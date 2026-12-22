package com.example.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.ReadLaterItem
import com.example.model.ReviewBookmarkEntry
import com.example.model.ReviewCollectionData
import com.example.model.ReviewEmptyFolderEntry
import com.example.parser.NetscapeBookmarkParser
import com.example.ui.SafeDateFormatter
import com.example.ui.theme.DmMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewCollectionDialog(
    data: ReviewCollectionData,
    onOpenFolder: (String?) -> Unit,
    onDeleteEntry: (id: String, isFolder: Boolean) -> Unit,
    onRemoveFavorite: (url: String) -> Unit = {},
    onRemoveReadLater: (url: String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val sectionLimit = 100
    val flatDuplicates = data.duplicateGroups.flatten()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .testTag("review_collection_dialog")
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
                        text = "🧹 Revisar colección",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SummaryChip("👯 Duplicados: ${data.duplicateTotalCount}")
                    SummaryChip("💤 Sin uso +6m: ${data.unusedBookmarks.size}")
                    SummaryChip("📭 Vacías: ${data.emptyFolders.size}")
                    SummaryChip("💔 Fav. sin tocar +6m: ${data.staleFavorites.size}")
                    SummaryChip("🕐 Leer después +3m: ${data.staleReadLater.size}")
                }

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item(key = "sec_dups_hdr") {
                        ReviewSectionTitle("👯 Enlaces duplicados")
                    }
                    if (flatDuplicates.isEmpty()) {
                        item(key = "sec_dups_empty") {
                            ReviewEmptyNote("Sin duplicados. 🎉")
                        }
                    } else {
                        itemsIndexed(
                            items = flatDuplicates.take(sectionLimit),
                            key = { idx, e -> "dup_${idx}_${e.item.id}" }
                        ) { _, entry ->
                            ReviewBookmarkRow(
                                entry = entry,
                                onOpenFolder = { onOpenFolder(entry.item.parentId) },
                                onDelete = { onDeleteEntry(entry.item.id, false) }
                            )
                        }
                        if (data.duplicateTotalCount > sectionLimit) {
                            item(key = "sec_dups_more") {
                                ReviewEmptyNote("…y ${data.duplicateTotalCount - sectionLimit} más.")
                            }
                        }
                    }

                    item(key = "sec_unused_hdr") {
                        Spacer(modifier = Modifier.height(4.dp))
                        ReviewSectionTitle("💤 Sin uso desde hace más de 6 meses")
                    }
                    if (data.unusedBookmarks.isEmpty()) {
                        item(key = "sec_unused_empty") {
                            ReviewEmptyNote("Todo se ha usado hace poco. 🎉")
                        }
                    } else {
                        itemsIndexed(
                            items = data.unusedBookmarks.take(sectionLimit),
                            key = { idx, e -> "unused_${idx}_${e.item.id}" }
                        ) { _, entry ->
                            ReviewBookmarkRow(
                                entry = entry,
                                onOpenFolder = { onOpenFolder(entry.item.parentId) },
                                onDelete = { onDeleteEntry(entry.item.id, false) }
                            )
                        }
                        if (data.unusedBookmarks.size > sectionLimit) {
                            item(key = "sec_unused_more") {
                                ReviewEmptyNote("…y ${data.unusedBookmarks.size - sectionLimit} más.")
                            }
                        }
                    }

                    item(key = "sec_empty_hdr") {
                        Spacer(modifier = Modifier.height(4.dp))
                        ReviewSectionTitle("📭 Carpetas vacías")
                    }
                    if (data.emptyFolders.isEmpty()) {
                        item(key = "sec_empty_none") {
                            ReviewEmptyNote("Sin carpetas vacías. 🎉")
                        }
                    } else {
                        itemsIndexed(
                            items = data.emptyFolders.take(sectionLimit),
                            key = { idx, e -> "empty_${idx}_${e.folder.id}" }
                        ) { _, entry ->
                            ReviewFolderRow(
                                entry = entry,
                                onOpenFolder = { onOpenFolder(entry.folder.id) },
                                onDelete = { onDeleteEntry(entry.folder.id, true) }
                            )
                        }
                        if (data.emptyFolders.size > sectionLimit) {
                            item(key = "sec_empty_more") {
                                ReviewEmptyNote("…y ${data.emptyFolders.size - sectionLimit} más.")
                            }
                        }
                    }

                    item(key = "sec_stale_fav_hdr") {
                        Spacer(modifier = Modifier.height(4.dp))
                        ReviewSectionTitle("💔 Favoritos sin tocar en +6 meses")
                    }
                    if (data.staleFavorites.isEmpty()) {
                        item(key = "sec_stale_fav_empty") {
                            ReviewEmptyNote("Todos tus favoritos están al día. 🎉")
                        }
                    } else {
                        itemsIndexed(
                            items = data.staleFavorites.take(sectionLimit),
                            key = { idx, e -> "sfav_${idx}_${e.item.id}" }
                        ) { _, entry ->
                            ReviewBookmarkRow(
                                entry = entry,
                                onOpenFolder = { onOpenFolder(entry.item.parentId) },
                                onDelete = { onRemoveFavorite(entry.item.url) },
                                deleteLabel = "Quitar ❤️"
                            )
                        }
                        if (data.staleFavorites.size > sectionLimit) {
                            item(key = "sec_stale_fav_more") {
                                ReviewEmptyNote("…y ${data.staleFavorites.size - sectionLimit} más.")
                            }
                        }
                    }

                    item(key = "sec_stale_rl_hdr") {
                        Spacer(modifier = Modifier.height(4.dp))
                        ReviewSectionTitle("🕐 En Leer después desde hace +3 meses")
                    }
                    if (data.staleReadLater.isEmpty()) {
                        item(key = "sec_stale_rl_empty") {
                            ReviewEmptyNote("Nada pendiente antiguo. 🎉")
                        }
                    } else {
                        itemsIndexed(
                            items = data.staleReadLater.take(sectionLimit),
                            key = { idx, e -> "srl_${idx}_${e.url}" }
                        ) { _, entry ->
                            ReviewStaleReadLaterRow(
                                entry = entry,
                                onRemove = { onRemoveReadLater(entry.url) }
                            )
                        }
                        if (data.staleReadLater.size > sectionLimit) {
                            item(key = "sec_stale_rl_more") {
                                ReviewEmptyNote("…y ${data.staleReadLater.size - sectionLimit} más.")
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
                        .testTag("review_close_btn")
                ) {
                    Text("Cerrar")
                }
            }
        }
    }
}

