package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items as staggeredItems
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import com.example.diagnostics.AppDiagnostics
import com.example.model.BookmarkItem
import com.example.model.ClicksData
import com.example.model.SyncStateStatus
import com.example.ui.components.BookmarkCard
import com.example.ui.components.DomainsMainView
import com.example.ui.components.FolderCard
import com.example.ui.components.GroupCard
import com.example.ui.components.SectionHeaderCard
import com.example.ui.components.ScrollJumpButton
import com.example.ui.components.SuggestionsMainView
import com.example.ui.components.WdLinksBreadcrumbsBar
import com.example.ui.components.WdLinksBulkBar
import com.example.ui.components.WdLinksFloatingBottomBar
import com.example.ui.components.WdLinksSearchBar
import com.example.ui.components.WdLinksTopBar
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.ui.dialogs.AddBookmarkDialog
import com.example.ui.dialogs.AppearanceDialog
import com.example.ui.dialogs.BrokenLinksDialog
import com.example.ui.dialogs.CalendarDialog
import com.example.ui.dialogs.DeleteConfirmDialog
import com.example.ui.dialogs.DuplicateConfirmDialog
import com.example.ui.dialogs.EditItemDialog
import com.example.ui.dialogs.EncryptionManagerDialog
import com.example.ui.dialogs.ExtensionsDialog
import com.example.ui.dialogs.FilesSelectorDialog
import com.example.ui.dialogs.GroupBookmarksDialog
import com.example.ui.dialogs.GroupManageDialog
import com.example.ui.dialogs.GroupSelectedDialog
import com.example.ui.dialogs.ImportLinksDialog
import com.example.ui.dialogs.MoveSelectedDialog
import com.example.ui.dialogs.NewFolderDialog
import com.example.ui.dialogs.PasswordAuthDialog
import com.example.ui.dialogs.QuickMoveDialog
import com.example.ui.dialogs.ReadLaterDialog
import com.example.ui.dialogs.ReaderOverlay
import com.example.ui.dialogs.ReviewCollectionDialog
import com.example.ui.dialogs.SettingsDialog
import com.example.ui.dialogs.ShortcutsDialog
import com.example.ui.dialogs.SuggestLinksDialog
import com.example.ui.dialogs.TreeDialog
import com.example.ui.dialogs.TreeFolderExplorerDialog
import com.example.ui.theme.GreenAccent
import com.example.ui.theme.RedAccent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private data class OverflowMenuAction(
    val id: String,
    val label: String,
    val keywords: String,
    val isChecked: Boolean? = null,
    val badgeText: String? = null,
    val badgeActive: Boolean = false,
    val onClick: () -> Unit
)

