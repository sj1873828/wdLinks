package com.example.ui

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BookmarkRepository
import com.example.data.SqliteIndexManager
import com.example.model.BookmarkGroup
import com.example.model.BookmarkItem
import com.example.model.BrokenLinkEntry
import com.example.model.BrokenLinksCheckState
import com.example.model.ClicksData
import com.example.model.DomainGroup
import com.example.model.FolderSuggestion
import com.example.model.GroupLinkCandidate
import com.example.model.GroupSuggestion
import com.example.model.GroupSummary
import com.example.model.ReadLaterItem
import com.example.model.RecentFolder
import com.example.model.ReviewBookmarkEntry
import com.example.model.ReviewCollectionData
import com.example.model.ReviewEmptyFolderEntry
import com.example.model.SearchSuggestion
import com.example.model.SuggestCandidate
import com.example.model.SyncStatus
import com.example.model.TreeFolderNode
import com.example.model.UndoBarState
import com.example.model.WebDavConfig
import com.example.parser.NetscapeBookmarkParser
import com.example.reader.ArticleExtractor
import com.example.service.ClipboardMonitorService
import com.example.ui.dialogs.ReaderUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

enum class FilterViewMode {
    NORMAL, PINNED_ONLY, FOLDERS_ONLY, GROUPS_ONLY, ALL_LINKS, DOMAINS, SUGGESTIONS, FAVORITES
}

