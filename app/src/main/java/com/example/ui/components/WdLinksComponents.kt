package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.delay
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BookmarkRepository
import com.example.model.BookmarkItem
import com.example.model.SearchSuggestion
import com.example.ui.FilterViewMode
import com.example.ui.theme.GoldStar
import com.example.ui.theme.GreenAccent
import kotlinx.coroutines.launch

@Composable
fun WdLinksTopBar(
    brandTitle: String = "Links",
    viewLinksCount: Int,
    favoriteCount: Int = 0,
    isFavoritesActive: Boolean = false,
    readLaterCount: Int = 0,
    isSearchRowVisible: Boolean,
    onTitleClick: () -> Unit,
    onTotalLinksClick: () -> Unit,
    onToggleSearchClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onReadLaterClick: () -> Unit,
    onMenuClick: () -> Unit,
    allFoldersWithPath: List<BookmarkRepository.FolderWithPath>,
    onFolderSelect: (String?) -> Unit
) {
    var showFoldersDropdown by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: dynamic #brandTitle + total stat badge + dropdown chevron button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Text(
                    text = brandTitle,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.6).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clickable { onTitleClick() }
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onTotalLinksClick() }
                        .testTag("header_total_links_badge")
                ) {
                    Text(
                        text = viewLinksCount.toString(),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Dropdown chevron button (id: btnHeaderFoldersMenu)
            Box {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 1.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showFoldersDropdown = true }
                        .testTag("header_folders_dropdown_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Carpetas",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                var folderFilterQuery by remember { mutableStateOf("") }
                LaunchedEffect(showFoldersDropdown) {
                    if (!showFoldersDropdown) folderFilterQuery = ""
                }
                val filteredFolders = remember(allFoldersWithPath, folderFilterQuery) {
                    if (folderFilterQuery.isBlank()) {
                        allFoldersWithPath.take(50)
                    } else {
                        val queryTrimmed = folderFilterQuery.trim()
                        allFoldersWithPath.asSequence()
                            .filter { f -> f.fullPath.contains(queryTrimmed, ignoreCase = true) }
                            .take(50)
                            .toList()
                    }
                }

                DropdownMenu(
                    expanded = showFoldersDropdown,
                    onDismissRequest = { showFoldersDropdown = false },
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .widthIn(min = 270.dp, max = 330.dp)
                        .heightIn(max = 420.dp)
                ) {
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
                                contentDescription = "Filtrar",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (folderFilterQuery.isEmpty()) {
                                    Text(
                                        text = "Filtrar carpetas...",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }
                                BasicTextField(
                                    value = folderFilterQuery,
                                    onValueChange = { folderFilterQuery = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            filteredFolders.firstOrNull()?.let { first ->
                                                showFoldersDropdown = false
                                                folderFilterQuery = ""
                                                onFolderSelect(first.folder.id)
                                            }
                                        },
                                        onDone = {
                                            filteredFolders.firstOrNull()?.let { first ->
                                                showFoldersDropdown = false
                                                folderFilterQuery = ""
                                                onFolderSelect(first.folder.id)
                                            }
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onKeyEvent { keyEvent ->
                                            if (keyEvent.type == KeyEventType.KeyDown &&
                                                (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                                            ) {
                                                val first = filteredFolders.firstOrNull()
                                                if (first != null) {
                                                    showFoldersDropdown = false
                                                    folderFilterQuery = ""
                                                    onFolderSelect(first.folder.id)
                                                    true
                                                } else false
                                            } else false
                                        }
                                )
                            }
                            if (folderFilterQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Limpiar",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { folderFilterQuery = "" }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (folderFilterQuery.isBlank()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "📁 [Inicio / Raíz]",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                showFoldersDropdown = false
                                folderFilterQuery = ""
                                onFolderSelect(null)
                            }
                        )
                    }

                    if (filteredFolders.isEmpty() && folderFilterQuery.isNotEmpty()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "No se encontraron carpetas",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            onClick = {}
                        )
                    } else {
                        filteredFolders.forEach { f ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "📁 ${f.fullPath}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    showFoldersDropdown = false
                                    folderFilterQuery = ""
                                    onFolderSelect(f.folder.id)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Right: SPA .ib buttons (Search, Favorites, ReadLater, Menu)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HeaderIconButton(
                icon = Icons.Default.Search,
                contentDescription = "Buscar o pegar URL",
                isActive = isSearchRowVisible,
                onClick = onToggleSearchClick,
                modifier = Modifier.testTag("header_toggle_search_btn")
            )
            Box {
                HeaderIconButton(
                    icon = if (isFavoritesActive || favoriteCount > 0) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "Favoritos",
                    isActive = isFavoritesActive,
                    onClick = onFavoritesClick,
                    activeTint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("header_favorites_btn")
                )
                if (favoriteCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .testTag("favorites_badge")
                    ) {
                        Text(
                            text = if (favoriteCount > 99) "99+" else favoriteCount.toString(),
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Box {
                HeaderIconButton(
                    icon = Icons.Default.Schedule,
                    contentDescription = "Leer después",
                    isActive = readLaterCount > 0,
                    onClick = onReadLaterClick,
                    modifier = Modifier.testTag("header_read_later_btn")
                )
                if (readLaterCount > 0) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .testTag("read_later_badge")
                    ) {
                        Text(
                            text = if (readLaterCount > 99) "99+" else readLaterCount.toString(),
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            HeaderIconButton(
                icon = Icons.Default.MoreVert,
                contentDescription = "Menú",
                isActive = false,
                onClick = onMenuClick,
                modifier = Modifier.testTag("header_menu_btn")
            )
        }
    }
}

@Composable
private fun HeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activeTint: Color? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        border = BorderStroke(
            1.dp,
            if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .size(40.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = when {
                    activeTint != null && isActive -> activeTint
                    isActive -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
fun WdLinksSearchBar(
    visible: Boolean,
    focusTrigger: Int = 0,
    query: String,
    placeholderModeText: String,
    suggestions: List<SearchSuggestion> = emptyList(),
    onSuggestionClick: (SearchSuggestion) -> Unit = {},
    onQueryChange: (String) -> Unit,
    sortMode: String,
    sortDirection: Int = 1,
    onSortModeChange: (String) -> Unit,
    onSortDirectionChange: (Int) -> Unit = {},
    onSearchSubmit: () -> Unit
) {
    var sortExpanded by remember { mutableStateOf(false) }
    var searchFocused by remember { mutableStateOf(false) }
    var hideSuggestionsForCurrent by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(query) {
        hideSuggestionsForCurrent = false
    }

    LaunchedEffect(visible, focusTrigger) {
        if (visible && focusTrigger > 0) {
            delay(80)
            try {
                searchFocusRequester.requestFocus()
            } catch (_: Throwable) {}
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
            // Single search/URL input (.searchInput: 46dp height, 14dp radius)
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
                border = BorderStroke(1.5.dp, if (query.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Buscar",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Buscar o pegar URL... $placeholderModeText",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = 14.5.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = { onSearchSubmit() },
                                onDone = { onSearchSubmit() }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                                .onFocusChanged { fs -> searchFocused = fs.isFocused }
                                .testTag("main_search_input")
                                .onKeyEvent { keyEvent ->
                                    if (keyEvent.type == KeyEventType.KeyDown &&
                                        (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                                    ) {
                                        hideSuggestionsForCurrent = true
                                        onSearchSubmit()
                                        true
                                    } else false
                                }
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Limpiar búsqueda",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }

            // Sort select (.header-sort-select: 46dp height, 14dp radius)
            Box {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { sortExpanded = true }
                        .testTag("header_sort_dropdown_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val sortLabel = when (sortMode) {
                            "relevance" -> "🎯 Relevancia"
                            "stars" -> "⭐ Estrellas"
                            "clicks" -> "🔥 Usados"
                            "pinned_first" -> "📌 Fijados"
                            "recent_all" -> "⏱️ Rec. Total"
                            "oldest_all" -> "⏳ Ant. Total"
                            "recent" -> "⏱️ Recientes"
                            "oldest" -> "⏳ Antiguos"
                            "az" -> "🔤 A-Z"
                            "za" -> "🔤 Z-A"
                            else -> "📄 Archivo"
                        }
                        Text(
                            text = sortLabel,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Orden",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = sortExpanded,
                    onDismissRequest = { sortExpanded = false },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    listOf(
                        "file" to "📄 Orden Archivo",
                        "relevance" to "🎯 Relevancia",
                        "stars" to "⭐ Estrellas",
                        "clicks" to "🔥 Más usados",
                        "pinned_first" to "📌 Fijados primero",
                        "recent_all" to "⏱️ Más recientes (Total)",
                        "oldest_all" to "⏳ Más antiguos (Total)",
                        "recent" to "⏱️ Más recientes",
                        "oldest" to "⏳ Más antiguos",
                        "az" to "🔤 Título (A-Z)",
                        "za" to "🔤 Título (Z-A)"
                    ).forEach { (mode, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = label,
                                    fontSize = 13.sp,
                                    fontWeight = if (sortMode == mode) FontWeight.Bold else FontWeight.Normal,
                                    color = if (sortMode == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            },
                            onClick = {
                                sortExpanded = false
                                onSortModeChange(mode)
                            }
                        )
                    }
                }
            }

            // Sort direction segmented toggle (↑ / ↓)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.height(48.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    val isAsc = sortDirection == 1
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isAsc) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable { onSortDirectionChange(1) }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("sort_dir_asc_btn")
                    ) {
                        Text(
                            text = "↑",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isAsc) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (!isAsc) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .clickable { onSortDirectionChange(-1) }
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .testTag("sort_dir_desc_btn")
                    ) {
                        Text(
                            text = "↓",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (!isAsc) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

            // Autocomplete dropdown (Recientes, Etiquetas, Carpetas, Dominios)
            AnimatedVisibility(visible = searchFocused && !hideSuggestionsForCurrent && suggestions.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp)
                        .heightIn(max = 260.dp)
                        .testTag("search_autocomplete_dropdown")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        var lastSection = ""
                        suggestions.take(10).forEachIndexed { idx, s ->
                            if (s.section != lastSection) {
                                lastSection = s.section
                                Text(
                                    text = s.section,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.6.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        hideSuggestionsForCurrent = s.isRecent
                                        onSuggestionClick(s)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .testTag("search_suggestion_$idx"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (s.isRecent) "🕘 ${s.label}" else s.label,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (s.detail.isNotBlank() && !s.isRecent) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = s.detail,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WdLinksBreadcrumbsBar(
    viewTitle: String,
    showViewTitle: Boolean = true,
    canGoBack: Boolean,
    onBackClick: () -> Unit,
    breadcrumbChain: List<Pair<String, String>> = emptyList(),
    onBreadcrumbClick: (String?) -> Unit = {},
    subfolders: List<BookmarkItem>,
    onSubfolderClick: (String) -> Unit
) {
    val subScrollState = rememberScrollState()
    val crumbScrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (breadcrumbChain.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(crumbScrollState),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onBreadcrumbClick(null) }
                        .testTag("breadcrumb_root_btn")
                ) {
                    Text(
                        text = "🏠 Inicio",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                breadcrumbChain.forEachIndexed { idx, (folderId, folderTitle) ->
                    val isLast = idx == breadcrumbChain.lastIndex
                    Text(
                        text = "›",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isLast) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !isLast) { onBreadcrumbClick(folderId) }
                            .testTag("breadcrumb_item_$idx")
                    ) {
                        Text(
                            text = "📁 $folderTitle",
                            fontSize = 11.5.sp,
                            fontWeight = if (isLast) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (canGoBack) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onBackClick() }
                        .testTag("breadcrumbs_back_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Volver",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    }
                }
            }

            if (showViewTitle && viewTitle.isNotBlank()) {
                Text(
                    text = viewTitle,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }

            if (subfolders.isNotEmpty()) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SubfolderScrollArrow(isLeft = true) {
                        scope.launch { subScrollState.animateScrollBy(-220f) }
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(subScrollState),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        subfolders.forEach { sub ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSubfolderClick(sub.id) }
                            ) {
                                Text(
                                    text = "📁 ${sub.title}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    SubfolderScrollArrow(isLeft = false) {
                        scope.launch { subScrollState.animateScrollBy(220f) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubfolderScrollArrow(isLeft: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isLeft) Icons.Default.ChevronLeft else Icons.Default.ChevronRight,
                contentDescription = if (isLeft) "Desplazar izquierda" else "Desplazar derecha",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun WdLinksFloatingBottomBar(
    currentFilterMode: FilterViewMode,
    foldersCount: Int,
    pinnedCount: Int,
    groupsCount: Int,
    onAllClick: () -> Unit,
    onFoldersClick: () -> Unit,
    onAddClick: () -> Unit,
    onPinnedClick: () -> Unit,
    onGroupsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        // 5-slot SPA .pill bottom bar (height 66dp, radius 26dp)
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .height(66.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                // 1. Todos
                BottomNavPillButton(
                    icon = Icons.AutoMirrored.Filled.List,
                    label = "Todos",
                    isActive = currentFilterMode == FilterViewMode.ALL_LINKS,
                    onClick = onAllClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_all_btn")
                )

                // 2. Carpetas
                BottomNavPillButton(
                    icon = Icons.Outlined.Folder,
                    label = "Carpetas",
                    badgeCount = foldersCount,
                    badgeColor = MaterialTheme.colorScheme.primary,
                    badgeTextColor = Color.White,
                    isActive = currentFilterMode == FilterViewMode.FOLDERS_ONLY,
                    onClick = onFoldersClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_folders_btn")
                )

                // 3. Center '+' squircle FAB matching SPA .fab-add (52dp, radius 20dp)
                Box(
                    modifier = Modifier
                        .padding(horizontal = 6.dp)
                        .size(52.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = RoundedCornerShape(20.dp),
                            spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        )
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable { onAddClick() }
                        .testTag("nav_add_fab"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Añadir enlace",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                // 4. Fijados
                BottomNavPillButton(
                    icon = Icons.Outlined.PushPin,
                    label = "Fijados",
                    badgeCount = pinnedCount,
                    badgeColor = GoldStar,
                    badgeTextColor = Color(0xFF0F172A),
                    isActive = currentFilterMode == FilterViewMode.PINNED_ONLY,
                    onClick = onPinnedClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_pinned_btn")
                )

                // 5. Grupos
                BottomNavPillButton(
                    icon = Icons.Default.GridView,
                    label = "Grupos",
                    badgeCount = groupsCount,
                    badgeColor = MaterialTheme.colorScheme.secondary,
                    badgeTextColor = Color.White,
                    isActive = currentFilterMode == FilterViewMode.GROUPS_ONLY,
                    onClick = onGroupsClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_groups_btn")
                )
            }
        }
    }
}

@Composable
private fun BottomNavPillButton(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int? = null,
    badgeColor: Color = MaterialTheme.colorScheme.primary,
    badgeTextColor: Color = Color.White
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val inactiveColor = MaterialTheme.colorScheme.onSurfaceVariant
    val color = if (isActive) activeColor else inactiveColor
    val bgColor = if (isActive) MaterialTheme.colorScheme.primaryContainer else Color.Transparent

    Box(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .clickable { onClick() }
            .padding(horizontal = 4.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = color,
                    modifier = Modifier
                        .padding(horizontal = 10.dp, vertical = 2.dp)
                        .size(20.dp)
                )
                if (badgeCount != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeColor
                    ) {
                        Text(
                            text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                            color = badgeTextColor,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.5.dp)
                        )
                    }
                }
            }
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                color = color,
                maxLines = 1
            )
        }
    }
}

@Composable
fun WdLinksBulkBar(
    selectedCount: Int,
    onSelectVisibleClick: () -> Unit = {},
    onPositionClick: () -> Unit,
    onGroupClick: () -> Unit,
    onMoveClick: () -> Unit,
    onPinClick: () -> Unit,
    onExportClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onCancelClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 10.dp,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "$selectedCount sel.",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 13.sp
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
            ) {
                BulkActionChip("☑️ Visibles", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, onSelectVisibleClick)
                BulkActionChip("🔢 Posición", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, onPositionClick)
                BulkActionChip("🗂️ Agrupar", MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.secondaryContainer, onGroupClick)
                BulkActionChip("📁 Mover", MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.surfaceVariant, onMoveClick)
                BulkActionChip("📌 Fijar", Color(0xFFB45309), GoldStar.copy(alpha = 0.22f), onPinClick)
                BulkActionChip("📤 Exportar", MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.surfaceVariant, onExportClick)
                BulkActionChip("🗑️", MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.error.copy(alpha = 0.14f), onDeleteClick)
                BulkActionChip("✕", MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surfaceVariant, onCancelClick)
            }
        }
    }
}

@Composable
private fun BulkActionChip(
    label: String,
    textColor: Color,
    bgColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
    ) {
        Text(
            text = label,
            color = textColor,
            fontWeight = FontWeight.Bold,
            fontSize = 11.5.sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
        )
    }
}

@Composable
fun ScrollJumpButton(
    isUp: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .testTag(if (isUp) "scroll_jump_up_btn" else "scroll_jump_down_btn"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isUp) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isUp) "Ir al primer enlace" else "Ir al último enlace",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
