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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import com.example.ui.components.SuggestionsMainView
import com.example.ui.components.WdLinksBreadcrumbsBar
import com.example.ui.components.WdLinksBulkBar
import com.example.ui.components.WdLinksFloatingBottomBar
import com.example.ui.components.WdLinksRecentFoldersBar
import com.example.ui.components.WdLinksSearchBar
import com.example.ui.components.WdLinksTopBar
import com.example.ui.dialogs.AddBookmarkDialog
import com.example.ui.dialogs.AnalyticsDialog
import com.example.ui.dialogs.AppearanceDialog
import com.example.ui.dialogs.CalendarDialog
import com.example.ui.dialogs.DeleteConfirmDialog
import com.example.ui.dialogs.EditItemDialog
import com.example.ui.dialogs.EncryptionManagerDialog
import com.example.ui.dialogs.ExtensionsDialog
import com.example.ui.dialogs.FilesSelectorDialog
import com.example.ui.dialogs.GroupSelectedDialog
import com.example.ui.dialogs.ImportLinksDialog
import com.example.ui.dialogs.MoveSelectedDialog
import com.example.ui.dialogs.NewFolderDialog
import com.example.ui.dialogs.PasswordAuthDialog
import com.example.ui.dialogs.QuickMoveDialog
import com.example.ui.dialogs.ReaderOverlay
import com.example.ui.dialogs.SettingsDialog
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
    val displayItems by viewModel.displayItems.collectAsState()
    val viewLinksCount by viewModel.viewLinksCount.collectAsState()
    val clicksData by viewModel.clicksData.collectAsState()
    val recentFolders by viewModel.recentFolders.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val config by viewModel.config.collectAsState()
    val isSystemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val isEffectiveDark = config.isDarkMode ?: isSystemDark
    val currentFolderId by viewModel.currentFolderId.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val filterViewMode by viewModel.filterViewMode.collectAsState()
    val selectedCalendarDate by viewModel.selectedCalendarDate.collectAsState()
    val isSelectionMode by viewModel.isSelectionMode.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val isPasswordRequired by viewModel.isPasswordRequired.collectAsState()
    val toastMsg by viewModel.toastMessage.collectAsState()
    val sharedUrlToPrompt by viewModel.sharedUrlToPrompt.collectAsState()
    val importProgress by viewModel.importProgress.collectAsState()
    val readerState by viewModel.readerState.collectAsState()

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
    var showAnalyticsDialog by remember { mutableStateOf(false) }
    var showCalendarDialog by remember { mutableStateOf(false) }
    var showEncryptionDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExtensionsDialog by remember { mutableStateOf(false) }
    var extensionsList by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var extensionsLoading by remember { mutableStateOf(false) }
    var showFilesDialog by remember { mutableStateOf(false) }
    var serverFilesList by remember { mutableStateOf(listOf(config.activeFile, "bookmarks.html")) }

    var editingItem by remember { mutableStateOf<BookmarkItem?>(null) }
    var quickMoveItem by remember { mutableStateOf<BookmarkItem?>(null) }
    var deletingFolderCandidate by remember { mutableStateOf<BookmarkItem?>(null) }
    var movingPositionItemId by remember { mutableStateOf<String?>(null) }

    var showTopMenuDropdown by remember { mutableStateOf(false) }
    var menuFilterQuery by remember { mutableStateOf("") }
    LaunchedEffect(showTopMenuDropdown) {
        if (!showTopMenuDropdown) menuFilterQuery = ""
    }

    val allFoldersFlat = remember(tree) { viewModel.getAllFoldersFlat() }
    val allFoldersWithPath = remember(tree) { viewModel.getAllFoldersWithPath() }
    val allBookmarksFlat = remember(tree) { viewModel.flattenBookmarks() }
    val allTagsList = remember(tree) { viewModel.getAllUniqueTags() }

    val canGoBack = currentFolderId != null ||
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

    val activeFolderName = remember(currentFolderId, allFoldersFlat) {
        if (currentFolderId == null) null
        else allFoldersFlat.find { it.first.id == currentFolderId }?.first?.title ?: "Carpeta"
    }

    val brandTitle = remember(activeFolderName, filterViewMode, searchQuery, selectedCalendarDate) {
        if (activeFolderName != null &&
            filterViewMode == FilterViewMode.NORMAL &&
            searchQuery.isBlank() &&
            selectedCalendarDate == null
        ) {
            activeFolderName
        } else {
            "Links"
        }
    }

    val viewTitle = remember(currentFolderId, activeFolderName, filterViewMode, searchQuery, selectedCalendarDate, config.calendarMode) {
        when {
            selectedCalendarDate != null -> {
                val suffix = if (config.calendarMode == "clicks") " · Clics" else ""
                "📅 ${selectedCalendarDate!!.second}$suffix"
            }
            searchQuery.isNotBlank() -> "Búsqueda: \"$searchQuery\""
            filterViewMode == FilterViewMode.PINNED_ONLY -> "📌 Fijados"
            filterViewMode == FilterViewMode.FOLDERS_ONLY -> "📁 Carpetas"
            filterViewMode == FilterViewMode.GROUPS_ONLY -> "🗂️ Grupos de Enlaces"
            filterViewMode == FilterViewMode.ALL_LINKS -> "🔗 Total Links"
            filterViewMode == FilterViewMode.DOMAINS -> "🌐 Dominios"
            filterViewMode == FilterViewMode.SUGGESTIONS -> "💡 Sugerencia Carpetas"
            activeFolderName != null -> "📁 $activeFolderName"
            else -> "Inicio"
        }
    }

    LaunchedEffect(viewTitle) {
        AppDiagnostics.setActiveScreen(viewTitle)
    }

    val currentSubfolders = remember(currentFolderId, tree, filterViewMode, searchQuery, selectedCalendarDate) {
        if (filterViewMode != FilterViewMode.NORMAL || searchQuery.isNotBlank() || selectedCalendarDate != null) {
            emptyList()
        } else if (currentFolderId == null) {
            tree.filter { it.isFolder }
        } else {
            val f = allFoldersFlat.find { it.first.id == currentFolderId }?.first
            f?.children?.filter { it.isFolder } ?: emptyList()
        }
    }

    val placeholderModeText = remember(filterViewMode, currentFolderId) {
        when {
            filterViewMode == FilterViewMode.FOLDERS_ONLY -> "(en Carpetas)"
            filterViewMode == FilterViewMode.PINNED_ONLY -> "(en Fijados)"
            filterViewMode == FilterViewMode.GROUPS_ONLY -> "(en Grupos)"
            filterViewMode == FilterViewMode.DOMAINS -> "(en Dominios)"
            filterViewMode == FilterViewMode.ALL_LINKS -> "(en Total Links)"
            currentFolderId != null -> "(global)"
            else -> ""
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
        isSelectionMode
    ) {
        listOf(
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
            OverflowMenuAction("sync", "🔄 Sincronizar Ahora", "sincronizar actualizar servidor") {
                viewModel.syncNow()
            },
            OverflowMenuAction("darkmode", if (isEffectiveDark) "☀️ Modo Claro" else "🌙 Modo Oscuro", "modo claro oscuro tema") {
                viewModel.updateConfig(config.copy(isDarkMode = !isEffectiveDark))
            },
            OverflowMenuAction("domains", "🌐 Todos los Dominios", "dominios sitios web") {
                viewModel.openDomainsView()
            },
            OverflowMenuAction("suggestions", "💡 Sugerencia Carpetas", "sugerencia carpetas organizar") {
                viewModel.openSuggestionsView()
            },
            OverflowMenuAction("clear_recent", "🗑️ Eliminar Recientes", "eliminar recientes historial") {
                viewModel.clearRecentFolders()
            },
            OverflowMenuAction("newpipe", "📺 Reproducir con NewPipe", "newpipe youtube video", isChecked = config.openWithNewPipe) {
                viewModel.updateConfig(config.copy(openWithNewPipe = !config.openWithNewPipe))
            },
            OverflowMenuAction("private", "🕵️ Navegación Privada", "privado incognito", isChecked = config.openInPrivateMode) {
                viewModel.updateConfig(config.copy(openInPrivateMode = !config.openInPrivateMode))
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
                        syncStatus = syncStatus,
                        isSearchRowVisible = isSearchRowVisible,
                        onTitleClick = { viewModel.clearFiltersAndShowAll() },
                        onTotalLinksClick = { viewModel.showAllTotalLinks() },
                        onToggleSearchClick = { isSearchRowVisible = !isSearchRowVisible },
                        onAnalyticsClick = { showAnalyticsDialog = true },
                        onCalendarClick = { showCalendarDialog = true },
                        onSyncClick = { viewModel.syncNow() },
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
                if (isSelectionMode) {
                    AnimatedVisibility(
                        visible = true,
                        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                    ) {
                        WdLinksBulkBar(
                            selectedCount = selectedIds.size,
                            onPositionClick = {
                                val firstId = selectedIds.firstOrNull()
                                movingPositionItemId = firstId ?: "bulk"
                            },
                            onGroupClick = { showGroupSelectedDialog = true },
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
                    pinnedCount = remember(allBookmarksFlat, clicksData) {
                        allBookmarksFlat.count { clicksData.pinned.contains(it.url) }
                    },
                    groupsCount = remember(allBookmarksFlat) {
                        allBookmarksFlat.mapNotNull {
                            if (it.title.contains("::")) it.title.split("::").first().trim() else null
                        }.distinct().size
                    },
                    onAllClick = { viewModel.showAllTotalLinks() },
                    onFoldersClick = { viewModel.openFoldersOnlyView() },
                    onAddClick = openAddFromCurrentQuery,
                    onPinnedClick = { viewModel.setFilterViewMode(FilterViewMode.PINNED_ONLY) },
                    onGroupsClick = { viewModel.openGroupsOnlyView() }
                )
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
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
                // Collapsible SPA search + sort row
                WdLinksSearchBar(
                    visible = isSearchRowVisible,
                    query = searchQuery,
                    placeholderModeText = placeholderModeText,
                    onQueryChange = { viewModel.setSearchQuery(it) },
                    sortMode = config.sortMode,
                    onSortModeChange = { viewModel.setSortMode(it) },
                    onSearchSubmit = {
                        val queryTrim = searchQuery.trim()
                        val firstNavigable = displayItems.firstOrNull { it !is DisplayItem.SectionHeader }
                        if (firstNavigable != null) {
                            when (firstNavigable) {
                                is DisplayItem.Bookmark -> {
                                    viewModel.recordClick(firstNavigable.item.url)
                                    openUrlSafely(context, firstNavigable.item.url, config.openWithNewPipe, config.openInPrivateMode)
                                }
                                is DisplayItem.Folder -> {
                                    viewModel.enterFolder(firstNavigable.item.id)
                                }
                                is DisplayItem.Group -> {
                                    viewModel.setSearchQuery(firstNavigable.group.title)
                                }
                                is DisplayItem.SectionHeader -> Unit
                            }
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

                // Breadcrumbs & Subfolders bar
                WdLinksBreadcrumbsBar(
                    viewTitle = viewTitle,
                    canGoBack = canGoBack,
                    onBackClick = { viewModel.navigateUp() },
                    subfolders = currentSubfolders,
                    onSubfolderClick = { viewModel.enterFolder(it) }
                )

                // Recent Folders row
                WdLinksRecentFoldersBar(
                    recentFolders = recentFolders,
                    onFolderClick = { viewModel.enterFolder(it) }
                )

                // Body content: Domains View, Suggestions View, Empty State, Moodboard, Tablet Grid, or List
                when (filterViewMode) {
                    FilterViewMode.DOMAINS -> {
                        DomainsMainView(
                            domains = remember(tree, clicksData) { viewModel.getDomainGroups() },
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
                            suggestions = remember(tree) { viewModel.getFolderSuggestions() },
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
                        val listState = rememberLazyListState()
                        val gridState = rememberLazyGridState()
                        val staggeredState = rememberLazyStaggeredGridState()

                        LaunchedEffect(listState.isScrollInProgress) {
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

                        LaunchedEffect(staggeredState.isScrollInProgress) {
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
                                        clicksData = clicksData,
                                        viewMode = config.viewMode,
                                        openWithNewPipe = config.openWithNewPipe,
                                        openInPrivateMode = config.openInPrivateMode,
                                        context = context,
                                        onEdit = { editingItem = it },
                                        onQuickMove = { quickMoveItem = it },
                                        onRequestDeleteFolder = { deletingFolderCandidate = it },
                                        onMovePosition = { movingPositionItemId = it }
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
                                        clicksData = clicksData,
                                        viewMode = config.viewMode,
                                        openWithNewPipe = config.openWithNewPipe,
                                        openInPrivateMode = config.openInPrivateMode,
                                        context = context,
                                        onEdit = { editingItem = it },
                                        onQuickMove = { quickMoveItem = it },
                                        onRequestDeleteFolder = { deletingFolderCandidate = it },
                                        onMovePosition = { movingPositionItemId = it }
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
                                        clicksData = clicksData,
                                        viewMode = config.viewMode,
                                        openWithNewPipe = config.openWithNewPipe,
                                        openInPrivateMode = config.openInPrivateMode,
                                        context = context,
                                        onEdit = { editingItem = it },
                                        onQuickMove = { quickMoveItem = it },
                                        onRequestDeleteFolder = { deletingFolderCandidate = it },
                                        onMovePosition = { movingPositionItemId = it }
                                    )
                                }
                            }
                        }
                    }
                }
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
            onConfirm = { title, url, folderId, newFolderName, group, tag, rating ->
                showAddDialog = false
                addInitialUrl = ""
                addInitialTitle = ""
                viewModel.setSearchQuery("")
                viewModel.addBookmark(title, url, folderId, group, tag, newFolderName, rating)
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
                viewModel.updateItem(item.id, item.isFolder, t, u, r, pId, rawTags)
                editingItem = null
            }
        )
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

    if (showAnalyticsDialog) {
        AnalyticsDialog(
            tree = tree,
            allFoldersWithPath = allFoldersWithPath,
            clicksData = clicksData,
            onDismiss = { showAnalyticsDialog = false }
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
            countLinksInFolder = { viewModel.countLinksInFolder(it) },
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
    clicksData: ClicksData,
    viewMode: String,
    openWithNewPipe: Boolean,
    openInPrivateMode: Boolean,
    context: Context,
    onEdit: (BookmarkItem) -> Unit,
    onQuickMove: (BookmarkItem) -> Unit,
    onRequestDeleteFolder: (BookmarkItem) -> Unit,
    onMovePosition: (String) -> Unit
) {
    when (displayItem) {
        is DisplayItem.SectionHeader -> {
            SectionHeaderCard(title = displayItem.title, count = displayItem.count)
        }

        is DisplayItem.Bookmark -> {
            BookmarkCard(
                item = displayItem.item,
                position = displayItem.position,
                dateOverride = displayItem.dateOverride ?: clicksData.dates[displayItem.item.url],
                isSelectionMode = isSelectionMode,
                isSelected = selectedIds.contains(displayItem.item.id),
                isPinned = clicksData.pinned.contains(displayItem.item.url),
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
                onDeleteClick = { viewModel.deleteItem(displayItem.item.id, false) },
                onPinToggle = { viewModel.togglePin(displayItem.item.url) },
                onRatingChange = { r -> viewModel.setRating(displayItem.item.url, r) },
                onMovePositionClick = { onMovePosition(displayItem.item.id) },
                onReaderClick = { viewModel.openReaderMode(displayItem.item) }
            )
        }

        is DisplayItem.Folder -> {
            FolderCard(
                item = displayItem.item,
                position = displayItem.position,
                childCount = displayItem.childCount,
                parentPath = displayItem.parentPath,
                isSelectionMode = isSelectionMode,
                isSelected = selectedIds.contains(displayItem.item.id),
                onClick = { viewModel.enterFolder(displayItem.item.id) },
                onSelectToggle = { viewModel.toggleSelectItem(displayItem.item.id) },
                onEditClick = { onEdit(displayItem.item) },
                onQuickMoveClick = { onQuickMove(displayItem.item) },
                onDeleteClick = { onRequestDeleteFolder(displayItem.item) }
            )
        }

        is DisplayItem.Group -> {
            GroupCard(
                group = displayItem.group,
                position = displayItem.position,
                isSelectionMode = isSelectionMode,
                selectedIds = selectedIds,
                onGroupSelectToggle = { viewModel.toggleGroupSelection(displayItem.group) },
                clicksMap = clicksData.clicks,
                ratingsMap = clicksData.ratings,
                pinnedSet = clicksData.pinned,
                onSubItemClick = { sub ->
                    viewModel.recordClick(sub.url)
                    openUrlSafely(context, sub.url, openWithNewPipe, openInPrivateMode)
                },
                onSubItemSelectToggle = { sub -> viewModel.toggleSelectItem(sub.id) },
                onSubItemEdit = { sub -> onEdit(sub) },
                onSubItemQuickMove = { sub -> onQuickMove(sub) },
                onSubItemDelete = { sub -> viewModel.deleteItem(sub.id, false) },
                onSubItemPinToggle = { url -> viewModel.togglePin(url) },
                onSubItemRatingChange = { url, r -> viewModel.setRating(url, r) },
                onSubItemMovePosition = { sub -> onMovePosition(sub.id) },
                onSubItemReaderClick = { sub -> viewModel.openReaderMode(sub) }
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