@Composable
fun WdLinksScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val tree by viewModel.tree.collectAsState()
    val treeIndex by viewModel.treeIndex.collectAsState()
    val displayItems by viewModel.displayItems.collectAsState()
    val viewLinksCount by viewModel.viewLinksCount.collectAsState()
    val domainGroups by viewModel.domainGroups.collectAsState()
    val folderSuggestions by viewModel.folderSuggestions.collectAsState()
    val clicksData by viewModel.clicksData.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val config by viewModel.config.collectAsState()
    val isSystemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val isEffectiveDark = config.isDarkMode ?: isSystemDark
    val currentFolderId by viewModel.currentFolderId.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val activeHighlightTerms by viewModel.activeHighlightTerms.collectAsState()
    val recentSearches by viewModel.recentSearches.collectAsState()
    val undoBarState by viewModel.undoBarState.collectAsState()
    val filterViewMode by viewModel.filterViewMode.collectAsState()
    val selectedGroupName by viewModel.selectedGroupName.collectAsState()
    val selectedCalendarDate by viewModel.selectedCalendarDate.collectAsState()
    val isSelectionMode by viewModel.isSelectionMode.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val isPasswordRequired by viewModel.isPasswordRequired.collectAsState()
    val toastMsg by viewModel.toastMessage.collectAsState()
    val sharedUrlToPrompt by viewModel.sharedUrlToPrompt.collectAsState()
    val importProgress by viewModel.importProgress.collectAsState()
    val readerState by viewModel.readerState.collectAsState()
    val readLaterItems by viewModel.readLaterItems.collectAsState()
    val readLaterUrls by viewModel.readLaterUrls.collectAsState()
    val favoriteUrls by viewModel.favoriteUrls.collectAsState()
    val brokenLinksState by viewModel.brokenLinksState.collectAsState()
    val isDiagnosticsEnabled by AppDiagnostics.isLoggingEnabled.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(toastMsg) {
        toastMsg?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    // Search row visibility (SPA header search icon toggles this)
    var isSearchRowVisible by remember { mutableStateOf(false) }
    var searchFocusTrigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotBlank()) isSearchRowVisible = true
    }

    // Modal / Dialog states
    var showAddDialog by remember { mutableStateOf(false) }
    var addInitialUrl by remember { mutableStateOf("") }
    var addInitialTitle by remember { mutableStateOf("") }

    LaunchedEffect(sharedUrlToPrompt) {
        sharedUrlToPrompt?.let { sharedUrl ->
            addInitialUrl = sharedUrl
            addInitialTitle = ""
            showAddDialog = true
            viewModel.clearSharedUrlToPrompt()
        }
    }

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showFolderExplorerDialog by remember { mutableStateOf(false) }
    var showMoveSelectedDialog by remember { mutableStateOf(false) }
    var showGroupSelectedDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showAppearanceDialog by remember { mutableStateOf(false) }
    var showReadLaterDialog by remember { mutableStateOf(false) }
    var showBrokenLinksDialog by remember { mutableStateOf(false) }
    var showCalendarDialog by remember { mutableStateOf(false) }
    var showEncryptionDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExtensionsDialog by remember { mutableStateOf(false) }
    var extensionsList by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var extensionsLoading by remember { mutableStateOf(false) }
    var showFilesDialog by remember { mutableStateOf(false) }
    var serverFilesList by remember { mutableStateOf(listOf(config.activeFile, "bookmarks.html")) }
    var showReviewDialog by remember { mutableStateOf(false) }
    var showShortcutsDialog by remember { mutableStateOf(false) }
    var showTreeDialog by remember { mutableStateOf(false) }
    var managingGroupName by remember { mutableStateOf<String?>(null) }
    var groupDialogTargets by remember { mutableStateOf<List<BookmarkItem>?>(null) }
    var suggestDialogTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) } // kind, idOrName, displayName
    var isFullscreen by remember { mutableStateOf(false) }
    var pendingDuplicateAction by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }

    val toggleFullscreen: () -> Unit = {
        val next = !isFullscreen
        isFullscreen = next
        val window = (context as? android.app.Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (next) controller.hide(WindowInsetsCompat.Type.systemBars())
            else controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    var editingItem by remember { mutableStateOf<BookmarkItem?>(null) }
    var quickMoveItem by remember { mutableStateOf<BookmarkItem?>(null) }
    var deletingFolderCandidate by remember { mutableStateOf<BookmarkItem?>(null) }
    var movingPositionItemId by remember { mutableStateOf<String?>(null) }

    var showTopMenuDropdown by remember { mutableStateOf(false) }
    var menuFilterQuery by remember { mutableStateOf("") }
    LaunchedEffect(showTopMenuDropdown) {
        if (!showTopMenuDropdown) menuFilterQuery = ""
    }

    val allFoldersFlat = treeIndex.allFoldersFlat
    val allFoldersWithPath = treeIndex.allFoldersWithPath
    val allBookmarksFlat = remember(treeIndex) { treeIndex.allBookmarks.map { it.item } }
    val allTagsList = treeIndex.allUniqueTags
    val pinnedCount = remember(treeIndex, clicksData) { treeIndex.countPinned(clicksData.pinned) }
    val favoritesCount = remember(treeIndex, favoriteUrls) {
        treeIndex.allBookmarks.count { favoriteUrls.contains(it.item.url) }
    }
    val groupsCount = treeIndex.groupsCount

    val canGoBack = currentFolderId != null ||
        selectedGroupName != null ||
        searchQuery.isNotBlank() ||
        filterViewMode != FilterViewMode.NORMAL ||
        selectedCalendarDate != null

    BackHandler(enabled = canGoBack || isSelectionMode) {
        if (isSelectionMode) {
            viewModel.clearSelection()
        } else {
            viewModel.navigateUp()
        }
    }

    val activeFolderName = remember(currentFolderId, treeIndex) {
        if (currentFolderId == null) null
        else treeIndex.folderById[currentFolderId]?.decodedTitle ?: "Carpeta"
    }

    val brandTitle = remember(activeFolderName, selectedGroupName, filterViewMode, searchQuery, selectedCalendarDate) {
        when {
            !selectedGroupName.isNullOrBlank() && searchQuery.isBlank() && selectedCalendarDate == null -> selectedGroupName!!
            activeFolderName != null &&
                filterViewMode == FilterViewMode.NORMAL &&
                searchQuery.isBlank() &&
                selectedCalendarDate == null -> activeFolderName
            else -> "Links"
        }
    }

    val viewTitle = remember(currentFolderId, activeFolderName, selectedGroupName, filterViewMode, searchQuery, selectedCalendarDate, config.calendarMode) {
        when {
            selectedCalendarDate != null -> {
                val modeLabel = if (config.calendarMode == "clicks") "Clics" else "Agregados"
                "📅 ${selectedCalendarDate!!.second} · $modeLabel"
            }
            searchQuery.isNotBlank() -> when {
                filterViewMode == FilterViewMode.FAVORITES -> "❤️ Favoritos · \"$searchQuery\""
                !selectedGroupName.isNullOrBlank() -> "🗂️ $selectedGroupName · \"$searchQuery\""
                else -> "Búsqueda: \"$searchQuery\""
            }
            !selectedGroupName.isNullOrBlank() -> "🗂️ $selectedGroupName"
            filterViewMode == FilterViewMode.FAVORITES -> "❤️ Favoritos"
            filterViewMode == FilterViewMode.PINNED_ONLY -> "📌 Fijados"
            filterViewMode == FilterViewMode.FOLDERS_ONLY -> "📁 Carpetas"
            filterViewMode == FilterViewMode.GROUPS_ONLY -> "🗂️ Grupos de Enlaces"
            filterViewMode == FilterViewMode.ALL_LINKS -> "🔗 Total Links"
            filterViewMode == FilterViewMode.DOMAINS -> "🌐 Dominios"
            filterViewMode == FilterViewMode.SUGGESTIONS -> "💡 Sugerencia Carpetas"
            activeFolderName != null -> "📁 $activeFolderName"
            else -> "📁 Inicio"
        }
    }

    LaunchedEffect(viewTitle) {
        AppDiagnostics.setActiveScreen(viewTitle)
    }

    val currentSubfolders = remember(currentFolderId, treeIndex, filterViewMode, searchQuery, selectedCalendarDate) {
        if (filterViewMode != FilterViewMode.NORMAL || searchQuery.isNotBlank() || selectedCalendarDate != null) {
            emptyList()
        } else {
            treeIndex.getDirectSubfolders(currentFolderId)
        }
    }

    val placeholderModeText = remember(filterViewMode, selectedCalendarDate, config.sortMode) {
        when {
            selectedCalendarDate != null -> "'${selectedCalendarDate!!.second}'"
            filterViewMode == FilterViewMode.DOMAINS -> "'Dominios'"
            filterViewMode == FilterViewMode.FOLDERS_ONLY -> "'Carpetas'"
            filterViewMode == FilterViewMode.GROUPS_ONLY -> "'Grupos'"
            filterViewMode == FilterViewMode.ALL_LINKS -> "'Todos'"
            else -> when (config.sortMode) {
                "relevance" -> "'Relevancia'"
                "stars" -> "'Estrellas'"
                "clicks" -> "'Más usados'"
                "pinned_first" -> "'Fijados primero'"
                "recent_all" -> "'Más recientes'"
                "oldest_all" -> "'Más antiguos'"
                "recent" -> "'Recientes'"
                "oldest" -> "'Antiguos'"
                "az" -> "'A-Z'"
                "za" -> "'Z-A'"
                else -> "'Archivo'"
            }
        }
    }

    val openAddFromCurrentQuery: () -> Unit = {
        val queryTrim = searchQuery.trim()
        val urlPattern = "(?i)https?://[\\w\\d:#@%/;\$()~_?\\+-=\\\\\\.&]+".toRegex()
        val match = urlPattern.find(queryTrim)
        var detectedUrl = match?.value?.trim()
        while (detectedUrl != null && (detectedUrl.endsWith(".") || detectedUrl.endsWith(",") || detectedUrl.endsWith(")"))) {
            detectedUrl = detectedUrl.substring(0, detectedUrl.length - 1)
        }
        if (detectedUrl == null && (queryTrim.startsWith("www.", ignoreCase = true) ||
                (!queryTrim.contains(" ") && queryTrim.contains(".") && queryTrim.length > 3))
        ) {
            detectedUrl = "https://$queryTrim"
        }

        if (detectedUrl != null) {
            addInitialUrl = detectedUrl
            addInitialTitle = ""
        } else {
            addInitialUrl = ""
            addInitialTitle = queryTrim
        }
        showAddDialog = true
    }

    val overflowActions = remember(
        config,
        isEffectiveDark,
        isSelectionMode,
        isFullscreen,
        readLaterItems.size,
        favoritesCount
    ) {
        listOf(
            OverflowMenuAction("tree", "🌳 Árbol de carpetas y grupos", "arbol carpetas grupos explorar organizar") {
                showTreeDialog = true
            },
            OverflowMenuAction(
                id = "favorites",
                label = "❤️ Favoritos",
                keywords = "favoritos corazon destacados",
                badgeText = if (favoritesCount > 0) favoritesCount.toString() else null,
                badgeActive = favoritesCount > 0
            ) {
                viewModel.showFavoritesView()
            },
            OverflowMenuAction("calendar", "📅 Calendario", "calendario fecha dia agregados clics") {
                showCalendarDialog = true
            },
            OverflowMenuAction("group_visible", "🗂️ Agrupar visibles", "agrupar visibles enlaces grupo") {
                val visible = viewModel.getVisibleBookmarkItems()
                if (visible.isEmpty()) {
                    viewModel.showToast("No hay enlaces visibles para agrupar")
                } else {
                    groupDialogTargets = visible
                }
            },
            OverflowMenuAction("explorer", "📁 Explorador Carpetas", "explorador carpetas arbol") {
                showFolderExplorerDialog = true
            },
            OverflowMenuAction("files", "📄 Seleccionar Archivo Bookmarks", "archivo bookmarks html webdav") {
                scope.launch {
                    serverFilesList = viewModel.discoverServerFiles()
                    showFilesDialog = true
                }
            },
            OverflowMenuAction("new_folder", "📁+ Nueva Carpeta", "nueva carpeta crear directorio") {
                showNewFolderDialog = true
            },
            OverflowMenuAction("select", "☑️ Selección múltiple", "seleccion multiple lote", isChecked = isSelectionMode) {
                viewModel.toggleSelectionMode()
            },
            OverflowMenuAction("articles", "🖼️ Imagen Artículos", "imagen articulos vista", isChecked = config.viewMode == "articles") {
                val newMode = if (config.viewMode == "articles") "list" else "articles"
                viewModel.updateConfig(config.copy(viewMode = newMode))
            },
            OverflowMenuAction("moodboard", "📋 Moodboard", "moodboard pinterest rejilla", isChecked = config.viewMode == "moodboard") {
                val newMode = if (config.viewMode == "moodboard") "list" else "moodboard"
                viewModel.updateConfig(config.copy(viewMode = newMode))
            },
            OverflowMenuAction("encryption", "🔐 Cifrar archivo Floccus", "cifrar floccus aes contraseña") {
                showEncryptionDialog = true
            },
            OverflowMenuAction("upload", "💾 Guardar en Servidor", "guardar subir servidor webdav") {
                viewModel.uploadNow()
            },
            OverflowMenuAction("force_reload", "⟳ Recargar desde servidor", "recargar forzar descargar servidor 304") {
                viewModel.forceReloadFromServer()
            },
            OverflowMenuAction("darkmode", if (isEffectiveDark) "☀️ Modo Claro" else "🌙 Modo Oscuro", "modo claro oscuro tema") {
                viewModel.updateConfig(config.copy(isDarkMode = !isEffectiveDark))
            },
            OverflowMenuAction("fullscreen", "🖥️ Pantalla Completa", "pantalla completa inmersivo", isChecked = isFullscreen) {
                toggleFullscreen()
            },
            OverflowMenuAction("domains", "🌐 Todos los Dominios", "dominios sitios web") {
                viewModel.openDomainsView()
            },
            OverflowMenuAction("suggestions", "💡 Sugerencia Carpetas", "sugerencia carpetas organizar") {
                viewModel.openSuggestionsView()
            },
            OverflowMenuAction("review", "🧹 Revisar colección", "revisar coleccion duplicados sin uso vacias limpiar") {
                showReviewDialog = true
            },
            OverflowMenuAction("newpipe", "📺 Reproducir con NewPipe", "newpipe youtube video", isChecked = config.openWithNewPipe) {
                viewModel.updateConfig(config.copy(openWithNewPipe = !config.openWithNewPipe))
            },
            OverflowMenuAction("private", "🕵️ Navegación Privada", "privado incognito", isChecked = config.openInPrivateMode) {
                viewModel.updateConfig(config.copy(openInPrivateMode = !config.openInPrivateMode))
            },
            OverflowMenuAction(
                id = "read_later",
                label = "🕐 Leer después",
                keywords = "leer despues tarde read later pendiente",
                badgeText = if (readLaterItems.isNotEmpty()) readLaterItems.size.toString() else null,
                badgeActive = readLaterItems.isNotEmpty()
            ) {
                showReadLaterDialog = true
            },
            OverflowMenuAction("broken_links", "🔗 Comprobar enlaces rotos", "enlaces rotos links caidos 404 verificar") {
                viewModel.startBrokenLinksCheck()
                showBrokenLinksDialog = true
            },
            OverflowMenuAction("yt_group", "🎬 Agrupar Vídeos YouTube", "agrupar youtube videos") {
                viewModel.groupYouTubeVideos()
            },
            OverflowMenuAction("import", "📥 Importar Links", "importar lote urls") {
                showImportDialog = true
            },
            OverflowMenuAction("export", "📤 Exportar Links HTML", "exportar netscape html compartir") {
                exportHtmlBookmarks(context, viewModel.buildExportHtmlContent(false), config.activeFile)
            },
            OverflowMenuAction("export_sqlite", "🗄️ Exportar .sqlite", "exportar sqlite base de datos db backup") {
                scope.launch {
                    val res = viewModel.exportSqliteDatabaseFile()
                    if (res.isSuccess) {
                        shareSqliteFile(context, res.getOrThrow())
                    } else {
                        viewModel.showToast("Error exportando SQLite: ${res.exceptionOrNull()?.message}")
                    }
                }
            },
            OverflowMenuAction("extensions", "🧩 Extensiones (*_EXT.html)", "extensiones ext html") {
                showExtensionsDialog = true
                extensionsLoading = true
                scope.launch {
                    extensionsList = viewModel.discoverExtensionFiles()
                    extensionsLoading = false
                }
            },
            OverflowMenuAction(
                id = "clipboard",
                label = "📋 Copiar Portapapeles",
                keywords = "portapapeles copiar notificacion servicio",
                badgeText = if (config.clipboardMonitorEnabled) "ON" else "OFF",
                badgeActive = config.clipboardMonitorEnabled
            ) {
                viewModel.updateConfig(config.copy(clipboardMonitorEnabled = !config.clipboardMonitorEnabled))
            },
            OverflowMenuAction("shortcuts", "⌨️ Atajos de Teclado", "atajos teclado shortcuts ayuda") {
                showShortcutsDialog = true
            },
            OverflowMenuAction("appearance", "🎨 Apariencia (Texto, Iconos, Colores)", "apariencia fuente texto iconos colores amoled") {
                showAppearanceDialog = true
            },
            OverflowMenuAction("settings", "⚙️ Configuración WebDAV & Proxy", "configuracion webdav proxy logs diagnostico") {
                showSettingsDialog = true
            }
        )
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(modifier = Modifier.statusBarsPadding()) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    WdLinksTopBar(
                        brandTitle = brandTitle,
                        viewLinksCount = viewLinksCount,
                        favoriteCount = favoritesCount,
                        isFavoritesActive = filterViewMode == FilterViewMode.FAVORITES,
                        readLaterCount = readLaterItems.size,
                        isSearchRowVisible = isSearchRowVisible,
                        onTitleClick = { viewModel.clearFiltersAndShowAll() },
                        onTotalLinksClick = { viewModel.showAllTotalLinks() },
                        onToggleSearchClick = {
                            val next = !isSearchRowVisible
                            isSearchRowVisible = next
                            if (next) searchFocusTrigger++
                        },
                        onFavoritesClick = { viewModel.showFavoritesView() },
                        onReadLaterClick = { showReadLaterDialog = true },
                        onMenuClick = { showTopMenuDropdown = true },
                        allFoldersWithPath = allFoldersWithPath,
                        onFolderSelect = { viewModel.enterFolder(it) }
                    )

                    // Anchor overflow DropdownMenu at top-right under menu button
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 50.dp, end = 12.dp)
                    ) {
                        DropdownMenu(
                            expanded = showTopMenuDropdown,
                            onDismissRequest = { showTopMenuDropdown = false },
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .widthIn(min = 270.dp, max = 330.dp)
                                .heightIn(max = 520.dp)
                        ) {
                            // First option in settings menu: Sincronizar (with live status indicator)
                            val syncDotColor = when (syncStatus.status) {
                                SyncStateStatus.SUCCESS -> GreenAccent
                                SyncStateStatus.SYNCING -> Color(0xFFFF9500)
                                SyncStateStatus.ERROR -> MaterialTheme.colorScheme.error
                                SyncStateStatus.OFFLINE -> Color.Gray
                                SyncStateStatus.IDLE -> GreenAccent
                            }
                            DropdownMenuItem(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("menu_sync_btn"),
                                leadingIcon = {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        if (syncStatus.status == SyncStateStatus.SYNCING) {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.Sync,
                                                contentDescription = "Sincronizar",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(8.dp)
                                                .background(syncDotColor, CircleShape)
                                                .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                        )
                                    }
                                },
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (syncStatus.status == SyncStateStatus.SYNCING) {
                                                "Sincronizando..."
                                            } else {
                                                "Sincronizar ahora"
                                            },
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        val statusLabel = when (syncStatus.status) {
                                            SyncStateStatus.ERROR -> "Error"
                                            SyncStateStatus.OFFLINE -> "Sin red"
                                            else -> null
                                        }
                                        if (statusLabel != null) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = syncDotColor.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = statusLabel,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = syncDotColor,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                },
                                onClick = {
                                    showTopMenuDropdown = false
                                    viewModel.syncNow()
                                }
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            // Menu Search Box matching SPA #menuSearchInput
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "Filtrar menú",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (menuFilterQuery.isEmpty()) {
                                            Text(
                                                text = "Filtrar opciones...",
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                            )
                                        }
                                        BasicTextField(
                                            value = menuFilterQuery,
                                            onValueChange = { menuFilterQuery = it },
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (menuFilterQuery.isNotEmpty()) {
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = "Limpiar",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { menuFilterQuery = "" }
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            if (config.pinnedFiles.isNotEmpty() && menuFilterQuery.isBlank()) {
                                Text(
                                    text = "ARCHIVOS CON LINKS",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                                config.pinnedFiles.forEach { pFile ->
                                    val isActive = pFile.equals(config.activeFile, ignoreCase = true)
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(if (isActive) "✓" else "📄", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                                Text(
                                                    text = pFile,
                                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (isActive) {
                                                    Surface(
                                                        shape = RoundedCornerShape(4.dp),
                                                        color = MaterialTheme.colorScheme.primaryContainer
                                                    ) {
                                                        Text(
                                                            text = "Activo",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        onClick = {
                                            showTopMenuDropdown = false
                                            viewModel.switchActiveFile(pFile)
                                        }
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 4.dp))
                            }

                            val mq = menuFilterQuery.trim().lowercase()
                            val visibleMenuActions = overflowActions.filter { act ->
                                mq.isBlank() ||
                                    act.label.lowercase().contains(mq) ||
                                    act.keywords.contains(mq)
                            }

                            visibleMenuActions.forEach { act ->
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = act.label,
                                                fontSize = 13.5.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (act.isChecked != null) {
                                                Checkbox(
                                                    checked = act.isChecked,
                                                    onCheckedChange = null
                                                )
                                            } else if (act.badgeText != null) {
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = if (act.badgeActive) {
                                                        GreenAccent.copy(alpha = 0.2f)
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceVariant
                                                    }
                                                ) {
                                                    Text(
                                                        text = act.badgeText,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (act.badgeActive) GreenAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    onClick = {
                                        showTopMenuDropdown = false
                                        act.onClick()
                                    }
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(top = 4.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "wdLinks",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = com.example.BuildConfig.VERSION_NAME,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // Non-blocking incremental sync progress bar
                if (syncStatus.status == SyncStateStatus.SYNCING) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = syncStatus.phase.ifBlank { syncStatus.message.ifBlank { "Sincronizando..." } },
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                if (syncStatus.totalItems > 0) {
                                    Text(
                                        text = "${syncStatus.processedItems}/${syncStatus.totalItems}",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            if (syncStatus.totalItems > 0) {
                                val pct = (syncStatus.processedItems.toFloat() / syncStatus.totalItems.toFloat()).coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { pct },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                )
                            }
                        }
                    }
                }

                // Status banner when sync error or offline
                if (syncStatus.status == SyncStateStatus.OFFLINE || syncStatus.status == SyncStateStatus.ERROR) {
                    Surface(
                        color = if (syncStatus.status == SyncStateStatus.OFFLINE) Color(0xFF64748B) else RedAccent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (syncStatus.status == SyncStateStatus.OFFLINE) Icons.Default.CloudOff else Icons.Default.Warning,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = syncStatus.message,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(
                    visible = undoBarState != null,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                ) {
                    undoBarState?.let { uState ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.inverseSurface,
                            shadowElevation = 8.dp,
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .fillMaxWidth()
                                .widthIn(max = 520.dp)
                                .testTag("undo_delete_bar")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val textLabel = if (uState.pendingCount > 1) {
                                    "${uState.label} (${uState.pendingCount} por deshacer)"
                                } else {
                                    uState.label
                                }
                                Text(
                                    text = textLabel,
                                    color = MaterialTheme.colorScheme.inverseOnSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp)
                                )
                                Button(
                                    onClick = { viewModel.undoLastDelete() },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("undo_delete_btn")
                                ) {
                                    Text("Deshacer", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                if (isSelectionMode) {
                    AnimatedVisibility(
                        visible = true,
                        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                    ) {
                        WdLinksBulkBar(
                            selectedCount = selectedIds.size,
                            onSelectVisibleClick = { viewModel.selectVisibleBookmarks() },
                            onPositionClick = {
                                val firstId = selectedIds.firstOrNull()
                                movingPositionItemId = firstId ?: "bulk"
                            },
                            onGroupClick = {
                                val selectedItems = allBookmarksFlat.filter { selectedIds.contains(it.id) }
                                if (selectedItems.isNotEmpty()) {
                                    groupDialogTargets = selectedItems
                                } else {
                                    showGroupSelectedDialog = true
                                }
                            },
                            onMoveClick = { showMoveSelectedDialog = true },
                            onPinClick = { viewModel.bulkPinSelected() },
                            onExportClick = {
                                exportHtmlBookmarks(context, viewModel.buildExportHtmlContent(true), config.activeFile)
                            },
                            onDeleteClick = { showDeleteConfirmDialog = true },
                            onCancelClick = { viewModel.clearSelection() }
                        )
                    }
                }

                WdLinksFloatingBottomBar(
                    currentFilterMode = filterViewMode,
                    foldersCount = allFoldersFlat.size,
                    pinnedCount = pinnedCount,
                    groupsCount = groupsCount,
                    onAllClick = { viewModel.showAllTotalLinks() },
                    onFoldersClick = { viewModel.openFoldersOnlyView() },
                    onAddClick = openAddFromCurrentQuery,
                    onPinnedClick = { viewModel.setFilterViewMode(FilterViewMode.PINNED_ONLY) },
                    onGroupsClick = { viewModel.openGroupsOnlyView() }
                )
            }
        }
    ) { innerPadding ->
        val listState = rememberLazyListState()
        val gridState = rememberLazyGridState()
        val staggeredState = rememberLazyStaggeredGridState()
        var kbFocusedKey by remember { mutableStateOf<String?>(null) }
        var pendingFilterScrollReset by remember { mutableStateOf(false) }

        LaunchedEffect(searchQuery, currentFolderId, filterViewMode, selectedCalendarDate, config.sortMode, config.sortDirection) {
            pendingFilterScrollReset = true
            try { listState.scrollToItem(0) } catch (_: Throwable) {}
            try { gridState.scrollToItem(0) } catch (_: Throwable) {}
            try { staggeredState.scrollToItem(0) } catch (_: Throwable) {}
            delay(220)
            pendingFilterScrollReset = false
        }

        LaunchedEffect(displayItems) {
            if (pendingFilterScrollReset) {
                try { listState.scrollToItem(0) } catch (_: Throwable) {}
                try { gridState.scrollToItem(0) } catch (_: Throwable) {}
                try { staggeredState.scrollToItem(0) } catch (_: Throwable) {}
                kbFocusedKey = if (searchQuery.isNotBlank()) {
                    displayItems.firstOrNull { it !is DisplayItem.SectionHeader }?.let { displayItemKey(it) }
                } else {
                    null
                }
            } else if (kbFocusedKey != null && displayItems.none { displayItemKey(it) == kbFocusedKey }) {
                kbFocusedKey = if (searchQuery.isNotBlank()) {
                    displayItems.firstOrNull { it !is DisplayItem.SectionHeader }?.let { displayItemKey(it) }
                } else {
                    null
                }
            }
        }

        val activateDisplayItem: (DisplayItem) -> Unit = { item ->
            when (item) {
                is DisplayItem.Bookmark -> {
                    viewModel.recordClick(item.item.url)
                    openUrlSafely(context, item.item.url, config.openWithNewPipe, config.openInPrivateMode)
                }
                is DisplayItem.Folder -> viewModel.enterFolder(item.item.id)
                is DisplayItem.Group -> viewModel.enterGroup(item.group.title)
                is DisplayItem.SectionHeader -> Unit
            }
        }

        val jumpToEdge: (Boolean) -> Unit = { toFirst ->
            val targetIdx = if (toFirst) {
                displayItems.indexOfFirst { it !is DisplayItem.SectionHeader }
            } else {
                displayItems.indexOfLast { it !is DisplayItem.SectionHeader }
            }
            if (targetIdx >= 0) {
                kbFocusedKey = displayItemKey(displayItems[targetIdx])
                scope.launch {
                    val scrollTarget = if (toFirst) 0 else (displayItems.size - 1).coerceAtLeast(0)
                    when {
                        config.viewMode == "moodboard" -> staggeredState.animateScrollToItem(scrollTarget)
                        config.viewMode == "articles" -> {
                            // Tablet uses gridState, handheld uses listState
                            try {
                                gridState.animateScrollToItem(scrollTarget)
                            } catch (_: Throwable) {}
                            try {
                                listState.animateScrollToItem(scrollTarget)
                            } catch (_: Throwable) {}
                        }
                        else -> listState.animateScrollToItem(scrollTarget)
                    }
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (keyEvent.isCtrlPressed && keyEvent.key == Key.F) {
                        isSearchRowVisible = true
                        searchFocusTrigger++
                        return@onPreviewKeyEvent true
                    }
                    if (keyEvent.isCtrlPressed && keyEvent.key == Key.S) {
                        viewModel.uploadNow()
                        return@onPreviewKeyEvent true
                    }
                    if (keyEvent.isCtrlPressed && keyEvent.key == Key.N) {
                        showNewFolderDialog = true
                        return@onPreviewKeyEvent true
                    }
                    if (keyEvent.isAltPressed && keyEvent.key == Key.H) {
                        showShortcutsDialog = true
                        return@onPreviewKeyEvent true
                    }
                    if (keyEvent.isCtrlPressed && keyEvent.key == Key.E) {
                        val focused = kbFocusedKey?.let { key ->
                            displayItems.firstOrNull { displayItemKey(it) == key }
                        }
                        when (focused) {
                            is DisplayItem.Bookmark -> { editingItem = focused.item; return@onPreviewKeyEvent true }
                            is DisplayItem.Folder -> { editingItem = focused.item; return@onPreviewKeyEvent true }
                            else -> Unit
                        }
                    }
                    if (keyEvent.key == Key.Plus || (keyEvent.key == Key.Equals && !isSearchRowVisible)) {
                        openAddFromCurrentQuery()
                        return@onPreviewKeyEvent true
                    }
                    val navigableIndices = displayItems.mapIndexedNotNull { i, item ->
                        if (item !is DisplayItem.SectionHeader) i else null
                    }
                    if (keyEvent.key == Key.Escape) {
                        return@onPreviewKeyEvent when {
                            searchQuery.isNotBlank() -> { viewModel.setSearchQuery(""); true }
                            kbFocusedKey != null -> { kbFocusedKey = null; true }
                            canGoBack -> { viewModel.navigateUp(); true }
                            else -> false
                        }
                    }
                    if (navigableIndices.isEmpty()) return@onPreviewKeyEvent false

                    when (keyEvent.key) {
                        Key.DirectionDown -> {
                            val currentNavPos = navigableIndices.indexOfFirst { displayItemKey(displayItems[it]) == kbFocusedKey }
                            val nextNavPos = if (currentNavPos < 0) 0 else (currentNavPos + 1).coerceAtMost(navigableIndices.lastIndex)
                            val targetIdx = navigableIndices[nextNavPos]
                            kbFocusedKey = displayItemKey(displayItems[targetIdx])
                            scope.launch {
                                when {
                                    config.viewMode == "moodboard" -> staggeredState.animateScrollToItem(targetIdx)
                                    else -> listState.animateScrollToItem(targetIdx)
                                }
                            }
                            true
                        }
                        Key.DirectionUp -> {
                            val currentNavPos = navigableIndices.indexOfFirst { displayItemKey(displayItems[it]) == kbFocusedKey }
                            val prevNavPos = if (currentNavPos <= 0) 0 else currentNavPos - 1
                            val targetIdx = navigableIndices[prevNavPos]
                            kbFocusedKey = displayItemKey(displayItems[targetIdx])
                            scope.launch {
                                when {
                                    config.viewMode == "moodboard" -> staggeredState.animateScrollToItem(targetIdx)
                                    else -> listState.animateScrollToItem(targetIdx)
                                }
                            }
                            true
                        }
                        Key.Enter, Key.NumPadEnter -> {
                            val focusedItem = kbFocusedKey?.let { key ->
                                displayItems.firstOrNull { displayItemKey(it) == key }
                            }
                            if (focusedItem != null) {
                                activateDisplayItem(focusedItem)
                                true
                            } else false
                        }
                        else -> false
                    }
                }
        ) {
            val isTabletOrLandscape = maxWidth >= 600.dp
            val isMoodboard = config.viewMode == "moodboard"
            val columnsCount = if (maxWidth >= 900.dp) 3 else 2

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = if (isMoodboard) 1200.dp else 740.dp)
                    .align(Alignment.TopCenter)
            ) {
                val searchSuggestions = remember(searchQuery, treeIndex, recentSearches, isSearchRowVisible) {
                    if (isSearchRowVisible) viewModel.buildSearchSuggestions(searchQuery) else emptyList()
                }

                // Collapsible SPA search + sort row with autocomplete
                WdLinksSearchBar(
                    visible = isSearchRowVisible,
                    focusTrigger = searchFocusTrigger,
                    query = searchQuery,
                    placeholderModeText = placeholderModeText,
                    suggestions = searchSuggestions,
                    onSuggestionClick = { suggestion ->
                        viewModel.setSearchQuery(suggestion.insertText)
                        if (suggestion.isRecent) {
                            viewModel.recordRecentSearch(suggestion.insertText)
                        }
                    },
                    onQueryChange = { viewModel.setSearchQuery(it) },
                    sortMode = config.sortMode,
                    sortDirection = config.sortDirection,
                    onSortModeChange = { viewModel.setSortMode(it) },
                    onSortDirectionChange = { viewModel.setSortDirection(it) },
                    onSearchSubmit = {
                        val queryTrim = searchQuery.trim()
                        if (queryTrim.length >= 2) viewModel.recordRecentSearch(queryTrim)
                        val immediateItems = viewModel.resolveDisplayItemsImmediate(searchQuery)
                        val firstNavigable = immediateItems.firstOrNull { it !is DisplayItem.SectionHeader }
                        if (firstNavigable != null) {
                            activateDisplayItem(firstNavigable)
                        } else if (queryTrim.isNotEmpty()) {
                            val urlPattern = "(?i)https?://[\\w\\d:#@%/;\$()~_?\\+-=\\\\\\.&]+".toRegex()
                            val match = urlPattern.find(queryTrim)
                            var detectedUrl = match?.value?.trim()
                            while (detectedUrl != null && (detectedUrl.endsWith(".") || detectedUrl.endsWith(",") || detectedUrl.endsWith(")"))) {
                                detectedUrl = detectedUrl.substring(0, detectedUrl.length - 1)
                            }
                            if (detectedUrl == null && (
                                    queryTrim.startsWith("www.", ignoreCase = true) ||
                                        (!queryTrim.contains(" ") && queryTrim.contains(".") && queryTrim.length > 3 && !queryTrim.startsWith(".") && !queryTrim.endsWith(".") && queryTrim.any { it.isLetter() })
                                )
                            ) {
                                detectedUrl = "https://$queryTrim"
                            }
                            if (detectedUrl != null) {
                                addInitialUrl = detectedUrl
                                addInitialTitle = ""
                                showAddDialog = true
                            }
                        }
                    }
                )

                val breadcrumbChain = remember(
                    currentFolderId,
                    treeIndex,
                    filterViewMode,
                    searchQuery,
                    selectedCalendarDate
                ) {
                    if (currentFolderId != null &&
                        filterViewMode == FilterViewMode.NORMAL &&
                        searchQuery.isBlank() &&
                        selectedCalendarDate == null
                    ) {
                        viewModel.getBreadcrumbChain(currentFolderId)
                    } else {
                        emptyList()
                    }
                }

                val isRootDefaultView = currentFolderId == null &&
                    selectedGroupName == null &&
                    filterViewMode == FilterViewMode.NORMAL &&
                    searchQuery.isBlank() &&
                    selectedCalendarDate == null

                // Breadcrumbs & Subfolders bar (hides root breadcrumb title like SPA so subfolder chips fill the row)
                WdLinksBreadcrumbsBar(
                    viewTitle = viewTitle,
                    showViewTitle = !isRootDefaultView,
                    canGoBack = canGoBack,
                    onBackClick = { viewModel.navigateUp() },
                    breadcrumbChain = breadcrumbChain,
                    onBreadcrumbClick = { viewModel.enterFolder(it) },
                    subfolders = currentSubfolders,
                    onSubfolderClick = { viewModel.enterFolder(it) }
                )

                // Body content: Domains View, Suggestions View, Empty State, Moodboard, Tablet Grid, or List
                when (filterViewMode) {
                    FilterViewMode.DOMAINS -> {
                        DomainsMainView(
                            domains = domainGroups,
                            searchQuery = searchQuery,
                            clicksMap = clicksData.clicks,
                            onOpenUrl = { url ->
                                viewModel.recordClick(url)
                                openUrlSafely(context, url, config.openWithNewPipe, config.openInPrivateMode)
                            },
                            onFilterDomain = { domain ->
                                viewModel.setSearchQuery(domain)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    FilterViewMode.SUGGESTIONS -> {
                        SuggestionsMainView(
                            suggestions = folderSuggestions,
                            onApplyGroup = { grp ->
                                viewModel.applySuggestionsBatch(listOf(grp), exitAfter = false)
                            },
                            onApplyAllSelected = { batch ->
                                viewModel.applySuggestionsBatch(batch, exitAfter = true)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    else -> {
                        LaunchedEffect(listState.isScrollInProgress, isDiagnosticsEnabled) {
                            if (!isDiagnosticsEnabled) return@LaunchedEffect
                            if (listState.isScrollInProgress) {
                                AppDiagnostics.log("UI_SCROLL", "Inicio de scroll en LazyColumn [Pantalla: $viewTitle, Elementos: ${displayItems.size}]")
                                val scrollStart = System.currentTimeMillis()
                                try {
                                    while (listState.isScrollInProgress) {
                                        delay(200)
                                    }
                                } finally {
                                    val scrollDuration = System.currentTimeMillis() - scrollStart
                                    AppDiagnostics.log("UI_SCROLL", "Fin de scroll (duración: ${scrollDuration}ms, índice visible: ${listState.firstVisibleItemIndex})")
                                    AppDiagnostics.logSystemMetrics("SCROLL_METRICS")
                                }
                            }
                        }

                        LaunchedEffect(staggeredState.isScrollInProgress, isDiagnosticsEnabled) {
                            if (!isDiagnosticsEnabled) return@LaunchedEffect
                            if (staggeredState.isScrollInProgress) {
                                AppDiagnostics.log("UI_SCROLL", "Inicio de scroll en Moodboard [Pantalla: $viewTitle, Elementos: ${displayItems.size}]")
                                val scrollStart = System.currentTimeMillis()
                                try {
                                    while (staggeredState.isScrollInProgress) {
                                        delay(200)
                                    }
                                } finally {
                                    val scrollDuration = System.currentTimeMillis() - scrollStart
                                    AppDiagnostics.log("UI_SCROLL", "Fin de scroll Moodboard (duración: ${scrollDuration}ms)")
                                    AppDiagnostics.logSystemMetrics("SCROLL_METRICS")
                                }
                            }
                        }

                        if (displayItems.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (searchQuery.isNotBlank()) "No se encontraron enlaces para \"$searchQuery\"" else "No hay elementos en esta vista",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else if (isMoodboard) {
                            LazyVerticalStaggeredGrid(
                                state = staggeredState,
                                columns = StaggeredGridCells.Fixed(columnsCount),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
                                verticalItemSpacing = 10.dp,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                staggeredItems(
                                    items = displayItems,
                                    key = { displayItemKey(it) },
                                    contentType = { it.javaClass.simpleName },
                                    span = { item ->
                                        if (item is DisplayItem.SectionHeader) StaggeredGridItemSpan.FullLine
                                        else StaggeredGridItemSpan.SingleLane
                                    }
                                ) { displayItem ->
                                    RenderDisplayItem(
                                        displayItem = displayItem,
                                        viewModel = viewModel,
                                        isSelectionMode = isSelectionMode,
                                        selectedIds = selectedIds,
                                        isKeyboardFocused = (kbFocusedKey != null && kbFocusedKey == displayItemKey(displayItem)),
                                        clicksData = clicksData,
                                        favoriteUrls = favoriteUrls,
                                        readLaterUrls = readLaterUrls,
                                        viewMode = config.viewMode,
                                        openWithNewPipe = config.openWithNewPipe,
                                        openInPrivateMode = config.openInPrivateMode,
                                        context = context,
                                        onEdit = { editingItem = it },
                                        onQuickMove = { quickMoveItem = it },
                                        onQuickGroup = { groupDialogTargets = listOf(it) },
                                        onSuggestFolder = { f -> suggestDialogTarget = Triple("folder", f.id, f.title) },
                                        onSuggestGroup = { g -> suggestDialogTarget = Triple("group", g.title, g.title) },
                                        onManageGroup = { g -> managingGroupName = g.title },
                                        onRequestDeleteFolder = { deletingFolderCandidate = it },
                                        onMovePosition = { movingPositionItemId = it },
                                        highlightTerms = activeHighlightTerms
                                    )
                                }
                            }
                        } else if (config.viewMode == "articles" && isTabletOrLandscape) {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(columnsCount),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(
                                    items = displayItems,
                                    key = { displayItemKey(it) },
                                    contentType = { it.javaClass.simpleName },
                                    span = { item ->
                                        if (item is DisplayItem.SectionHeader) GridItemSpan(columnsCount)
                                        else GridItemSpan(1)
                                    }
                                ) { displayItem ->
                                    RenderDisplayItem(
                                        displayItem = displayItem,
                                        viewModel = viewModel,
                                        isSelectionMode = isSelectionMode,
                                        selectedIds = selectedIds,
                                        isKeyboardFocused = (kbFocusedKey != null && kbFocusedKey == displayItemKey(displayItem)),
                                        clicksData = clicksData,
                                        favoriteUrls = favoriteUrls,
                                        readLaterUrls = readLaterUrls,
                                        viewMode = config.viewMode,
                                        openWithNewPipe = config.openWithNewPipe,
                                        openInPrivateMode = config.openInPrivateMode,
                                        context = context,
                                        onEdit = { editingItem = it },
                                        onQuickMove = { quickMoveItem = it },
                                        onQuickGroup = { groupDialogTargets = listOf(it) },
                                        onSuggestFolder = { f -> suggestDialogTarget = Triple("folder", f.id, f.title) },
                                        onSuggestGroup = { g -> suggestDialogTarget = Triple("group", g.title, g.title) },
                                        onManageGroup = { g -> managingGroupName = g.title },
                                        onRequestDeleteFolder = { deletingFolderCandidate = it },
                                        onMovePosition = { movingPositionItemId = it },
                                        highlightTerms = activeHighlightTerms
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                contentPadding = PaddingValues(top = 4.dp, bottom = 96.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(
                                    items = displayItems,
                                    key = { displayItemKey(it) },
                                    contentType = { it.javaClass.simpleName }
                                ) { displayItem ->
                                    RenderDisplayItem(
                                        displayItem = displayItem,
                                        viewModel = viewModel,
                                        isSelectionMode = isSelectionMode,
                                        selectedIds = selectedIds,
                                        isKeyboardFocused = (kbFocusedKey != null && kbFocusedKey == displayItemKey(displayItem)),
                                        clicksData = clicksData,
                                        favoriteUrls = favoriteUrls,
                                        readLaterUrls = readLaterUrls,
                                        viewMode = config.viewMode,
                                        openWithNewPipe = config.openWithNewPipe,
                                        openInPrivateMode = config.openInPrivateMode,
                                        context = context,
                                        onEdit = { editingItem = it },
                                        onQuickMove = { quickMoveItem = it },
                                        onQuickGroup = { groupDialogTargets = listOf(it) },
                                        onSuggestFolder = { f -> suggestDialogTarget = Triple("folder", f.id, f.title) },
                                        onSuggestGroup = { g -> suggestDialogTarget = Triple("group", g.title, g.title) },
                                        onManageGroup = { g -> managingGroupName = g.title },
                                        onRequestDeleteFolder = { deletingFolderCandidate = it },
                                        onMovePosition = { movingPositionItemId = it },
                                        highlightTerms = activeHighlightTerms
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (filterViewMode != FilterViewMode.DOMAINS &&
                filterViewMode != FilterViewMode.SUGGESTIONS &&
                displayItems.isNotEmpty()
            ) {
                ScrollJumpButton(
                    isUp = true,
                    onClick = { jumpToEdge(true) },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, bottom = 10.dp)
                )
                ScrollJumpButton(
                    isUp = false,
                    onClick = { jumpToEdge(false) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = 10.dp)
                )
            }
        }
    }

    // Dialogs
    if (showAddDialog) {
        AddBookmarkDialog(
            initialUrl = addInitialUrl,
            initialTitle = addInitialTitle,
            allFolders = allFoldersFlat,
            allTags = allTagsList,
            currentFolderId = currentFolderId,
            metadataFetcher = viewModel.metadataFetcher,
            onDismiss = { showAddDialog = false },
            onConfirm = { title, url, folderId, newFolderName, group, tag, rating, isFavorite, isReadLater ->
                val doSave = {
                    addInitialUrl = ""
                    addInitialTitle = ""
                    viewModel.setSearchQuery("")
                    viewModel.addBookmark(title, url, folderId, group, tag, newFolderName, rating, isFavorite, isReadLater)
                }
                showAddDialog = false
                val dup = viewModel.findDuplicateBookmark(url, excludeId = null)
                if (dup != null) {
                    pendingDuplicateAction = Triple(dup.first.title, dup.second, doSave)
                } else {
                    doSave()
                }
            }
        )
    }

    if (showNewFolderDialog) {
        NewFolderDialog(
            allFolders = allFoldersFlat,
            currentFolderId = currentFolderId,
            onDismiss = { showNewFolderDialog = false },
            onConfirm = { name, parentId, sub ->
                viewModel.addFolder(name, parentId, sub)
                showNewFolderDialog = false
            }
        )
    }

    editingItem?.let { item ->
        EditItemDialog(
            item = item,
            allFolders = allFoldersFlat,
            allTags = allTagsList,
            initialRating = clicksData.ratings[item.url] ?: 0,
            onDismiss = { editingItem = null },
            onConfirm = { t, u, r, pId, rawTags ->
                val doUpdate = {
                    viewModel.updateItem(item.id, item.isFolder, t, u, r, pId, rawTags)
                }
                editingItem = null
                val dup = if (!item.isFolder) viewModel.findDuplicateBookmark(u, excludeId = item.id) else null
                if (dup != null) {
                    pendingDuplicateAction = Triple(dup.first.title, dup.second, doUpdate)
                } else {
                    doUpdate()
                }
            }
        )
    }

    pendingDuplicateAction?.let { (dupTitle, dupPath, action) ->
        DuplicateConfirmDialog(
            existingTitle = dupTitle,
            existingFolderPath = dupPath,
            onConfirmSaveAnyway = {
                pendingDuplicateAction = null
                action()
            },
            onDismiss = { pendingDuplicateAction = null }
        )
    }

    if (showReviewDialog) {
        val reviewData = remember(treeIndex, clicksData, readLaterItems) {
            viewModel.buildReviewCollectionData()
        }
        ReviewCollectionDialog(
            data = reviewData,
            onOpenFolder = { folderId ->
                showReviewDialog = false
                if (!folderId.isNullOrBlank()) viewModel.enterFolder(folderId)
                else viewModel.clearFiltersAndShowAll()
            },
            onDeleteEntry = { id, isFolder ->
                viewModel.deleteItem(id, isFolder)
            },
            onRemoveFavorite = { url ->
                viewModel.toggleFavorite(url, forceState = false)
            },
            onRemoveReadLater = { url ->
                viewModel.markReadLaterDone(url)
            },
            onDismiss = { showReviewDialog = false }
        )
    }

    if (showTreeDialog) {
        val folderNodes = remember(tree, treeIndex) { viewModel.buildFolderTreeNodes() }
        val groupSummaries = remember(treeIndex) { viewModel.getAllGroupSummaries() }
        TreeDialog(
            folders = folderNodes,
            groups = groupSummaries,
            onFolderSelect = { viewModel.enterFolder(it) },
            onGroupSelect = { viewModel.enterGroup(it) },
            onManageGroup = { managingGroupName = it },
            onDismiss = { showTreeDialog = false }
        )
    }

    managingGroupName?.let { gName ->
        val groupSummaries = remember(treeIndex) { viewModel.getAllGroupSummaries() }
        GroupManageDialog(
            groupName = gName,
            allGroups = groupSummaries,
            onRenameOrMerge = { oldName, newName ->
                viewModel.renameOrMergeGroup(oldName, newName)
            },
            onUngroupAll = { oldName ->
                viewModel.renameOrMergeGroup(oldName, "")
            },
            onDismiss = { managingGroupName = null }
        )
    }

    groupDialogTargets?.let { targets ->
        val excludeIds = remember(targets) { targets.map { it.id }.toSet() }
        val suggestions = remember(targets, treeIndex, searchQuery, currentFolderId) {
            viewModel.buildGroupSuggestions(targets)
        }
        val groupSummaries = remember(treeIndex) { viewModel.getAllGroupSummaries() }
        val extraCandidates = remember(treeIndex, excludeIds) {
            viewModel.getGroupLinkCandidates(excludeIds)
        }
        GroupBookmarksDialog(
            targetBookmarks = targets,
            suggestions = suggestions,
            existingGroups = groupSummaries,
            extraCandidates = extraCandidates,
            onConfirmApply = { ids, groupName, moveFolderId, shouldMove, isNewGroup ->
                viewModel.applyGroupToBookmarks(ids, groupName, moveFolderId, shouldMove)
                if (isNewGroup && groupName.isNotBlank()) {
                    suggestDialogTarget = Triple("group", groupName, groupName)
                }
            },
            onDismiss = { groupDialogTargets = null }
        )
    }

    suggestDialogTarget?.let { (kind, idOrName, displayName) ->
        val candidates = remember(kind, idOrName, displayName, treeIndex) {
            viewModel.findSuggestCandidates(kind, idOrName, displayName)
        }
        SuggestLinksDialog(
            targetKind = kind,
            targetDisplayName = displayName,
            candidates = candidates,
            onApply = { chosenIds ->
                viewModel.applySuggestCandidates(kind, idOrName, displayName, chosenIds)
            },
            onDismiss = { suggestDialogTarget = null }
        )
    }

    if (showShortcutsDialog) {
        ShortcutsDialog(onDismiss = { showShortcutsDialog = false })
    }

    quickMoveItem?.let { targetItem ->
        val excluded = remember(targetItem) { collectFolderAndDescendantIds(targetItem) }
        QuickMoveDialog(
            itemTitle = targetItem.title,
            currentParentId = targetItem.parentId,
            allFoldersWithPath = allFoldersWithPath,
            excludedFolderIds = excluded,
            onDismiss = { quickMoveItem = null },
            onConfirmMove = { destFolderId ->
                viewModel.moveSingleItemToFolder(targetItem.id, targetItem.isFolder, destFolderId)
            }
        )
    }

    deletingFolderCandidate?.let { folder ->
        AlertDialog(
            onDismissRequest = { deletingFolderCandidate = null },
            title = { Text("🗑️ ¿Eliminar carpeta?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "¿Eliminar la carpeta \"${folder.title}\" y todo su contenido? Esta acción no se puede deshacer.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteItem(folder.id, true)
                        deletingFolderCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Eliminar", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingFolderCandidate = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(
            config = config,
            onDismiss = { showSettingsDialog = false },
            onSaveConfig = { viewModel.updateConfig(it) },
            onOpenFiles = {
                scope.launch {
                    serverFilesList = viewModel.discoverServerFiles()
                    showFilesDialog = true
                }
            },
            onOpenEncryption = {
                showEncryptionDialog = true
            },
            onSelectFile = { fileName ->
                viewModel.switchActiveFile(fileName)
            },
            onOpenAppearance = {
                showAppearanceDialog = true
            }
        )
    }

    if (showAppearanceDialog) {
        AppearanceDialog(
            config = config,
            onDismiss = { showAppearanceDialog = false },
            onSaveConfig = { viewModel.updateConfig(it) }
        )
    }

    if (showReadLaterDialog) {
        ReadLaterDialog(
            items = readLaterItems,
            onOpenReader = { entry ->
                showReadLaterDialog = false
                viewModel.openReaderModeForUrl(entry.url, entry.title)
            },
            onOpenExternal = { entry ->
                viewModel.recordClick(entry.url)
                openUrlSafely(context, entry.url, config.openWithNewPipe, config.openInPrivateMode)
            },
            onMarkDone = { entry ->
                viewModel.markReadLaterDone(entry.url)
            },
            onDismiss = { showReadLaterDialog = false }
        )
    }

    if (showBrokenLinksDialog) {
        BrokenLinksDialog(
            state = brokenLinksState,
            onCancel = { viewModel.cancelBrokenLinksCheck() },
            onOpenUrl = { item ->
                viewModel.recordClick(item.url)
                openUrlSafely(context, item.url, config.openWithNewPipe, config.openInPrivateMode)
            },
            onEditItem = { item ->
                editingItem = item
            },
            onDeleteItem = { item ->
                viewModel.deleteItem(item.id, false)
            },
            onRestart = { viewModel.startBrokenLinksCheck() },
            onDismiss = { showBrokenLinksDialog = false }
        )
    }

    if (showCalendarDialog) {
        CalendarDialog(
            bookmarks = allBookmarksFlat,
            clicksData = clicksData,
            selectedCalendarIso = selectedCalendarDate?.first,
            calendarMode = config.calendarMode,
            onModeChange = { viewModel.setCalendarMode(it) },
            onDismiss = { showCalendarDialog = false },
            onSelectDate = { iso, title ->
                viewModel.setCalendarDateFilter(iso, title)
            },
            onEmptyDayClick = { mode ->
                viewModel.showToast(
                    if (mode == "clicks") "Sin clics en este día" else "Sin enlaces agregados este día"
                )
            }
        )
    }

    if (showFolderExplorerDialog) {
        TreeFolderExplorerDialog(
            tree = tree,
            countLinksInFolder = { treeIndex.getFolderLinksCount(it.id) },
            onDismiss = { showFolderExplorerDialog = false },
            onFolderSelect = { viewModel.enterFolder(it) },
            onNewFolderClick = { showNewFolderDialog = true },
            onEditFolder = { editingItem = it },
            onQuickMoveFolder = { quickMoveItem = it }
        )
    }

    if (showEncryptionDialog) {
        EncryptionManagerDialog(
            activeFile = config.activeFile,
            isEncryptedLocally = viewModel.isFileEncryptedLocally(),
            currentSalt = viewModel.getEncryptionSalt(),
            onDismiss = { showEncryptionDialog = false },
            onInspectRaw = { viewModel.inspectRawFile() },
            onApplyEncryption = { encrypt, pass, salt ->
                viewModel.applyEncryptionChange(encrypt, pass, salt) {
                    showEncryptionDialog = false
                }
            }
        )
    }

    if (showImportDialog) {
        ImportLinksDialog(
            allFolders = allFoldersFlat,
            currentFolderId = currentFolderId,
            progressState = importProgress,
            onDismiss = { showImportDialog = false },
            onStartImport = { urlsText, targetFolderId, newFolder ->
                viewModel.batchImportUrls(urlsText, targetFolderId, newFolder) {
                    showImportDialog = false
                }
            }
        )
    }

    if (showExtensionsDialog) {
        ExtensionsDialog(
            extensions = extensionsList,
            isLoading = extensionsLoading,
            onDismiss = { showExtensionsDialog = false },
            onOpenExtension = { extUrl ->
                openUrlSafely(context, extUrl, false, config.openInPrivateMode)
            }
        )
    }

    if (showMoveSelectedDialog) {
        MoveSelectedDialog(
            allFolders = allFoldersFlat,
            onDismiss = { showMoveSelectedDialog = false },
            onFolderSelect = { viewModel.bulkMoveSelected(it) }
        )
    }

    if (showGroupSelectedDialog) {
        GroupSelectedDialog(
            selectedCount = selectedIds.size,
            onDismiss = { showGroupSelectedDialog = false },
            onConfirm = { groupName ->
                viewModel.bulkGroupSelected(groupName)
            }
        )
    }

    if (showDeleteConfirmDialog) {
        DeleteConfirmDialog(
            selectedCount = selectedIds.size,
            onDismiss = { showDeleteConfirmDialog = false },
            onConfirm = {
                viewModel.bulkDeleteSelected()
            }
        )
    }

    val mId = movingPositionItemId
    if (mId != null) {
        var posInput by remember { mutableStateOf("1") }
        val totalBookmarksCount = remember(allBookmarksFlat) { allBookmarksFlat.size }
        AlertDialog(
            onDismissRequest = { movingPositionItemId = null },
            title = { Text("🔢 Mover Posición Global") },
            text = {
                OutlinedTextField(
                    value = posInput,
                    onValueChange = { posInput = it },
                    label = { Text("Nueva posición (1..$totalBookmarksCount)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val p = posInput.toIntOrNull()
                    if (p != null) {
                        viewModel.movePosition(if (mId == "bulk") null else mId, p)
                    }
                    movingPositionItemId = null
                }) {
                    Text("Mover")
                }
            },
            dismissButton = {
                TextButton(onClick = { movingPositionItemId = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showFilesDialog) {
        FilesSelectorDialog(
            activeFile = config.activeFile,
            filesList = serverFilesList,
            pinnedFiles = config.pinnedFiles,
            onTogglePinFile = { viewModel.togglePinnedFile(it) },
            onDismiss = { showFilesDialog = false },
            onSelectFile = { fileName ->
                viewModel.switchActiveFile(fileName)
                showFilesDialog = false
            }
        )
    }

    if (isPasswordRequired) {
        val activity = context as? FragmentActivity
        val hasBio = viewModel.hasBiometricForActiveFile()

        LaunchedEffect(isPasswordRequired) {
            if (hasBio && activity != null) {
                com.example.crypto.BiometricHelper.promptBiometric(
                    activity = activity,
                    onSuccess = { viewModel.unlockWithBiometric() },
                    onError = { viewModel.showToast(it) }
                )
            }
        }

        PasswordAuthDialog(
            activeFile = config.activeFile,
            hasBiometricRegistered = hasBio,
            onBiometricClick = {
                if (activity != null) {
                    com.example.crypto.BiometricHelper.promptBiometric(
                        activity = activity,
                        onSuccess = { viewModel.unlockWithBiometric() },
                        onError = { viewModel.showToast(it) }
                    )
                }
            },
            onDismiss = {},
            onSubmit = { pass, salt, saveBio ->
                viewModel.unlockPassword(pass, salt, saveBio)
            }
        )
    }

    ReaderOverlay(
        state = readerState,
        onClose = { viewModel.closeReaderMode() },
        onOpenOriginal = { url ->
            viewModel.recordClick(url)
            openUrlSafely(context, url, config.openWithNewPipe, config.openInPrivateMode)
        }
    )
}

@Composable
private fun RenderDisplayItem(
    displayItem: DisplayItem,
    viewModel: MainViewModel,
    isSelectionMode: Boolean,
    selectedIds: Set<String>,
    isKeyboardFocused: Boolean,
    clicksData: ClicksData,
    favoriteUrls: Set<String>,
    readLaterUrls: Set<String>,
    viewMode: String,
    openWithNewPipe: Boolean,
    openInPrivateMode: Boolean,
    context: Context,
    onEdit: (BookmarkItem) -> Unit,
    onQuickMove: (BookmarkItem) -> Unit,
    onQuickGroup: (BookmarkItem) -> Unit,
    onSuggestFolder: (BookmarkItem) -> Unit,
    onSuggestGroup: (com.example.model.BookmarkGroup) -> Unit,
    onManageGroup: (com.example.model.BookmarkGroup) -> Unit,
    onRequestDeleteFolder: (BookmarkItem) -> Unit,
    onMovePosition: (String) -> Unit,
    highlightTerms: List<HighlightTerm> = emptyList()
) {
    when (displayItem) {
        is DisplayItem.SectionHeader -> {
            SectionHeaderCard(title = displayItem.title, count = displayItem.count)
        }

        is DisplayItem.Bookmark -> {
            BookmarkCard(
                item = displayItem.item,
                position = displayItem.position,
                dateOverride = displayItem.dateOverride,
                decodedTitle = displayItem.decodedTitle,
                precomputedDateFormatted = if (displayItem.dateOverride == null) displayItem.dateFormatted else null,
                isSelectionMode = isSelectionMode,
                isSelected = selectedIds.contains(displayItem.item.id),
                isKeyboardFocused = isKeyboardFocused,
                isPinned = clicksData.pinned.contains(displayItem.item.url),
                isFavorite = favoriteUrls.contains(displayItem.item.url),
                isReadLater = readLaterUrls.contains(displayItem.item.url),
                clicks = clicksData.clicks[displayItem.item.url] ?: 0,
                rating = clicksData.ratings[displayItem.item.url] ?: 0,
                viewMode = viewMode,
                onCardClick = {
                    viewModel.recordClick(displayItem.item.url)
                    openUrlSafely(context, displayItem.item.url, openWithNewPipe, openInPrivateMode)
                },
                onSelectToggle = { viewModel.toggleSelectItem(displayItem.item.id) },
                onEditClick = { onEdit(displayItem.item) },
                onQuickMoveClick = { onQuickMove(displayItem.item) },
                onQuickGroupClick = { onQuickGroup(displayItem.item) },
                onDeleteClick = { viewModel.deleteItem(displayItem.item.id, false) },
                onPinToggle = { viewModel.togglePin(displayItem.item.url) },
                onFavoriteToggle = { viewModel.toggleFavorite(displayItem.item.url) },
                onRatingChange = { r -> viewModel.setRating(displayItem.item.url, r) },
                onMovePositionClick = { onMovePosition(displayItem.item.id) },
                onReaderClick = { viewModel.openReaderMode(displayItem.item) },
                onReadLaterToggle = { viewModel.toggleReadLater(displayItem.item.url, displayItem.item.title) },
                highlightTerms = highlightTerms
            )
        }

        is DisplayItem.Folder -> {
            FolderCard(
                item = displayItem.item,
                position = displayItem.position,
                childCount = displayItem.childCount,
                parentPath = displayItem.parentPath,
                decodedTitle = displayItem.decodedTitle,
                isSelectionMode = isSelectionMode,
                isSelected = selectedIds.contains(displayItem.item.id),
                isKeyboardFocused = isKeyboardFocused,
                onClick = { viewModel.enterFolder(displayItem.item.id) },
                onSelectToggle = { viewModel.toggleSelectItem(displayItem.item.id) },
                onEditClick = { onEdit(displayItem.item) },
                onQuickMoveClick = { onQuickMove(displayItem.item) },
                onSuggestClick = { onSuggestFolder(displayItem.item) },
                onDeleteClick = { onRequestDeleteFolder(displayItem.item) },
                highlightTerms = highlightTerms
            )
        }

        is DisplayItem.Group -> {
            GroupCard(
                group = displayItem.group,
                position = displayItem.position,
                decodedTitle = displayItem.decodedTitle,
                isSelectionMode = isSelectionMode,
                isKeyboardFocused = isKeyboardFocused,
                selectedIds = selectedIds,
                onGroupSelectToggle = { viewModel.toggleGroupSelection(displayItem.group) },
                clicksMap = clicksData.clicks,
                ratingsMap = clicksData.ratings,
                pinnedSet = clicksData.pinned,
                favoritesSet = favoriteUrls,
                readLaterUrls = readLaterUrls,
                onSuggestClick = { onSuggestGroup(displayItem.group) },
                onManageClick = { onManageGroup(displayItem.group) },
                onSubItemClick = { sub ->
                    viewModel.recordClick(sub.url)
                    openUrlSafely(context, sub.url, openWithNewPipe, openInPrivateMode)
                },
                onSubItemSelectToggle = { sub -> viewModel.toggleSelectItem(sub.id) },
                onSubItemEdit = { sub -> onEdit(sub) },
                onSubItemQuickMove = { sub -> onQuickMove(sub) },
                onSubItemQuickGroup = { sub -> onQuickGroup(sub) },
                onSubItemDelete = { sub -> viewModel.deleteItem(sub.id, false) },
                onSubItemPinToggle = { url -> viewModel.togglePin(url) },
                onSubItemFavoriteToggle = { url -> viewModel.toggleFavorite(url) },
                onSubItemRatingChange = { url, r -> viewModel.setRating(url, r) },
                onSubItemMovePosition = { sub -> onMovePosition(sub.id) },
                onSubItemReaderClick = { sub -> viewModel.openReaderMode(sub) },
                onSubItemReadLaterToggle = { sub -> viewModel.toggleReadLater(sub.url, sub.title) }
            )
        }
    }
}

private fun displayItemKey(item: DisplayItem): String {
    return when (item) {
        is DisplayItem.SectionHeader -> "hdr_${item.keyId}"
        is DisplayItem.Bookmark -> "b_${item.item.id}_${item.position}"
        is DisplayItem.Folder -> "f_${item.item.id}_${item.position}"
        is DisplayItem.Group -> "g_${item.group.id}_${item.position}"
    }
}

private fun collectFolderAndDescendantIds(item: BookmarkItem): Set<String> {
    if (!item.isFolder) return emptySet()
    val ids = mutableSetOf<String>()
    fun walk(node: BookmarkItem) {
        ids.add(node.id)
        node.children.forEach { if (it.isFolder) walk(it) }
    }
    walk(item)
    return ids
}

private fun exportHtmlBookmarks(context: Context, htmlContent: String, activeFileName: String) {
    try {
        val exportName = activeFileName.ifBlank { "bookmarks.html" }.let {
            if (it.endsWith(".html", ignoreCase = true)) it else "$it.html"
        }
        val cacheDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val exportFile = File(cacheDir, exportName)
        exportFile.writeText(htmlContent, Charsets.UTF_8)

        val uri = try {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", exportFile)
        } catch (_: Throwable) {
            null
        }

        val shareIntent = if (uri != null) {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/html"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, htmlContent)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, htmlContent)
            }
        }
        context.startActivity(Intent.createChooser(shareIntent, "Exportar Bookmarks HTML"))
    } catch (_: Throwable) {
        val fallbackIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, htmlContent)
        }
        context.startActivity(Intent.createChooser(fallbackIntent, "Exportar Bookmarks"))
    }
}

private fun shareSqliteFile(context: Context, sqliteFile: File) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", sqliteFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/x-sqlite3"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Exportar base de datos SQLite"))
    } catch (e: Exception) {
        Toast.makeText(context, "No se pudo compartir SQLite: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}

private fun openUrlSafely(
    context: Context,
    url: String,
    openWithNewPipe: Boolean,
    openInPrivateMode: Boolean
) {
    if (url.isBlank()) return
    try {
        if (openWithNewPipe) {
            val ytMatch = "(?i)(?:youtube\\.com/(?:[^/]+/.*|(?:v|e(?:mbed)?)/|.*[?&]v=)|youtu\\.be/)([a-zA-Z0-9_-]{11})".toRegex().find(url)
            if (ytMatch != null) {
                val videoId = ytMatch.groupValues[1]
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$videoId")).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                return
            }
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
            if (openInPrivateMode) {
                putExtra("com.android.browser.application_id", context.packageName)
                putExtra("private_browsing_mode", true)
            }
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }
}
