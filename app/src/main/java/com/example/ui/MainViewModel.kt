package com.example.ui

import android.app.Application
import android.content.Context
import android.content.ClipboardManager
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BookmarkRepository
import com.example.model.BookmarkGroup
import com.example.model.BookmarkItem
import com.example.model.DomainGroup
import com.example.model.FolderSuggestion
import com.example.model.RecentFolder
import com.example.model.SyncStatus
import com.example.model.WebDavConfig
import com.example.parser.NetscapeBookmarkParser
import com.example.reader.ArticleExtractor
import com.example.service.ClipboardMonitorService
import com.example.ui.components.FastDateFormatter
import com.example.ui.dialogs.ReaderUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class FilterViewMode {
    NORMAL, PINNED_ONLY, FOLDERS_ONLY, GROUPS_ONLY, ALL_LINKS, DOMAINS, SUGGESTIONS
}

@Immutable
sealed class DisplayItem {
    @Immutable
    data class SectionHeader(val keyId: String, val title: String, val count: Int) : DisplayItem()
    @Immutable
    data class Bookmark(
        val item: BookmarkItem,
        val position: Int,
        val dateOverride: Long? = null
    ) : DisplayItem()
    @Immutable
    data class Folder(val item: BookmarkItem, val position: Int, val childCount: Int, val parentPath: String) : DisplayItem()
    @Immutable
    data class Group(val group: BookmarkGroup, val position: Int) : DisplayItem()
}

