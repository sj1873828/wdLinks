package com.example.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.BookmarkItem
import com.example.model.GroupLinkCandidate
import com.example.model.GroupSuggestion
import com.example.model.GroupSummary
import com.example.model.SuggestCandidate
import com.example.model.TreeFolderNode
import com.example.parser.NetscapeBookmarkParser
import com.example.ui.BookmarkDisplayFilter
import com.example.ui.TextNormalizer

@Composable
fun TreeDialog(
    folders: List<TreeFolderNode>,
    groups: List<GroupSummary>,
    onFolderSelect: (String?) -> Unit,
    onGroupSelect: (String) -> Unit,
    onManageGroup: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var filterQuery by remember { mutableStateOf("") }
    val qNorm = remember(filterQuery) { TextNormalizer.fold(filterQuery.trim()) }

    val visibleFolders = remember(folders, qNorm) {
        if (qNorm.isEmpty()) folders
        else folders.filter { TextNormalizer.fold(it.decodedTitle).contains(qNorm) }
    }
    val visibleGroups = remember(groups, qNorm) {
        if (qNorm.isEmpty()) groups
        else groups.filter { TextNormalizer.fold(it.name).contains(qNorm) }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .testTag("tree_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🌳 Árbol de carpetas y grupos",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = { Text("🔎 Filtrar el árbol...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Filtrar") },
                    trailingIcon = {
                        if (filterQuery.isNotEmpty()) {
                            IconButton(onClick = { filterQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Limpiar")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tree_filter_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item(key = "hdr_folders") {
                        Text(
                            text = "📁 CARPETAS (${visibleFolders.size})",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    if (qNorm.isEmpty()) {
                        item(key = "root_node") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onDismiss()
                                        onFolderSelect(null)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("tree_root_item"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "🏠 Inicio / Raíz",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    if (visibleFolders.isEmpty()) {
                        item(key = "empty_folders") {
                            Text(
                                text = "Sin carpetas que coincidan.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else {
                        items(visibleFolders, key = { "tf_${it.folder.id}" }) { node ->
                            val indent = if (qNorm.isEmpty()) (node.depth.coerceAtMost(5) * 14).dp else 0.dp
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onDismiss()
                                        onFolderSelect(node.folder.id)
                                    }
                                    .padding(start = 10.dp + indent, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "📁 ${node.decodedTitle}",
                                    fontSize = 13.5.sp,
                                    fontWeight = if (node.depth == 0) FontWeight.Bold else FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = node.linksCount.toString(),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    item(key = "div_groups") {
                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "🗂️ GRUPOS (${visibleGroups.size})",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                    }

                    if (visibleGroups.isEmpty()) {
                        item(key = "empty_groups") {
                            Text(
                                text = "Sin grupos (::) que coincidan.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else {
                        items(visibleGroups, key = { "tg_${it.name}" }) { grp ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onDismiss()
                                        onGroupSelect(grp.name)
                                    }
                                    .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "🗂️ ${grp.name}",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Text(
                                        text = grp.count.toString(),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onManageGroup(grp.name) },
                                    modifier = Modifier.testTag("tree_manage_group_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Gestionar grupo ${grp.name}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tree_close_btn")
                ) {
                    Text("Cerrar")
                }
            }
        }
    }
}

@Composable
fun GroupManageDialog(
    groupName: String,
    allGroups: List<GroupSummary>,
    onRenameOrMerge: (oldName: String, newName: String) -> Unit,
    onUngroupAll: (groupName: String) -> Unit,
    onDismiss: () -> Unit
) {
    var newNameInput by remember(groupName) { mutableStateOf(groupName) }
    var showUngroupConfirm by remember { mutableStateOf(false) }

    val otherGroups = remember(allGroups, groupName) {
        allGroups.filter { it.name != groupName }
    }
    val trimmedNew = newNameInput.trim()
    val willMerge = remember(trimmedNew, otherGroups) {
        trimmedNew.isNotBlank() && otherGroups.any { it.name == trimmedNew }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .testTag("group_manage_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🗂️ Gestionar grupo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }

                Text(
                    text = "Grupo actual: «$groupName»",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.secondary
                )

                OutlinedTextField(
                    value = newNameInput,
                    onValueChange = { newNameInput = it },
                    label = { Text("Nuevo nombre del grupo") },
                    singleLine = true,
                    supportingText = if (willMerge) {
                        { Text("Ya existe «$trimmedNew»: se fusionarán ambos grupos.") }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("group_manage_name_input")
                )

                Button(
                    onClick = {
                        if (trimmedNew.isNotBlank() && trimmedNew != groupName) {
                            onRenameOrMerge(groupName, trimmedNew)
                            onDismiss()
                        }
                    },
                    enabled = trimmedNew.isNotBlank() && trimmedNew != groupName,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("group_manage_rename_btn")
                ) {
                    Text(if (willMerge) "Fusionar en «$trimmedNew»" else "✏️ Renombrar grupo")
                }

                if (otherGroups.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "Fusionar con otro grupo:",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        otherGroups.take(25).forEach { target ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onRenameOrMerge(groupName, target.name)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "🗂️ ${target.name}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${target.count} → fusionar",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Button(
                    onClick = { showUngroupConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("group_manage_ungroup_btn")
                ) {
                    Text("🧹 Desagrupar todo", color = MaterialTheme.colorScheme.onError)
                }

                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Cancelar")
                }
            }
        }
    }

    if (showUngroupConfirm) {
        AlertDialog(
            onDismissRequest = { showUngroupConfirm = false },
            title = { Text("🧹 Desagrupar todo", fontWeight = FontWeight.Bold) },
            text = {
                Text("Se quitará el prefijo «$groupName :: » de todos sus enlaces. Los enlaces se conservan.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUngroupConfirm = false
                        onUngroupAll(groupName)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Desagrupar", color = MaterialTheme.colorScheme.onError)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showUngroupConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupBookmarksDialog(
    targetBookmarks: List<BookmarkItem>,
    suggestions: List<GroupSuggestion>,
    existingGroups: List<GroupSummary>,
    extraCandidates: List<GroupLinkCandidate>,
    onConfirmApply: (
        selectedIds: Set<String>,
        groupName: String,
        moveToFolderId: String?,
        shouldMoveToFolder: Boolean,
        isNewGroup: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val initialGroup = remember(targetBookmarks) {
        if (targetBookmarks.size == 1) {
            BookmarkDisplayFilter.extractGroupName(targetBookmarks.first().title).orEmpty()
        } else ""
    }
    var groupName by remember(initialGroup) { mutableStateOf(initialGroup) }
    var searchExtraQuery by remember { mutableStateOf("") }
    var selectedExtraIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pickedFolderSuggestion by remember { mutableStateOf<Pair<String, String>?>(null) }
    var shouldMoveToFolder by remember { mutableStateOf(false) }

    val titleWordChips = remember(targetBookmarks) {
        val out = LinkedHashSet<String>()
        val wordRe = "[\\p{L}\\p{N}]{2,}".toRegex()
        targetBookmarks.take(5).forEach { b ->
            val clean = BookmarkDisplayFilter.stripGroupPrefix(NetscapeBookmarkParser.unescapeHtml(b.title))
            wordRe.findAll(clean).take(8).forEach { m ->
                out.add(m.value)
            }
        }
        out.take(18).toList()
    }

    val searchNorm = remember(searchExtraQuery) { TextNormalizer.fold(searchExtraQuery.trim()) }
    val matchingGroups = remember(existingGroups, searchNorm) {
        if (searchNorm.length < 2) emptyList()
        else existingGroups.filter { TextNormalizer.fold(it.name).contains(searchNorm) }.take(6)
    }
    val matchingExtras = remember(extraCandidates, searchNorm, selectedExtraIds) {
        if (searchNorm.length < 2) {
            extraCandidates.filter { selectedExtraIds.contains(it.item.id) }
        } else {
            extraCandidates.filter { c ->
                selectedExtraIds.contains(c.item.id) ||
                    TextNormalizer.fold(c.decodedTitle).contains(searchNorm) ||
                    TextNormalizer.fold(c.item.url).contains(searchNorm) ||
                    TextNormalizer.fold(c.folderPath).contains(searchNorm)
            }.take(40)
        }
    }

    val allTargetIds = remember(targetBookmarks, selectedExtraIds) {
        targetBookmarks.map { it.id }.toSet() + selectedExtraIds
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 660.dp)
                .testTag("group_bookmarks_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🗂️ Agrupar ${allTargetIds.size} enlace(s)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = { Text("Nombre del grupo") },
                        placeholder = { Text("Ej. Series, Noticias...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("group_name_input")
                    )

                    if (suggestions.isNotEmpty()) {
                        Text(
                            text = "Sugerencias:",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            suggestions.forEach { s ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (s.kind == "folder") MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            groupName = s.value
                                            if (s.kind == "folder" && s.folderId != null && s.folderTitle != null) {
                                                pickedFolderSuggestion = s.folderId to s.folderTitle
                                                shouldMoveToFolder = true
                                            }
                                        }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = s.label,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (s.kind == "folder") MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    pickedFolderSuggestion?.let { (_, fTitle) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { shouldMoveToFolder = !shouldMoveToFolder }
                                .padding(vertical = 2.dp)
                        ) {
                            Checkbox(
                                checked = shouldMoveToFolder,
                                onCheckedChange = { shouldMoveToFolder = it }
                            )
                            Text(
                                text = "Mover también a la carpeta «$fTitle»",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (titleWordChips.isNotEmpty()) {
                        Text(
                            text = "Palabras del título (toca para añadir):",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            titleWordChips.forEach { w ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            groupName = if (groupName.isBlank()) w else "${groupName.trim()} $w"
                                        }
                                ) {
                                    Text(
                                        text = w,
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    OutlinedTextField(
                        value = searchExtraQuery,
                        onValueChange = { searchExtraQuery = it },
                        placeholder = { Text("🔎 Buscar grupo existente o más enlaces...") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Buscar") },
                        trailingIcon = {
                            if (searchExtraQuery.isNotEmpty()) {
                                IconButton(onClick = { searchExtraQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Limpiar")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("group_extra_search_input")
                    )

                    if (matchingGroups.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            matchingGroups.forEach { g ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { groupName = g.name }
                                ) {
                                    Text(
                                        text = "🗂️ ${g.name} (${g.count})",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (matchingExtras.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            matchingExtras.forEach { c ->
                                val isChecked = selectedExtraIds.contains(c.item.id)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isChecked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            selectedExtraIds = if (isChecked) selectedExtraIds - c.item.id
                                            else selectedExtraIds + c.item.id
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = {
                                                selectedExtraIds = if (it) selectedExtraIds + c.item.id
                                                else selectedExtraIds - c.item.id
                                            }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = c.decodedTitle.ifBlank { "Sin título" },
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = "📁 ${c.folderPath}",
                                                    fontSize = 10.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (!c.groupName.isNullOrBlank()) {
                                                    Text(
                                                        text = "🗂️ ${c.groupName}",
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.secondary,
                                                        maxLines = 1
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

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Cancelar", fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            onConfirmApply(allTargetIds, "", null, false, false)
                            onDismiss()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("group_dialog_ungroup_btn")
                    ) {
                        Text("Desagrupar", fontSize = 12.sp, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val cleanName = groupName.trim()
                            val isNew = cleanName.isNotBlank() && existingGroups.none { it.name == cleanName }
                            val fId = pickedFolderSuggestion?.first
                            onConfirmApply(allTargetIds, cleanName, fId, shouldMoveToFolder && fId != null, isNew)
                            onDismiss()
                        },
                        enabled = groupName.trim().isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("group_dialog_apply_btn")
                    ) {
                        Text("Agrupar", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun SuggestLinksDialog(
    targetKind: String,
    targetDisplayName: String,
    candidates: List<SuggestCandidate>,
    onApply: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var filterQuery by remember { mutableStateOf("") }
    var checkedIds by remember(candidates) {
        mutableStateOf(candidates.filter { it.preChecked }.map { it.item.id }.toSet())
    }

    val qNorm = remember(filterQuery) { TextNormalizer.fold(filterQuery.trim()) }
    val visibleCandidates = remember(candidates, qNorm) {
        if (qNorm.isEmpty()) candidates
        else candidates.filter { c ->
            TextNormalizer.fold(c.decodedTitle).contains(qNorm) ||
                TextNormalizer.fold(c.item.url).contains(qNorm) ||
                TextNormalizer.fold(c.reason).contains(qNorm)
        }
    }

    val kindLabel = if (targetKind == "folder") "la carpeta" else "el grupo"

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 650.dp)
                .testTag("suggest_links_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "💡 Sugerencias para «$targetDisplayName»",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }

                Text(
                    text = "Enlaces que encajan en $kindLabel (${candidates.size}):",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = { Text("🔎 Filtrar sugeridos por título o URL...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Filtrar") },
                    trailingIcon = {
                        if (filterQuery.isNotEmpty()) {
                            IconButton(onClick = { filterQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Limpiar")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("suggest_filter_input")
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            checkedIds = checkedIds + visibleCandidates.map { it.item.id }
                        },
                        enabled = visibleCandidates.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("☑️ Marcar todos", fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            checkedIds = checkedIds - visibleCandidates.map { it.item.id }.toSet()
                        },
                        enabled = visibleCandidates.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("⬜ Desmarcar", fontSize = 12.sp, maxLines = 1)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (visibleCandidates.isEmpty()) {
                    Text(
                        text = if (candidates.isEmpty()) "No se encontraron enlaces sugeridos para «$targetDisplayName»."
                        else "Ningún sugerido coincide con el filtro.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(visibleCandidates, key = { "sg_${it.item.id}" }) { c ->
                            val isChecked = checkedIds.contains(c.item.id)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isChecked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        checkedIds = if (isChecked) checkedIds - c.item.id else checkedIds + c.item.id
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = {
                                            checkedIds = if (it) checkedIds + c.item.id else checkedIds - c.item.id
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = c.decodedTitle.ifBlank { "Sin título" },
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${c.reason} · 📁 ${c.folderPath}" +
                                                if (!c.groupName.isNullOrBlank()) " · 🗂️ ${c.groupName}" else "",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = {
                            onApply(checkedIds)
                            onDismiss()
                        },
                        enabled = checkedIds.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("suggest_apply_btn")
                    ) {
                        Text("Aplicar (${checkedIds.size})")
                    }
                }
            }
        }
    }
}
