package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.crypto.FloccusCrypto
import com.example.data.db.WdLinksDatabase
import com.example.model.BookmarkGroup
import com.example.model.BookmarkItem
import com.example.model.ClicksData
import com.example.model.DomainGroup
import com.example.model.FolderSuggestion
import com.example.model.ReadLaterItem
import com.example.model.RecentFolder
import com.example.model.SyncStateStatus
import com.example.model.SyncStatus
import com.example.model.WebDavConfig
import com.example.network.MetadataFetcher
import com.example.network.WebDavClient
import com.example.parser.NetscapeBookmarkParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.text.Normalizer

class BookmarkRepository private constructor(private val context: Context) {

    companion object {
        @Volatile
        private var INSTANCE: BookmarkRepository? = null
        private const val READ_LATER_FILE = "leer-despues.json"
        private const val PREFS_SYNC_FILE = "wdlinks_preferencias.json"
        private const val PREFS_UPDATED_KEY = "wdlinks_prefs_updated"
        private const val RECENT_SEARCHES_KEY = "floccus_recent_searches"

        fun getInstance(context: Context): BookmarkRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: BookmarkRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private val prefs: SharedPreferences = context.getSharedPreferences("wdlinks_prefs", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(Dispatchers.IO + Job())

    private val db = WdLinksDatabase.getInstance(context)
    private val indexManager = SqliteIndexManager(db.wdLinksDao())

    private val _config = MutableStateFlow(loadConfigFromPrefs())
    val config: StateFlow<WebDavConfig> = _config.asStateFlow()

    private val webDavClient = WebDavClient { _config.value }
    val metadataFetcher = MetadataFetcher(
        configProvider = { _config.value },
        onMetadataFetched = { url, meta -> indexManager.saveUrlMetadata(url, meta) }
    )

    private val _tree = MutableStateFlow<List<BookmarkItem>>(emptyList())
    val tree: StateFlow<List<BookmarkItem>> = _tree.asStateFlow()

    val readLaterItems: StateFlow<List<ReadLaterItem>> = indexManager.observeReadLater()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _clicksData = MutableStateFlow(ClicksData())
    val clicksData: StateFlow<ClicksData> = _clicksData.asStateFlow()

    private val _recentFolders = MutableStateFlow<List<RecentFolder>>(emptyList())
    val recentFolders: StateFlow<List<RecentFolder>> = _recentFolders.asStateFlow()

    private val _syncStatus = MutableStateFlow(SyncStatus(status = SyncStateStatus.IDLE, message = "Listo"))
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private val _currentFolderId = MutableStateFlow<String?>(null)
    val currentFolderId: StateFlow<String?> = _currentFolderId.asStateFlow()

    private val _isPasswordRequired = MutableStateFlow(false)
    val isPasswordRequired: StateFlow<Boolean> = _isPasswordRequired.asStateFlow()

    private val _isBiometricPromptReady = MutableStateFlow(false)
    val isBiometricPromptReady: StateFlow<Boolean> = _isBiometricPromptReady.asStateFlow()

    private var autoUploadJob: Job? = null
    private var prefsSyncJob: Job? = null
    @Volatile
    private var prefsUpdatedAt: Long = prefs.getLong(PREFS_UPDATED_KEY, 0L)
    private val treeMutex = Mutex()
    @Volatile
    private var localCacheInitialized = false

    @Volatile
    private var lastProcessedClipboardText: String? = null

    data class SavedSharedResult(
        val item: BookmarkItem,
        val folderId: String,
        val folderTitle: String
    )

    private data class PendingSharedEntry(
        val item: BookmarkItem,
        val folderId: String?,
        val folderTitle: String?
    )

    init {
        lastProcessedClipboardText = prefs.getString("last_clipboard_processed", null)
        scope.launch {
            loadClicksCache()
            loadRecentFoldersCache()
            indexManager.preloadMetadataInto(metadataFetcher)
            ensureLocalCacheLoaded()
            // Try incremental remote sync
            refreshFromRemote(false)
        }
    }

    private fun ensureLocalCacheLoaded() {
        if (localCacheInitialized) return
        synchronized(this) {
            if (!localCacheInitialized) {
                loadLocalCache()
                localCacheInitialized = true
            }
        }
    }

    fun hasBiometricForFile(file: String = _config.value.activeFile): Boolean {
        return prefs.contains("bio_pass_$file")
    }

    fun getBiometricCredentials(file: String = _config.value.activeFile): Pair<String, String>? {
        val pass = prefs.getString("bio_pass_$file", null) ?: return null
        val salt = prefs.getString("bio_salt_$file", file) ?: file
        return pass to salt
    }

    fun saveBiometricCredentials(file: String, pass: String, salt: String) {
        prefs.edit()
            .putString("bio_pass_$file", pass)
            .putString("bio_salt_$file", salt)
            .apply()
    }

    fun getKnownFiles(): List<String> {
        val set = mutableSetOf("bookmarks.html")
        val saved = prefs.getStringSet("known_files_set", emptySet()) ?: emptySet()
        set.addAll(saved)
        set.add(_config.value.activeFile)
        return set.toList().sorted()
    }

    fun addKnownFile(fileName: String) {
        val set = (prefs.getStringSet("known_files_set", emptySet()) ?: emptySet()).toMutableSet()
        set.add(fileName)
        prefs.edit().putStringSet("known_files_set", set).apply()
    }

    suspend fun discoverServerFiles(): List<String> = withContext(Dispatchers.IO) {
        val remote = webDavClient.listHtmlFiles().getOrDefault(emptyList())
        val set = mutableSetOf("bookmarks.html")
        set.addAll(remote)
        set.addAll(getKnownFiles())
        val updated = set.toList().sorted()
        prefs.edit().putStringSet("known_files_set", set).apply()
        updated
    }

    suspend fun switchActiveFile(newFileName: String) = withContext(Dispatchers.IO) {
        val cleanName = newFileName.trim().trimStart('/')
        if (cleanName.isNotBlank()) {
            addKnownFile(cleanName)
            updateConfig(_config.value.copy(activeFile = cleanName))
            loadLocalCache()
            loadRecentFoldersCache()
            refreshFromRemote(false)
        }
    }

    private fun loadConfigFromPrefs(): WebDavConfig {
        val pinned = prefs.getStringSet("pinned_files_set", setOf("bookmarks.html"))?.toList() ?: listOf("bookmarks.html")
        return WebDavConfig(
            baseUrl = prefs.getString("webdav_url", "http://192.168.1.116/dav/floccus/") ?: "http://192.168.1.116/dav/floccus/",
            username = prefs.getString("webdav_user", "") ?: "",
            password = prefs.getString("webdav_pass", "") ?: "",
            activeFile = prefs.getString("active_file", "bookmarks.html") ?: "bookmarks.html",
            autoUpload = prefs.getBoolean("auto_upload", true),
            proxyType = prefs.getString("proxy_type", "local") ?: "local",
            proxyUrl = prefs.getString("proxy_url", "http://192.168.1.116:94/raw?url=") ?: "http://192.168.1.116:94/raw?url=",
            useProxy = prefs.getBoolean("use_proxy", true),
            openWithNewPipe = prefs.getBoolean("open_newpipe", false),
            clipboardMonitorEnabled = prefs.getBoolean("clipboard_monitor", false),
            sortMode = prefs.getString("sort_mode", "file") ?: "file",
            sortDirection = prefs.getInt("sort_direction", 1).let { if (it == -1) -1 else 1 },
            viewMode = prefs.getString("view_mode", "list") ?: "list",
            openInPrivateMode = prefs.getBoolean("open_in_private_mode", false),
            pinnedFiles = pinned,
            isDarkMode = if (prefs.contains("dark_mode")) prefs.getBoolean("dark_mode", false) else null,
            fontSizePx = prefs.getInt("font_size_px", 15),
            iconSizeDp = prefs.getInt("icon_size_dp", 22),
            themeColor = prefs.getString("theme_color", "blue") ?: "blue",
            amoledDark = prefs.getBoolean("amoled_dark", false),
            calendarMode = prefs.getString("floccus_calendar_mode", "added") ?: "added"
        )
    }

    fun updateConfig(newConfig: WebDavConfig, syncRemote: Boolean = true) {
        val oldConfig = _config.value
        _config.value = newConfig
        prefs.edit()
            .putString("webdav_url", newConfig.baseUrl)
            .putString("webdav_user", newConfig.username)
            .putString("webdav_pass", newConfig.password)
            .putString("active_file", newConfig.activeFile)
            .putBoolean("auto_upload", newConfig.autoUpload)
            .putString("proxy_type", newConfig.proxyType)
            .putString("proxy_url", newConfig.proxyUrl)
            .putBoolean("use_proxy", newConfig.useProxy)
            .putBoolean("open_newpipe", newConfig.openWithNewPipe)
            .putBoolean("clipboard_monitor", newConfig.clipboardMonitorEnabled)
            .putString("sort_mode", newConfig.sortMode)
            .putInt("sort_direction", if (newConfig.sortDirection == -1) -1 else 1)
            .putString("view_mode", newConfig.viewMode)
            .putBoolean("open_in_private_mode", newConfig.openInPrivateMode)
            .putStringSet("pinned_files_set", newConfig.pinnedFiles.toSet())
            .putInt("font_size_px", newConfig.fontSizePx)
            .putInt("icon_size_dp", newConfig.iconSizeDp)
            .putString("theme_color", newConfig.themeColor)
            .putBoolean("amoled_dark", newConfig.amoledDark)
            .putString("floccus_calendar_mode", newConfig.calendarMode)
            .apply()

        if (newConfig.isDarkMode != null) {
            prefs.edit().putBoolean("dark_mode", newConfig.isDarkMode).apply()
        } else {
            prefs.edit().remove("dark_mode").apply()
        }

        val syncedFieldChanged =
            newConfig.isDarkMode != oldConfig.isDarkMode ||
                newConfig.viewMode != oldConfig.viewMode ||
                newConfig.openWithNewPipe != oldConfig.openWithNewPipe ||
                newConfig.sortMode != oldConfig.sortMode ||
                newConfig.sortDirection != oldConfig.sortDirection
        if (syncRemote && syncedFieldChanged) {
            schedulePrefsSyncSave()
        }
    }

    fun togglePinFile(fileName: String) {
        val current = _config.value.pinnedFiles.toMutableList()
        if (current.contains(fileName)) {
            current.remove(fileName)
        } else {
            current.add(fileName)
        }
        updateConfig(_config.value.copy(pinnedFiles = current))
    }

    fun getRecentFoldersFileName(): String {
        val active = _config.value.activeFile
        val base = active.substringBeforeLast(".")
        return "${base}_recent.json"
    }

    fun getRecentFoldersStorageKey(): String {
        return "floccus_recent_folders_${_config.value.activeFile}"
    }

    private fun getLastOpenedFolderStorageKey(): String {
        return "last_opened_folder_id_${_config.value.activeFile}"
    }

    fun setFolder(folderId: String?) {
        _currentFolderId.value = folderId
        if (folderId != null) {
            prefs.edit().putString(getLastOpenedFolderStorageKey(), folderId).apply()
            val f = findFolderById(_tree.value, folderId)
            if (f != null) {
                registerFolderVisit(f.id, f.title)
            }
        }
    }

    fun registerFolderVisit(id: String, title: String) {
        if (id.isBlank() || title.isBlank()) return
        val list = _recentFolders.value.filter { it.id != id }.toMutableList()
        list.add(0, RecentFolder(id, title, System.currentTimeMillis()))
        val trimmed = if (list.size > 25) list.subList(0, 25) else list
        _recentFolders.value = trimmed
        saveRecentFoldersCache(trimmed)
        scope.launch {
            saveRecentFoldersRemote(trimmed)
        }
    }

    suspend fun clearRecentFolders() = withContext(Dispatchers.IO) {
        _recentFolders.value = emptyList()
        prefs.edit()
            .remove(getRecentFoldersStorageKey())
            .remove(getLastOpenedFolderStorageKey())
            .apply()
        val recentFile = getRecentFoldersFileName()
        val activeFile = _config.value.activeFile
        var emptyBody = "[]"
        val pass = prefs.getString("enc_pass_$activeFile", null)
        val salt = prefs.getString("enc_salt_$activeFile", activeFile) ?: activeFile
        if (!pass.isNullOrBlank()) {
            try {
                emptyBody = FloccusCrypto.encryptAES(pass, emptyBody, salt)
            } catch (_: Exception) {}
        }
        try {
            webDavClient.putFile(recentFile, emptyBody)
        } catch (_: Exception) {}
    }

    suspend fun refreshFromRemote(
        forcePromptPassword: Boolean = false,
        providedPass: String? = null,
        providedSalt: String? = null,
        forceReload: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val activeFile = _config.value.activeFile
        _syncStatus.value = SyncStatus(
            status = SyncStateStatus.SYNCING,
            message = "Comprobando cambios...",
            phase = "Comprobando firmas en servidor..."
        )

        // Fetch clicks, recent folders, read-later, and synced preferences concurrently
        coroutineScope {
            val sideJob1 = async { fetchClicksAndRecentFoldersRemote() }
            val sideJob2 = async { fetchReadLaterRemote() }
            val sideJob3 = async { loadSyncedPreferences() }
            sideJob1.await()
            sideJob2.await()
            sideJob3.await()
        }

        val pending = getPendingSharedEntries()
        val storedState = indexManager.getFileState(activeFile)
        val hasPopulatedIndex = _tree.value.isNotEmpty() && (storedState?.totalItems ?: 0) > 0

        // Fast HEAD check: skip downloading if ETag / Last-Modified matches stored state and no pending local shares exist
        if (!forceReload && !forcePromptPassword && pending.isEmpty() && hasPopulatedIndex && storedState != null &&
            (storedState.etag.isNotBlank() || storedState.lastModifiedHeader.isNotBlank())
        ) {
            val headRes = webDavClient.headFile(activeFile)
            if (headRes.isSuccess) {
                val head = headRes.getOrThrow()
                val etagMatches = head.etag.isNotBlank() && storedState.etag.isNotBlank() && head.etag == storedState.etag
                val modMatches = head.etag.isBlank() && head.lastModified.isNotBlank() &&
                    storedState.lastModifiedHeader.isNotBlank() && head.lastModified == storedState.lastModifiedHeader
                if (etagMatches || modMatches) {
                    indexManager.updateFileStateTimestamps(activeFile)
                    _syncStatus.value = SyncStatus(
                        status = SyncStateStatus.SUCCESS,
                        message = "Sin cambios (SQLite al día)",
                        lastSyncTime = System.currentTimeMillis(),
                        processedItems = storedState.totalItems,
                        totalItems = storedState.totalItems,
                        skippedItems = storedState.totalItems,
                        updatedItems = 0,
                        phase = "Al día"
                    )
                    return@withContext Result.success(Unit)
                }
            }
        }

        _syncStatus.value = SyncStatus(
            status = SyncStateStatus.SYNCING,
            message = "Descargando $activeFile...",
            phase = "Descargando cambios..."
        )

        val useCondHeaders = !forceReload && !forcePromptPassword && pending.isEmpty() && hasPopulatedIndex && storedState != null
        val remoteResult = webDavClient.getFileWithMetadata(
            fileName = activeFile,
            ifNoneMatch = if (useCondHeaders) storedState?.etag else null,
            ifModifiedSince = if (useCondHeaders && storedState?.etag.isNullOrBlank()) storedState?.lastModifiedHeader else null
        )

        if (remoteResult.isSuccess) {
            val response = remoteResult.getOrThrow()
            if (response.notModified && hasPopulatedIndex) {
                indexManager.updateFileStateTimestamps(activeFile, etag = response.etag, lastModifiedHeader = response.lastModified)
                val total = storedState?.totalItems ?: 0
                _syncStatus.value = SyncStatus(
                    status = SyncStateStatus.SUCCESS,
                    message = "Sin cambios (304)",
                    lastSyncTime = System.currentTimeMillis(),
                    processedItems = total,
                    totalItems = total,
                    skippedItems = total,
                    updatedItems = 0,
                    phase = "Al día"
                )
                return@withContext Result.success(Unit)
            }

            var content = response.content
            if (FloccusCrypto.isContentEncrypted(content)) {
                val pass = providedPass ?: prefs.getString("enc_pass_$activeFile", null)
                val salt = providedSalt ?: prefs.getString("enc_salt_$activeFile", activeFile) ?: activeFile

                if (pass.isNullOrBlank()) {
                    _isPasswordRequired.value = true
                    _syncStatus.value = SyncStatus(
                        status = SyncStateStatus.ERROR,
                        message = "Archivo cifrado. Contraseña requerida."
                    )
                    return@withContext Result.failure(Exception("Archivo cifrado"))
                }

                try {
                    content = FloccusCrypto.decryptAES(pass, content, salt)
                    prefs.edit()
                        .putString("enc_pass_$activeFile", pass)
                        .putString("enc_salt_$activeFile", salt)
                        .apply()
                    _isPasswordRequired.value = false
                } catch (e: Exception) {
                    com.example.diagnostics.AppDiagnostics.logError("CRYPTO", "Error al descifrar archivo '$activeFile'", e)
                    _isPasswordRequired.value = true
                    _syncStatus.value = SyncStatus(
                        status = SyncStateStatus.ERROR,
                        message = "Contraseña de cifrado incorrecta"
                    )
                    return@withContext Result.failure(e)
                }
            } else {
                _isPasswordRequired.value = false
            }

            val fileSignature = NetscapeBookmarkParser.computeSha256(content)
            if (pending.isEmpty() && hasPopulatedIndex && storedState != null && storedState.fileSignature == fileSignature) {
                indexManager.updateFileStateTimestamps(
                    activeFile = activeFile,
                    etag = response.etag,
                    lastModifiedHeader = response.lastModified,
                    fileSignature = fileSignature
                )
                val total = storedState.totalItems
                _syncStatus.value = SyncStatus(
                    status = SyncStateStatus.SUCCESS,
                    message = "Sin cambios (firma verificada)",
                    lastSyncTime = System.currentTimeMillis(),
                    processedItems = total,
                    totalItems = total,
                    skippedItems = total,
                    updatedItems = 0,
                    phase = "Al día"
                )
                return@withContext Result.success(Unit)
            }

            val parsedTree = NetscapeBookmarkParser.parse(content)
            val workingTree = parsedTree.map { it.deepCopy() }.toMutableList()
            var addedPendingAny = false
            if (pending.isNotEmpty()) {
                pending.forEach { entry ->
                    val targetFolder = resolveOrCreateShareFolder(workingTree, entry.folderId, entry.folderTitle)
                    val existingUrls = flattenBookmarks(listOf(targetFolder)).map { it.url }.toSet()
                    if (!existingUrls.contains(entry.item.url)) {
                        val copy = entry.item.copy(parentId = targetFolder.id)
                        targetFolder.children.add(copy)
                        addedPendingAny = true
                    }
                }
            }

            val emitProgressive = _tree.value.isEmpty()
            val syncResult = treeMutex.withLock {
                val res = indexManager.syncTreeIncremental(
                    activeFile = activeFile,
                    tree = workingTree,
                    fallbackDatesMap = _clicksData.value.dates,
                    fileSignature = fileSignature,
                    etag = response.etag,
                    lastModifiedHeader = response.lastModified,
                    emitProgressiveTree = emitProgressive
                ) { processed, total, skipped, updated, partialTree ->
                    if (partialTree != null && partialTree.isNotEmpty()) {
                        _tree.value = partialTree
                    }
                    _syncStatus.value = SyncStatus(
                        status = SyncStateStatus.SYNCING,
                        message = "Indexando $processed/$total...",
                        processedItems = processed,
                        totalItems = total,
                        skippedItems = skipped,
                        updatedItems = updated,
                        phase = if (skipped > 0) "Actualizando ($skipped omitidos)" else "Indexando en SQLite"
                    )
                }
                _tree.value = workingTree
                val serializedToCache = NetscapeBookmarkParser.serialize(workingTree)
                saveLocalCache(serializedToCache)
                res
            }

            prewarmFavicons(workingTree)
            if (addedPendingAny) {
                scope.launch { uploadToServer() }
            }

            _syncStatus.value = SyncStatus(
                status = SyncStateStatus.SUCCESS,
                message = "Sincronizado (${syncResult.updatedItems} act. · ${syncResult.skippedItems} sin cambios)",
                lastSyncTime = System.currentTimeMillis(),
                processedItems = syncResult.totalItems,
                totalItems = syncResult.totalItems,
                skippedItems = syncResult.skippedItems,
                updatedItems = syncResult.updatedItems,
                phase = "Completado"
            )
            Result.success(Unit)
        } else {
            val err = remoteResult.exceptionOrNull()
            com.example.diagnostics.AppDiagnostics.logError("WEBDAV_SYNC", "Fallo al descargar '$activeFile' (${err?.message ?: "Sin conexión"})", err)
            _syncStatus.value = SyncStatus(
                status = SyncStateStatus.OFFLINE,
                message = "Modo offline activo (${err?.message ?: "Sin conexión"})"
            )
            Result.failure(err ?: Exception("Offline"))
        }
    }

    private suspend fun fetchClicksAndRecentFoldersRemote() {
        try {
            val clicksRes = webDavClient.getFile("floccus_clicks.json")
            if (clicksRes.isSuccess) {
                parseClicksJson(clicksRes.getOrThrow())
            }
        } catch (_: Exception) {}

        fetchRecentFoldersRemote()
    }

    private suspend fun fetchRecentFoldersRemote() {
        val recentFile = getRecentFoldersFileName()
        try {
            val rfRes = webDavClient.getFile(recentFile)
            if (rfRes.isSuccess) {
                var text = rfRes.getOrThrow()
                if (FloccusCrypto.isContentEncrypted(text)) {
                    val activeFile = _config.value.activeFile
                    val pass = prefs.getString("enc_pass_$activeFile", null)
                    val salt = prefs.getString("enc_salt_$activeFile", activeFile) ?: activeFile
                    if (!pass.isNullOrBlank()) {
                        val possibleSalts = listOf(salt, activeFile, "floccus", recentFile)
                        for (s in possibleSalts) {
                            try {
                                text = FloccusCrypto.decryptAES(pass, text, s)
                                break
                            } catch (_: Exception) {}
                        }
                    }
                }
                if (parseRecentFoldersJson(text)) {
                    saveRecentFoldersCache(_recentFolders.value)
                    return
                }
            }
        } catch (_: Exception) {}

        loadRecentFoldersCache()
    }

    private fun parseClicksJson(jsonStr: String) {
        try {
            val json = JSONObject(jsonStr)
            val clicksMap = mutableMapOf<String, Int>()
            val pinnedSet = mutableSetOf<String>()
            val ratingsMap = mutableMapOf<String, Int>()
            val datesMap = mutableMapOf<String, Long>()
            val clickLogMap = mutableMapOf<String, MutableList<Long>>()
            val favoritesSet = mutableSetOf<String>()

            if (json.has("clicks")) {
                val cObj = json.getJSONObject("clicks")
                cObj.keys().forEach { k -> clicksMap[k] = cObj.getInt(k) }
            }
            if (json.has("pinned")) {
                val pArr = json.getJSONArray("pinned")
                for (i in 0 until pArr.length()) pinnedSet.add(pArr.getString(i))
            }
            if (json.has("favorites")) {
                val fArr = json.getJSONArray("favorites")
                for (i in 0 until fArr.length()) favoritesSet.add(fArr.getString(i))
            }
            if (json.has("ratings")) {
                val rObj = json.getJSONObject("ratings")
                rObj.keys().forEach { k -> ratingsMap[k] = rObj.getInt(k) }
            }
            if (json.has("dates")) {
                val dObj = json.getJSONObject("dates")
                dObj.keys().forEach { k -> datesMap[k] = dObj.getLong(k) }
            }
            if (json.has("clickLog")) {
                val clObj = json.getJSONObject("clickLog")
                clObj.keys().forEach { k ->
                    val arr = clObj.optJSONArray(k)
                    if (arr != null) {
                        val list = mutableListOf<Long>()
                        for (i in 0 until arr.length()) {
                            val ts = arr.optLong(i, 0L)
                            if (ts > 0L) list.add(ts)
                        }
                        if (list.isNotEmpty()) clickLogMap[k] = list
                    }
                }
            }

            val data = ClicksData(clicksMap, pinnedSet, ratingsMap, datesMap, clickLogMap, favoritesSet)
            _clicksData.value = data
            saveClicksCache(data)
        } catch (_: Exception) {}
    }

    private fun parseRecentFoldersJson(jsonStr: String): Boolean {
        return try {
            val arr = JSONArray(jsonStr)
            val list = mutableListOf<RecentFolder>()
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                list.add(RecentFolder(item.getString("id"), item.getString("title"), item.optLong("timestamp", System.currentTimeMillis())))
            }
            _recentFolders.value = list
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun saveRecentFoldersRemote(list: List<RecentFolder>) = withContext(Dispatchers.IO) {
        val recentFile = getRecentFoldersFileName()
        val activeFile = _config.value.activeFile
        val arr = JSONArray()
        list.forEach {
            val obj = JSONObject()
            obj.put("id", it.id)
            obj.put("title", it.title)
            obj.put("timestamp", it.timestamp)
            arr.put(obj)
        }
        val plainJson = arr.toString(2)
        var finalBody = plainJson
        val pass = prefs.getString("enc_pass_$activeFile", null)
        val salt = prefs.getString("enc_salt_$activeFile", activeFile) ?: activeFile
        if (!pass.isNullOrBlank()) {
            try {
                finalBody = FloccusCrypto.encryptAES(pass, plainJson, salt)
            } catch (_: Exception) {}
        }
        try {
            webDavClient.putFile(recentFile, finalBody)
        } catch (_: Exception) {}
    }

    suspend fun uploadToServer(skipEncryption: Boolean = false): Result<Unit> = withContext(Dispatchers.IO) {
        _syncStatus.value = SyncStatus(status = SyncStateStatus.SYNCING, message = "Subiendo cambios...", phase = "Subiendo cambios...")
        val activeFile = _config.value.activeFile
        val plainSerialized = NetscapeBookmarkParser.serialize(_tree.value)
        var content = plainSerialized

        val pass = prefs.getString("enc_pass_$activeFile", null)
        val salt = prefs.getString("enc_salt_$activeFile", activeFile) ?: activeFile
        if (!skipEncryption && !pass.isNullOrBlank()) {
            content = FloccusCrypto.encryptAES(pass, content, salt)
        }

        val putResult = webDavClient.putFile(activeFile, content)
        if (putResult.isSuccess) {
            saveLocalCache(plainSerialized)
            val fileSig = NetscapeBookmarkParser.computeSha256(plainSerialized)
            indexManager.updateFileStateTimestamps(activeFile = activeFile, fileSignature = fileSig)
            saveClicksAndRecentFoldersRemote()
            removePendingSharedLinks(getPendingSharedLinks().map { it.url }.toSet())
            _syncStatus.value = SyncStatus(
                status = SyncStateStatus.SUCCESS,
                message = "Guardado en servidor",
                lastSyncTime = System.currentTimeMillis(),
                phase = "Completado"
            )
            Result.success(Unit)
        } else {
            val err = putResult.exceptionOrNull()
            com.example.diagnostics.AppDiagnostics.logError("WEBDAV_UPLOAD", "Error al subir '$activeFile' (${err?.message ?: "desconocido"})", err)
            _syncStatus.value = SyncStatus(
                status = SyncStateStatus.ERROR,
                message = "Error al subir (${err?.message})"
            )
            Result.failure(err ?: Exception("Upload error"))
        }
    }

    private suspend fun saveClicksAndRecentFoldersRemote() {
        try {
            val clicksObj = JSONObject()
            clicksObj.put("lastSaved", System.currentTimeMillis())

            val cMap = JSONObject()
            _clicksData.value.clicks.forEach { (k, v) -> cMap.put(k, v) }
            clicksObj.put("clicks", cMap)

            val pArr = JSONArray()
            _clicksData.value.pinned.forEach { pArr.put(it) }
            clicksObj.put("pinned", pArr)

            val fArr = JSONArray()
            _clicksData.value.favorites.forEach { fArr.put(it) }
            clicksObj.put("favorites", fArr)

            val rMap = JSONObject()
            _clicksData.value.ratings.forEach { (k, v) -> rMap.put(k, v) }
            clicksObj.put("ratings", rMap)

            val dMap = JSONObject()
            _clicksData.value.dates.forEach { (k, v) -> dMap.put(k, v) }
            clicksObj.put("dates", dMap)

            val clMap = JSONObject()
            _clicksData.value.clickLog.forEach { (k, list) ->
                val arr = JSONArray()
                list.forEach { arr.put(it) }
                clMap.put(k, arr)
            }
            clicksObj.put("clickLog", clMap)

            webDavClient.putFile("floccus_clicks.json", clicksObj.toString(2))
        } catch (e: Exception) {
            com.example.diagnostics.AppDiagnostics.logError("CLICKS_SYNC", "Error guardando floccus_clicks.json", e)
        }

        saveRecentFoldersRemote(_recentFolders.value)
    }

    private fun scheduleAutoUpload() {
        if (!_config.value.autoUpload) return
        autoUploadJob?.cancel()
        autoUploadJob = scope.launch {
            delay(2000)
            uploadToServer()
        }
    }

    // CRUD OPERATIONS
    suspend fun addBookmark(
        title: String,
        url: String,
        targetFolderId: String?,
        groupName: String?,
        tag: String?,
        newFolderName: String? = null,
        rating: Int = 0,
        rawTags: String = ""
    ) = withContext(Dispatchers.IO) {
        val meta = withTimeoutOrNull(3000L) { metadataFetcher.fetchMetadata(url) }
        val finalTitleRaw = if (title.isNotBlank()) title else (meta?.title?.ifEmpty { url } ?: url)
        var finalTitle = finalTitleRaw

        if (!tag.isNullOrBlank()) {
            val cleanTag = if (tag.startsWith("#")) tag else "#$tag"
            if (!finalTitle.contains(cleanTag, ignoreCase = true)) {
                finalTitle = "$finalTitle $cleanTag"
            }
        }

        if (!groupName.isNullOrBlank()) {
            finalTitle = "$groupName :: $finalTitle"
        }

        val now = System.currentTimeMillis()
        val newItem = BookmarkItem(
            id = "b_${now}_${(1000..9999).random()}",
            title = finalTitle,
            url = url,
            rawTags = rawTags,
            dateAdded = now,
            lastModified = now,
            icon = meta?.favicon ?: "",
            articleImage = meta?.articleImage ?: "",
            description = meta?.description ?: "",
            isFolder = false,
            parentId = targetFolderId
        )

        treeMutex.withLock {
            ensureLocalCacheLoaded()
            val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
            if (!newFolderName.isNullOrBlank()) {
                val createdFolder = BookmarkItem(
                    id = "f_${now}_${(1000..9999).random()}",
                    title = newFolderName.trim(),
                    dateAdded = now,
                    isFolder = true,
                    parentId = targetFolderId
                )
                newItem.parentId = createdFolder.id
                createdFolder.children.add(newItem)
                if (targetFolderId == null) {
                    currentList.add(createdFolder)
                } else {
                    val parentFolder = findFolderById(currentList, targetFolderId)
                    if (parentFolder != null) {
                        parentFolder.children.add(createdFolder)
                    } else {
                        createdFolder.parentId = null
                        currentList.add(createdFolder)
                    }
                }
            } else if (targetFolderId == null) {
                currentList.add(newItem)
            } else {
                val folder = findFolderById(currentList, targetFolderId)
                if (folder != null) {
                    folder.children.add(newItem)
                } else {
                    newItem.parentId = null
                    currentList.add(newItem)
                }
            }

            if (rating in 1..5) {
                val newRatings = _clicksData.value.ratings.toMutableMap()
                newRatings[url] = rating
                val updatedClicks = _clicksData.value.copy(ratings = newRatings)
                _clicksData.value = updatedClicks
                saveClicksCache(updatedClicks)
            }

            persistTreeToLocalAndSqliteLocked(currentList)
        }
        scheduleAutoUpload()
    }

    suspend fun addFolder(name: String, parentId: String?, subName: String?) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val newFolder = BookmarkItem(
            id = "f_${now}_${(1000..9999).random()}",
            title = name.trim(),
            dateAdded = now,
            isFolder = true,
            parentId = parentId
        )

        if (!subName.isNullOrBlank()) {
            val sub = BookmarkItem(
                id = "f_${now + 1}_${(1000..9999).random()}",
                title = subName.trim(),
                dateAdded = now,
                isFolder = true,
                parentId = newFolder.id
            )
            newFolder.children.add(sub)
        }

        treeMutex.withLock {
            val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
            if (parentId == null) {
                currentList.add(0, newFolder)
            } else {
                val parent = findFolderById(currentList, parentId)
                if (parent != null) {
                    parent.children.add(0, newFolder)
                } else {
                    currentList.add(0, newFolder)
                }
            }
            persistTreeToLocalAndSqliteLocked(currentList)
        }
        scheduleAutoUpload()
    }

    suspend fun updateItem(
        id: String,
        isFolder: Boolean,
        newTitle: String,
        newUrl: String,
        newRating: Int,
        newParentId: String?,
        newRawTags: String? = null
    ) = withContext(Dispatchers.IO) {
        treeMutex.withLock {
            val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
            val item = (if (isFolder) findFolderById(currentList, id) else findBookmarkById(currentList, id)) ?: return@withContext

            val oldUrl = item.url
            item.title = newTitle.trim()
            item.lastModified = System.currentTimeMillis()

            if (!isFolder) {
                item.url = newUrl.trim()
                if (newRawTags != null) {
                    item.rawTags = newRawTags.trim()
                }
                val data = _clicksData.value
                val newClicks = data.clicks.toMutableMap()
                val newPinned = data.pinned.toMutableSet()
                val newFavorites = data.favorites.toMutableSet()
                val newDates = data.dates.toMutableMap()
                val newRatings = data.ratings.toMutableMap()
                val newClickLog = data.clickLog.toMutableMap()

                if (oldUrl.isNotBlank() && oldUrl != item.url) {
                    newClicks[oldUrl]?.let {
                        newClicks[item.url] = it
                        newClicks.remove(oldUrl)
                    }
                    newClickLog[oldUrl]?.let {
                        newClickLog[item.url] = it
                        newClickLog.remove(oldUrl)
                    }
                    if (newPinned.contains(oldUrl)) {
                        newPinned.remove(oldUrl)
                        newPinned.add(item.url)
                    }
                    if (newFavorites.contains(oldUrl)) {
                        newFavorites.remove(oldUrl)
                        newFavorites.add(item.url)
                    }
                    newDates[oldUrl]?.let {
                        newDates[item.url] = it
                        newDates.remove(oldUrl)
                    }
                    newRatings.remove(oldUrl)
                }

                if (newRating > 0) {
                    newRatings[item.url] = newRating
                } else {
                    newRatings.remove(item.url)
                }
                val updatedClicks = ClicksData(newClicks, newPinned, newRatings, newDates, newClickLog, newFavorites)
                _clicksData.value = updatedClicks
                saveClicksCache(updatedClicks)
            }

            if (item.parentId != newParentId) {
                if (!isFolder || (newParentId != id && !isNodeInsideBranch(item, newParentId))) {
                    moveSingleNodeToFolder(currentList, id, isFolder, newParentId)
                }
            }

            persistTreeToLocalAndSqliteLocked(currentList)
        }
        scheduleAutoUpload()
    }

    suspend fun deleteItem(id: String, isFolder: Boolean) = withContext(Dispatchers.IO) {
        treeMutex.withLock {
            val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
            val updatedClicks = _clicksData.value.deepCopy()
            val removed = removeItemRecursive(currentList, id, updatedClicks)
            if (removed) {
                _clicksData.value = updatedClicks
                saveClicksCache(updatedClicks)
            }
            persistTreeToLocalAndSqliteLocked(currentList)
        }
        scheduleAutoUpload()
    }

    private fun removeItemRecursive(nodes: MutableList<BookmarkItem>, id: String, targetClicks: ClicksData): Boolean {
        val iter = nodes.iterator()
        while (iter.hasNext()) {
            val n = iter.next()
            if (n.id == id) {
                removeClicksForBranch(n, targetClicks)
                iter.remove()
                return true
            }
            if (n.isFolder && removeItemRecursive(n.children, id, targetClicks)) return true
        }
        return false
    }

    private fun removeClicksForBranch(node: BookmarkItem, targetClicks: ClicksData) {
        if (!node.isFolder && node.url.isNotBlank()) {
            targetClicks.clicks.remove(node.url)
            targetClicks.pinned.remove(node.url)
            targetClicks.favorites.remove(node.url)
            targetClicks.ratings.remove(node.url)
            targetClicks.dates.remove(node.url)
            targetClicks.clickLog.remove(node.url)
        } else if (node.isFolder) {
            node.children.forEach { removeClicksForBranch(it, targetClicks) }
        }
    }

    suspend fun restoreTreeSnapshot(snapshotTree: List<BookmarkItem>, snapshotClicks: ClicksData) = withContext(Dispatchers.IO) {
        treeMutex.withLock {
            val restoredTree = snapshotTree.map { it.deepCopy() }
            val restoredClicks = snapshotClicks.deepCopy()
            _clicksData.value = restoredClicks
            saveClicksCache(restoredClicks)
            persistTreeToLocalAndSqliteLocked(restoredTree)
        }
        scheduleAutoUpload()
    }

    fun togglePin(url: String) {
        scope.launch(Dispatchers.IO) {
            val data = _clicksData.value
            val newPinned = data.pinned.toMutableSet()
            val willPin = !newPinned.contains(url)
            if (willPin) {
                newPinned.add(url)
            } else {
                newPinned.remove(url)
            }
            val newData = data.copy(pinned = newPinned)
            _clicksData.value = newData
            saveClicksCache(newData)

            if (willPin) {
                treeMutex.withLock {
                    val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
                    if (moveUrlToTopInParentList(currentList, url)) {
                        persistTreeToLocalAndSqliteLocked(currentList)
                    }
                }
            }
            scheduleAutoUpload()
        }
    }

    fun toggleFavorite(url: String, forceState: Boolean? = null): Boolean {
        if (url.isBlank()) return false
        val data = _clicksData.value
        val newFavorites = data.favorites.toMutableSet()
        val willFavorite = forceState ?: !newFavorites.contains(url)
        if (willFavorite) newFavorites.add(url) else newFavorites.remove(url)
        val newData = data.copy(favorites = newFavorites)
        _clicksData.value = newData
        scope.launch(Dispatchers.IO) {
            saveClicksCache(newData)
            scheduleAutoUpload()
        }
        return willFavorite
    }

    private fun moveUrlToTopInParentList(nodes: MutableList<BookmarkItem>, url: String): Boolean {
        val idx = nodes.indexOfFirst { !it.isFolder && it.url == url }
        if (idx > 0) {
            val item = nodes.removeAt(idx)
            nodes.add(0, item)
            return true
        } else if (idx == 0) {
            return false
        }
        for (n in nodes) {
            if (n.isFolder && moveUrlToTopInParentList(n.children, url)) return true
        }
        return false
    }

    fun recordClick(url: String) {
        scope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val data = _clicksData.value
            val newClicks = data.clicks.toMutableMap()
            val current = newClicks[url] ?: 0
            newClicks[url] = current + 1
            val newDates = data.dates.toMutableMap()
            newDates[url] = now
            val newClickLog = data.clickLog.toMutableMap()
            val urlLog = (newClickLog[url]?.toMutableList() ?: mutableListOf()).apply {
                add(now)
                if (size > 500) removeAt(0)
            }
            newClickLog[url] = urlLog
            val newData = data.copy(clicks = newClicks, dates = newDates, clickLog = newClickLog)
            _clicksData.value = newData
            saveClicksCache(newData)
            scheduleAutoUpload()
        }
    }

    fun setRating(url: String, rating: Int) {
        scope.launch(Dispatchers.IO) {
            val data = _clicksData.value
            val newRatings = data.ratings.toMutableMap()
            if (newRatings[url] == rating) {
                newRatings.remove(url)
            } else {
                newRatings[url] = rating
            }
            val newData = data.copy(ratings = newRatings)
            _clicksData.value = newData
            saveClicksCache(newData)
            scheduleAutoUpload()
        }
    }

    suspend fun moveItemPosition(itemId: String, targetPosition: Int) = withContext(Dispatchers.IO) {
        bulkMoveItemsPosition(setOf(itemId), targetPosition)
    }

    suspend fun bulkMoveItemsPosition(ids: Set<String>, targetPosition: Int) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        treeMutex.withLock {
            val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
            val allTotalBookmarks = flattenBookmarks(currentList)
            val validPos = targetPosition.coerceIn(1, allTotalBookmarks.size.coerceAtLeast(1))

            val movedItems = mutableListOf<BookmarkItem>()

            fun extractFromTree(nodes: MutableList<BookmarkItem>) {
                val iter = nodes.iterator()
                while (iter.hasNext()) {
                    val n = iter.next()
                    if (ids.contains(n.id)) {
                        movedItems.add(n)
                        iter.remove()
                    } else if (n.isFolder) {
                        extractFromTree(n.children)
                    }
                }
            }
            extractFromTree(currentList)

            var bookmarkCounter = 0
            var inserted = false

            fun insertAtTarget(nodes: MutableList<BookmarkItem>): Boolean {
                var i = 0
                while (i < nodes.size) {
                    if (nodes[i].isFolder) {
                        if (insertAtTarget(nodes[i].children)) return true
                    } else {
                        bookmarkCounter++
                        if (bookmarkCounter == validPos) {
                            movedItems.forEach { it.parentId = nodes[i].parentId }
                            nodes.addAll(i, movedItems)
                            inserted = true
                            return true
                        }
                    }
                    i++
                }
                return false
            }

            insertAtTarget(currentList)

            if (!inserted) {
                movedItems.forEach { it.parentId = null }
                currentList.addAll(movedItems)
            }

            persistTreeToLocalAndSqliteLocked(currentList)
        }
        scheduleAutoUpload()
    }