@Immutable
sealed class DisplayItem {
    @Immutable
    data class SectionHeader(val keyId: String, val title: String, val count: Int) : DisplayItem()
    @Immutable
    data class Bookmark(
        val item: BookmarkItem,
        val position: Int,
        val dateOverride: Long? = null,
        val decodedTitle: String = NetscapeBookmarkParser.unescapeHtml(item.title),
        val dateFormatted: String = SafeDateFormatter.format(dateOverride ?: item.dateAdded)
    ) : DisplayItem()
    @Immutable
    data class Folder(
        val item: BookmarkItem,
        val position: Int,
        val childCount: Int,
        val parentPath: String,
        val decodedTitle: String = NetscapeBookmarkParser.unescapeHtml(item.title)
    ) : DisplayItem()
    @Immutable
    data class Group(
        val group: BookmarkGroup,
        val position: Int,
        val decodedTitle: String = NetscapeBookmarkParser.unescapeHtml(group.title)
    ) : DisplayItem()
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
    val readLaterItems: StateFlow<List<ReadLaterItem>> = repository.readLaterItems
    val readLaterUrls: StateFlow<Set<String>> = readLaterItems
        .map { list -> list.mapTo(HashSet(list.size)) { it.url } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val favoriteUrls: StateFlow<Set<String>> = clicksData
        .map { it.favorites.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filterViewMode = MutableStateFlow(FilterViewMode.NORMAL)
    val filterViewMode: StateFlow<FilterViewMode> = _filterViewMode.asStateFlow()

    private val _selectedGroupName = MutableStateFlow<String?>(null)
    val selectedGroupName: StateFlow<String?> = _selectedGroupName.asStateFlow()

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

    private val _brokenLinksState = MutableStateFlow(BrokenLinksCheckState())
    val brokenLinksState: StateFlow<BrokenLinksCheckState> = _brokenLinksState.asStateFlow()

    private data class UndoSnapshot(
        val label: String,
        val tree: List<BookmarkItem>,
        val clicks: ClicksData
    )
    private val undoStack = ArrayDeque<UndoSnapshot>()
    private var undoTimerJob: Job? = null
    private val _undoBarState = MutableStateFlow<UndoBarState?>(null)
    val undoBarState: StateFlow<UndoBarState?> = _undoBarState.asStateFlow()

    private val _recentSearches = MutableStateFlow<List<String>>(emptyList())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    private var readerJob: Job? = null
    private var brokenLinksJob: Job? = null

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

    fun openReaderModeForUrl(url: String, title: String) {
        openReaderMode(BookmarkItem(id = "rl_${url.hashCode()}", title = title, url = url))
    }

    fun closeReaderMode() {
        readerJob?.cancel()
        readerJob = null
        _readerState.value = ReaderUiState.Closed
    }

    fun toggleReadLater(url: String, title: String? = null) {
        if (url.isBlank()) return
        viewModelScope.launch {
            val added = repository.toggleReadLater(url, title)
            showToast(if (added) "Guardado en Leer después" else "Quitado de Leer después")
        }
    }

    fun markReadLaterDone(url: String) {
        viewModelScope.launch {
            repository.markReadLaterDone(url)
            showToast("Marcado como leído")
        }
    }

    fun startBrokenLinksCheck() {
        brokenLinksJob?.cancel()
        val targets = treeIndex.value.allBookmarks
            .map { it.item }
            .filter { b ->
                b.url.startsWith("http://", ignoreCase = true) ||
                    b.url.startsWith("https://", ignoreCase = true)
            }

        if (targets.isEmpty()) {
            _brokenLinksState.value = BrokenLinksCheckState(
                isRunning = false,
                isFinished = true,
                checkedCount = 0,
                totalCount = 0,
                brokenItems = emptyList()
            )
            return
        }

        _brokenLinksState.value = BrokenLinksCheckState(
            isRunning = true,
            isFinished = false,
            wasCancelled = false,
            checkedCount = 0,
            totalCount = targets.size,
            brokenItems = emptyList()
        )

        brokenLinksJob = viewModelScope.launch(Dispatchers.IO) {
            val channel = Channel<BookmarkItem>(capacity = Channel.UNLIMITED)
            targets.forEach { channel.trySend(it) }
            channel.close()

            val checkedCounter = AtomicInteger(0)
            val listMutex = Mutex()
            val foundBroken = mutableListOf<BrokenLinkEntry>()

            val workerCount = 4
            val workers = List(workerCount) {
                launch {
                    for (item in channel) {
                        val (ok, code, reason) = repository.probeBookmarkUrl(item.url)
                        val count = checkedCounter.incrementAndGet()
                        if (!ok) {
                            listMutex.withLock {
                                foundBroken.add(BrokenLinkEntry(item = item, reason = reason, statusCode = code))
                                _brokenLinksState.value = BrokenLinksCheckState(
                                    isRunning = true,
                                    isFinished = false,
                                    checkedCount = count,
                                    totalCount = targets.size,
                                    brokenItems = foundBroken.toList()
                                )
                            }
                        } else if (count % 3 == 0 || count == targets.size) {
                            val snapshot = listMutex.withLock { foundBroken.toList() }
                            _brokenLinksState.value = BrokenLinksCheckState(
                                isRunning = true,
                                isFinished = false,
                                checkedCount = count,
                                totalCount = targets.size,
                                brokenItems = snapshot
                            )
                        }
                    }
                }
            }
            workers.forEach { it.join() }

            val finalBroken = listMutex.withLock { foundBroken.toList() }
            _brokenLinksState.value = BrokenLinksCheckState(
                isRunning = false,
                isFinished = true,
                wasCancelled = false,
                checkedCount = checkedCounter.get(),
                totalCount = targets.size,
                brokenItems = finalBroken
            )
        }
    }

    fun cancelBrokenLinksCheck() {
        brokenLinksJob?.cancel()
        brokenLinksJob = null
        _brokenLinksState.value = _brokenLinksState.value.copy(
            isRunning = false,
            isFinished = true,
            wasCancelled = true
        )
    }

    private val datesOnlyFlow = clicksData
        .map { it.dates }
        .distinctUntilChanged()

    val treeIndex: StateFlow<BookmarkTreeIndex> = combine(tree, datesOnlyFlow) { treeList, datesMap ->
        BookmarkTreeIndex.build(treeList, datesMap)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BookmarkTreeIndex.EMPTY)

    @OptIn(FlowPreview::class)
    private val debouncedSearchQuery = _searchQuery
        .debounce { q ->
            if (q.isBlank()) 0L
            else if (treeIndex.value.allBookmarks.size >= 2000) 120L
            else 0L
        }

    // Queries SQLite persistent FTS4/LIKE index asynchronously for instant candidate matching
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val sqliteSearchIdsFlow: StateFlow<Pair<String, Set<String>>> = debouncedSearchQuery
        .mapLatest { q ->
            val trimmed = q.trim()
            if (trimmed.isEmpty()) {
                "" to emptySet()
            } else {
                trimmed to repository.searchIndexedIds(trimmed)
            }
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "" to emptySet())

    private val computedDisplayResult: StateFlow<Pair<List<DisplayItem>, Int>> = combine(
        combine(treeIndex, currentFolderId, _selectedGroupName) { idx, f, g -> Triple(idx, f, g) },
        combine(debouncedSearchQuery, _filterViewMode, _selectedCalendarDate) { q, v, d -> Triple(q, v, d) },
        combine(clicksData, sqliteSearchIdsFlow) { c, s -> c to s },
        config
    ) { (idx, activeFolderId, activeGroup), (query, viewMode, calDate), (clicks, sqlPair), curConfig ->
        val trimmed = query.trim()
        val matchingSqlIds = if (trimmed.isNotEmpty() && sqlPair.first == trimmed) sqlPair.second else null
        BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = idx,
            currentFolderId = activeFolderId,
            query = trimmed,
            viewMode = viewMode,
            calendarIsoDate = calDate?.first,
            calendarMode = curConfig.calendarMode,
            sortMode = curConfig.sortMode,
            sortDirection = curConfig.sortDirection,
            pinnedSet = clicks.pinned,
            clicksMap = clicks.clicks,
            ratingsMap = clicks.ratings,
            datesMap = clicks.dates,
            clickLogMap = clicks.clickLog,
            favoritesSet = clicks.favorites,
            selectedGroupName = activeGroup,
            sqliteMatchedIds = matchingSqlIds
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<DisplayItem>() to 0)

    val displayItems: StateFlow<List<DisplayItem>> = computedDisplayResult
        .map { it.first }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val viewLinksCount: StateFlow<Int> = computedDisplayResult
        .map { it.second }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val activeHighlightTerms: StateFlow<List<HighlightTerm>> = debouncedSearchQuery
        .map { q -> BookmarkDisplayFilter.extractHighlightTerms(q) }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val domainGroups: StateFlow<List<DomainGroup>> = combine(_filterViewMode, tree, clicksData) { mode, _, _ ->
        if (mode == FilterViewMode.DOMAINS) repository.getDomainGroups() else emptyList()
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folderSuggestions: StateFlow<List<FolderSuggestion>> = combine(_filterViewMode, tree) { mode, _ ->
        if (mode == FilterViewMode.SUGGESTIONS) repository.getFolderSuggestions() else emptyList()
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        _recentSearches.value = repository.getRecentSearches()
        if (config.value.clipboardMonitorEnabled) {
            ClipboardMonitorService.startService(application)
        }
    }

    fun recordRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        repository.recordRecentSearch(trimmed)
        _recentSearches.value = repository.getRecentSearches()
    }

    fun buildSearchSuggestions(rawQuery: String): List<SearchSuggestion> {
        return BookmarkDisplayFilter.buildSearchSuggestions(
            rawQuery = rawQuery,
            index = treeIndex.value,
            recentSearches = _recentSearches.value
        )
    }

    fun findDuplicateBookmark(url: String, excludeId: String? = null): Pair<BookmarkItem, String>? {
        val norm = SqliteIndexManager.normalizeUrlForCompare(url)
        if (norm.isEmpty()) return null
        val match = treeIndex.value.allBookmarks.firstOrNull { entry ->
            entry.item.id != excludeId && entry.normUrlCompare == norm
        } ?: return null
        return match.item to match.folderPath.ifBlank { "Inicio / Raíz" }
    }

    fun buildReviewCollectionData(): ReviewCollectionData {
        return BookmarkDisplayFilter.buildReviewCollectionData(
            index = treeIndex.value,
            clicks = clicksData.value,
            readLaterItems = readLaterItems.value
        )
    }

    fun resolveDisplayItemsImmediate(queryOverride: String = _searchQuery.value): List<DisplayItem> {
        val clicks = clicksData.value
        val curConfig = config.value
        return BookmarkDisplayFilter.buildDisplayItemsFromIndex(
            index = treeIndex.value,
            currentFolderId = currentFolderId.value,
            query = queryOverride.trim(),
            viewMode = _filterViewMode.value,
            calendarIsoDate = _selectedCalendarDate.value?.first,
            calendarMode = curConfig.calendarMode,
            sortMode = curConfig.sortMode,
            sortDirection = curConfig.sortDirection,
            pinnedSet = clicks.pinned,
            clicksMap = clicks.clicks,
            ratingsMap = clicks.ratings,
            datesMap = clicks.dates,
            clickLogMap = clicks.clickLog,
            favoritesSet = clicks.favorites,
            selectedGroupName = _selectedGroupName.value
        ).first
    }

    fun getFolderParentId(folderId: String?): String? = treeIndex.value.getParentId(folderId)
    fun getBreadcrumbChain(folderId: String?): List<Pair<String, String>> = treeIndex.value.getBreadcrumbChain(folderId)
    fun flattenBookmarks(): List<BookmarkItem> = treeIndex.value.allBookmarks.map { it.item }
    fun countLinksInFolder(folder: BookmarkItem): Int = treeIndex.value.folderById[folder.id]?.linksCount ?: repository.countLinksInFolder(folder)
    fun getAllUniqueTags(): List<String> = treeIndex.value.allUniqueTags

    fun clearFiltersAndShowAll() {
        _searchQuery.value = ""
        _selectedCalendarDate.value = null
        _selectedGroupName.value = null
        _filterViewMode.value = FilterViewMode.NORMAL
        repository.setFolder(null)
    }

    fun showAllTotalLinks() {
        _searchQuery.value = ""
        _selectedCalendarDate.value = null
        _selectedGroupName.value = null
        _filterViewMode.value = FilterViewMode.ALL_LINKS
        repository.setFolder(null)
    }

    fun showFavoritesView() {
        _searchQuery.value = ""
        _selectedCalendarDate.value = null
        _selectedGroupName.value = null
        if (_filterViewMode.value == FilterViewMode.FAVORITES) {
            _filterViewMode.value = FilterViewMode.NORMAL
        } else {
            _filterViewMode.value = FilterViewMode.FAVORITES
            repository.setFolder(null)
        }
    }

    fun enterGroup(groupName: String) {
        val clean = groupName.trim()
        if (clean.isBlank()) return
        _searchQuery.value = ""
        _selectedCalendarDate.value = null
        _filterViewMode.value = FilterViewMode.NORMAL
        _selectedGroupName.value = clean
        repository.setFolder(null)
    }

    fun exitGroupView() {
        _selectedGroupName.value = null
    }

    fun openFoldersOnlyView() {
        _searchQuery.value = ""
        _selectedCalendarDate.value = null
        _selectedGroupName.value = null
        if (_filterViewMode.value == FilterViewMode.FOLDERS_ONLY) {
            _filterViewMode.value = FilterViewMode.NORMAL
        } else {
            _filterViewMode.value = FilterViewMode.FOLDERS_ONLY
            repository.setFolder(null)
        }
    }

    fun openGroupsOnlyView() {
        _searchQuery.value = ""
        _selectedCalendarDate.value = null
        _selectedGroupName.value = null
        if (_filterViewMode.value == FilterViewMode.GROUPS_ONLY) {
            _filterViewMode.value = FilterViewMode.NORMAL
        } else {
            _filterViewMode.value = FilterViewMode.GROUPS_ONLY
            repository.setFolder(null)
        }
    }

    fun openDomainsView() {
        _searchQuery.value = ""
        _selectedCalendarDate.value = null
        _selectedGroupName.value = null
        _filterViewMode.value = FilterViewMode.DOMAINS
        repository.setFolder(null)
    }

    fun openSuggestionsView() {
        _searchQuery.value = ""
        _selectedCalendarDate.value = null
        _selectedGroupName.value = null
        _filterViewMode.value = FilterViewMode.SUGGESTIONS
        repository.setFolder(null)
    }

    fun setCalendarDateFilter(isoKey: String, displayTitle: String) {
        _searchQuery.value = ""
        _selectedGroupName.value = null
        _selectedCalendarDate.value = isoKey to displayTitle
        _filterViewMode.value = FilterViewMode.NORMAL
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
        _selectedGroupName.value = null
        if (_filterViewMode.value == mode) {
            _filterViewMode.value = FilterViewMode.NORMAL
        } else {
            _filterViewMode.value = mode
            if (mode == FilterViewMode.PINNED_ONLY || mode == FilterViewMode.FAVORITES) {
                repository.setFolder(null)
            }
        }
    }

    fun setSortMode(mode: String) {
        repository.updateConfig(config.value.copy(sortMode = mode))
    }

    fun setSortDirection(dir: Int) {
        val norm = if (dir == -1) -1 else 1
        repository.updateConfig(config.value.copy(sortDirection = norm))
    }

    fun setCalendarMode(mode: String) {
        val normalized = if (mode == "clicks") "clicks" else "added"
        repository.updateConfig(config.value.copy(calendarMode = normalized))
    }

    fun enterFolder(folderId: String?) {
        _selectedCalendarDate.value = null
        _selectedGroupName.value = null
        _filterViewMode.value = FilterViewMode.NORMAL
        _searchQuery.value = ""
        repository.setFolder(folderId)
    }

    fun navigateUp() {
        if (_selectedCalendarDate.value != null) {
            _selectedCalendarDate.value = null
            _searchQuery.value = ""
            return
        }
        if (_selectedGroupName.value != null) {
            _selectedGroupName.value = null
            _searchQuery.value = ""
            return
        }
        if (_filterViewMode.value != FilterViewMode.NORMAL) {
            _filterViewMode.value = FilterViewMode.NORMAL
            _searchQuery.value = ""
            repository.setFolder(null)
            return
        }
        if (_searchQuery.value.isNotBlank()) {
            _searchQuery.value = ""
            return
        }
        val activeId = currentFolderId.value ?: return
        repository.setFolder(getFolderParentId(activeId))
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

    fun toggleFavorite(url: String, forceState: Boolean? = null) {
        if (url.isBlank()) return
        val nowFav = repository.toggleFavorite(url, forceState)
        showToast(if (nowFav) "Añadido a Favoritos ❤️" else "Quitado de Favoritos")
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
        rating: Int = 0,
        isFavorite: Boolean = false,
        isReadLater: Boolean = false
    ) {
        _searchQuery.value = ""
        viewModelScope.launch {
            repository.addBookmark(title, url, targetFolderId, groupName, tag, newFolderName, rating)
            if (isFavorite) {
                repository.toggleFavorite(url, forceState = true)
            }
            if (isReadLater) {
                if (!readLaterUrls.value.contains(url)) {
                    repository.toggleReadLater(url, title.ifBlank { url })
                }
            }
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

    private fun pushUndoSnapshot(label: String) {
        val snapshot = UndoSnapshot(
            label = label,
            tree = tree.value.map { it.deepCopy() },
            clicks = clicksData.value.deepCopy()
        )
        if (undoStack.size >= 5) undoStack.removeFirst()
        undoStack.addLast(snapshot)
        _undoBarState.value = UndoBarState(label = label, pendingCount = undoStack.size)
        undoTimerJob?.cancel()
        undoTimerJob = viewModelScope.launch {
            kotlinx.coroutines.delay(9_000L)
            undoStack.clear()
            _undoBarState.value = null
        }
    }

    fun undoLastDelete() {
        val snapshot = if (undoStack.isNotEmpty()) undoStack.removeLast() else return
        undoTimerJob?.cancel()
        if (undoStack.isNotEmpty()) {
            _undoBarState.value = UndoBarState(
                label = undoStack.last().label,
                pendingCount = undoStack.size
            )
            undoTimerJob = viewModelScope.launch {
                kotlinx.coroutines.delay(9_000L)
                undoStack.clear()
                _undoBarState.value = null
            }
        } else {
            _undoBarState.value = null
        }
        viewModelScope.launch {
            repository.restoreTreeSnapshot(snapshot.tree, snapshot.clicks)
            showToast("Deshecho: ${snapshot.label}")
        }
    }

    fun dismissUndoBar() {
        undoTimerJob?.cancel()
        undoStack.clear()
        _undoBarState.value = null
    }

    fun deleteItem(id: String, isFolder: Boolean) {
        val label = if (isFolder) "Carpeta eliminada" else "Bookmark eliminado"
        pushUndoSnapshot(label)
        viewModelScope.launch {
            repository.deleteItem(id, isFolder)
            if (_brokenLinksState.value.brokenItems.isNotEmpty()) {
                _brokenLinksState.value = _brokenLinksState.value.copy(
                    brokenItems = _brokenLinksState.value.brokenItems.filterNot { it.item.id == id }
                )
            }
        }
    }

    fun moveSingleItemToFolder(id: String, isFolder: Boolean, targetFolderId: String?) {
        pushUndoSnapshot(if (isFolder) "Carpeta movida" else "Enlace movido")
        viewModelScope.launch {
            val ok = repository.moveSingleItemToFolder(id, isFolder, targetFolderId)
            showToast(if (ok) "Movido a carpeta" else "No se puede mover a esta carpeta")
        }
    }

    fun syncNow(pass: String? = null, salt: String? = null) {
        viewModelScope.launch {
            val res = repository.refreshFromRemote(false, pass, salt, forceReload = false)
            if (res.isSuccess) {
                val msg = syncStatus.value.message.ifBlank { "Sincronización completada" }
                showToast(msg)
            } else {
                showToast("Aviso: ${res.exceptionOrNull()?.message ?: "Error de red"}")
            }
        }
    }

    fun forceReloadFromServer() {
        viewModelScope.launch {
            val res = repository.refreshFromRemote(forceReload = true)
            if (res.isSuccess) {
                val msg = syncStatus.value.message.ifBlank { "Recargado desde servidor" }
                showToast(msg)
            } else {
                showToast("Error al recargar: ${res.exceptionOrNull()?.message ?: "Error de red"}")
            }
        }
    }

    suspend fun exportSqliteDatabaseFile(): Result<java.io.File> = repository.exportSqliteDatabaseFile()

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
        val ids = _selectedIds.value
        if (ids.isEmpty()) return
        pushUndoSnapshot(if (groupName.isBlank()) "Enlaces desagrupados" else "Enlaces agrupados en «$groupName»")
        viewModelScope.launch {
            repository.bulkGroupSelected(ids, groupName)
            clearSelection()
            showToast(if (groupName.isBlank()) "Enlaces desagrupados" else "Elementos agrupados")
        }
    }

    fun applyGroupToBookmarks(
        ids: Set<String>,
        groupName: String,
        moveToFolderId: String? = null,
        shouldMoveToFolder: Boolean = false
    ) {
        if (ids.isEmpty()) return
        val clean = groupName.trim()
        val label = if (clean.isBlank()) "Enlaces desagrupados" else "Agrupados en «$clean»"
        pushUndoSnapshot(label)
        viewModelScope.launch {
            repository.batchSetGroupName(ids, clean, moveToFolderId, shouldMoveToFolder)
            clearSelection()
            showToast(label)
        }
    }

    fun renameOrMergeGroup(oldName: String, newName: String) {
        val newTrim = newName.trim()
        val label = if (newTrim.isBlank()) "Grupo «$oldName» desagrupado" else "Grupo «$oldName» → «$newTrim»"
        pushUndoSnapshot(label)
        viewModelScope.launch {
            val count = repository.renameOrMergeGroup(oldName, newTrim)
            if (_selectedGroupName.value == oldName) {
                _selectedGroupName.value = newTrim.ifBlank { null }
            }
            showToast(if (count > 0) "$label ($count)" else "Sin cambios")
        }
    }

    fun applySuggestCandidates(
        targetKind: String, // "folder" or "group"
        targetIdOrName: String,
        targetDisplayName: String,
        selectedIds: Set<String>
    ) {
        if (selectedIds.isEmpty()) return
        val label = if (targetKind == "folder") {
            "Movidos ${selectedIds.size} a «$targetDisplayName»"
        } else {
            "Añadidos ${selectedIds.size} a grupo «$targetDisplayName»"
        }
        pushUndoSnapshot(label)
        viewModelScope.launch {
            if (targetKind == "folder") {
                repository.bulkMoveSelected(selectedIds, targetIdOrName)
            } else {
                repository.batchSetGroupName(selectedIds, targetIdOrName)
            }
            showToast(label)
        }
    }

    fun getVisibleBookmarkItems(): List<BookmarkItem> {
        val out = mutableListOf<BookmarkItem>()
        for (d in displayItems.value) {
            when (d) {
                is DisplayItem.Bookmark -> out.add(d.item)
                is DisplayItem.Group -> d.group.items.forEach { out.add(it) }
                else -> Unit
            }
        }
        return out
    }

    fun selectVisibleBookmarks() {
        val visibleIds = getVisibleBookmarkItems().map { it.id }.toSet()
        if (visibleIds.isEmpty()) {
            showToast("No hay enlaces visibles")
            return
        }
        _isSelectionMode.value = true
        _selectedIds.value = visibleIds
        showToast("${visibleIds.size} enlace(s) visibles seleccionados")
    }

    fun buildFolderTreeNodes(): List<TreeFolderNode> =
        BookmarkDisplayFilter.buildFolderTreeNodes(tree.value, treeIndex.value)

    fun getAllGroupSummaries(): List<GroupSummary> =
        BookmarkDisplayFilter.getAllGroupSummaries(treeIndex.value)

    fun buildGroupSuggestions(targetBookmarks: List<BookmarkItem>): List<GroupSuggestion> =
        BookmarkDisplayFilter.buildGroupSuggestions(
            targetBookmarks = targetBookmarks,
            index = treeIndex.value,
            currentQuery = _searchQuery.value,
            currentFolderId = currentFolderId.value
        )

    fun getGroupLinkCandidates(excludeIds: Set<String>): List<GroupLinkCandidate> =
        BookmarkDisplayFilter.getGroupLinkCandidates(treeIndex.value, excludeIds)

    fun findSuggestCandidates(targetKind: String, targetIdOrName: String, targetDisplayName: String): List<SuggestCandidate> =
        BookmarkDisplayFilter.findSuggestCandidates(targetKind, targetIdOrName, targetDisplayName, treeIndex.value)

    fun bulkMoveSelected(targetFolderId: String?) {
        val ids = _selectedIds.value
        if (ids.isEmpty()) return
        pushUndoSnapshot("${ids.size} elemento(s) movidos")
        viewModelScope.launch {
            repository.bulkMoveSelected(ids, targetFolderId)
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
        val count = _selectedIds.value.size
        if (count == 0) return
        val ids = _selectedIds.value
        pushUndoSnapshot("$count elemento(s) eliminados")
        clearSelection()
        viewModelScope.launch {
            repository.bulkDeleteSelected(ids)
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

    fun getFolderParentPath(id: String?): String = treeIndex.value.folderById[id]?.parentPath ?: repository.getFolderParentPath(id)
    fun getAllFoldersFlat(): List<Pair<BookmarkItem, Int>> = treeIndex.value.allFoldersFlat
    fun getAllFoldersWithPath(): List<BookmarkRepository.FolderWithPath> = treeIndex.value.allFoldersWithPath
}

@Immutable
data class HighlightTerm(val norm: String, val fuzzy: Boolean = false)

internal object SearchHighlightHelper {
    fun subsequencePositions(needle: String, hay: String): List<Int>? {
        if (needle.isEmpty()) return emptyList()
        val pos = ArrayList<Int>(needle.length)
        var j = 0
        for (i in hay.indices) {
            if (j >= needle.length) break
            if (hay[i] == needle[j]) {
                pos.add(i)
                j++
            }
        }
        return if (j == needle.length) pos else null
    }

    fun computeHighlightRanges(text: String, terms: List<HighlightTerm>): List<IntRange> {
        if (text.isEmpty() || terms.isEmpty()) return emptyList()
        val built = TextNormalizer.normWithMap(text)
        val norm = built.norm
        val map = built.map
        if (norm.isEmpty() || map.isEmpty()) return emptyList()

        val rawRanges = mutableListOf<Pair<Int, Int>>()
        for (term in terms) {
            val n = term.norm
            if (n.isEmpty() || n.length > norm.length) continue
            if (term.fuzzy) {
                val pos = subsequencePositions(n, norm)
                if (pos != null) {
                    for (p in pos) rawRanges.add(p to (p + 1))
                }
            } else {
                var from = 0
                while (true) {
                    val idx = norm.indexOf(n, from)
                    if (idx < 0) break
                    rawRanges.add(idx to (idx + n.length))
                    from = idx + 1
                }
            }
        }
        if (rawRanges.isEmpty()) return emptyList()
        rawRanges.sortBy { it.first }
        val merged = mutableListOf<Pair<Int, Int>>()
        for (r in rawRanges) {
            val last = merged.lastOrNull()
            if (last != null && r.first <= last.second) {
                if (r.second > last.second) {
                    merged[merged.lastIndex] = last.first to r.second
                }
            } else {
                merged.add(r)
            }
        }
        return merged.mapNotNull { (start, endExcl) ->
            if (start < 0 || endExcl <= start || endExcl - 1 >= map.size) null
            else map[start]..map[endExcl - 1]
        }
    }
}

internal object BookmarkDisplayFilter {

    private val isoDateFormatter = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }
    private val cmpNumRegex = Regex("^(>=|<=|>|<|=)?(\\d+)$")
    private val cmpDateRegex = Regex("^(>=|<=|>|<|=)?(\\d{4}-\\d{2}(?:-\\d{2})?)$")
    private val daysAgoRegex = Regex("^(\\d+)d$", RegexOption.IGNORE_CASE)
    private val imageExtRegex = Regex("\\.(jpg|jpeg|png|gif|webp|svg|avif)(\\?|#|$)", RegexOption.IGNORE_CASE)
    private val nonAlphaNumRegex = Regex("[^a-z0-9]+")

    internal fun isSubsequence(needle: String, hay: String): Boolean {
        if (needle.isEmpty()) return true
        var j = 0
        var i = 0
        while (i < hay.length && j < needle.length) {
            if (hay[i] == needle[j]) j++
            i++
        }
        return j == needle.length
    }

    internal fun damerauLevenshtein1(a: String, b: String): Boolean {
        val la = a.length
        val lb = b.length
        if (kotlin.math.abs(la - lb) > 1) return false
        if (a == b) return true
        if (la == lb) {
            var diffCount = 0
            var d0 = -1
            var d1 = -1
            for (i in 0 until la) {
                if (a[i] != b[i]) {
                    if (diffCount == 0) d0 = i
                    else if (diffCount == 1) d1 = i
                    else return false
                    diffCount++
                }
            }
            if (diffCount == 1) return true
            return diffCount == 2 && d1 == d0 + 1 && a[d0] == b[d1] && a[d1] == b[d0]
        }
        val short = if (la < lb) a else b
        val long = if (la < lb) b else a
        var i = 0
        var j = 0
        var skipped = false
        while (i < short.length && j < long.length) {
            if (short[i] == long[j]) {
                i++
                j++
            } else if (!skipped) {
                skipped = true
                j++
            } else {
                return false
            }
        }
        return true
    }

    private fun wordPrefixIn(text: String, term: String): Boolean {
        if (term.isEmpty()) return false
        val normalized = " " + nonAlphaNumRegex.replace(text, " ") + " "
        return normalized.contains(" $term")
    }

    private enum class TokenKind {
        TEXT, PHRASE, TAG, FOLDER, DOMAIN, TITLE, URL, IS_PINNED, IS_FAV, IS_UNREAD, IS_GROUP, IS_DUPLICATE,
        HAS_IMAGE, ADDED, CLICKS, RATING
    }

    private data class QueryToken(
        val kind: TokenKind,
        val value: String,
        val rawText: String,
        val negated: Boolean
    )

    private data class ParsedSearchQuery(
        val branches: List<List<QueryToken>>,
        val positivePlainTerms: List<String>,
        val hasSpecialOperators: Boolean
    )

    private fun tokenizeRawQuery(rawQuery: String): List<String> {
        val tokens = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < rawQuery.length) {
            val ch = rawQuery[i]
            if (ch == '"') {
                inQuotes = !inQuotes
                sb.append(ch)
            } else if (ch.isWhitespace() && !inQuotes) {
                if (sb.isNotEmpty()) {
                    tokens.add(sb.toString())
                    sb.setLength(0)
                }
            } else {
                sb.append(ch)
            }
            i++
        }
        if (sb.isNotEmpty()) tokens.add(sb.toString())
        return tokens
    }

    private fun parseSearchQuery(rawQuery: String): ParsedSearchQuery {
        val rawTokens = tokenizeRawQuery(rawQuery.trim())
        val branches = mutableListOf<MutableList<QueryToken>>(mutableListOf())
        val positivePlainTerms = mutableListOf<String>()
        var hasSpecial = false

        for (raw in rawTokens) {
            if (raw.equals("OR", ignoreCase = false) && branches.last().isNotEmpty()) {
                branches.add(mutableListOf())
                hasSpecial = true
                continue
            }

            var negated = false
            var body = raw
            if (body.startsWith("-") && body.length > 1) {
                negated = true
                body = body.substring(1)
                hasSpecial = true
            }

            if (body.startsWith("\"") && body.endsWith("\"") && body.length >= 2) {
                val phrase = TextNormalizer.fold(body.substring(1, body.length - 1).trim())
                if (phrase.isNotEmpty()) {
                    branches.last().add(QueryToken(TokenKind.PHRASE, phrase, phrase, negated))
                    if (!negated) positivePlainTerms.add(phrase)
                    hasSpecial = true
                }
                continue
            }

            val colonIdx = body.indexOf(':')
            if (colonIdx > 0 && colonIdx < body.length - 1) {
                val prefix = body.substring(0, colonIdx).lowercase(Locale.ROOT)
                val vRaw = body.substring(colonIdx + 1).trim().removeSurrounding("\"")
                val vFold = TextNormalizer.fold(vRaw)
                val token = when (prefix) {
                    "tag" -> QueryToken(TokenKind.TAG, vFold.removePrefix("#"), vFold, negated)
                    "folder" -> QueryToken(TokenKind.FOLDER, vFold, vFold, negated)
                    "domain" -> QueryToken(TokenKind.DOMAIN, vRaw.lowercase(Locale.ROOT).removePrefix("www."), vFold, negated)
                    "title" -> QueryToken(TokenKind.TITLE, vFold, vFold, negated)
                    "url" -> QueryToken(TokenKind.URL, vRaw.lowercase(Locale.ROOT), vFold, negated)
                    "is" -> when (vFold) {
                        "pinned" -> QueryToken(TokenKind.IS_PINNED, "", vFold, negated)
                        "fav", "favorite", "favorito" -> QueryToken(TokenKind.IS_FAV, "", vFold, negated)
                        "unread" -> QueryToken(TokenKind.IS_UNREAD, "", vFold, negated)
                        "group" -> QueryToken(TokenKind.IS_GROUP, "", vFold, negated)
                        "duplicate", "duplicado" -> QueryToken(TokenKind.IS_DUPLICATE, "", vFold, negated)
                        else -> null
                    }
                    "pinned" -> if (vFold == "true" || vFold == "1") QueryToken(TokenKind.IS_PINNED, "", vFold, negated) else null
                    "has" -> if (vFold == "image" || vFold == "imagen") QueryToken(TokenKind.HAS_IMAGE, "", vFold, negated) else null
                    "added" -> QueryToken(TokenKind.ADDED, vRaw.lowercase(Locale.ROOT), vFold, negated)
                    "clicks" -> QueryToken(TokenKind.CLICKS, vRaw.lowercase(Locale.ROOT), vFold, negated)
                    "rating" -> QueryToken(TokenKind.RATING, vRaw.lowercase(Locale.ROOT), vFold, negated)
                    else -> null
                }
                if (token != null) {
                    hasSpecial = true
                    branches.last().add(token)
                    continue
                }
            }

            val folded = TextNormalizer.fold(body)
            if (folded.isNotEmpty()) {
                branches.last().add(QueryToken(TokenKind.TEXT, folded, folded, negated))
                if (!negated) positivePlainTerms.add(folded)
            }
        }

        val cleanBranches = branches.filter { it.isNotEmpty() }
        return ParsedSearchQuery(cleanBranches, positivePlainTerms, hasSpecial)
    }

    private fun compareIntOp(actual: Int, expr: String): Boolean {
        val m = cmpNumRegex.matchEntire(expr.trim()) ?: return false
        val op = m.groupValues[1]
        val target = m.groupValues[2].toIntOrNull() ?: return false
        return when (op) {
            ">" -> actual > target
            ">=" -> actual >= target
            "<" -> actual < target
            "<=" -> actual <= target
            else -> actual == target
        }
    }

    private fun matchesAddedExpr(effectiveDateMs: Long, expr: String): Boolean {
        if (effectiveDateMs <= 0L) return false
        val ms = if (effectiveDateMs < 10000000000L) effectiveDateMs * 1000L else effectiveDateMs
        val iso = toIsoDate(ms)
        if (iso.isEmpty()) return false

        daysAgoRegex.matchEntire(expr.trim())?.let { dm ->
            val days = dm.groupValues[1].toLongOrNull() ?: return false
            val cutoff = System.currentTimeMillis() - days * 86_400_000L
            return ms >= cutoff
        }

        val m = cmpDateRegex.matchEntire(expr.trim()) ?: return iso.startsWith(expr.trim())
        val op = m.groupValues[1]
        val target = m.groupValues[2]
        return when (op) {
            ">" -> iso > target
            ">=" -> iso >= target
            "<" -> iso < target
            "<=" -> iso <= target
            else -> iso.startsWith(target)
        }
    }

    private fun fuzzyTermMatches(entry: IndexedBookmark, term: QueryToken): Boolean {
        val n = term.value
        if (n.length < 3 || term.kind == TokenKind.PHRASE) return false
        if (isSubsequence(n, entry.normTitle) || isSubsequence(n, entry.normUrl)) return true
        if (n.length >= 4) {
            for (w in entry.words) {
                if (damerauLevenshtein1(n, w)) return true
            }
        }
        return false
    }

    private fun tokenMatchesBookmark(
        entry: IndexedBookmark,
        token: QueryToken,
        pinnedSet: Set<String>,
        favoritesSet: Set<String>,
        clicksMap: Map<String, Int>,
        ratingsMap: Map<String, Int>,
        sqliteMatchedIds: Set<String>?
    ): Boolean {
        val rawMatch = when (token.kind) {
            TokenKind.TEXT ->
                entry.searchBlob.contains(token.value) ||
                    (sqliteMatchedIds != null && sqliteMatchedIds.contains(entry.item.id)) ||
                    fuzzyTermMatches(entry, token)
            TokenKind.PHRASE ->
                entry.searchBlob.contains(token.value)
            TokenKind.TAG -> entry.normTagsList.any { it.contains(token.value) }
            TokenKind.FOLDER -> entry.normFolderPath.contains(token.value)
            TokenKind.DOMAIN -> entry.normDomain.contains(token.value)
            TokenKind.TITLE -> entry.normTitle.contains(token.value)
            TokenKind.URL -> entry.normUrl.contains(token.value)
            TokenKind.IS_PINNED -> pinnedSet.contains(entry.item.url)
            TokenKind.IS_FAV -> favoritesSet.contains(entry.item.url)
            TokenKind.IS_UNREAD -> (clicksMap[entry.item.url] ?: 0) == 0
            TokenKind.IS_GROUP -> entry.item.title.contains("::")
            TokenKind.IS_DUPLICATE -> entry.isDuplicate
            TokenKind.HAS_IMAGE -> entry.item.articleImage.isNotBlank() || imageExtRegex.containsMatchIn(entry.item.url)
            TokenKind.ADDED -> matchesAddedExpr(entry.effectiveDate, token.value)
            TokenKind.CLICKS -> compareIntOp(clicksMap[entry.item.url] ?: 0, token.value)
            TokenKind.RATING -> compareIntOp(ratingsMap[entry.item.url] ?: 0, token.value)
        }
        return if (token.negated) !rawMatch else rawMatch
    }

    private fun matchesParsedQueryBookmark(
        entry: IndexedBookmark,
        parsed: ParsedSearchQuery,
        pinnedSet: Set<String>,
        favoritesSet: Set<String>,
        clicksMap: Map<String, Int>,
        ratingsMap: Map<String, Int>,
        sqliteMatchedIds: Set<String>?
    ): Boolean {
        if (parsed.branches.isEmpty()) return true
        return parsed.branches.any { branch ->
            branch.all { tok ->
                tokenMatchesBookmark(entry, tok, pinnedSet, favoritesSet, clicksMap, ratingsMap, sqliteMatchedIds)
            }
        }
    }

    private fun matchesParsedQueryFolder(
        folder: IndexedFolder,
        parsed: ParsedSearchQuery
    ): Boolean {
        if (parsed.branches.isEmpty()) return true
        return parsed.branches.any { branch ->
            branch.all { tok ->
                val raw = when (tok.kind) {
                    TokenKind.TEXT -> folder.normTitle.contains(tok.value) ||
                        folder.searchBlob.contains(tok.value) ||
                        (tok.value.length >= 3 && isSubsequence(tok.value, folder.normTitle))
                    TokenKind.PHRASE, TokenKind.TITLE -> folder.normTitle.contains(tok.value) || folder.searchBlob.contains(tok.value)
                    TokenKind.FOLDER -> folder.normFullPath.contains(tok.value)
                    else -> false
                }
                if (tok.negated) !raw else raw
            }
        }
    }

    private fun termScoreInBookmark(tok: QueryToken, entry: IndexedBookmark): Double {
        val n = tok.value
        val title = entry.normTitle
        if (tok.kind == TokenKind.PHRASE) {
            if (title.contains(n)) return 12.0
            if (entry.searchBlob.contains(n)) return 4.0
            return 0.0
        }
        if (wordPrefixIn(title, n)) return 10.0
        if (title.contains(n)) return 6.0
        if (entry.normTagsList.any { it == n || it.startsWith(n) }) return 5.0
        if (entry.normDomain.contains(n)) return 4.0
        if (entry.normFolderPath.contains(n)) return 3.0
        if (entry.normUrl.contains(n)) return 2.0
        if (entry.normDesc.contains(n)) return 1.0
        if (entry.dateFormatted.lowercase(Locale.ROOT).contains(n)) return 1.0
        if (fuzzyTermMatches(entry, tok)) return 2.0
        return 0.0
    }

    private fun scoreBookmark(
        entry: IndexedBookmark,
        parsed: ParsedSearchQuery,
        pinnedSet: Set<String>,
        clicksMap: Map<String, Int>,
        ratingsMap: Map<String, Int>,
        nowMs: Long = System.currentTimeMillis()
    ): Double {
        var best = 0.0
        for (branch in parsed.branches) {
            var s = 0.0
            for (tok in branch) {
                if (tok.negated) continue
                when (tok.kind) {
                    TokenKind.TEXT, TokenKind.PHRASE -> s += termScoreInBookmark(tok, entry)
                    else -> s += 2.0
                }
            }
            if (s > best) best = s
        }
        if (pinnedSet.contains(entry.item.url)) best += 3.0
        best += minOf(clicksMap[entry.item.url] ?: 0, 50) * 0.05
        best += (ratingsMap[entry.item.url] ?: 0) * 0.5
        val added = entry.effectiveDate
        if (added > 0L) {
            val ms = if (added < 10_000_000_000L) added * 1000L else added
            val ageDays = (nowMs - ms) / 86_400_000.0
            if (ageDays < 30.0) best += 2.0
            else if (ageDays < 180.0) best += 1.0
        }
        return best
    }

    fun extractHighlightTerms(rawQuery: String): List<HighlightTerm> {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return emptyList()
        val parsed = parseSearchQuery(trimmed)
        val out = LinkedHashMap<String, HighlightTerm>()
        for (branch in parsed.branches) {
            for (tok in branch) {
                if (tok.negated) continue
                when (tok.kind) {
                    TokenKind.TEXT, TokenKind.PHRASE, TokenKind.TITLE, TokenKind.URL, TokenKind.DOMAIN, TokenKind.TAG -> {
                        if (tok.value.isNotEmpty()) {
                            out.putIfAbsent(tok.value, HighlightTerm(norm = tok.value, fuzzy = tok.kind == TokenKind.TEXT && tok.value.length >= 3))
                        }
                    }
                    else -> Unit
                }
            }
        }
        return out.values.toList()
    }

    fun buildSearchSuggestions(
        rawQuery: String,
        index: BookmarkTreeIndex,
        recentSearches: List<String>
    ): List<SearchSuggestion> {
        val trimmed = rawQuery
        val lastSpace = trimmed.lastIndexOfAny(charArrayOf(' ', '\t'))
        val prefix = if (lastSpace >= 0) trimmed.substring(0, lastSpace + 1) else ""
        val currentToken = if (lastSpace >= 0) trimmed.substring(lastSpace + 1) else trimmed
        val tokenFold = TextNormalizer.fold(currentToken)
        val out = mutableListOf<SearchSuggestion>()

        if (trimmed.isBlank()) {
            recentSearches.take(8).forEach { r ->
                out.add(SearchSuggestion("RECIENTES", r, "Búsqueda reciente", r, isRecent = true))
            }
            return out
        }

        // Recent matches
        recentSearches.filter { TextNormalizer.fold(it).contains(tokenFold) && !it.equals(trimmed.trim(), ignoreCase = true) }
            .take(4)
            .forEach { r ->
                out.add(SearchSuggestion("RECIENTES", r, "Búsqueda reciente", r, isRecent = true))
            }

        // Matching tags (plain text without tag: operator prefix)
        index.allUniqueTags
            .filter { TextNormalizer.fold(it).contains(tokenFold) }
            .take(4)
            .forEach { t ->
                val clean = t.removePrefix("#")
                out.add(SearchSuggestion("ETIQUETAS", t, "Etiqueta", "$prefix$clean "))
            }

        // Matching folders (plain text without folder: operator prefix)
        index.allFoldersWithPath
            .filter { TextNormalizer.fold(it.fullPath).contains(tokenFold) }
            .take(4)
            .forEach { f ->
                val title = NetscapeBookmarkParser.unescapeHtml(f.folder.title)
                out.add(SearchSuggestion("CARPETAS", title, f.fullPath, "$prefix$title "))
            }

        // Top 6 matching domains (plain text without domain: operator prefix)
        val domainCounts = HashMap<String, Int>()
        index.allBookmarks.forEach { b ->
            val d = b.normDomain
            if (d.isNotEmpty() && d.startsWith(tokenFold)) {
                domainCounts[d] = (domainCounts[d] ?: 0) + 1
            }
        }
        domainCounts.entries.sortedByDescending { it.value }.take(6).forEach { (d, cnt) ->
            out.add(SearchSuggestion("DOMINIOS", d, "$cnt enlace(s)", "$prefix$d "))
        }

        return out.take(16)
    }

    fun buildReviewCollectionData(
        index: BookmarkTreeIndex,
        clicks: ClicksData,
        readLaterItems: List<ReadLaterItem> = emptyList(),
        nowMs: Long = System.currentTimeMillis()
    ): ReviewCollectionData {
        val byKey = LinkedHashMap<String, MutableList<IndexedBookmark>>()
        for (b in index.allBookmarks) {
            val k = b.normUrlCompare
            if (k.isNotEmpty()) {
                byKey.getOrPut(k) { mutableListOf() }.add(b)
            }
        }
        val dupGroups = byKey.values.filter { it.size > 1 }
        val dupTotal = dupGroups.sumOf { it.size }
        val mappedDupGroups = dupGroups.map { group ->
            group.map { entry ->
                val path = entry.folderPath.ifBlank { "Inicio / Raíz" }
                ReviewBookmarkEntry(entry.item, path, "$path · ${entry.item.url}")
            }
        }

        val cutoff180Ms = nowMs - 180L * 24L * 60L * 60L * 1000L
        val cutoff90Ms = nowMs - 90L * 24L * 60L * 60L * 1000L
        fun toMs(ts: Long): Long = if (ts in 1L..9_999_999_999L) ts * 1000L else ts
        val unused = index.allBookmarks.mapNotNull { entry ->
            val log = clicks.clickLog[entry.item.url]
            val lastClickMs = if (!log.isNullOrEmpty()) toMs(log.maxOrNull() ?: 0L) else 0L
            val addedMs = toMs(entry.effectiveDate)
            val isUnused = if (lastClickMs > 0L) lastClickMs < cutoff180Ms else addedMs < cutoff180Ms
            if (!isUnused) null
            else Triple(entry, lastClickMs, addedMs)
        }.sortedBy { (_, lastClickMs, addedMs) -> if (lastClickMs > 0L) lastClickMs else addedMs }
            .map { (entry, lastClickMs, addedMs) ->
                val path = entry.folderPath.ifBlank { "Inicio / Raíz" }
                val detail = if (lastClickMs > 0L) {
                    "$path · último uso: ${SafeDateFormatter.format(lastClickMs)}"
                } else {
                    val addedStr = if (addedMs > 0L) SafeDateFormatter.format(addedMs) else "fecha desconocida"
                    "$path · nunca abierto, añadido: $addedStr"
                }
                ReviewBookmarkEntry(entry.item, path, detail)
            }

        val staleFavorites = index.allBookmarks.mapNotNull { entry ->
            if (!clicks.favorites.contains(entry.item.url)) return@mapNotNull null
            val log = clicks.clickLog[entry.item.url]
            val lastClickMs = if (!log.isNullOrEmpty()) toMs(log.maxOrNull() ?: 0L) else 0L
            val addedMs = toMs(entry.effectiveDate)
            val isStale = if (lastClickMs > 0L) lastClickMs < cutoff180Ms else addedMs < cutoff180Ms
            if (!isStale) null
            else Triple(entry, lastClickMs, addedMs)
        }.sortedBy { (_, lastClickMs, addedMs) -> if (lastClickMs > 0L) lastClickMs else addedMs }
            .map { (entry, lastClickMs, addedMs) ->
                val path = entry.folderPath.ifBlank { "Inicio / Raíz" }
                val detail = if (lastClickMs > 0L) {
                    "$path · último uso: ${SafeDateFormatter.format(lastClickMs)}"
                } else {
                    val addedStr = if (addedMs > 0L) SafeDateFormatter.format(addedMs) else "fecha desconocida"
                    "$path · nunca abierto, añadido: $addedStr"
                }
                ReviewBookmarkEntry(entry.item, path, detail)
            }

        val staleReadLater = readLaterItems
            .filter { it.addedMs in 1L until cutoff90Ms }
            .sortedBy { it.addedMs }

        val emptyFolders = index.allFolders
            .filter { it.linksCount == 0 }
            .map { f -> ReviewEmptyFolderEntry(f.folder, f.fullPath) }

        return ReviewCollectionData(
            duplicateGroups = mappedDupGroups,
            duplicateTotalCount = dupTotal,
            unusedBookmarks = unused,
            emptyFolders = emptyFolders,
            staleFavorites = staleFavorites,
            staleReadLater = staleReadLater
        )
    }

    private fun toIsoDate(timestamp: Long): String {
        if (timestamp <= 0L) return ""
        val ms = if (timestamp < 10000000000L) timestamp * 1000L else timestamp
        return isoDateFormatter.get()?.format(Date(ms)) ?: ""
    }

    private fun getAddedTimestamp(entry: IndexedBookmark): Long {
        return entry.effectiveDate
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
        clickLogMap: Map<String, List<Long>> = emptyMap(),
        sortDirection: Int = 1,
        favoritesSet: Set<String> = emptySet(),
        selectedGroupName: String? = null,
        sqliteMatchedIds: Set<String>? = null
    ): Pair<List<DisplayItem>, Int> {
        val index = BookmarkTreeIndex.build(tree, datesMap)
        return buildDisplayItemsFromIndex(
            index = index,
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
            clickLogMap = clickLogMap,
            sortDirection = sortDirection,
            favoritesSet = favoritesSet,
            selectedGroupName = selectedGroupName,
            sqliteMatchedIds = sqliteMatchedIds
        )
    }

    fun buildDisplayItemsFromIndex(
        index: BookmarkTreeIndex,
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
        clickLogMap: Map<String, List<Long>> = emptyMap(),
        sortDirection: Int = 1,
        favoritesSet: Set<String> = emptySet(),
        selectedGroupName: String? = null,
        sqliteMatchedIds: Set<String>? = null
    ): Pair<List<DisplayItem>, Int> {
        if (viewMode == FilterViewMode.DOMAINS || viewMode == FilterViewMode.SUGGESTIONS) {
            return emptyList<DisplayItem>() to index.allBookmarks.size
        }

        val trimmedQuery = query.trim()
        val parsedQuery = parseSearchQuery(trimmedQuery)
        val isPurePinnedOperator = parsedQuery.branches.size == 1 &&
            parsedQuery.branches[0].size == 1 &&
            parsedQuery.branches[0][0].kind == TokenKind.IS_PINNED &&
            !parsedQuery.branches[0][0].negated
        val isTextSearch = trimmedQuery.isNotEmpty() && !isPurePinnedOperator && calendarIsoDate == null
        val isClicksCalendar = calendarMode == "clicks"
        val dir = if (sortDirection == -1) -1 else 1

        val nowMs = System.currentTimeMillis()
        val hasPositiveTextTerms = parsedQuery.positivePlainTerms.isNotEmpty()
        val useRelevance = sortMode == "relevance" || (hasPositiveTextTerms && (sortMode.isBlank() || sortMode == "file"))

        fun sortBookmarksIfNeeded(list: List<IndexedBookmark>): List<IndexedBookmark> {
            if (list.size <= 1) return list
            if (!useRelevance && (sortMode.isBlank() || sortMode == "file")) {
                return if (dir == -1) list.asReversed() else list
            }
            return list.sortedWith { a, b ->
                val rawCmp = when {
                    useRelevance -> {
                        val sA = scoreBookmark(a, parsedQuery, pinnedSet, clicksMap, ratingsMap, nowMs)
                        val sB = scoreBookmark(b, parsedQuery, pinnedSet, clicksMap, ratingsMap, nowMs)
                        sB.compareTo(sA)
                    }
                    sortMode == "stars" -> {
                        val rA = ratingsMap[a.item.url] ?: 0
                        val rB = ratingsMap[b.item.url] ?: 0
                        if (rA != rB) rB.compareTo(rA)
                        else (clicksMap[b.item.url] ?: 0).compareTo(clicksMap[a.item.url] ?: 0)
                    }
                    sortMode == "clicks" -> (clicksMap[b.item.url] ?: 0).compareTo(clicksMap[a.item.url] ?: 0)
                    sortMode == "pinned_first" -> {
                        val pA = if (pinnedSet.contains(a.item.url)) 1 else 0
                        val pB = if (pinnedSet.contains(b.item.url)) 1 else 0
                        pB.compareTo(pA)
                    }
                    sortMode == "recent" || sortMode == "recent_all" -> b.effectiveDate.compareTo(a.effectiveDate)
                    sortMode == "oldest" || sortMode == "oldest_all" -> a.effectiveDate.compareTo(b.effectiveDate)
                    sortMode == "az" -> TitleCollator.compare(a.decodedTitle, b.decodedTitle)
                    sortMode == "za" -> TitleCollator.compare(b.decodedTitle, a.decodedTitle)
                    else -> 0
                }
                rawCmp * dir
            }
        }

        fun sortFoldersIfNeeded(list: List<IndexedFolder>): List<IndexedFolder> {
            if (list.size <= 1) return list
            return when (sortMode) {
                "az" -> list.sortedWith { a, b -> TitleCollator.compare(a.decodedTitle, b.decodedTitle) * dir }
                "za" -> list.sortedWith { a, b -> TitleCollator.compare(b.decodedTitle, a.decodedTitle) * dir }
                else -> if (dir == -1) list.asReversed() else list
            }
        }

        if (isTextSearch) {
            val isScopedToFavorites = viewMode == FilterViewMode.FAVORITES
            val isScopedToGroup = !selectedGroupName.isNullOrBlank()
            val sourceFolders = if (isScopedToFavorites || isScopedToGroup) emptyList() else index.getSubfoldersInBranch(currentFolderId)
            val sourceBookmarks = when {
                isScopedToFavorites -> index.allBookmarks.filter { favoritesSet.contains(it.item.url) }
                isScopedToGroup -> index.allBookmarks.filter { extractGroupName(it.item.title) == selectedGroupName }
                else -> index.getBookmarksInBranch(currentFolderId)
            }

            val matchedFolders = sortFoldersIfNeeded(
                sourceFolders.filter { matchesParsedQueryFolder(it, parsedQuery) }
            )

            val useSqlBoost = !parsedQuery.hasSpecialOperators && !sqliteMatchedIds.isNullOrEmpty()
            val matchedBookmarks = sortBookmarksIfNeeded(
                sourceBookmarks.filter { entry ->
                    matchesParsedQueryBookmark(
                        entry = entry,
                        parsed = parsedQuery,
                        pinnedSet = pinnedSet,
                        favoritesSet = favoritesSet,
                        clicksMap = clicksMap,
                        ratingsMap = ratingsMap,
                        sqliteMatchedIds = if (useSqlBoost) sqliteMatchedIds else null
                    )
                }
            )

            val result = ArrayList<DisplayItem>(matchedFolders.size + matchedBookmarks.size + 2)
            if (matchedFolders.isNotEmpty()) {
                result.add(DisplayItem.SectionHeader("hdr_folders", "📁 CARPETAS", matchedFolders.size))
                matchedFolders.forEachIndexed { idx, f ->
                    result.add(
                        DisplayItem.Folder(
                            item = f.folder,
                            position = idx + 1,
                            childCount = f.linksCount,
                            parentPath = f.parentPath,
                            decodedTitle = f.decodedTitle
                        )
                    )
                }
            }
            if (matchedBookmarks.isNotEmpty()) {
                if (isScopedToFavorites || isScopedToGroup) {
                    matchedBookmarks.forEach { entry ->
                        result.add(
                            DisplayItem.Bookmark(
                                item = entry.item,
                                position = entry.globalPos,
                                decodedTitle = entry.decodedTitle,
                                dateFormatted = entry.dateFormatted
                            )
                        )
                    }
                } else {
                    result.add(DisplayItem.SectionHeader("hdr_links", "🔗 ENLACES", matchedBookmarks.size))
                    appendGroupedOrFlatIndexedLinks(matchedBookmarks, result)
                }
            }
            return result to matchedBookmarks.size
        }

        if (calendarIsoDate != null) {
            val matchedCal = sortBookmarksIfNeeded(
                index.allBookmarks.filter { entry ->
                    val b = entry.item
                    val matchesDate = if (isClicksCalendar) {
                        getClickTimestamps(b, clicksMap, datesMap, clickLogMap).any { toIsoDate(it) == calendarIsoDate }
                    } else {
                        toIsoDate(getAddedTimestamp(entry)) == calendarIsoDate
                    }
                    matchesDate && matchesParsedQueryBookmark(entry, parsedQuery, pinnedSet, favoritesSet, clicksMap, ratingsMap, null)
                }
            )
            val display = matchedCal.map { entry ->
                val dateOverride = if (isClicksCalendar) {
                    getClickTimestamps(entry.item, clicksMap, datesMap, clickLogMap)
                        .lastOrNull { toIsoDate(it) == calendarIsoDate }
                } else {
                    getAddedTimestamp(entry)
                }
                DisplayItem.Bookmark(
                    item = entry.item,
                    position = entry.globalPos,
                    dateOverride = dateOverride,
                    decodedTitle = entry.decodedTitle,
                    dateFormatted = SafeDateFormatter.format(dateOverride ?: entry.effectiveDate)
                )
            }
            return display to display.size
        }

        if (isPurePinnedOperator) {
            val pinnedInScope = sortBookmarksIfNeeded(
                index.getBookmarksInBranch(currentFolderId).filter { pinnedSet.contains(it.item.url) }
            )
            val result = ArrayList<DisplayItem>(pinnedInScope.size)
            appendGroupedOrFlatIndexedLinks(pinnedInScope, result)
            return result to pinnedInScope.size
        }

        if (!selectedGroupName.isNullOrBlank()) {
            val members = sortBookmarksIfNeeded(
                index.allBookmarks.filter { extractGroupName(it.item.title) == selectedGroupName }
            )
            val display = members.map { entry ->
                DisplayItem.Bookmark(
                    item = entry.item,
                    position = entry.globalPos,
                    decodedTitle = entry.decodedTitle,
                    dateFormatted = entry.dateFormatted
                )
            }
            return display to display.size
        }

        if (viewMode == FilterViewMode.FOLDERS_ONLY) {
            val sortedFolders = sortFoldersIfNeeded(index.allFolders)
            val result = sortedFolders.mapIndexed { idx, f ->
                DisplayItem.Folder(
                    item = f.folder,
                    position = idx + 1,
                    childCount = f.linksCount,
                    parentPath = f.parentPath,
                    decodedTitle = f.decodedTitle
                )
            }
            return result to index.allBookmarks.size
        }

        val rawBookmarks: List<IndexedBookmark> = when {
            viewMode == FilterViewMode.FAVORITES -> {
                index.allBookmarks.filter { favoritesSet.contains(it.item.url) }
            }
            viewMode == FilterViewMode.PINNED_ONLY -> {
                index.allBookmarks.filter { pinnedSet.contains(it.item.url) }
            }
            viewMode == FilterViewMode.GROUPS_ONLY -> {
                index.allBookmarks.filter { it.item.title.contains("::") }
            }
            viewMode == FilterViewMode.ALL_LINKS -> {
                index.allBookmarks
            }
            currentFolderId != null -> {
                index.getBookmarksInBranch(currentFolderId)
            }
            sortMode == "recent_all" || sortMode == "oldest_all" -> {
                index.allBookmarks
            }
            else -> {
                index.rootDirectBookmarks
            }
        }

        val sortedBookmarks = sortBookmarksIfNeeded(rawBookmarks)

        if (viewMode == FilterViewMode.ALL_LINKS || viewMode == FilterViewMode.FAVORITES) {
            val display = sortedBookmarks.map { entry ->
                DisplayItem.Bookmark(
                    item = entry.item,
                    position = entry.globalPos,
                    decodedTitle = entry.decodedTitle,
                    dateFormatted = entry.dateFormatted
                )
            }
            return display to display.size
        }

        val result = ArrayList<DisplayItem>(sortedBookmarks.size)
        appendGroupedOrFlatIndexedLinks(sortedBookmarks, result)
        return result to sortedBookmarks.size
    }

    fun extractGroupName(rawTitle: String): String? {
        val idx = rawTitle.indexOf("::")
        if (idx < 0) return null
        val name = NetscapeBookmarkParser.unescapeHtml(rawTitle.substring(0, idx).trim())
        return name.ifBlank { null }
    }

    fun stripGroupPrefix(rawTitle: String): String {
        val idx = rawTitle.indexOf("::")
        return if (idx >= 0) rawTitle.substring(idx + 2).trim() else rawTitle.trim()
    }

    fun buildFolderTreeNodes(tree: List<BookmarkItem>, index: BookmarkTreeIndex): List<TreeFolderNode> {
        val out = mutableListOf<TreeFolderNode>()
        fun walk(nodes: List<BookmarkItem>, depth: Int) {
            val folders = nodes.filter { it.isFolder }
                .sortedWith { a, b ->
                    TitleCollator.compare(
                        NetscapeBookmarkParser.unescapeHtml(a.title),
                        NetscapeBookmarkParser.unescapeHtml(b.title)
                    )
                }
            for (f in folders) {
                val decoded = NetscapeBookmarkParser.unescapeHtml(f.title).ifBlank { "Sin nombre" }
                val count = index.folderById[f.id]?.linksCount ?: 0
                out.add(TreeFolderNode(f, decoded, count, depth))
                walk(f.children, depth + 1)
            }
        }
        walk(tree, 0)
        return out
    }

    fun getAllGroupSummaries(index: BookmarkTreeIndex): List<GroupSummary> {
        val map = LinkedHashMap<String, MutableList<String>>()
        for (b in index.allBookmarks) {
            val g = extractGroupName(b.item.title) ?: continue
            map.getOrPut(g) { mutableListOf() }.add(b.item.id)
        }
        return map.entries
            .map { GroupSummary(it.key, it.value.size, it.value) }
            .sortedWith { a, b -> TitleCollator.compare(a.name, b.name) }
    }

    fun getGroupLinkCandidates(index: BookmarkTreeIndex, excludeIds: Set<String>): List<GroupLinkCandidate> {
        return index.allBookmarks.mapNotNull { entry ->
            if (excludeIds.contains(entry.item.id)) return@mapNotNull null
            GroupLinkCandidate(
                item = entry.item,
                decodedTitle = entry.decodedTitle,
                folderPath = entry.folderPath.ifBlank { "Inicio / Raíz" },
                groupName = extractGroupName(entry.item.title)
            )
        }
    }

    fun buildGroupSuggestions(
        targetBookmarks: List<BookmarkItem>,
        index: BookmarkTreeIndex,
        currentQuery: String,
        currentFolderId: String?
    ): List<GroupSuggestion> {
        val out = mutableListOf<GroupSuggestion>()
        val seen = HashSet<String>()
        fun push(s: GroupSuggestion) {
            val key = "${s.kind}:${TextNormalizer.fold(s.value)}"
            if (s.value.isNotBlank() && seen.add(key)) out.add(s)
        }

        val qTrim = currentQuery.trim()
        if (qTrim.length >= 2) {
            push(GroupSuggestion("🔎 $qTrim", qTrim, "query"))
        }

        if (currentFolderId != null) {
            val folder = index.folderById[currentFolderId]
            if (folder != null) {
                push(
                    GroupSuggestion(
                        label = "📁 ${folder.decodedTitle}",
                        value = folder.decodedTitle,
                        kind = "folder",
                        folderId = folder.folder.id,
                        folderTitle = folder.decodedTitle
                    )
                )
            }
        }

        // Common keywords across target titles (freq >= 2)
        val kwFreq = LinkedHashMap<String, Pair<String, Int>>()
        for (b in targetBookmarks) {
            val clean = stripGroupPrefix(NetscapeBookmarkParser.unescapeHtml(b.title))
            val kws = BookmarkRepository.KeywordAnalyzer.analyzeTitleKeywords(clean)
            val seenInTitle = HashSet<String>()
            for (kw in kws) {
                if (seenInTitle.add(kw.norm)) {
                    val prev = kwFreq[kw.norm]
                    if (prev == null) kwFreq[kw.norm] = kw.word to 1
                    else kwFreq[kw.norm] = prev.first to (prev.second + 1)
                }
            }
        }
        val queryNorm = TextNormalizer.fold(qTrim)
        val commonKeywords = kwFreq.entries
            .filter { it.value.second >= 2 }
            .sortedByDescending { it.value.second }
            .map { it.key to it.value.first }

        // Matching existing groups
        val matchNorms = buildSet {
            if (queryNorm.length >= 2) add(queryNorm)
            commonKeywords.take(5).forEach { add(it.first) }
        }
        val existingGroups = getAllGroupSummaries(index)
        existingGroups.filter { g ->
            val gn = TextNormalizer.fold(g.name)
            matchNorms.any { m -> gn.contains(m) || m.contains(gn) }
        }.take(4).forEach { g ->
            push(GroupSuggestion("🗂️ ${g.name} (${g.count})", g.name, "group"))
        }

        // Matching folders
        index.allFolders.filter { f ->
            val fn = f.normTitle
            matchNorms.any { m -> fn.contains(m) || m.contains(fn) }
        }.take(4).forEach { f ->
            push(
                GroupSuggestion(
                    label = "📁 ${f.decodedTitle}",
                    value = f.decodedTitle,
                    kind = "folder",
                    folderId = f.folder.id,
                    folderTitle = f.decodedTitle
                )
            )
        }

        // Top common words
        commonKeywords.take(6).forEach { (_, word) ->
            push(GroupSuggestion("💡 $word", word, "word"))
        }

        return out.take(12)
    }

    fun findSuggestCandidates(
        targetKind: String, // "folder" or "group"
        targetIdOrName: String,
        targetDisplayName: String,
        index: BookmarkTreeIndex
    ): List<SuggestCandidate> {
        val targetNormName = BookmarkRepository.KeywordAnalyzer.normalize(targetDisplayName.trim())
        val targetNameKws = BookmarkRepository.KeywordAnalyzer.analyzeTitleKeywords(targetDisplayName)
            .map { it.norm }.toSet()

        val members = if (targetKind == "folder") {
            index.getBookmarksInBranch(targetIdOrName)
        } else {
            index.allBookmarks.filter { extractGroupName(it.item.title) == targetIdOrName }
        }
        val memberIds = members.mapTo(HashSet()) { it.item.id }

        val memberKwFreq = HashMap<String, Int>()
        for (m in members) {
            val clean = stripGroupPrefix(m.decodedTitle)
            BookmarkRepository.KeywordAnalyzer.analyzeTitleKeywords(clean).forEach { kw ->
                memberKwFreq[kw.norm] = (memberKwFreq[kw.norm] ?: 0) + 1
            }
        }

        val scored = mutableListOf<SuggestCandidate>()
        for (b in index.allBookmarks) {
            if (memberIds.contains(b.item.id)) continue
            val cleanTitle = stripGroupPrefix(b.decodedTitle)
            val normTitle = BookmarkRepository.KeywordAnalyzer.normalize(cleanTitle)
            val bKws = BookmarkRepository.KeywordAnalyzer.analyzeTitleKeywords(cleanTitle).map { it.norm }.toSet()
            var score = 0.0
            val reasons = mutableListOf<String>()

            if (targetNormName.length >= 2 && (normTitle.contains(targetNormName) || b.normUrl.contains(targetNormName))) {
                score += 30.0
                reasons.add("coincide con «$targetDisplayName»")
            } else {
                val nameHits = targetNameKws.intersect(bKws)
                if (nameHits.isNotEmpty()) {
                    score += 30.0
                    reasons.add("palabra: ${nameHits.first()}")
                }
            }

            for (kw in bKws) {
                val freq = memberKwFreq[kw] ?: 0
                if (freq > 0) {
                    score += minOf(freq, 5) * 4.0
                    if (reasons.size < 2) reasons.add("similar: $kw")
                }
            }

            if (score > 0.0) {
                scored.add(
                    SuggestCandidate(
                        item = b.item,
                        decodedTitle = b.decodedTitle,
                        folderPath = b.folderPath.ifBlank { "Inicio / Raíz" },
                        groupName = extractGroupName(b.item.title),
                        reason = reasons.joinToString(" · "),
                        score = score,
                        preChecked = false
                    )
                )
            }
        }

        return scored
            .sortedByDescending { it.score }
            .take(100)
            .mapIndexed { idx, c -> c.copy(preChecked = idx < 20) }
    }

    private fun appendGroupedOrFlatIndexedLinks(
        entries: List<IndexedBookmark>,
        result: MutableList<DisplayItem>
    ) {
        val groupsMap = linkedMapOf<String, MutableList<BookmarkItem>>()
        val pendingEntries = ArrayList<Pair<Boolean, Any>>(entries.size)

        for (entry in entries) {
            val item = entry.item
            if (item.title.contains("::")) {
                val parts = item.title.split("::", limit = 2)
                val grpName = NetscapeBookmarkParser.unescapeHtml(parts[0].trim())
                val subTitle = parts[1].trim()
                val subItem = item.copy(title = subTitle)
                var grpList = groupsMap[grpName]
                if (grpList == null) {
                    grpList = mutableListOf()
                    groupsMap[grpName] = grpList
                    pendingEntries.add(true to grpName)
                }
                grpList.add(subItem)
            } else {
                pendingEntries.add(false to entry)
            }
        }

        var groupIdx = 1
        for ((isGrp, payload) in pendingEntries) {
            if (isGrp) {
                val gName = payload as String
                val itemsInGroup = groupsMap[gName] ?: emptyList()
                val gId = "grp_" + gName.hashCode().toString()
                result.add(
                    DisplayItem.Group(
                        group = BookmarkGroup(gId, gName, itemsInGroup),
                        position = groupIdx++,
                        decodedTitle = gName
                    )
                )
            } else {
                val entry = payload as IndexedBookmark
                result.add(
                    DisplayItem.Bookmark(
                        item = entry.item,
                        position = entry.globalPos,
                        decodedTitle = entry.decodedTitle,
                        dateFormatted = entry.dateFormatted
                    )
                )
            }
        }
    }
}