@Composable
private fun SummaryChip(text: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
    ) {
        Text(
            text = text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun ReviewSectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
private fun ReviewEmptyNote(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 4.dp)
    )
}

@Composable
private fun ReviewBookmarkRow(
    entry: ReviewBookmarkEntry,
    onOpenFolder: () -> Unit,
    onDelete: () -> Unit,
    deleteLabel: String = "Eliminar"
) {
    val displayTitle = NetscapeBookmarkParser.unescapeHtml(entry.item.title).ifBlank { "Sin título" }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = displayTitle,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = entry.detail,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                OutlinedButton(
                    onClick = onOpenFolder,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Carpeta", fontSize = 12.sp)
                }
                Button(
                    onClick = onDelete,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(deleteLabel, fontSize = 12.sp, color = MaterialTheme.colorScheme.onError)
                }
            }
        }
    }
}

@Composable
private fun ReviewStaleReadLaterRow(
    entry: ReadLaterItem,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = entry.title.ifBlank { entry.url },
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Añadido: ${SafeDateFormatter.format(entry.addedMs)} · ${entry.url}",
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = onRemove,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Quitar", fontSize = 12.sp, color = MaterialTheme.colorScheme.onError)
                }
            }
        }
    }
}

@Composable
private fun ReviewFolderRow(
    entry: ReviewEmptyFolderEntry,
    onOpenFolder: () -> Unit,
    onDelete: () -> Unit
) {
    val displayTitle = NetscapeBookmarkParser.unescapeHtml(entry.folder.title).ifBlank { "Sin nombre" }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = "📁 $displayTitle",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = entry.fullPath,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                OutlinedButton(
                    onClick = onOpenFolder,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Abrir", fontSize = 12.sp)
                }
                Button(
                    onClick = onDelete,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Eliminar", fontSize = 12.sp, color = MaterialTheme.colorScheme.onError)
                }
            }
        }
    }
}

@Composable
fun ShortcutsDialog(onDismiss: () -> Unit) {
    val shortcuts = listOf(
        "Abrir \"Nueva Carpeta\"" to listOf("Ctrl", "N"),
        "Mostrar esta ayuda de atajos" to listOf("Alt", "H"),
        "Abrir \"Añadir Bookmark\"" to listOf("+"),
        "Buscar o enfocar buscador" to listOf("Ctrl", "F"),
        "Guardar cambios en servidor" to listOf("Ctrl", "S"),
        "Editar tarjeta enfocada" to listOf("Ctrl", "E"),
        "Moverse entre elementos" to listOf("↑", "↓"),
        "Abrir o activar la tarjeta enfocada" to listOf("Enter"),
        "Cerrar ventanas, limpiar búsqueda o subir" to listOf("Esc")
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("shortcuts_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "⌨️ Atajos de Teclado",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                shortcuts.forEachIndexed { idx, (desc, keys) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = desc,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            keys.forEach { k ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = k,
                                        fontFamily = DmMonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (idx < shortcuts.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("shortcuts_close_btn")
                ) {
                    Text("Cerrar")
                }
            }
        }
    }
}

@Composable
fun DuplicateConfirmDialog(
    existingTitle: String,
    existingFolderPath: String,
    onConfirmSaveAnyway: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "👯 Enlace duplicado",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "Ya existe un enlace igual: «${existingTitle.ifBlank { "Sin título" }}» en la carpeta «$existingFolderPath».\n\n¿Guardar igualmente?",
                fontSize = 13.5.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmSaveAnyway,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("duplicate_confirm_save_btn")
            ) {
                Text("Guardar igualmente")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("duplicate_confirm_cancel_btn")
            ) {
                Text("Cancelar")
            }
        }
    )
}