    suspend fun bulkGroupSelected(ids: Set<String>, groupName: String) = withContext(Dispatchers.IO) {
        batchSetGroupName(ids, groupName, moveToFolderId = null)
    }

    suspend fun batchSetGroupName(
        ids: Set<String>,
        groupName: String,
        moveToFolderId: String? = null,
        shouldMoveToFolder: Boolean = false
    ) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        val cleanGroup = groupName.trim()
        treeMutex.withLock {
            val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
            val allBookmarks = flattenBookmarks(currentList)
            val targets = allBookmarks.filter { ids.contains(it.id) }
            val now = System.currentTimeMillis()

            targets.forEach { b ->
                val raw = if (b.title.contains("::")) b.title.split("::", limit = 2).last().trim() else b.title.trim()
                b.title = if (cleanGroup.isNotBlank()) "$cleanGroup :: $raw" else raw
                b.lastModified = now
            }

            if (shouldMoveToFolder) {
                val movedItems = mutableListOf<BookmarkItem>()
                fun extract(nodes: MutableList<BookmarkItem>) {
                    val iter = nodes.iterator()
                    while (iter.hasNext()) {
                        val n = iter.next()
                        if (!n.isFolder && ids.contains(n.id)) {
                            movedItems.add(n)
                            iter.remove()
                        } else if (n.isFolder) {
                            extract(n.children)
                        }
                    }
                }
                extract(currentList)
                if (moveToFolderId == null) {
                    movedItems.forEach {
                        it.parentId = null
                        currentList.add(it)
                    }
                } else {
                    val targetFolder = findFolderById(currentList, moveToFolderId)
                    if (targetFolder != null) {
                        movedItems.forEach {
                            it.parentId = moveToFolderId
                            targetFolder.children.add(it)
                        }
                    } else {
                        movedItems.forEach { it.parentId = null }
                        currentList.addAll(movedItems)
                    }
                }
            }

            persistTreeToLocalAndSqliteLocked(currentList)
        }
        scheduleAutoUpload()
    }

    suspend fun renameOrMergeGroup(oldName: String, newName: String): Int = withContext(Dispatchers.IO) {
        val oldTrim = oldName.trim()
        val newTrim = newName.trim()
        if (oldTrim.isBlank()) return@withContext 0
        var count = 0
        treeMutex.withLock {
            val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
            val allBookmarks = flattenBookmarks(currentList)
            val now = System.currentTimeMillis()
            allBookmarks.forEach { b ->
                val idx = b.title.indexOf("::")
                if (idx >= 0) {
                    val gName = NetscapeBookmarkParser.unescapeHtml(b.title.substring(0, idx).trim())
                    if (gName.equals(oldTrim, ignoreCase = false)) {
                        val rest = b.title.substring(idx + 2).trim()
                        b.title = if (newTrim.isNotBlank()) "$newTrim :: $rest" else rest
                        b.lastModified = now
                        count++
                    }
                }
            }
            if (count > 0) {
                persistTreeToLocalAndSqliteLocked(currentList)
            }
        }
        if (count > 0) scheduleAutoUpload()
        count
    }

    suspend fun bulkMoveSelected(ids: Set<String>, targetFolderId: String?) = withContext(Dispatchers.IO) {
        treeMutex.withLock {
            val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
            val movedItems = mutableListOf<BookmarkItem>()

            fun extract(nodes: MutableList<BookmarkItem>) {
                val iter = nodes.iterator()
                while (iter.hasNext()) {
                    val n = iter.next()
                    if (ids.contains(n.id)) {
                        movedItems.add(n)
                        iter.remove()
                    } else if (n.isFolder) {
                        extract(n.children)
                    }
                }
            }
            extract(currentList)

            if (targetFolderId == null) {
                movedItems.forEach {
                    it.parentId = null
                    currentList.add(it)
                }
            } else {
                val targetFolder = findFolderById(currentList, targetFolderId)
                if (targetFolder != null) {
                    movedItems.forEach {
                        it.parentId = targetFolderId
                        targetFolder.children.add(it)
                    }
                } else {
                    movedItems.forEach { it.parentId = null }
                    currentList.addAll(movedItems)
                }
            }

            persistTreeToLocalAndSqliteLocked(currentList)
        }
        scheduleAutoUpload()
    }

    suspend fun bulkDeleteSelected(ids: Set<String>) = withContext(Dispatchers.IO) {
        treeMutex.withLock {
            val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
            val updatedClicks = _clicksData.value.deepCopy()
            fun remove(nodes: MutableList<BookmarkItem>) {
                val iter = nodes.iterator()
                while (iter.hasNext()) {
                    val n = iter.next()
                    if (ids.contains(n.id)) {
                        removeClicksForBranch(n, updatedClicks)
                        iter.remove()
                    } else if (n.isFolder) {
                        remove(n.children)
                    }
                }
            }
            remove(currentList)
            _clicksData.value = updatedClicks
            saveClicksCache(updatedClicks)
            persistTreeToLocalAndSqliteLocked(currentList)
        }
        scheduleAutoUpload()
    }

    suspend fun groupYouTubeVideos() = withContext(Dispatchers.IO) {
        var changed = false
        treeMutex.withLock {
            val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
            var ytFolder = findFolderByName(currentList, "Vídeos de Youtube") ?: findFolderByName(currentList, "YouTube")
            if (ytFolder == null) {
                ytFolder = BookmarkItem(
                    id = "f_${System.currentTimeMillis()}_yt",
                    title = "Vídeos de Youtube",
                    dateAdded = System.currentTimeMillis(),
                    isFolder = true
                )
                currentList.add(0, ytFolder)
            }

            val ytRegex = "(?i)(?:youtube\\.com/(?:[^/]+/.*|(?:v|e(?:mbed)?)/|.*[?&]v=)|youtu\\.be/)".toRegex()
            val ytItems = mutableListOf<BookmarkItem>()

            fun extract(nodes: MutableList<BookmarkItem>) {
                val iter = nodes.iterator()
                while (iter.hasNext()) {
                    val n = iter.next()
                    if (n.id == ytFolder.id) continue
                    if (!n.isFolder && n.url.contains(ytRegex)) {
                        ytItems.add(n)
                        iter.remove()
                    } else if (n.isFolder) {
                        extract(n.children)
                    }
                }
            }
            extract(currentList)

            if (ytItems.isNotEmpty()) {
                ytItems.forEach {
                    it.parentId = ytFolder.id
                    ytFolder.children.add(it)
                }
                persistTreeToLocalAndSqliteLocked(currentList)
                changed = true
            }
        }
        if (changed) scheduleAutoUpload()
    }

    fun recordAppActive() {
        prefs.edit().putLong("last_app_active_timestamp", System.currentTimeMillis()).apply()
    }

    private fun getPendingSharedEntries(): List<PendingSharedEntry> {
        val jsonStr = prefs.getString("pending_shared_links_queue", null) ?: return emptyList()
        return try {
            val arr = JSONArray(jsonStr)
            val list = mutableListOf<PendingSharedEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val item = BookmarkItem(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    url = obj.getString("url"),
                    dateAdded = obj.optLong("dateAdded", System.currentTimeMillis()),
                    icon = obj.optString("icon", ""),
                    articleImage = obj.optString("articleImage", ""),
                    isFolder = false,
                    parentId = obj.optString("folderId", "").ifBlank { null }
                )
                list.add(
                    PendingSharedEntry(
                        item = item,
                        folderId = obj.optString("folderId", "").ifBlank { null },
                        folderTitle = obj.optString("folderTitle", "").ifBlank { null }
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun getPendingSharedLinks(): List<BookmarkItem> {
        return getPendingSharedEntries().map { it.item }
    }

    private fun addPendingSharedLink(item: BookmarkItem, folderId: String?, folderTitle: String?) {
        val current = getPendingSharedEntries().toMutableList()
        if (current.none { it.item.url == item.url }) {
            current.add(PendingSharedEntry(item, folderId, folderTitle))
            savePendingSharedEntries(current)
        }
    }

    private fun removePendingSharedLinks(urls: Set<String>) {
        val current = getPendingSharedEntries().filterNot { urls.contains(it.item.url) }
        savePendingSharedEntries(current)
    }

    private fun savePendingSharedEntries(list: List<PendingSharedEntry>) {
        val arr = JSONArray()
        list.forEach { entry ->
            val obj = JSONObject()
            obj.put("id", entry.item.id)
            obj.put("title", entry.item.title)
            obj.put("url", entry.item.url)
            obj.put("dateAdded", entry.item.dateAdded)
            obj.put("icon", entry.item.icon)
            obj.put("articleImage", entry.item.articleImage)
            if (!entry.folderId.isNullOrBlank()) obj.put("folderId", entry.folderId)
            if (!entry.folderTitle.isNullOrBlank()) obj.put("folderTitle", entry.folderTitle)
            arr.put(obj)
        }
        prefs.edit().putString("pending_shared_links_queue", arr.toString()).apply()
    }

    fun extractFirstUrl(rawText: String): String? {
        val urlPattern = "(?i)https?://[\\w\\d:#@%/;\$()~_?\\+-=\\\\\\.&]+".toRegex()
        val wwwPattern = "(?i)\\bwww\\.[\\w\\d-]+(?:\\.[\\w\\d-]+)+(?::\\d+)?(?:/[\\w\\d:#@%/;\$()~_?\\+-=\\\\\\.&]*)?".toRegex()
        val match = urlPattern.find(rawText)
        var url = match?.value?.trim()
        if (url == null) {
            val wwwMatch = wwwPattern.find(rawText)
            if (wwwMatch != null) {
                url = "https://${wwwMatch.value.trim()}"
            }
        }
        var cleanUrl = url ?: return null
        while (cleanUrl.endsWith(".") || cleanUrl.endsWith(",") || cleanUrl.endsWith(")")) {
            cleanUrl = cleanUrl.substring(0, cleanUrl.length - 1)
        }
        return cleanUrl.ifBlank { null }
    }

    fun markClipboardTextProcessed(text: String) {
        val normalized = text.trim()
        lastProcessedClipboardText = normalized
        prefs.edit().putString("last_clipboard_processed", normalized).apply()
    }

    fun shouldProcessClipboardText(text: String): Boolean {
        val normalized = text.trim()
        if (normalized.isBlank()) return false
        if (normalized == lastProcessedClipboardText) return false
        val saved = prefs.getString("last_clipboard_processed", null)
        return normalized != saved
    }

    private fun resolveOrCreateShareFolder(
        nodes: MutableList<BookmarkItem>,
        preferredFolderId: String?,
        preferredFolderTitle: String?
    ): BookmarkItem {
        if (!preferredFolderId.isNullOrBlank()) {
            findFolderById(nodes, preferredFolderId)?.let { return it }
        }
        if (!preferredFolderTitle.isNullOrBlank() && !preferredFolderTitle.equals("Compartido Android", ignoreCase = true)) {
            findFolderByName(nodes, preferredFolderTitle)?.let { return it }
        }
        var sharedFolder = findFolderByName(nodes, "Compartido Android")
        if (sharedFolder == null) {
            sharedFolder = BookmarkItem(
                id = "f_${System.currentTimeMillis()}_ca",
                title = "Compartido Android",
                isFolder = true
            )
            nodes.add(sharedFolder)
        }
        return sharedFolder
    }

    private fun resolveLastOpenedOrSharedFolder(nodes: MutableList<BookmarkItem>): BookmarkItem {
        val activeId = _currentFolderId.value
        if (!activeId.isNullOrBlank()) {
            findFolderById(nodes, activeId)?.let { return it }
        }
        val lastOpenedId = prefs.getString(getLastOpenedFolderStorageKey(), null)
        if (!lastOpenedId.isNullOrBlank()) {
            findFolderById(nodes, lastOpenedId)?.let { return it }
        }
        val recentId = _recentFolders.value.firstOrNull()?.id
        if (!recentId.isNullOrBlank()) {
            findFolderById(nodes, recentId)?.let { return it }
        }
        return resolveOrCreateShareFolder(nodes, null, "Compartido Android")
    }

    /**
     * Guarda en segundo plano de forma ultra rápida en el último directorio abierto
     * (o en "Compartido Android" si no se ha abierto ninguno) y muestra notificación.
     */
    fun saveSharedUrlInBackground(
        appContext: Context,
        rawText: String,
        fallbackTitle: String? = null,
        showNotification: Boolean = true
    ) {
        scope.launch {
            val saved = saveSharedUrl(rawText, fallbackTitle)
            if (saved != null && showNotification) {
                com.example.service.NotificationHelper.showSavedLinkNotification(
                    context = appContext,
                    title = saved.item.title,
                    url = saved.item.url,
                    folderId = saved.folderId,
                    folderTitle = saved.folderTitle
                )
            }
        }
    }

    suspend fun saveSharedUrl(rawText: String, fallbackTitle: String? = null): SavedSharedResult? = withContext(Dispatchers.IO) {
        val url = extractFirstUrl(rawText) ?: return@withContext null
        val now = System.currentTimeMillis()
        val targetFile = _config.value.activeFile

        // Quick host fallback so saving never blocks long
        val hostFallback = try {
            java.net.URI(url).host?.takeIf { it.isNotBlank() } ?: url
        } catch (_: Exception) {
            url
        }

        // Fetch metadata fast (max 1.8s so notification is snappy)
        val meta = withTimeoutOrNull(1800L) {
            metadataFetcher.fetchMetadata(url)
        }

        val resolvedTitle = when {
            meta != null && meta.title.isNotBlank() && meta.title != url && meta.title != hostFallback -> meta.title
            !fallbackTitle.isNullOrBlank() -> fallbackTitle.trim()
            meta != null && meta.title.isNotBlank() -> meta.title
            else -> hostFallback
        }

        val newItem = BookmarkItem(
            id = "b_${now}_${(1000..9999).random()}",
            title = resolvedTitle,
            url = url,
            dateAdded = now,
            lastModified = now,
            icon = meta?.favicon ?: "",
            articleImage = meta?.articleImage ?: "",
            description = meta?.description ?: "",
            isFolder = false
        )

        var targetFolderId = ""
        var targetFolderTitle = "Compartido Android"

        // 1. ALWAYS save immediately to local state, SQLite, and disk cache (zero lag, zero link loss)
        treeMutex.withLock {
            ensureLocalCacheLoaded()
            val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
            val folder = resolveLastOpenedOrSharedFolder(currentList)
            targetFolderId = folder.id
            targetFolderTitle = folder.title
            newItem.parentId = folder.id
            folder.children.add(newItem)

            persistTreeToLocalAndSqliteLocked(currentList)
            addPendingSharedLink(newItem, folder.id, folder.title)
        }

        val result = SavedSharedResult(newItem, targetFolderId, targetFolderTitle)

        // 2. Sync to WebDAV server asynchronously in background so local save & notification are instant
        scope.launch {
            syncPendingSharedLinksRemote(targetFile, now)
        }

        result
    }

    private suspend fun syncPendingSharedLinksRemote(targetFile: String, now: Long) {
        if (_config.value.baseUrl.isNotBlank()) {
            try {
                com.example.diagnostics.AppDiagnostics.log("SHARE_SYNC", "Iniciando subida prioritaria a WebDAV del enlace compartido")
                _syncStatus.value = SyncStatus(status = SyncStateStatus.SYNCING, message = "Guardando en servidor WebDAV...")
                val remoteResult = webDavClient.getFile(targetFile)
                if (remoteResult.isSuccess) {
                    var content = remoteResult.getOrThrow()
                    val pass = prefs.getString("enc_pass_$targetFile", null)
                    val salt = prefs.getString("enc_salt_$targetFile", targetFile) ?: targetFile
                    if (FloccusCrypto.isContentEncrypted(content) && !pass.isNullOrBlank()) {
                        content = FloccusCrypto.decryptAES(pass, content, salt)
                    }

                    val remoteTree = NetscapeBookmarkParser.parse(content).map { it.deepCopy() }.toMutableList()
                    val pendingEntries = getPendingSharedEntries()
                    val syncedUrls = mutableSetOf<String>()

                    pendingEntries.forEach { entry ->
                        val remoteFolder = resolveOrCreateShareFolder(remoteTree, entry.folderId, entry.folderTitle)
                        val existingUrls = flattenBookmarks(listOf(remoteFolder)).map { it.url }.toSet()
                        if (!existingUrls.contains(entry.item.url)) {
                            val copy = entry.item.copy(parentId = remoteFolder.id)
                            remoteFolder.children.add(copy)
                        }
                        syncedUrls.add(entry.item.url)
                    }

                    var updatedContent = NetscapeBookmarkParser.serialize(remoteTree)
                    if (!pass.isNullOrBlank()) {
                        updatedContent = FloccusCrypto.encryptAES(pass, updatedContent, salt)
                    }

                    val putResult = webDavClient.putFile(targetFile, updatedContent)
                    if (putResult.isSuccess) {
                        treeMutex.withLock {
                            persistTreeToLocalAndSqliteLocked(remoteTree)
                        }
                        removePendingSharedLinks(syncedUrls)
                        _syncStatus.value = SyncStatus(
                            status = SyncStateStatus.SUCCESS,
                            message = "Enlace guardado en servidor WebDAV ($targetFile)",
                            lastSyncTime = now
                        )
                        com.example.diagnostics.AppDiagnostics.log("SHARE_SYNC", "Enlace sincronizado exitosamente con el servidor WebDAV")
                    } else {
                        com.example.diagnostics.AppDiagnostics.logWarning("SHARE_SYNC", "Fallo al subir a WebDAV (${putResult.exceptionOrNull()?.message}). Queda en cola local.")
                        _syncStatus.value = SyncStatus(
                            status = SyncStateStatus.OFFLINE,
                            message = "Sin conexión al servidor: guardado en local (se subirá al conectar)"
                        )
                    }
                } else {
                    com.example.diagnostics.AppDiagnostics.logWarning("SHARE_SYNC", "No se pudo obtener archivo remoto. Guardado en local.")
                    _syncStatus.value = SyncStatus(
                        status = SyncStateStatus.OFFLINE,
                        message = "Modo offline: Guardado en local (se subirá al conectar)"
                    )
                }
            } catch (e: Exception) {
                com.example.diagnostics.AppDiagnostics.logError("SHARE_SYNC", "Error sincronizando enlace compartido a WebDAV", e)
                _syncStatus.value = SyncStatus(
                    status = SyncStateStatus.OFFLINE,
                    message = "Guardado en local. Error conexión: ${e.message}"
                )
            }
        } else {
            if (_config.value.autoUpload) {
                scheduleAutoUpload()
            }
        }
    }

    // Helpers
    fun flattenBookmarks(nodes: List<BookmarkItem> = _tree.value): List<BookmarkItem> {
        val res = mutableListOf<BookmarkItem>()
        fun traverse(list: List<BookmarkItem>) {
            list.forEach {
                if (it.isFolder) traverse(it.children)
                else res.add(it)
            }
        }
        traverse(nodes)
        return res
    }

    data class FolderWithPath(
        val folder: BookmarkItem,
        val depth: Int,
        val fullPath: String
    )

    fun getAllFoldersWithPath(nodes: List<BookmarkItem> = _tree.value): List<FolderWithPath> {
        val res = mutableListOf<FolderWithPath>()
        fun traverse(list: List<BookmarkItem>, depth: Int, currentPath: String) {
            list.forEach {
                if (it.isFolder) {
                    val full = if (currentPath.isBlank()) it.title else "$currentPath / ${it.title}"
                    res.add(FolderWithPath(it, depth, full))
                    traverse(it.children, depth + 1, full)
                }
            }
        }
        traverse(nodes, 0, "")
        return res.sortedBy { it.fullPath.lowercase() }
    }

    fun getFolderParentPath(folderId: String?, nodes: List<BookmarkItem> = _tree.value): String {
        if (folderId.isNullOrBlank()) return ""
        val path = mutableListOf<String>()
        fun dfs(list: List<BookmarkItem>, parents: List<String>): Boolean {
            for (n in list) {
                if (n.isFolder) {
                    if (n.id == folderId) {
                        path.addAll(parents)
                        return true
                    }
                    if (dfs(n.children, parents + n.title)) return true
                }
            }
            return false
        }
        dfs(nodes, emptyList())
        return path.joinToString(" / ")
    }

    fun flattenFolders(nodes: List<BookmarkItem> = _tree.value): List<Pair<BookmarkItem, Int>> {
        val res = mutableListOf<Pair<BookmarkItem, Int>>()
        fun traverse(list: List<BookmarkItem>, depth: Int) {
            list.forEach {
                if (it.isFolder) {
                    res.add(it to depth)
                    traverse(it.children, depth + 1)
                }
            }
        }
        traverse(nodes, 0)
        return res
    }

    fun findFolderById(nodes: List<BookmarkItem>, id: String): BookmarkItem? {
        for (n in nodes) {
            if (n.isFolder && n.id == id) return n
            if (n.isFolder) {
                val f = findFolderById(n.children, id)
                if (f != null) return f
            }
        }
        return null
    }

    private fun findBookmarkById(nodes: List<BookmarkItem>, id: String): BookmarkItem? {
        for (n in nodes) {
            if (!n.isFolder && n.id == id) return n
            if (n.isFolder) {
                val b = findBookmarkById(n.children, id)
                if (b != null) return b
            }
        }
        return null
    }

    private fun findFolderByName(nodes: List<BookmarkItem>, name: String): BookmarkItem? {
        for (n in nodes) {
            if (n.isFolder && n.title.equals(name, ignoreCase = true)) return n
            if (n.isFolder) {
                val f = findFolderByName(n.children, name)
                if (f != null) return f
            }
        }
        return null
    }

    fun countLinksInFolder(folder: BookmarkItem): Int {
        var count = 0
        folder.children.forEach { c ->
            count += if (c.isFolder) countLinksInFolder(c) else 1
        }
        return count
    }

    fun isNodeInsideBranch(rootNode: BookmarkItem, targetId: String?): Boolean {
        if (targetId == null || !rootNode.isFolder) return false
        for (c in rootNode.children) {
            if (c.id == targetId) return true
            if (c.isFolder && isNodeInsideBranch(c, targetId)) return true
        }
        return false
    }

    fun getAllUniqueTags(): List<String> {
        val tags = mutableSetOf<String>()
        val tagRegex = "(#[\\p{L}\\p{N}_-]+)".toRegex()
        flattenBookmarks().forEach { b ->
            tagRegex.findAll(b.title).forEach { m -> tags.add(m.value) }
            if (b.rawTags.isNotBlank()) {
                b.rawTags.split(",").forEach { raw ->
                    val clean = raw.trim()
                    if (clean.isNotBlank()) {
                        tags.add(if (clean.startsWith("#")) clean else "#$clean")
                    }
                }
            }
        }
        return tags.sortedBy { it.lowercase() }
    }

    suspend fun moveSingleItemToFolder(id: String, isFolder: Boolean, targetFolderId: String?): Boolean = withContext(Dispatchers.IO) {
        var moved = false
        treeMutex.withLock {
            val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
            val node = if (isFolder) findFolderById(currentList, id) else findBookmarkById(currentList, id)
            if (node == null) return@withLock
            if (isFolder && (targetFolderId == id || isNodeInsideBranch(node, targetFolderId))) {
                return@withLock
            }
            moveSingleNodeToFolder(currentList, id, isFolder, targetFolderId)
            persistTreeToLocalAndSqliteLocked(currentList)
            moved = true
        }
        if (moved) scheduleAutoUpload()
        moved
    }

    private fun moveSingleNodeToFolder(tree: MutableList<BookmarkItem>, nodeId: String, isFolder: Boolean, targetFolderId: String?) {
        var extracted: BookmarkItem? = null
        fun extract(nodes: MutableList<BookmarkItem>): Boolean {
            val iter = nodes.iterator()
            while (iter.hasNext()) {
                val n = iter.next()
                if (n.id == nodeId) {
                    extracted = n
                    iter.remove()
                    return true
                }
                if (n.isFolder && extract(n.children)) return true
            }
            return false
        }
        extract(tree)

        extracted?.let { item ->
            item.parentId = targetFolderId
            if (targetFolderId == null) {
                tree.add(item)
            } else {
                val targetFolder = findFolderById(tree, targetFolderId)
                if (targetFolder != null) {
                    targetFolder.children.add(item)
                } else {
                    item.parentId = null
                    tree.add(item)
                }
            }
        }
    }

    fun getDomainGroups(): List<DomainGroup> {
        val all = flattenBookmarks()
        val map = mutableMapOf<String, MutableList<BookmarkItem>>()
        all.forEach { b ->
            if (b.url.isNotBlank()) {
                try {
                    val uri = URI(b.url)
                    if (!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank()) {
                        val origin = uri.scheme + "://" + uri.host
                        map.getOrPut(origin) { mutableListOf() }.add(b)
                    }
                } catch (_: Exception) {}
            }
        }

        return map.map { (origin, items) ->
            val clicks = items.sumOf { _clicksData.value.clicks[it.url] ?: 0 }
            DomainGroup(origin, items.size, clicks, items)
        }.sortedWith(compareByDescending<DomainGroup> { it.clicks }.thenByDescending { it.count })
    }

    internal object KeywordAnalyzer {
        private val stopwords = setOf(
            "a","aca","ahi","ajena","ajenas","ajeno","ajenos","al","algo","algun","alguna","algunas","alguno","algunos",
            "alla","alli","ambos","ante","antes","aquel","aquella","aquellas","aquello","aquellos","aqui","arriba",
            "asi","atras","aun","aunque","bajo","bastante","bien","cabe","cada","casi","cierto","cierta","ciertas",
            "cierto","ciertos","como","con","conmigo","conseguimos","conseguir","consigo","consigue","consiguen",
            "consigues","contigo","contra","cual","cuales","cualquier","cualquiera","cualesquiera","cuan","cuando",
            "cuanto","cuanta","cuantas","cuantos","de","dejar","del","demas","demasiada","demasiadas","demasiado",
            "demasiados","dentro","desde","donde","dos","el","ella","ellas","ello","ellos","empleais","emplean",
            "emplear","empleas","empleo","en","encima","entonces","entre","era","eramos","eran","eras","eres","es",
            "esa","esas","ese","eso","esos","esta","estaba","estabamos","estaban","estabas","estad","estada",
            "estadas","estado","estados","estais","estamos","estan","estando","estar","estara","estaran","estaras",
            "estare","estaremos","estaria","estariais","estariamos","estarian","estarias","estas","este","estemos",
            "esten","estes","esto","estos","estoy","estuve","estuviera","estuvieramos","estuvieran","estuvieras",
            "estuvieron","estuviese","estuviesemos","estuviesen","estuvieses","estuvimos","estuviste","estuvisteis",
            "estuvo","fin","fue","fuera","fueramos","fueran","fueras","fueron","fuese","fuesemos","fuesen","fueses",
            "fui","fuimos","fuiste","fuisteis","gran","grande","grandes","ha","habia","habiais","habiamos","habian",
            "habias","habida","habidas","habido","habidos","habiendo","habra","habran","habras","habre","habremos",
            "habria","habriais","habriamos","habrian","habrias","hace","haceis","hacemos","hacen","hacer","haces",
            "hacia","hago","han","has","hasta","hay","haya","hayamos","hayan","hayas","he","hemos","hube","hubiera",
            "hubieramos","hubieran","hubieras","hubieron","hubiese","hubiesemos","hubiesen","hubieses","hubimos",
            "hubiste","hubisteis","hubo","igual","incluso","intenta","intentais","intentamos","intentan","intentar",
            "intentas","intento","ir","jamás","junto","juntos","la","las","le","les","lo","los","luego","mas","me",
            "menos","mi","mientras","mio","mia","mios","mias","misma","mismas","mismo","mismos","modo","mucha",
            "muchas","mucho","muchos","muy","nada","ni","no","nos","nosotros","nuestra","nuestras","nuestro","nuestros",
            "o","otra","otras","otro","otros","para","pero","poco","pocos","por","porque","que","quien","quienes",
            "se","sea","sean","segun","ser","si","sin","sobre","somos","son","su","sus","tal","tambien","tampoco",
            "te","tenemos","tiene","tienen","toda","todas","todavia","todo","todos","tras","tu","tus","un","una",
            "unas","uno","unos","usted","ustedes","va","vamos","ya","yo","e","u",
            "the","an","and","or","but","of","to","in","on","at","for","with","from","by","is","are","was","were",
            "be","been","has","have","had","will","would","could","should","can","may","might","this","that","these",
            "those","it","its","as","not","new","says","said","after","over","about","up","out","than","then","so",
            "who","what","when","where","why","how","his","her","he","she","they","we","you","our","your","their"
        )
        private val wordRegex = "[\\p{L}]+".toRegex()
        private val combiningMarksRegex = "\\p{InCombiningDiacriticalMarks}+".toRegex()

        fun normalize(s: String): String {
            val nfd = Normalizer.normalize(s, Normalizer.Form.NFD)
            return combiningMarksRegex.replace(nfd, "").lowercase()
        }

        private fun isCap(w: String): Boolean = w.isNotEmpty() && w[0].isUpperCase()

        data class Keyword(val word: String, val norm: String, val freq: Int, val capRatio: Double, val score: Double)

        fun analyzeTitleKeywords(raw: String): List<Keyword> {
            if (raw.isBlank()) return emptyList()
            data class Token(val word: String, val norm: String, val cap: Boolean)
            val tokens = wordRegex.findAll(raw).map { m ->
                val w = m.value
                Token(w, normalize(w), isCap(w))
            }.toList()
            val total = tokens.size
            class Group(val norm: String, val variants: MutableMap<String, Int>, var freq: Int, var caps: Int, val firstIdx: Int)
            val groups = mutableMapOf<String, Group>()
            tokens.forEachIndexed { idx, t ->
                if (stopwords.contains(t.norm) || t.norm.length < 2) return@forEachIndexed
                val g = groups.getOrPut(t.norm) { Group(t.norm, mutableMapOf(), 0, 0, idx) }
                g.freq++
                if (t.cap) g.caps++
                g.variants[t.word] = (g.variants[t.word] ?: 0) + 1
            }

            return groups.values.map { g ->
                var bestWord = g.variants.entries.maxByOrNull { it.value }?.key ?: g.norm
                val capRatio = g.caps.toDouble() / g.freq
                if (capRatio >= 0.6) {
                    g.variants.keys.firstOrNull { isCap(it) }?.let { bestWord = it }
                }
                val score = g.freq * 10.0 +
                    minOf(g.norm.length, 12) * 1.2 +
                    capRatio * 8.0 +
                    if (g.firstIdx < total * 0.35) 3.0 else 0.0
                Keyword(bestWord, g.norm, g.freq, capRatio, score)
            }.sortedWith(
                compareByDescending<Keyword> { it.score }
                    .thenByDescending { it.norm.length }
                    .thenBy { it.norm }
            ).take(3)
        }
    }

    // Suggestions generator matching SPA keyword extraction & scoring
    fun getFolderSuggestions(): List<FolderSuggestion> {
        val allFolders = flattenFolders().map { it.first }
        val allBookmarks = flattenBookmarks()
        val folderKeywordsMap = allFolders.associate { f ->
            val kws = KeywordAnalyzer.analyzeTitleKeywords(f.title).map { it.norm }.toSet()
            f.id to (kws to KeywordAnalyzer.normalize(f.title.trim()))
        }

        val bookmarkKeywordsMap = allBookmarks.associate { b ->
            val cleanTitle = if (b.title.contains("::")) {
                b.title.split("::", limit = 2).last().trim()
            } else {
                b.title
            }
            b.id to KeywordAnalyzer.analyzeTitleKeywords(cleanTitle)
        }

        val suggestions = mutableListOf<FolderSuggestion>()
        val matchedBookmarkIds = mutableSetOf<String>()

        allFolders.forEach { f ->
            val (kws, fullNorm) = folderKeywordsMap[f.id] ?: return@forEach
            val matched = allBookmarks.filter { b ->
                b.parentId != f.id && (bookmarkKeywordsMap[b.id] ?: emptyList()).any { bk ->
                    kws.contains(bk.norm) || bk.norm == fullNorm
                }
            }
            if (matched.isNotEmpty()) {
                matched.forEach { matchedBookmarkIds.add(it.id) }
                suggestions.add(
                    FolderSuggestion(
                        folderId = f.id,
                        folderTitle = f.title,
                        isNewFolder = false,
                        items = matched,
                        score = matched.size * 10.0
                    )
                )
            }
        }

        data class GlobalKwEntry(val displayWord: String, var totalScore: Double, val bookmarks: LinkedHashMap<String, BookmarkItem>)
        val globalKeywordMap = mutableMapOf<String, GlobalKwEntry>()
        allBookmarks.forEach { b ->
            if (matchedBookmarkIds.contains(b.id)) return@forEach
            (bookmarkKeywordsMap[b.id] ?: emptyList()).forEach { k ->
                val display = k.word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                val entry = globalKeywordMap.getOrPut(k.norm) { GlobalKwEntry(display, 0.0, linkedMapOf()) }
                entry.totalScore += k.score
                if (!entry.bookmarks.containsKey(b.id)) {
                    entry.bookmarks[b.id] = b
                }
            }
        }

        globalKeywordMap.forEach { (normKey, data) ->
            val bList = data.bookmarks.values.toList()
            if (bList.size >= 2 && allFolders.none { KeywordAnalyzer.normalize(it.title) == normKey }) {
                suggestions.add(
                    FolderSuggestion(
                        folderId = null,
                        folderTitle = data.displayWord,
                        isNewFolder = true,
                        items = bList,
                        score = data.totalScore
                    )
                )
            }
        }

        return suggestions.sortedWith(
            compareByDescending<FolderSuggestion> { it.items.size }
                .thenByDescending { it.score }
        )
    }

    data class SuggestionApplyGroup(
        val folderTitle: String,
        val existingFolderId: String?,
        val isNewFolder: Boolean,
        val bookmarkIds: List<String>
    )

    suspend fun applySuggestionsBatch(groups: List<SuggestionApplyGroup>): Int = withContext(Dispatchers.IO) {
        if (groups.isEmpty()) return@withContext 0
        var movedCount = 0
        treeMutex.withLock {
            val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
            val newFoldersCache = mutableMapOf<String, String>()
            val now = System.currentTimeMillis()
            groups.forEach { g ->
                if (g.bookmarkIds.isEmpty()) return@forEach
                val cleanTitle = g.folderTitle.trim()
                if (cleanTitle.isBlank()) return@forEach
                val existingById = g.existingFolderId?.let { findFolderById(currentList, it) }
                val targetFolderId = if (!g.isNewFolder && existingById != null && existingById.title.equals(cleanTitle, ignoreCase = true)) {
                    existingById.id
                } else {
                    newFoldersCache.getOrPut(cleanTitle.lowercase()) {
                        val byName = findFolderByName(currentList, cleanTitle)
                        if (byName != null) {
                            byName.id
                        } else {
                            val nf = BookmarkItem(
                                id = "f_${now}_${(1000..9999).random()}",
                                title = cleanTitle,
                                isFolder = true,
                                parentId = null
                            )
                            currentList.add(nf)
                            nf.id
                        }
                    }
                }
                g.bookmarkIds.forEach { bId ->
                    if (findBookmarkById(currentList, bId) != null) {
                        moveSingleNodeToFolder(currentList, bId, false, targetFolderId)
                        movedCount++
                    }
                }
            }
            if (movedCount > 0) {
                persistTreeToLocalAndSqliteLocked(currentList)
            }
        }
        if (movedCount > 0) scheduleAutoUpload()
        movedCount
    }

    suspend fun batchImportUrls(
        rawUrls: List<String>,
        targetFolderId: String?,
        newFolderName: String?,
        onProgress: (current: Int, total: Int, currentUrl: String) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        val urls = rawUrls.mapNotNull { line ->
            val t = line.trim()
            if (t.isBlank()) null
            else if (t.startsWith("http://", ignoreCase = true) || t.startsWith("https://", ignoreCase = true)) t
            else "https://$t"
        }
        if (urls.isEmpty()) return@withContext 0

        val nowBase = System.currentTimeMillis()
        var resolvedTargetId = targetFolderId
        if (!newFolderName.isNullOrBlank()) {
            val cleanName = newFolderName.trim()
            treeMutex.withLock {
                val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
                val existing = findFolderByName(currentList, cleanName)
                if (existing != null) {
                    resolvedTargetId = existing.id
                } else {
                    val created = BookmarkItem(
                        id = "f_${nowBase}_${(1000..9999).random()}",
                        title = cleanName,
                        dateAdded = nowBase,
                        isFolder = true,
                        parentId = targetFolderId
                    )
                    if (targetFolderId == null) {
                        currentList.add(created)
                    } else {
                        findFolderById(currentList, targetFolderId)?.children?.add(created) ?: currentList.add(created.copy(parentId = null))
                    }
                    resolvedTargetId = created.id
                    persistTreeToLocalAndSqliteLocked(currentList)
                }
            }
        }

        val fetchedItems = mutableListOf<BookmarkItem>()
        urls.forEachIndexed { index, url ->
            onProgress(index + 1, urls.size, url)
            val meta = withTimeoutOrNull(1800L) { metadataFetcher.fetchMetadata(url) }
            val resolvedTitle = meta?.title?.takeIf { it.isNotBlank() } ?: try {
                URI(url).host?.removePrefix("www.") ?: url
            } catch (_: Exception) {
                url
            }
            val ts = System.currentTimeMillis()
            fetchedItems.add(
                BookmarkItem(
                    id = "b_${ts}_${(1000..9999).random()}",
                    title = resolvedTitle,
                    url = url,
                    dateAdded = ts,
                    lastModified = ts,
                    icon = meta?.favicon ?: "",
                    articleImage = meta?.articleImage ?: "",
                    description = meta?.description ?: "",
                    isFolder = false,
                    parentId = resolvedTargetId
                )
            )
        }

        treeMutex.withLock {
            val currentList = _tree.value.map { it.deepCopy() }.toMutableList()
            val targetFolder = resolvedTargetId?.let { findFolderById(currentList, it) }
            fetchedItems.forEach { item ->
                if (targetFolder != null) {
                    item.parentId = targetFolder.id
                    targetFolder.children.add(item)
                } else {
                    item.parentId = null
                    currentList.add(item)
                }
            }
            persistTreeToLocalAndSqliteLocked(currentList)
        }
        uploadToServer()
        fetchedItems.size
    }

    data class RawFileInspection(
        val activeFile: String,
        val isEncryptedOnServer: Boolean,
        val rawPreview: String,
        val totalChars: Int
    )

    fun isFileEncryptedLocally(file: String = _config.value.activeFile): Boolean {
        return !prefs.getString("enc_pass_$file", null).isNullOrBlank()
    }

    fun getEncryptionSalt(file: String = _config.value.activeFile): String {
        return prefs.getString("enc_salt_$file", file) ?: file
    }

    suspend fun inspectRawFile(): Result<RawFileInspection> = withContext(Dispatchers.IO) {
        val activeFile = _config.value.activeFile
        val remote = webDavClient.getFile(activeFile)
        val raw = if (remote.isSuccess) {
            remote.getOrThrow()
        } else {
            val localFile = File(context.filesDir, "cached_$activeFile")
            if (localFile.exists()) localFile.readText()
            else NetscapeBookmarkParser.serialize(_tree.value)
        }
        val encrypted = FloccusCrypto.isContentEncrypted(raw)
        val preview = if (raw.length > 4000) raw.take(4000) + "\n\n... (${raw.length} caracteres totales)" else raw
        Result.success(RawFileInspection(activeFile, encrypted, preview, raw.length))
    }

    suspend fun applyEncryptionChange(encrypt: Boolean, pass: String, salt: String): Result<Unit> = withContext(Dispatchers.IO) {
        val activeFile = _config.value.activeFile
        if (encrypt) {
            if (pass.isBlank()) return@withContext Result.failure(Exception("Introduce una contraseña válida"))
            val effectiveSalt = salt.ifBlank { activeFile }
            prefs.edit()
                .putString("enc_pass_$activeFile", pass)
                .putString("enc_salt_$activeFile", effectiveSalt)
                .apply()
            _isPasswordRequired.value = false
            uploadToServer(skipEncryption = false)
        } else {
            prefs.edit()
                .remove("enc_pass_$activeFile")
                .remove("enc_salt_$activeFile")
                .remove("bio_pass_$activeFile")
                .remove("bio_salt_$activeFile")
                .apply()
            _isPasswordRequired.value = false
            uploadToServer(skipEncryption = true)
        }
    }

    suspend fun discoverExtensionFiles(): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        webDavClient.listExtensionFiles().getOrDefault(emptyList())
    }

    // SQLite + Local Disk Persistence
    private suspend fun persistTreeToLocalAndSqliteLocked(updatedTree: List<BookmarkItem>) {
        val activeFile = _config.value.activeFile
        val serialized = NetscapeBookmarkParser.serialize(updatedTree)
        val fileSig = NetscapeBookmarkParser.computeSha256(serialized)
        indexManager.syncTreeIncremental(
            activeFile = activeFile,
            tree = updatedTree,
            fallbackDatesMap = _clicksData.value.dates,
            fileSignature = fileSig,
            emitProgressiveTree = false
        )
        _tree.value = updatedTree
        saveLocalCache(serialized)
    }

    suspend fun searchIndexedIds(query: String): Set<String> = withContext(Dispatchers.IO) {
        indexManager.searchEntryIds(_config.value.activeFile, query)
    }

    suspend fun fetchReadLaterRemote() = withContext(Dispatchers.IO) {
        try {
            val res = webDavClient.getFile(READ_LATER_FILE)
            if (res.isSuccess) {
                indexManager.parseAndMergeRemoteReadLater(res.getOrThrow())
            }
        } catch (_: Exception) {}
    }

    suspend fun toggleReadLater(url: String, title: String?): Boolean = withContext(Dispatchers.IO) {
        val added = indexManager.toggleReadLater(url, title)
        scope.launch { pushReadLaterRemote() }
        added
    }

    suspend fun markReadLaterDone(url: String) = withContext(Dispatchers.IO) {
        indexManager.removeReadLater(url)
        scope.launch { pushReadLaterRemote() }
    }

    private suspend fun pushReadLaterRemote() {
        try {
            val json = indexManager.serializeReadLaterJson()
            webDavClient.putFile(READ_LATER_FILE, json)
        } catch (e: Exception) {
            com.example.diagnostics.AppDiagnostics.logWarning("READ_LATER", "Error guardando $READ_LATER_FILE (${e.message})")
        }
    }

    suspend fun probeBookmarkUrl(url: String): Triple<Boolean, Int, String> {
        return webDavClient.checkUrlStatus(url)
    }

    // Local Disk Caching + SQLite Fast Index Startup
    private fun saveLocalCache(content: String) {
        try {
            val file = File(context.filesDir, "cached_${_config.value.activeFile}")
            file.writeText(content)
        } catch (_: Exception) {}
    }

    private fun loadLocalCache() {
        try {
            val activeFile = _config.value.activeFile
            val sqliteTree = runBlocking { indexManager.loadTreeFromSqlite(activeFile) }
            if (sqliteTree.isNotEmpty()) {
                _tree.value = sqliteTree
                prewarmFavicons(sqliteTree)
                return
            }

            val file = File(context.filesDir, "cached_$activeFile")
            if (file.exists()) {
                val content = file.readText()
                if (content.isNotBlank() && !FloccusCrypto.isContentEncrypted(content)) {
                    val parsed = NetscapeBookmarkParser.parse(content)
                    val fileSig = NetscapeBookmarkParser.computeSha256(content)
                    runBlocking {
                        indexManager.syncTreeIncremental(
                            activeFile = activeFile,
                            tree = parsed,
                            fallbackDatesMap = _clicksData.value.dates,
                            fileSignature = fileSig,
                            emitProgressiveTree = false
                        )
                    }
                    _tree.value = parsed
                    saveLocalCache(NetscapeBookmarkParser.serialize(parsed))
                    prewarmFavicons(parsed)
                    return
                }
            }
            _tree.value = emptyList()
        } catch (_: Exception) {}
    }

    private fun prewarmFavicons(nodes: List<BookmarkItem>) {
        scope.launch(Dispatchers.Default) {
            try {
                val bms = flattenBookmarks(nodes)
                val icons = bms.mapNotNull { if (it.icon.startsWith("data:image/", ignoreCase = true)) it.icon else null }
                com.example.ui.components.FaviconCache.prewarm(icons)
            } catch (_: Exception) {}
        }
    }

    private fun saveClicksCache(data: ClicksData) {
        try {
            val file = File(context.filesDir, "cached_clicks.json")
            val obj = JSONObject()
            val cMap = JSONObject()
            data.clicks.forEach { (k, v) -> cMap.put(k, v) }
            obj.put("clicks", cMap)
            val pArr = JSONArray()
            data.pinned.forEach { pArr.put(it) }
            obj.put("pinned", pArr)
            val fArr = JSONArray()
            data.favorites.forEach { fArr.put(it) }
            obj.put("favorites", fArr)
            val rMap = JSONObject()
            data.ratings.forEach { (k, v) -> rMap.put(k, v) }
            obj.put("ratings", rMap)
            val dMap = JSONObject()
            data.dates.forEach { (k, v) -> dMap.put(k, v) }
            obj.put("dates", dMap)
            val clMap = JSONObject()
            data.clickLog.forEach { (k, list) ->
                val arr = JSONArray()
                list.forEach { arr.put(it) }
                clMap.put(k, arr)
            }
            obj.put("clickLog", clMap)
            file.writeText(obj.toString())
        } catch (_: Exception) {}
    }

    private fun loadClicksCache() {
        try {
            val file = File(context.filesDir, "cached_clicks.json")
            if (file.exists()) parseClicksJson(file.readText())
        } catch (_: Exception) {}
    }

    private fun saveRecentFoldersCache(list: List<RecentFolder>) {
        try {
            val key = getRecentFoldersStorageKey()
            val arr = JSONArray()
            list.forEach {
                val obj = JSONObject()
                obj.put("id", it.id)
                obj.put("title", it.title)
                obj.put("timestamp", it.timestamp)
                arr.put(obj)
            }
            prefs.edit().putString(key, arr.toString()).apply()
        } catch (_: Exception) {}
    }

    private fun loadRecentFoldersCache() {
        try {
            val key = getRecentFoldersStorageKey()
            val jsonStr = prefs.getString(key, null)
            if (!jsonStr.isNullOrBlank()) {
                parseRecentFoldersJson(jsonStr)
            } else {
                _recentFolders.value = emptyList()
            }
        } catch (_: Exception) {}
    }

    // Recent Searches history (max 8, matching SPA floccus_recent_searches)
    fun getRecentSearches(): List<String> {
        return try {
            val raw = prefs.getString(RECENT_SEARCHES_KEY, null) ?: return emptyList()
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i, "").trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun recordRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        try {
            val list = getRecentSearches().filter { !it.equals(trimmed, ignoreCase = false) }.toMutableList()
            list.add(0, trimmed)
            val arr = JSONArray()
            list.take(8).forEach { arr.put(it) }
            prefs.edit().putString(RECENT_SEARCHES_KEY, arr.toString()).apply()
        } catch (_: Exception) {}
    }

    // Synced Preferences (wdlinks_preferencias.json, last-write-wins timestamp merge)
    private fun currentSyncedPrefsJson(): String {
        val cfg = _config.value
        val ts = if (prefsUpdatedAt > 0L) prefsUpdatedAt else System.currentTimeMillis()
        val obj = JSONObject().apply {
            put("version", 1)
            put("actualizado", SqliteIndexManager.toIsoUtc(ts))
            if (cfg.isDarkMode != null) put("darkMode", cfg.isDarkMode)
            put("showArticleImages", cfg.viewMode == "articles")
            put("showMoodboard", cfg.viewMode == "moodboard")
            put("openNewPipe", cfg.openWithNewPipe)
            put("sortMode", cfg.sortMode)
            put("sortDirection", if (cfg.sortDirection == -1) -1 else 1)
        }
        return obj.toString(2)
    }

    private fun applySyncedPrefs(json: JSONObject, updatedAt: Long) {
        val cur = _config.value
        val newDarkMode = if (json.has("darkMode") && !json.isNull("darkMode")) json.optBoolean("darkMode") else cur.isDarkMode
        val showArticles = if (json.has("showArticleImages")) json.optBoolean("showArticleImages") else (cur.viewMode == "articles")
        val showMood = if (json.has("showMoodboard")) json.optBoolean("showMoodboard") else (cur.viewMode == "moodboard")
        val newViewMode = when {
            showMood -> "moodboard"
            showArticles -> "articles"
            json.has("showArticleImages") || json.has("showMoodboard") -> "list"
            else -> cur.viewMode
        }
        val newPipe = if (json.has("openNewPipe")) json.optBoolean("openNewPipe") else cur.openWithNewPipe
        val newSort = json.optString("sortMode", "").ifBlank { cur.sortMode }
        val newDir = if (json.has("sortDirection")) {
            val d = json.optInt("sortDirection", cur.sortDirection)
            if (d == -1) -1 else 1
        } else cur.sortDirection

        prefsUpdatedAt = if (updatedAt > 0L) updatedAt else System.currentTimeMillis()
        prefs.edit().putLong(PREFS_UPDATED_KEY, prefsUpdatedAt).apply()

        updateConfig(
            cur.copy(
                isDarkMode = newDarkMode,
                viewMode = newViewMode,
                openWithNewPipe = newPipe,
                sortMode = newSort,
                sortDirection = newDir
            ),
            syncRemote = false
        )
    }

    private fun schedulePrefsSyncSave() {
        prefsUpdatedAt = System.currentTimeMillis()
        prefs.edit().putLong(PREFS_UPDATED_KEY, prefsUpdatedAt).apply()
        prefsSyncJob?.cancel()
        prefsSyncJob = scope.launch {
            delay(1500)
            flushPrefsSyncSave()
        }
    }

    private suspend fun flushPrefsSyncSave() {
        try {
            val remote = webDavClient.getFile(PREFS_SYNC_FILE)
            if (remote.isSuccess) {
                val text = remote.getOrThrow()
                if (text.isNotBlank()) {
                    val server = JSONObject(text)
                    val serverAt = SqliteIndexManager.parseIsoToMs(server.optString("actualizado", ""))
                    if (serverAt > prefsUpdatedAt) {
                        applySyncedPrefs(server, serverAt)
                        return
                    }
                }
            }
        } catch (_: Exception) {}
        try {
            webDavClient.putFile(PREFS_SYNC_FILE, currentSyncedPrefsJson())
        } catch (_: Exception) {}
    }

    suspend fun loadSyncedPreferences() = withContext(Dispatchers.IO) {
        try {
            val remote = webDavClient.getFile(PREFS_SYNC_FILE)
            if (remote.isSuccess) {
                val text = remote.getOrThrow()
                if (text.isNotBlank()) {
                    val server = JSONObject(text)
                    val isoStr = server.optString("actualizado", "")
                    val serverAt = if (isoStr.isNotBlank()) SqliteIndexManager.parseIsoToMs(isoStr) else 0L
                    if (serverAt > prefsUpdatedAt) {
                        applySyncedPrefs(server, serverAt)
                        return@withContext
                    }
                    if (prefsUpdatedAt > serverAt) {
                        schedulePrefsSyncSave()
                    }
                    return@withContext
                }
            }
        } catch (_: Exception) {}
        if (prefsUpdatedAt == 0L) {
            prefsUpdatedAt = System.currentTimeMillis()
            prefs.edit().putLong(PREFS_UPDATED_KEY, prefsUpdatedAt).apply()
        }
    }

    // Export Room SQLite database file (checkpoints WAL first so the copy is complete)
    suspend fun exportSqliteDatabaseFile(): Result<File> = withContext(Dispatchers.IO) {
        try {
            val sqlDb = db.openHelper.writableDatabase
            try {
                sqlDb.query("PRAGMA wal_checkpoint(FULL)").use { c ->
                    while (c.moveToNext()) { /* drain */ }
                }
            } catch (_: Exception) {}
            val dbFile = context.getDatabasePath("wdlinks_index.db")
            if (!dbFile.exists()) {
                return@withContext Result.failure(Exception("Base de datos SQLite no encontrada"))
            }
            val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(exportsDir, "wdlinks_index.sqlite")
            dbFile.copyTo(outFile, overwrite = true)
            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