data class ImportProgressState(
    val isImporting: Boolean = false,
    val current: Int = 0,
    val total: Int = 0,
    val currentUrl: String = ""
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = BookmarkRepository.getInstance(application)
    val metadataFetcher: com.example.network.MetadataFetcher = repository.metadataFetcher

    val tree: StateFlow<List<BookmarkItem>> = repository.tree
    val clicksData = repository.clicksData
    val recentFolders: StateFlow<List<RecentFolder>> = repository.recentFolders
    val syncStatus: StateFlow<SyncStatus> = repository.syncStatus
    val config: StateFlow<WebDavConfig> = repository.config
    val currentFolderId: StateFlow<String?> = repository.currentFolderId
    val isPasswordRequired: StateFlow<Boolean> = repository.isPasswordRequired

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filterViewMode = MutableStateFlow(FilterViewMode.NORMAL)
    val filterViewMode: StateFlow<FilterViewMode> = _filterViewMode.asStateFlow()

    private val _selectedCalendarDate = MutableStateFlow<Pair<String, String>?>(null)
    val selectedCalendarDate: StateFlow<Pair<String, String>?> = _selectedCalendarDate.asStateFlow()

    private val _isSelectionMode = MutableStateFlow(false)
    val isSelectionMode: StateFlow<Boolean> = _isSelectionMode.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedIds: StateFlow<Set<String>> = _selectedIds.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _sharedUrlToPrompt = MutableStateFlow<String?>(null)
    val sharedUrlToPrompt: StateFlow<String?> = _sharedUrlToPrompt.asStateFlow()

    private val _importProgress = MutableStateFlow(ImportProgressState())
    val importProgress: StateFlow<ImportProgressState> = _importProgress.asStateFlow()

    private val _readerState = MutableStateFlow<ReaderUiState>(ReaderUiState.Closed)
    val readerState: StateFlow<ReaderUiState> = _readerState.asStateFlow()

    private var readerJob: Job? = null
    private val folderHistory = mutableListOf<String?>()

    fun prepareAddBookmark(url: String) {
        _sharedUrlToPrompt.value = url
    }

    fun clearSharedUrlToPrompt() {
        _sharedUrlToPrompt.value = null
    }

    fun openReaderMode(item: BookmarkItem) {
        val url = item.url.trim()
        if (url.isBlank()) return
        val title = item.title.ifBlank { url }
        readerJob?.cancel()
        _readerState.value = ReaderUiState.Loading(url = url, title = title)
        readerJob = viewModelScope.launch {
            val htmlRes = metadataFetcher.fetchRawHtml(url)
            if (htmlRes.isFailure) {
                val msg = htmlRes.exceptionOrNull()?.message
                    ?: "No se pudo descargar el contenido (el servidor o proxy no respondió)."
                _readerState.value = ReaderUiState.Error(
                    url = url,
                    title = title,
                    message = "No se pudo descargar la página ($msg). Ábrela en tu navegador original."
                )
                return@launch
            }
            val rawHtml = htmlRes.getOrNull().orEmpty()
            val article = withContext(Dispatchers.Default) {
                ArticleExtractor.extract(rawHtml = rawHtml, sourceUrl = url, fallbackTitle = title)
            }
            if (article != null) {
                _readerState.value = ReaderUiState.Ready(article)
            } else {
                _readerState.value = ReaderUiState.Error(
                    url = url,
                    title = title,
                    message = "Este enlace no tiene texto de artículo extraíble (por ejemplo, es una app web, vídeo o requiere JavaScript). Puedes abrir el enlace original."
                )
            }
        }
    }

    fun closeReaderMode() {
        readerJob?.cancel()
        readerJob = null
        _readerState.value = ReaderUiState.Closed
    }

    private val isoDateFormatter = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }

    private fun toIsoDate(timestamp: Long): String {
        if (timestamp <= 0L) return ""
        val ms = if (timestamp < 10000000000L) timestamp * 1000L else timestamp
        return isoDateFormatter.get()?.format(Date(ms)) ?: ""
    }

    // Combined filtered items flow + view links count on Dispatchers.Default for zero UI jank
    private val computedDisplayResult: StateFlow<Pair<List<DisplayItem>, Int>> = combine(
        combine(tree, currentFolderId) { t, f -> t to f },
        combine(_searchQuery, _filterViewMode, _selectedCalendarDate) { q, v, d -> Triple(q, v, d) },
        clicksData,
        config
    ) { (treeList, activeFolderId), (query, viewMode, calDate), clicks, curConfig ->
        buildDisplayItems(
            tree = treeList,
            currentFolderId = activeFolderId,
            query = query.trim(),
            viewMode = viewMode,
            calendarIsoDate = calDate?.first,
            calendarMode = curConfig.calendarMode,
            sortMode = curConfig.sortMode,
            pinnedSet = clicks.pinned,
            clicksMap = clicks.clicks,
            ratingsMap = clicks.ratings,
            datesMap = clicks.dates,
            clickLogMap = clicks.clickLog
        )
    }
    .flowOn(Dispatchers.Default)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<DisplayItem>() to 0)

    val displayItems: StateFlow<List<DisplayItem>> = combine(computedDisplayResult) { arr ->
        arr[0].first
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val viewLinksCount: StateFlow<Int> = combine(computedDisplayResult) { arr ->
        arr[0].second
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    init {
        if (config.value.clipboardMonitorEnabled) {
            ClipboardMonitorService.startService(application)
        }
    }

    fun flattenBookmarks(): List<BookmarkItem> = repository.flattenBookmarks()
    fun countLinksInFolder(folder: BookmarkItem): Int = repository.countLinksInFolder(folder)
    fun getAllUniqueTags(): List<String> = repository.getAllUniqueTags()

    fun clearFiltersAndShowAll() {
        _searchQuery.value = ""
        _selectedCalendarDate.value = null
        _filterViewMode.value = FilterViewMode.NORMAL
        folderHistory.clear()
        repository.setFolder(null)
    }

    fun showAllTotalLinks() {
        _searchQuery.value = ""
        _selectedCalendarDate.value = null
        _filterViewMode.value = FilterViewMode.ALL_LINKS
        folderHistory.clear()
        repository.setFolder(null)
    }

    fun openFoldersOnlyView() {
        _searchQuery.value = ""
        _selectedCalendarDate.value = null
        if (_filterViewMode.value == FilterViewMode.FOLDERS_ONLY) {
            _filterViewMode.value = FilterViewMode.NORMAL
        } else {
            _filterViewMode.value = FilterViewMode.FOLDERS_ONLY
            folderHistory.clear()
            repository.setFolder(null)
        }
    }

    fun openGroupsOnlyView() {
        _searchQuery.value = ""
        _selectedCalendarDate.value = null
        if (_filterViewMode.value == FilterViewMode.GROUPS_ONLY) {
            _filterViewMode.value = FilterViewMode.NORMAL
        } else {
            _filterViewMode.value = FilterViewMode.GROUPS_ONLY
            folderHistory.clear()
            repository.setFolder(null)
        }
    }

    fun openDomainsView() {
        _searchQuery.value = ""
        _selectedCalendarDate.value = null
        _filterViewMode.value = FilterViewMode.DOMAINS
        folderHistory.clear()
        repository.setFolder(null)
    }

    fun openSuggestionsView() {
        _searchQuery.value = ""
        _selectedCalendarDate.value = null
        _filterViewMode.value = FilterViewMode.SUGGESTIONS
        folderHistory.clear()
        repository.setFolder(null)
    }

    fun setCalendarDateFilter(isoKey: String, displayTitle: String) {
        _searchQuery.value = ""
        _selectedCalendarDate.value = isoKey to displayTitle
        _filterViewMode.value = FilterViewMode.NORMAL
        folderHistory.clear()
        repository.setFolder(null)
    }

    fun clearRecentFolders() {
        viewModelScope.launch {
            repository.clearRecentFolders()
            showToast("Historial de recientes eliminado")
        }
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun setSearchQuery(q: String) {
        if (q.isNotEmpty() && _selectedCalendarDate.value != null) {
            _selectedCalendarDate.value = null
        }
        _searchQuery.value = q
    }

    fun setFilterViewMode(mode: FilterViewMode) {
        _selectedCalendarDate.value = null
        if (_filterViewMode.value == mode) {
            _filterViewMode.value = FilterViewMode.NORMAL
        } else {
            _filterViewMode.value = mode
        }
    }

    fun setSortMode(mode: String) {
        repository.updateConfig(config.value.copy(sortMode = mode))
    }

    fun setCalendarMode(mode: String) {
        val normalized = if (mode == "clicks") "clicks" else "added"
        repository.updateConfig(config.value.copy(calendarMode = normalized))
    }

    fun enterFolder(folderId: String?) {
        _selectedCalendarDate.value = null
        folderHistory.add(currentFolderId.value)
        _filterViewMode.value = FilterViewMode.NORMAL
        _searchQuery.value = ""
        repository.setFolder(folderId)
    }

    fun navigateUp() {
        if (_selectedCalendarDate.value != null) {
            _selectedCalendarDate.value = null
            return
        }
        if (_filterViewMode.value != FilterViewMode.NORMAL) {
            _filterViewMode.value = FilterViewMode.NORMAL
            return
        }
        if (_searchQuery.value.isNotBlank()) {
            _searchQuery.value = ""
            return
        }
        if (folderHistory.isNotEmpty()) {
            val prev = folderHistory.removeAt(folderHistory.size - 1)
            repository.setFolder(prev)
        } else {
            repository.setFolder(null)
        }
    }

    fun toggleSelectionMode() {
        _isSelectionMode.value = !_isSelectionMode.value
        _selectedIds.value = emptySet()
    }

    fun startSelectionWithItem(id: String) {
        _isSelectionMode.value = true
        _selectedIds.value = setOf(id)
    }

    fun toggleSelectItem(id: String) {
        val current = _selectedIds.value.toMutableSet()
        if (current.contains(id)) current.remove(id) else current.add(id)
        _selectedIds.value = current
    }

    fun toggleGroupSelection(group: BookmarkGroup) {
        val current = _selectedIds.value.toMutableSet()
        val allSubSelected = group.items.all { current.contains(it.id) }
        if (allSubSelected) {
            current.remove(group.id)
            group.items.forEach { current.remove(it.id) }
        } else {
            current.add(group.id)
            group.items.forEach { current.add(it.id) }
        }
        _selectedIds.value = current
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
        _isSelectionMode.value = false
    }

    fun togglePin(url: String) {
        val wasPinned = clicksData.value.pinned.contains(url)
        repository.togglePin(url)
        showToast(if (!wasPinned) "Fijado arriba" else "Desfijado")
    }

    fun recordClick(url: String) {
        repository.recordClick(url)
    }

    fun setRating(url: String, rating: Int) {
        val prev = clicksData.value.ratings[url] ?: 0
        repository.setRating(url, rating)
        showToast(if (prev == rating) "Valoración eliminada" else "Puntuación: $rating ⭐")
    }

    fun addBookmark(
        title: String,
        url: String,
        targetFolderId: String?,
        groupName: String?,
        tag: String?,
        newFolderName: String? = null,
        rating: Int = 0
    ) {
        _searchQuery.value = ""
        viewModelScope.launch {
            repository.addBookmark(title, url, targetFolderId, groupName, tag, newFolderName, rating)
            _searchQuery.value = ""
            showToast("Bookmark añadido")
        }
    }

    fun addFolder(name: String, parentId: String?, subName: String?) {
        viewModelScope.launch {
            repository.addFolder(name, parentId, subName)
            showToast("Carpeta creada correctamente")
        }
    }

    fun updateItem(
        id: String,
        isFolder: Boolean,
        newTitle: String,
        newUrl: String,
        newRating: Int,
        newParentId: String?,
        newRawTags: String? = null
    ) {
        viewModelScope.launch {
            repository.updateItem(id, isFolder, newTitle, newUrl, newRating, newParentId, newRawTags)
            showToast("Cambios guardados")
        }
    }

    fun deleteItem(id: String, isFolder: Boolean) {
        viewModelScope.launch {
            repository.deleteItem(id, isFolder)
            showToast(if (isFolder) "Carpeta eliminada" else "Bookmark eliminado")
        }
    }

    fun moveSingleItemToFolder(id: String, isFolder: Boolean, targetFolderId: String?) {
        viewModelScope.launch {
            val ok = repository.moveSingleItemToFolder(id, isFolder, targetFolderId)
            showToast(if (ok) "Movido a carpeta" else "No se puede mover a esta carpeta")
        }
    }

    fun syncNow(pass: String? = null, salt: String? = null) {
        viewModelScope.launch {
            val res = repository.refreshFromRemote(false, pass, salt)
            if (res.isSuccess) {
                showToast("Sincronización completada")
            } else {
                showToast("Aviso: ${res.exceptionOrNull()?.message ?: "Error de red"}")
            }
        }
    }

    fun uploadNow() {
        viewModelScope.launch {
            val res = repository.uploadToServer()
            if (res.isSuccess) {
                showToast("Guardado en servidor")
            } else {
                showToast("Error al subir: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    fun movePosition(itemId: String?, targetPos: Int) {
        viewModelScope.launch {
            val targets = if (_selectedIds.value.isNotEmpty()) _selectedIds.value else (if (itemId != null) setOf(itemId) else emptySet())
            repository.bulkMoveItemsPosition(targets, targetPos)
            clearSelection()
            showToast("Movido a la posición $targetPos")
        }
    }

    fun bulkGroupSelected(groupName: String) {
        viewModelScope.launch {
            repository.bulkGroupSelected(_selectedIds.value, groupName)
            clearSelection()
            showToast("Elementos agrupados")
        }
    }

    fun bulkMoveSelected(targetFolderId: String?) {
        viewModelScope.launch {
            repository.bulkMoveSelected(_selectedIds.value, targetFolderId)
            clearSelection()
            showToast("Elementos movidos")
        }
    }

    fun bulkPinSelected() {
        viewModelScope.launch {
            val allBookmarks = repository.flattenBookmarks()
            val targets = allBookmarks.filter { _selectedIds.value.contains(it.id) }
            targets.forEach { repository.togglePin(it.url) }
            clearSelection()
            showToast("Fijados actualizados")
        }
    }

    fun bulkDeleteSelected() {
        viewModelScope.launch {
            repository.bulkDeleteSelected(_selectedIds.value)
            clearSelection()
            showToast("Elementos eliminados")
        }
    }

    fun groupYouTubeVideos() {
        viewModelScope.launch {
            repository.groupYouTubeVideos()
            showToast("Vídeos de YouTube organizados")
        }
    }

    fun updateConfig(newConfig: WebDavConfig) {
        val oldClip = config.value.clipboardMonitorEnabled
        repository.updateConfig(newConfig)
        if (newConfig.clipboardMonitorEnabled != oldClip) {
            if (newConfig.clipboardMonitorEnabled) {
                snapshotCurrentClipboardAsSeen()
                ClipboardMonitorService.startService(getApplication())
            } else {
                ClipboardMonitorService.stopService(getApplication())
            }
        }
        showToast("Configuración actualizada")
    }

    private fun snapshotCurrentClipboardAsSeen() {
        try {
            val ctx = getApplication<Application>()
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = cm?.primaryClip
            if (clip != null && clip.itemCount > 0) {
                val text = clip.getItemAt(0)?.coerceToText(ctx)?.toString()
                if (!text.isNullOrBlank()) {
                    repository.markClipboardTextProcessed(text)
                }
            }
        } catch (_: Exception) {}
    }

    fun checkClipboardOnFocus(context: Context) {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = cm?.primaryClip ?: return
            if (clip.itemCount <= 0) return
            val text = clip.getItemAt(0)?.coerceToText(context)?.toString() ?: return
            if (!repository.shouldProcessClipboardText(text)) return
            if (repository.extractFirstUrl(text) != null) {
                repository.markClipboardTextProcessed(text)
                saveSharedUrlAndNotify(text)
            }
        } catch (_: Exception) {}
    }

    fun saveSharedUrlAndNotify(text: String, fallbackTitle: String? = null) {
        repository.saveSharedUrlInBackground(
            appContext = getApplication(),
            rawText = text,
            fallbackTitle = fallbackTitle,
            showNotification = true
        )
    }

    fun hasBiometricForActiveFile(): Boolean = repository.hasBiometricForFile(config.value.activeFile)
    fun getBiometricCredentialsForActiveFile(): Pair<String, String>? = repository.getBiometricCredentials(config.value.activeFile)

    fun unlockPassword(pass: String, salt: String, saveBiometric: Boolean) {
        if (saveBiometric) {
            repository.saveBiometricCredentials(config.value.activeFile, pass, salt)
        }
        syncNow(pass, salt)
    }

    fun unlockWithBiometric() {
        val creds = getBiometricCredentialsForActiveFile()
        if (creds != null) {
            syncNow(creds.first, creds.second)
        } else {
            showToast("No hay huella registrada para este archivo")
        }
    }

    fun toggleArticleImages(show: Boolean) {
        val newMode = if (show) "articles" else "list"
        updateConfig(config.value.copy(viewMode = newMode))
    }

    fun togglePinnedFile(file: String) {
        val currentPinned = config.value.pinnedFiles.toMutableList()
        if (currentPinned.contains(file)) {
            currentPinned.remove(file)
        } else {
            currentPinned.add(file)
        }
        updateConfig(config.value.copy(pinnedFiles = currentPinned))
    }

    fun recordAppActive() {
        repository.recordAppActive()
    }

    fun saveSharedUrl(text: String) {
        viewModelScope.launch {
            val saved = repository.saveSharedUrl(text)
            if (saved != null) {
                showToast("Enlace guardado en '${saved.folderTitle}'")
            }
        }
    }

    fun getDomainGroups(): List<DomainGroup> = repository.getDomainGroups()
    fun getFolderSuggestions(): List<FolderSuggestion> = repository.getFolderSuggestions()

    fun applySuggestionsBatch(groups: List<BookmarkRepository.SuggestionApplyGroup>, exitAfter: Boolean = false) {
        viewModelScope.launch {
            val count = repository.applySuggestionsBatch(groups)
            if (count > 0) {
                showToast("$count enlaces organizados")
                if (exitAfter) _filterViewMode.value = FilterViewMode.NORMAL
            } else {
                showToast("No se movieron enlaces")
            }
        }
    }

    fun batchImportUrls(rawText: String, targetFolderId: String?, newFolderName: String?, onFinished: () -> Unit) {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) {
            showToast("Introduce al menos un enlace")
            return
        }
        viewModelScope.launch {
            _importProgress.value = ImportProgressState(isImporting = true, current = 0, total = lines.size, currentUrl = "")
            val count = repository.batchImportUrls(lines, targetFolderId, newFolderName) { cur, tot, url ->
                _importProgress.value = ImportProgressState(isImporting = true, current = cur, total = tot, currentUrl = url)
            }
            _importProgress.value = ImportProgressState(isImporting = false)
            showToast("$count enlaces importados y guardados")
            onFinished()
        }
    }

    fun buildExportHtmlContent(onlySelected: Boolean): String {
        val allB = repository.flattenBookmarks()
        val exportItems = if (onlySelected && _selectedIds.value.isNotEmpty()) {
            allB.filter { _selectedIds.value.contains(it.id) }
        } else {
            allB
        }
        return NetscapeBookmarkParser.serialize(exportItems)
    }

    fun isFileEncryptedLocally(file: String = config.value.activeFile): Boolean = repository.isFileEncryptedLocally(file)
    fun getEncryptionSalt(file: String = config.value.activeFile): String = repository.getEncryptionSalt(file)
    suspend fun inspectRawFile(): Result<BookmarkRepository.RawFileInspection> = repository.inspectRawFile()

    fun applyEncryptionChange(encrypt: Boolean, pass: String, salt: String, onDone: () -> Unit) {
        viewModelScope.launch {
            val res = repository.applyEncryptionChange(encrypt, pass, salt)
            if (res.isSuccess) {
                showToast(if (encrypt) "Archivo cifrado y guardado en servidor" else "Archivo descifrado permanentemente")
                onDone()
            } else {
                showToast("Error: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    suspend fun discoverServerFiles(): List<String> = repository.discoverServerFiles()
    suspend fun discoverExtensionFiles(): List<Pair<String, String>> = repository.discoverExtensionFiles()

    fun switchActiveFile(fileName: String) {
        viewModelScope.launch {
            repository.switchActiveFile(fileName)
            showToast("Cambiado a $fileName")
        }
    }

    fun getFolderParentPath(id: String?): String = repository.getFolderParentPath(id)
    fun getAllFoldersFlat(): List<Pair<BookmarkItem, Int>> = repository.flattenFolders()
    fun getAllFoldersWithPath(): List<BookmarkRepository.FolderWithPath> = repository.getAllFoldersWithPath()

    private fun getAddedTimestamp(b: BookmarkItem, datesMap: Map<String, Long>): Long {
        return if (b.dateAdded > 0L) b.dateAdded else (datesMap[b.url] ?: 0L)
    }

    private fun getClickTimestamps(
        b: BookmarkItem,
        clicksMap: Map<String, Int>,
        datesMap: Map<String, Long>,
        clickLogMap: Map<String, List<Long>>
    ): List<Long> {
        val log = clickLogMap[b.url]
        if (!log.isNullOrEmpty()) return log
        val count = clicksMap[b.url] ?: 0
        val fallbackDate = datesMap[b.url] ?: 0L
        return if (count > 0 && fallbackDate > 0L) listOf(fallbackDate) else emptyList()
    }

    private fun buildDisplayItems(
        tree: List<BookmarkItem>,
        currentFolderId: String?,
        query: String,
        viewMode: FilterViewMode,
        calendarIsoDate: String?,
        calendarMode: String,
        sortMode: String,
        pinnedSet: Set<String>,
        clicksMap: Map<String, Int>,
        ratingsMap: Map<String, Int>,
        datesMap: Map<String, Long>,
        clickLogMap: Map<String, List<Long>>
    ): Pair<List<DisplayItem>, Int> {
        return BookmarkDisplayFilter.buildDisplayItems(
            tree = tree,
            currentFolderId = currentFolderId,
            query = query,
            viewMode = viewMode,
            calendarIsoDate = calendarIsoDate,
            calendarMode = calendarMode,
            sortMode = sortMode,
            pinnedSet = pinnedSet,
            clicksMap = clicksMap,
            ratingsMap = ratingsMap,
            datesMap = datesMap,
            clickLogMap = clickLogMap
        )
    }
}

internal object BookmarkDisplayFilter {

    private val isoDateFormatter = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }

    private fun toIsoDate(timestamp: Long): String {
        if (timestamp <= 0L) return ""
        val ms = if (timestamp < 10000000000L) timestamp * 1000L else timestamp
        return isoDateFormatter.get()?.format(Date(ms)) ?: ""
    }

    private fun getAddedTimestamp(b: BookmarkItem, datesMap: Map<String, Long>): Long {
        return if (b.dateAdded > 0L) b.dateAdded else (datesMap[b.url] ?: 0L)
    }

    private fun getClickTimestamps(
        b: BookmarkItem,
        clicksMap: Map<String, Int>,
        datesMap: Map<String, Long>,
        clickLogMap: Map<String, List<Long>>
    ): List<Long> {
        val log = clickLogMap[b.url]
        if (!log.isNullOrEmpty()) return log
        val count = clicksMap[b.url] ?: 0
        val fallbackDate = datesMap[b.url] ?: 0L
        return if (count > 0 && fallbackDate > 0L) listOf(fallbackDate) else emptyList()
    }

    private fun flattenBookmarks(nodes: List<BookmarkItem>): List<BookmarkItem> {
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

    private fun flattenFolders(nodes: List<BookmarkItem>): List<Pair<BookmarkItem, Int>> {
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

    private fun findFolderById(nodes: List<BookmarkItem>, id: String): BookmarkItem? {
        for (n in nodes) {
            if (n.isFolder && n.id == id) return n
            if (n.isFolder) {
                val f = findFolderById(n.children, id)
                if (f != null) return f
            }
        }
        return null
    }

    private fun countLinksInFolder(folder: BookmarkItem): Int {
        var count = 0
        folder.children.forEach { c ->
            count += if (c.isFolder) countLinksInFolder(c) else 1
        }
        return count
    }

    private fun getFolderParentPath(folderId: String?, nodes: List<BookmarkItem>): String {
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

    fun buildDisplayItems(
        tree: List<BookmarkItem>,
        currentFolderId: String?,
        query: String,
        viewMode: FilterViewMode,
        calendarIsoDate: String? = null,
        calendarMode: String = "added",
        sortMode: String = "file",
        pinnedSet: Set<String> = emptySet(),
        clicksMap: Map<String, Int> = emptyMap(),
        ratingsMap: Map<String, Int> = emptyMap(),
        datesMap: Map<String, Long> = emptyMap(),
        clickLogMap: Map<String, List<Long>> = emptyMap()
    ): Pair<List<DisplayItem>, Int> {
        val allTotalBookmarks = flattenBookmarks(tree)
        val globalPosMap = allTotalBookmarks.mapIndexed { idx, item -> item.id to (idx + 1) }.toMap()

        if (viewMode == FilterViewMode.DOMAINS || viewMode == FilterViewMode.SUGGESTIONS) {
            return emptyList<DisplayItem>() to allTotalBookmarks.size
        }

        val isGlobalSearch = query.isNotBlank()
        val isClicksCalendar = calendarMode == "clicks"
        val rawItems: List<BookmarkItem> = when {
            calendarIsoDate != null -> {
                allTotalBookmarks.filter { b ->
                    if (isClicksCalendar) {
                        getClickTimestamps(b, clicksMap, datesMap, clickLogMap).any { toIsoDate(it) == calendarIsoDate }
                    } else {
                        toIsoDate(getAddedTimestamp(b, datesMap)) == calendarIsoDate
                    }
                }
            }
            isGlobalSearch -> {
                val allF = flattenFolders(tree).map { it.first }
                if (query.contains("is:pinned", ignoreCase = true) || query.contains("pinned:true", ignoreCase = true)) {
                    allTotalBookmarks.filter { pinnedSet.contains(it.url) }
                } else {
                    val q = query.lowercase()
                    val matchedFolders = allF.filter { it.title.lowercase().contains(q) }
                    val matchedB = allTotalBookmarks.filter { b ->
                        val ts = datesMap[b.url] ?: b.dateAdded
                        val dateText = FastDateFormatter.format(ts).lowercase()
                        b.title.lowercase().contains(q) ||
                            b.url.lowercase().contains(q) ||
                            b.rawTags.lowercase().contains(q) ||
                            dateText.contains(q)
                    }
                    matchedFolders + matchedB
                }
            }
            viewMode == FilterViewMode.PINNED_ONLY -> {
                allTotalBookmarks.filter { pinnedSet.contains(it.url) }
            }
            viewMode == FilterViewMode.FOLDERS_ONLY -> {
                flattenFolders(tree).map { it.first }
            }
            viewMode == FilterViewMode.GROUPS_ONLY -> {
                allTotalBookmarks.filter { it.title.contains("::") }
            }
            viewMode == FilterViewMode.ALL_LINKS -> {
                allTotalBookmarks
            }
            currentFolderId != null -> {
                val folder = findFolderById(tree, currentFolderId)
                if (folder != null) flattenBookmarks(listOf(folder)) else emptyList()
            }
            sortMode == "recent_all" || sortMode == "oldest_all" -> {
                allTotalBookmarks
            }
            else -> {
                tree.filter { !it.isFolder }
            }
        }

        val sortedList = rawItems.sortedWith { a, b ->
            when (sortMode) {
                "stars" -> {
                    if (a.isFolder != b.isFolder) if (a.isFolder) -1 else 1
                    else {
                        val rA = ratingsMap[a.url] ?: 0
                        val rB = ratingsMap[b.url] ?: 0
                        if (rA != rB) rB.compareTo(rA)
                        else (clicksMap[b.url] ?: 0).compareTo(clicksMap[a.url] ?: 0)
                    }
                }
                "clicks" -> {
                    if (a.isFolder != b.isFolder) if (a.isFolder) -1 else 1
                    else (clicksMap[b.url] ?: 0).compareTo(clicksMap[a.url] ?: 0)
                }
                "pinned_first" -> {
                    if (a.isFolder != b.isFolder) if (a.isFolder) -1 else 1
                    else {
                        val pA = if (pinnedSet.contains(a.url)) 1 else 0
                        val pB = if (pinnedSet.contains(b.url)) 1 else 0
                        pB.compareTo(pA)
                    }
                }
                "recent", "recent_all" -> {
                    if (a.isFolder != b.isFolder) if (a.isFolder) -1 else 1
                    else {
                        val dA = datesMap[a.url] ?: a.dateAdded
                        val dB = datesMap[b.url] ?: b.dateAdded
                        dB.compareTo(dA)
                    }
                }
                "oldest", "oldest_all" -> {
                    if (a.isFolder != b.isFolder) if (a.isFolder) -1 else 1
                    else {
                        val dA = datesMap[a.url] ?: a.dateAdded
                        val dB = datesMap[b.url] ?: b.dateAdded
                        dA.compareTo(dB)
                    }
                }
                "az" -> {
                    if (a.isFolder != b.isFolder) if (a.isFolder) -1 else 1
                    else a.title.compareTo(b.title, ignoreCase = true)
                }
                "za" -> {
                    if (a.isFolder != b.isFolder) if (a.isFolder) -1 else 1
                    else b.title.compareTo(a.title, ignoreCase = true)
                }
                else -> 0
            }
        }

        val viewCount = when {
            viewMode == FilterViewMode.FOLDERS_ONLY && !isGlobalSearch -> allTotalBookmarks.size
            else -> sortedList.count { !it.isFolder }
        }

        if (viewMode == FilterViewMode.ALL_LINKS || calendarIsoDate != null) {
            return sortedList.mapIndexed { idx, item ->
                val dateOverride = if (calendarIsoDate != null) {
                    if (isClicksCalendar) {
                        getClickTimestamps(item, clicksMap, datesMap, clickLogMap)
                            .lastOrNull { toIsoDate(it) == calendarIsoDate }
                    } else {
                        getAddedTimestamp(item, datesMap)
                    }
                } else null
                DisplayItem.Bookmark(
                    item = item,
                    position = globalPosMap[item.id] ?: (idx + 1),
                    dateOverride = dateOverride
                )
            } to viewCount
        }

        if (isGlobalSearch) {
            val folderItems = sortedList.filter { it.isFolder }
            val linkItems = sortedList.filter { !it.isFolder }
            val result = mutableListOf<DisplayItem>()
            if (folderItems.isNotEmpty()) {
                result.add(DisplayItem.SectionHeader("hdr_folders", "📁 CARPETAS", folderItems.size))
                folderItems.forEachIndexed { idx, item ->
                    val pPath = getFolderParentPath(item.id, tree).trimEnd('/', ' ')
                    result.add(DisplayItem.Folder(item, idx + 1, countLinksInFolder(item), pPath))
                }
            }
            if (linkItems.isNotEmpty()) {
                result.add(DisplayItem.SectionHeader("hdr_links", "🔗 ENLACES", linkItems.size))
                appendGroupedOrFlatLinks(linkItems, globalPosMap, result)
            }
            return result to linkItems.size
        }

        val result = mutableListOf<DisplayItem>()
        val folderItems = sortedList.filter { it.isFolder }
        val linkItems = sortedList.filter { !it.isFolder }
        folderItems.forEachIndexed { idx, item ->
            val pPath = getFolderParentPath(item.id, tree).trimEnd('/', ' ')
            result.add(DisplayItem.Folder(item, idx + 1, countLinksInFolder(item), pPath))
        }
        appendGroupedOrFlatLinks(linkItems, globalPosMap, result)

        return result to viewCount
    }

    private fun appendGroupedOrFlatLinks(
        linkItems: List<BookmarkItem>,
        globalPosMap: Map<String, Int>,
        result: MutableList<DisplayItem>
    ) {
        val groupsMap = linkedMapOf<String, MutableList<BookmarkItem>>()
        val pendingEntries = mutableListOf<Pair<Boolean, Any>>()

        linkItems.forEach { item ->
            if (item.title.contains("::")) {
                val parts = item.title.split("::", limit = 2)
                val grpName = parts[0].trim()
                val subTitle = parts[1].trim()
                val subItem = item.copy(title = subTitle)
                if (!groupsMap.containsKey(grpName)) {
                    groupsMap[grpName] = mutableListOf()
                    pendingEntries.add(true to grpName)
                }
                groupsMap[grpName]?.add(subItem)
            } else {
                pendingEntries.add(false to item)
            }
        }

        var groupIdx = 1
        pendingEntries.forEach { (isGrp, payload) ->
            if (isGrp) {
                val gName = payload as String
                val itemsInGroup = groupsMap[gName] ?: emptyList()
                val gId = "grp_" + gName.hashCode().toString()
                result.add(DisplayItem.Group(BookmarkGroup(gId, gName, itemsInGroup), groupIdx++))
            } else {
                val item = payload as BookmarkItem
                result.add(DisplayItem.Bookmark(item, globalPosMap[item.id] ?: (result.size + 1)))
            }
        }
    }
}
