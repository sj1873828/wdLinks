package com.example.ui.dialogs

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.BookmarkItem
import com.example.model.WebDavConfig
import com.example.ui.theme.DmMonoFontFamily
import com.example.ui.theme.GoldStar
import com.example.ui.theme.GreenAccent
import com.example.ui.theme.LightPrimary
import com.example.ui.theme.RedAccent
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.example.model.ConfigJsonCodec
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun AddBookmarkDialog(
    initialUrl: String,
    initialTitle: String,
    allFolders: List<Pair<BookmarkItem, Int>>,
    allTags: List<String> = emptyList(),
    currentFolderId: String?,
    metadataFetcher: com.example.network.MetadataFetcher? = null,
    onDismiss: () -> Unit,
    onConfirm: (title: String, url: String, folderId: String?, newFolderName: String?, groupName: String?, tag: String?, rating: Int) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var url by remember { mutableStateOf(initialUrl) }
    var groupName by remember { mutableStateOf("") }
    var tag by remember { mutableStateOf("") }
    var rating by remember { mutableIntStateOf(0) }
    var selectedFolderId by remember { mutableStateOf(currentFolderId) }
    var newFolderName by remember { mutableStateOf("") }
    var isCreatingFolder by remember { mutableStateOf(false) }
    var folderFilter by remember { mutableStateOf("") }
    var tagDropdownExpanded by remember { mutableStateOf(false) }

    var faviconUrl by remember { mutableStateOf("") }
    var articleImageUrl by remember { mutableStateOf("") }
    var isFetchingMetadata by remember { mutableStateOf(false) }

    // Fetch rich metadata (title, favicon, article image via AllOrigins / proxy :94)
    LaunchedEffect(url) {
        val trimmed = url.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            if (metadataFetcher != null) {
                isFetchingMetadata = true
                try {
                    val meta = metadataFetcher.fetchMetadata(trimmed)
                    if (title.isBlank() || title == initialTitle || title == trimmed) {
                        if (meta.title.isNotBlank()) title = meta.title
                    }
                    if (meta.favicon.isNotBlank()) faviconUrl = meta.favicon
                    if (meta.articleImage.isNotBlank()) articleImageUrl = meta.articleImage
                } catch (_: Throwable) {
                } finally {
                    isFetchingMetadata = false
                }
            }
        }
    }

    // Auto-save countdown if URL provided directly; stops immediately on any focus/edit/interaction
    var countdown by remember { mutableIntStateOf(if (initialUrl.isNotBlank()) 5 else 0) }
    var userInteracted by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }

    val stopCountdown: () -> Unit = {
        if (!userInteracted) {
            userInteracted = true
            countdown = 0
        }
    }

    val submitSave: () -> Unit = {
        if (!submitted && url.isNotBlank()) {
            submitted = true
            val finalNewFolder = if (isCreatingFolder && newFolderName.isNotBlank()) newFolderName.trim() else null
            onConfirm(title, url, selectedFolderId, finalNewFolder, groupName, tag, rating)
        }
    }

    LaunchedEffect(countdown, userInteracted) {
        if (countdown > 0 && !userInteracted) {
            delay(1000)
            if (!userInteracted) {
                val next = countdown - 1
                countdown = next
                if (next == 0) {
                    submitSave()
                }
            }
        }
    }

    val fieldKeyModifier: Modifier = Modifier
        .onFocusChanged { focusState ->
            if (focusState.isFocused) {
                stopCountdown()
            }
        }
        .onPreviewKeyEvent { keyEvent ->
            if (keyEvent.type == KeyEventType.KeyDown) {
                if (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter) {
                    submitSave()
                    true
                } else {
                    stopCountdown()
                    false
                }
            } else {
                false
            }
        }

    val filteredTagOptions = remember(tag, allTags) {
        val q = tag.trim().removePrefix("#").lowercase()
        if (q.isBlank()) allTags.take(20)
        else allTags.filter { it.lowercase().contains(q) }.take(20)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Añadir Enlace",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (isFetchingMetadata) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }

                if (countdown > 0 && !userInteracted) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(
                                text = "Guardado automático en ${countdown}s · Toca un campo para editar",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { countdown / 5f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Rich Preview Box: Image, Favicon, Title
                if (articleImageUrl.isNotBlank() || faviconUrl.isNotBlank() || title.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            if (articleImageUrl.isNotBlank()) {
                                AsyncImage(
                                    model = articleImageUrl,
                                    contentDescription = "Vista previa",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(130.dp)
                                        .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                                )
                            }
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (faviconUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = faviconUrl,
                                        contentDescription = "Icono",
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                    )
                                } else {
                                    Text("🌐", fontSize = 18.sp)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title.ifBlank { "Cargando título..." },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 2
                                    )
                                    if (url.isNotBlank()) {
                                        Text(
                                            text = url,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; stopCountdown() },
                    label = { Text("Título") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitSave() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_bookmark_title_input")
                        .then(fieldKeyModifier)
                )

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; stopCountdown() },
                    label = { Text("URL") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitSave() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_bookmark_url_input")
                        .then(fieldKeyModifier)
                )

                // Tags selector + filter
                Box {
                    OutlinedTextField(
                        value = tag,
                        onValueChange = {
                            tag = it
                            stopCountdown()
                            if (allTags.isNotEmpty() || it.isNotBlank()) tagDropdownExpanded = true
                        },
                        label = { Text("Etiqueta (ej. #noticias)") },
                        singleLine = true,
                        trailingIcon = {
                            if (allTags.isNotEmpty()) {
                                IconButton(onClick = { tagDropdownExpanded = !tagDropdownExpanded; stopCountdown() }) {
                                    Icon(Icons.Default.Add, contentDescription = "Elegir etiqueta")
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitSave() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_bookmark_tag_input")
                            .then(fieldKeyModifier)
                    )

                    DropdownMenu(
                        expanded = tagDropdownExpanded && (filteredTagOptions.isNotEmpty() || tag.trim().removePrefix("#").isNotBlank()),
                        onDismissRequest = { tagDropdownExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        val cleanTag = tag.trim().removePrefix("#")
                        if (cleanTag.isNotBlank() && allTags.none { it.equals(cleanTag, ignoreCase = true) }) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "➕ Añadir etiqueta \"#$cleanTag\"",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = {
                                    tag = "#$cleanTag"
                                    tagDropdownExpanded = false
                                }
                            )
                        }
                        filteredTagOptions.forEach { t ->
                            DropdownMenuItem(
                                text = { Text("#$t") },
                                onClick = {
                                    tag = "#$t"
                                    tagDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it; stopCountdown() },
                    label = { Text("Grupo (opcional, ej. Finanzas)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitSave() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_bookmark_group_input")
                        .then(fieldKeyModifier)
                )

                // 5-star rating selector
                Column {
                    Text("Valoración:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        (1..5).forEach { star ->
                            IconButton(
                                onClick = {
                                    stopCountdown()
                                    rating = if (rating == star) 0 else star
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (star <= rating) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "$star estrellas",
                                    tint = GoldStar
                                )
                            }
                        }
                    }
                }

                // Folder selection + filter + inline creation
                Text("Guardar en Carpeta:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = isCreatingFolder,
                        onCheckedChange = { isCreatingFolder = it; stopCountdown() }
                    )
                    Text("Crear nueva carpeta para este enlace", fontSize = 12.sp)
                }

                if (isCreatingFolder) {
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it; stopCountdown() },
                        label = { Text("Nombre de la nueva carpeta") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitSave() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_bookmark_new_folder_input")
                            .then(fieldKeyModifier)
                    )
                } else {
                    var folderDropdownExpanded by remember { mutableStateOf(false) }
                    val currentFolderName = remember(selectedFolderId, allFolders) {
                        allFolders.find { it.first.id == selectedFolderId }?.first?.title ?: "[Inicio / Raíz]"
                    }
                    val filteredFolders = remember(allFolders, folderFilter) {
                        val q = folderFilter.trim()
                        if (q.isBlank()) allFolders
                        else allFolders.filter { it.first.title.contains(q, ignoreCase = true) }
                    }

                    OutlinedTextField(
                        value = folderFilter,
                        onValueChange = {
                            folderFilter = it
                            stopCountdown()
                            folderDropdownExpanded = true
                        },
                        label = { Text("Filtrar o crear carpeta") },
                        placeholder = { Text("Escribe para buscar o crear...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Box {
                        OutlinedButton(
                            onClick = { folderDropdownExpanded = true; stopCountdown() },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("📁 $currentFolderName", maxLines = 1)
                        }

                        DropdownMenu(
                            expanded = folderDropdownExpanded,
                            onDismissRequest = { folderDropdownExpanded = false },
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            val trimmedFilter = folderFilter.trim()
                            if (trimmedFilter.isNotBlank() && allFolders.none { it.first.title.equals(trimmedFilter, ignoreCase = true) }) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "➕ Crear carpeta \"$trimmedFilter\"",
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    onClick = {
                                        isCreatingFolder = true
                                        newFolderName = trimmedFilter
                                        folderDropdownExpanded = false
                                    }
                                )
                            }
                            if (trimmedFilter.isBlank()) {
                                DropdownMenuItem(
                                    text = { Text("📁 [Inicio / Raíz]") },
                                    onClick = {
                                        selectedFolderId = null
                                        folderDropdownExpanded = false
                                    }
                                )
                            }
                            filteredFolders.forEach { (f, depth) ->
                                DropdownMenuItem(
                                    text = { Text("${"— ".repeat(depth)}📁 ${f.title}") },
                                    onClick = {
                                        selectedFolderId = f.id
                                        folderDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_bookmark_cancel_button")
                    ) {
                        Text("Cancelar")
                    }

                    Button(
                        onClick = { submitSave() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_bookmark_save_button")
                    ) {
                        Text(if (countdown > 0 && !userInteracted) "Guardar (${countdown}s)" else "Guardar")
                    }
                }
            }
        }
    }
}

@Composable
fun NewFolderDialog(
    allFolders: List<Pair<BookmarkItem, Int>>,
    currentFolderId: String?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, parentId: String?, subName: String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var subName by remember { mutableStateOf("") }
    var selectedParentId by remember { mutableStateOf(currentFolderId) }
    var dropdownExpanded by remember { mutableStateOf(false) }

    val parentFolderName = remember(selectedParentId, allFolders) {
        allFolders.find { it.first.id == selectedParentId }?.first?.title ?: "[Inicio / Raíz]"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva Carpeta", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre de la Carpeta") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Ubicación Padre:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box {
                    OutlinedButton(
                        onClick = { dropdownExpanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("📁 $parentFolderName", maxLines = 1)
                    }

                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("📁 [Inicio / Raíz]") },
                            onClick = {
                                selectedParentId = null
                                dropdownExpanded = false
                            }
                        )
                        allFolders.forEach { (f, depth) ->
                            DropdownMenuItem(
                                text = { Text("${"— ".repeat(depth)}📁 ${f.title}") },
                                onClick = {
                                    selectedParentId = f.id
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = subName,
                    onValueChange = { subName = it },
                    label = { Text("Subdirectorio (Opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onConfirm(name, selectedParentId, subName) }
            ) {
                Text("Crear Carpeta")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun EditItemDialog(
    item: BookmarkItem,
    allFolders: List<Pair<BookmarkItem, Int>>,
    allTags: List<String> = emptyList(),
    initialRating: Int,
    onDismiss: () -> Unit,
    onConfirm: (title: String, url: String, rating: Int, parentId: String?, rawTags: String?) -> Unit
) {
    val parsedParts = remember(item.id, item.title, item.isFolder) {
        if (!item.isFolder && item.title.contains("::")) {
            val idx = item.title.indexOf("::")
            item.title.substring(0, idx).trim() to item.title.substring(idx + 2).trim()
        } else {
            "" to item.title
        }
    }

    var groupName by remember { mutableStateOf(parsedParts.first) }
    var title by remember { mutableStateOf(parsedParts.second) }
    var tagFilter by remember { mutableStateOf("") }
    var tagDropdownExpanded by remember { mutableStateOf(false) }
    var rawTags by remember { mutableStateOf(item.rawTags) }
    var url by remember { mutableStateOf(item.url) }
    var rating by remember { mutableIntStateOf(initialRating) }
    var selectedParentId by remember { mutableStateOf(item.parentId) }
    var dropdownExpanded by remember { mutableStateOf(false) }

    val excludedIds = remember(item) {
        if (!item.isFolder) emptySet()
        else {
            val out = mutableSetOf<String>()
            fun collect(node: BookmarkItem) {
                out.add(node.id)
                node.children.forEach { if (it.isFolder) collect(it) }
            }
            collect(item)
            out
        }
    }

    val parentFolderName = remember(selectedParentId, allFolders) {
        allFolders.find { it.first.id == selectedParentId }?.first?.title ?: "[Inicio / Raíz]"
    }

    val filteredTags = remember(tagFilter, allTags) {
        val q = tagFilter.trim().removePrefix("#").lowercase()
        if (q.isBlank()) allTags.take(20) else allTags.filter { it.lowercase().contains(q) }.take(20)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (item.isFolder) "Editar Carpeta" else "Editar Enlace", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!item.isFolder) {
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = { Text("Grupo (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Título") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (!item.isFolder) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Tag picker appending #tag to title
                    Box {
                        OutlinedTextField(
                            value = tagFilter,
                            onValueChange = {
                                tagFilter = it
                                tagDropdownExpanded = true
                            },
                            label = { Text("Añadir etiqueta (#tag)") },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(onClick = { tagDropdownExpanded = !tagDropdownExpanded }) {
                                    Icon(Icons.Default.Add, contentDescription = "Añadir etiqueta")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        DropdownMenu(
                            expanded = tagDropdownExpanded && (filteredTags.isNotEmpty() || tagFilter.trim().removePrefix("#").isNotBlank()),
                            onDismissRequest = { tagDropdownExpanded = false },
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            val cleanTag = tagFilter.trim().removePrefix("#")
                            if (cleanTag.isNotBlank() && allTags.none { it.equals(cleanTag, ignoreCase = true) }) {
                                DropdownMenuItem(
                                    text = { Text("➕ Añadir \"#$cleanTag\"", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) },
                                    onClick = {
                                        if (!title.contains("#$cleanTag", ignoreCase = true)) {
                                            title = "$title #$cleanTag".trim()
                                        }
                                        tagFilter = ""
                                        tagDropdownExpanded = false
                                    }
                                )
                            }
                            filteredTags.forEach { t ->
                                DropdownMenuItem(
                                    text = { Text("#$t") },
                                    onClick = {
                                        if (!title.contains("#$t", ignoreCase = true)) {
                                            title = "$title #$t".trim()
                                        }
                                        tagFilter = ""
                                        tagDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = rawTags,
                        onValueChange = { rawTags = it },
                        label = { Text("Etiquetas Netscape (TAGS)") },
                        placeholder = { Text("tag1,tag2") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Rating stars
                    Text("Puntuación:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        (1..5).forEach { star ->
                            IconButton(
                                onClick = { rating = if (rating == star) 0 else star },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = if (star <= rating) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "$star estrellas",
                                    tint = GoldStar
                                )
                            }
                        }
                    }
                }

                Text("Ubicación / Carpeta:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box {
                    OutlinedButton(
                        onClick = { dropdownExpanded = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("📁 $parentFolderName", maxLines = 1)
                    }

                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        DropdownMenuItem(
                            text = { Text("📁 [Inicio / Raíz]") },
                            onClick = {
                                selectedParentId = null
                                dropdownExpanded = false
                            }
                        )
                        allFolders.filter { !excludedIds.contains(it.first.id) }.forEach { (f, depth) ->
                            DropdownMenuItem(
                                text = { Text("${"— ".repeat(depth)}📁 ${f.title}") },
                                onClick = {
                                    selectedParentId = f.id
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        if (item.isFolder) {
                            onConfirm(title.trim(), "", 0, selectedParentId, null)
                        } else {
                            val cleanTagToken = tagFilter.trim().let {
                                val bare = it.removePrefix("#").trim()
                                if (bare.isNotBlank()) "#$bare" else ""
                            }
                            val titleWithPendingTag = if (cleanTagToken.isNotBlank() && !title.contains(cleanTagToken, ignoreCase = true)) {
                                "${title.trim()} $cleanTagToken"
                            } else title.trim()
                            val finalTitle = if (groupName.isNotBlank()) {
                                "${groupName.trim()} :: $titleWithPendingTag"
                            } else titleWithPendingTag
                            onConfirm(finalTitle, url.trim(), rating, selectedParentId, rawTags.trim())
                        }
                    }
                }
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun SettingsDialog(
    config: WebDavConfig,
    onDismiss: () -> Unit,
    onSaveConfig: (WebDavConfig) -> Unit,
    onOpenFiles: () -> Unit,
    onOpenEncryption: () -> Unit,
    onSelectFile: (String) -> Unit,
    onOpenAppearance: () -> Unit = {}
) {
    var baseUrl by remember { mutableStateOf(config.baseUrl) }
    var user by remember { mutableStateOf(config.username) }
    var pass by remember { mutableStateOf(config.password) }
    var activeFile by remember { mutableStateOf(config.activeFile) }
    var autoUpload by remember { mutableStateOf(config.autoUpload) }
    var useProxy by remember { mutableStateOf(config.useProxy) }
    var proxyType by remember { mutableStateOf(config.proxyType) }
    var proxyUrl by remember { mutableStateOf(config.proxyUrl) }
    var openWithNewPipe by remember { mutableStateOf(config.openWithNewPipe) }
    var clipboardMonitor by remember { mutableStateOf(config.clipboardMonitorEnabled) }
    var viewMode by remember { mutableStateOf(config.viewMode) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Configuración wdLinks", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }

                // Checked/pinned files appearing right above WebDAV & Proxy config
                if (config.pinnedFiles.isNotEmpty()) {
                    Text("ARCHIVOS SELECCIONADOS:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LightPrimary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        config.pinnedFiles.forEach { pFile ->
                            val isAct = pFile.equals(config.activeFile, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isAct) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = if (isAct) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier.clickable {
                                    onSelectFile(pFile)
                                    onDismiss()
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("📄", fontSize = 12.sp)
                                    Text(pFile, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                }

                // WebDAV settings
                Text("SERVIDOR WEBDAV", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LightPrimary)

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("URL WebDAV") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = user,
                    onValueChange = { user = it },
                    label = { Text("Usuario WebDAV") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text("Contraseña WebDAV") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = onOpenFiles,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("📄 Archivo Activo: $activeFile")
                }

                OutlinedButton(
                    onClick = onOpenEncryption,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("🔐 Cifrado Floccus (AES-256)")
                }

                // Proxy AllOrigins / Local
                Spacer(modifier = Modifier.height(4.dp))
                Text("CONFIGURACIÓN DE PROXY", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LightPrimary)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Usar Proxy para títulos e imágenes", fontSize = 13.sp)
                    Switch(checked = useProxy, onCheckedChange = { useProxy = it })
                }

                if (useProxy) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = proxyType == "allorigins", onClick = { proxyType = "allorigins" })
                        Text("Proxy AllOrigins (allorigins.win)", fontSize = 12.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = proxyType == "local", onClick = { proxyType = "local" })
                        Text("Proxy Local (192.168.1.116:94)", fontSize = 12.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = proxyType == "custom", onClick = { proxyType = "custom" })
                        Text("Proxy Personalizado", fontSize = 12.sp)
                    }

                    if (proxyType == "custom") {
                        OutlinedTextField(
                            value = proxyUrl,
                            onValueChange = { proxyUrl = it },
                            label = { Text("URL del Proxy") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Appearance shortcut button
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenAppearance()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("🎨 Apariencia (Texto, Iconos, Colores)")
                }

                // Features
                Spacer(modifier = Modifier.height(4.dp))
                Text("AUTOMATIZACIÓN Y SISTEMA", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LightPrimary)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-subida al servidor (2s)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Sube automáticamente a WebDAV 2s tras agregar enlaces", fontSize = 10.sp, color = Color.Gray)
                    }
                    Switch(checked = autoUpload, onCheckedChange = { autoUpload = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Notificación persistente y Portapapeles", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Guarda enlaces copiados desde cualquier aplicación", fontSize = 10.sp, color = Color.Gray)
                    }
                    Switch(checked = clipboardMonitor, onCheckedChange = { clipboardMonitor = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Reproducir con NewPipe", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Abre vídeos de YouTube directamente en NewPipe", fontSize = 10.sp, color = Color.Gray)
                    }
                    Switch(checked = openWithNewPipe, onCheckedChange = { openWithNewPipe = it })
                }

                // View Mode
                Text("VISTA DE MARCADORES", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LightPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("list" to "Lista", "articles" to "Artículos", "moodboard" to "Moodboard").forEach { (vKey, vLabel) ->
                        OutlinedButton(
                            onClick = { viewMode = vKey },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (viewMode == vKey) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(vLabel, fontSize = 11.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Diagnostic Logs section
                val context = LocalContext.current
                val isLogsEnabled by com.example.diagnostics.AppDiagnostics.isLoggingEnabled.collectAsState()
                var showClearLogsConfirmDialog by remember { mutableStateOf(false) }
                var logActionToast by remember { mutableStateOf<String?>(null) }
                var logFileSizeBytes by remember(isLogsEnabled) {
                    mutableStateOf(com.example.diagnostics.AppDiagnostics.getLogFileSizeBytes())
                }

                // JSON Export / Import state
                var showExportJsonDialog by remember { mutableStateOf(false) }
                var exportedJsonPreview by remember { mutableStateOf("") }
                var showImportJsonDialog by remember { mutableStateOf(false) }
                var importJsonInput by remember { mutableStateOf("") }
                var importJsonError by remember { mutableStateOf<String?>(null) }
                var jsonActionStatus by remember { mutableStateOf<String?>(null) }

                Text("DIAGNÓSTICO Y REGISTRO", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LightPrimary)

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Habilitar logs", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (isLogsEnabled) {
                                        "Activo: Guarda errores, excepciones no controladas, stack traces y eventos en archivo privado (sin contraseñas ni tokens). Al desactivar y reactivar, continúa el historial (máx. 512 KB) hasta que lo borres."
                                    } else {
                                        "Desactivado: No se escriben registros en disco. Si vuelves a habilitarlo, continuará desde los registros previos si no los has borrado."
                                    },
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isLogsEnabled,
                                onCheckedChange = { enabled ->
                                    com.example.diagnostics.AppDiagnostics.setLoggingEnabled(enabled)
                                    logFileSizeBytes = com.example.diagnostics.AppDiagnostics.getLogFileSizeBytes()
                                    logActionToast = if (enabled) {
                                        "Logs de diagnóstico habilitados (continúa historial existente)"
                                    } else {
                                        "Logs deshabilitados: no se escribirán nuevos registros"
                                    }
                                },
                                modifier = Modifier.testTag("enable_logs_switch")
                            )
                        }

                        Text(
                            text = if (logFileSizeBytes <= 0L) {
                                "Estado del archivo: Sin registros guardados"
                            } else {
                                val kb = (logFileSizeBytes / 1024.0)
                                String.format(java.util.Locale.US, "Archivo privado: %.1f KB / 512 KB máx.", kb)
                            },
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )

                        if (logActionToast != null) {
                            Text(
                                text = logActionToast ?: "",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val logs = com.example.diagnostics.AppDiagnostics.getLogs()
                                    if (logs.isBlank()) {
                                        val msg = "No hay logs guardados para copiar."
                                        logActionToast = msg
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    } else {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val clip = ClipData.newPlainText("wdLinks Diagnostic Logs", logs)
                                        clipboard.setPrimaryClip(clip)
                                        val lineCount = logs.lines().size
                                        val msg = "Logs copiados al portapapeles ($lineCount líneas)."
                                        logActionToast = msg
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("copy_logs_btn"),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("📋 Copiar logs", fontSize = 12.sp)
                            }

                            OutlinedButton(
                                onClick = { showClearLogsConfirmDialog = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("clear_logs_btn"),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RedAccent)
                            ) {
                                Text("🗑️ Borrar logs", fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (showClearLogsConfirmDialog) {
                    AlertDialog(
                        onDismissRequest = { showClearLogsConfirmDialog = false },
                        title = { Text("¿Borrar logs de diagnóstico?") },
                        text = {
                            Text("Esta acción eliminará el archivo privado de logs para empezar desde cero. ¿Deseas continuar?")
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val success = com.example.diagnostics.AppDiagnostics.clearLogs()
                                    logFileSizeBytes = com.example.diagnostics.AppDiagnostics.getLogFileSizeBytes()
                                    val msg = if (success) "Logs borrados: archivo reiniciado desde cero." else "Error al borrar el archivo de logs."
                                    logActionToast = msg
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    showClearLogsConfirmDialog = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RedAccent)
                            ) {
                                Text("Borrar")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showClearLogsConfirmDialog = false }) {
                                Text("Cancelar")
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Exportar / Importar Parámetros JSON
                Text("PARÁMETROS DE LA APLICACIÓN (JSON)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LightPrimary)

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Exporta todos tus parámetros en formato .json (copiándolos automáticamente al portapapeles) o impórtalos pegando un JSON válido.",
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (jsonActionStatus != null) {
                            Text(
                                text = jsonActionStatus ?: "",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val currentSnapshot = config.copy(
                                        baseUrl = baseUrl,
                                        username = user,
                                        password = pass,
                                        activeFile = activeFile,
                                        autoUpload = autoUpload,
                                        useProxy = useProxy,
                                        proxyType = proxyType,
                                        proxyUrl = proxyUrl,
                                        openWithNewPipe = openWithNewPipe,
                                        clipboardMonitorEnabled = clipboardMonitor,
                                        viewMode = viewMode
                                    )
                                    val jsonText = ConfigJsonCodec.exportToJson(
                                        config = currentSnapshot,
                                        diagnosticsLoggingEnabled = isLogsEnabled
                                    )
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("wdLinks Config JSON", jsonText))
                                    exportedJsonPreview = jsonText
                                    showExportJsonDialog = true
                                    jsonActionStatus = "JSON exportado y copiado al portapapeles."
                                    Toast.makeText(context, "Parámetros exportados y copiados al portapapeles", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_config_json_btn"),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("📤 Exportar JSON", fontSize = 12.sp)
                            }

                            OutlinedButton(
                                onClick = {
                                    importJsonError = null
                                    showImportJsonDialog = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("import_config_json_btn"),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("📥 Importar JSON", fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (showExportJsonDialog) {
                    AlertDialog(
                        onDismissRequest = { showExportJsonDialog = false },
                        title = { Text("📤 Parámetros exportados (.json)", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "El contenido JSON se ha copiado automáticamente al portapapeles.",
                                    fontSize = 12.sp,
                                    color = GreenAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 260.dp)
                                ) {
                                    Text(
                                        text = exportedJsonPreview,
                                        fontFamily = DmMonoFontFamily,
                                        fontSize = 11.sp,
                                        modifier = Modifier
                                            .padding(10.dp)
                                            .verticalScroll(rememberScrollState())
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    exportConfigJsonFile(context, exportedJsonPreview)
                                }
                            ) {
                                Text("Guardar / Compartir .json")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showExportJsonDialog = false }) {
                                Text("Cerrar")
                            }
                        }
                    )
                }

                if (showImportJsonDialog) {
                    AlertDialog(
                        onDismissRequest = { showImportJsonDialog = false },
                        title = { Text("📥 Importar parámetros JSON", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Pega el contenido JSON:",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            val clip = cm.primaryClip
                                            val clipText = if (clip != null && clip.itemCount > 0) {
                                                clip.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                            } else ""
                                            if (clipText.isNotBlank()) {
                                                importJsonInput = clipText
                                                importJsonError = null
                                            } else {
                                                importJsonError = "El portapapeles está vacío."
                                            }
                                        }
                                    ) {
                                        Text("Pegar", fontSize = 12.sp)
                                    }
                                }

                                OutlinedTextField(
                                    value = importJsonInput,
                                    onValueChange = {
                                        importJsonInput = it
                                        importJsonError = null
                                    },
                                    placeholder = { Text("{\n  \"baseUrl\": \"...\",\n  \"autoUpload\": true\n}") },
                                    minLines = 6,
                                    maxLines = 10,
                                    textStyle = androidx.compose.ui.text.TextStyle(
                                        fontFamily = DmMonoFontFamily,
                                        fontSize = 11.5.sp
                                    ),
                                    isError = importJsonError != null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("import_config_json_input")
                                )

                                if (importJsonError != null) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = RedAccent.copy(alpha = 0.12f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = importJsonError ?: "",
                                            color = RedAccent,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    val result = ConfigJsonCodec.importFromJson(
                                        rawJson = importJsonInput,
                                        currentConfig = config
                                    )
                                    if (result.isFailure) {
                                        importJsonError = result.exceptionOrNull()?.message
                                            ?: "El JSON no es válido o tiene una estructura incompatible."
                                    } else {
                                        val imported = result.getOrThrow()
                                        val newCfg = imported.config
                                        baseUrl = newCfg.baseUrl
                                        user = newCfg.username
                                        pass = newCfg.password
                                        activeFile = newCfg.activeFile
                                        autoUpload = newCfg.autoUpload
                                        useProxy = newCfg.useProxy
                                        proxyType = newCfg.proxyType
                                        proxyUrl = newCfg.proxyUrl
                                        openWithNewPipe = newCfg.openWithNewPipe
                                        clipboardMonitor = newCfg.clipboardMonitorEnabled
                                        viewMode = newCfg.viewMode

                                        imported.diagnosticsLoggingEnabled?.let { diagEnabled ->
                                            com.example.diagnostics.AppDiagnostics.setLoggingEnabled(diagEnabled)
                                            logFileSizeBytes = com.example.diagnostics.AppDiagnostics.getLogFileSizeBytes()
                                        }

                                        onSaveConfig(newCfg)
                                        showImportJsonDialog = false
                                        importJsonError = null
                                        val okMsg = "Importación completada (${imported.importedCount} parámetros cargados)."
                                        jsonActionStatus = okMsg
                                        Toast.makeText(context, okMsg, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.testTag("confirm_import_config_json_btn")
                            ) {
                                Text("Importar")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showImportJsonDialog = false }) {
                                Text("Cancelar")
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = {
                        val updated = config.copy(
                            baseUrl = baseUrl,
                            username = user,
                            password = pass,
                            activeFile = activeFile,
                            autoUpload = autoUpload,
                            useProxy = useProxy,
                            proxyType = proxyType,
                            proxyUrl = proxyUrl,
                            openWithNewPipe = openWithNewPipe,
                            clipboardMonitorEnabled = clipboardMonitor,
                            viewMode = viewMode
                        )
                        onSaveConfig(updated)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Guardar Configuración")
                }
            }
        }
    }
}

private fun exportConfigJsonFile(context: Context, jsonContent: String) {
    try {
        val cacheDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val exportFile = File(cacheDir, "wdlinks_config.json")
        exportFile.writeText(jsonContent, Charsets.UTF_8)

        val uri = try {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", exportFile)
        } catch (_: Throwable) {
            null
        }

        val shareIntent = if (uri != null) {
            Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, jsonContent)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, jsonContent)
            }
        }
        context.startActivity(Intent.createChooser(shareIntent, "Exportar parámetros JSON"))
    } catch (_: Throwable) {
        val fallbackIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, jsonContent)
        }
        context.startActivity(Intent.createChooser(fallbackIntent, "Exportar parámetros JSON"))
    }
}

@Composable
fun PasswordAuthDialog(
    activeFile: String,
    hasBiometricRegistered: Boolean,
    onBiometricClick: () -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (pass: String, salt: String, saveBiometric: Boolean) -> Unit
) {
    var pass by remember { mutableStateOf("") }
    var salt by remember { mutableStateOf(activeFile) }
    var saveBiometric by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = LightPrimary)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Archivo Cifrado (Floccus)", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "El archivo '$activeFile' está protegido con AES-256-GCM. Introduce tu contraseña:",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (hasBiometricRegistered) {
                    OutlinedButton(
                        onClick = onBiometricClick,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f))
                    ) {
                        Text("🖐️ Desbloquear con Huella Digital", fontWeight = FontWeight.Bold)
                    }
                    Text("O introduce tu contraseña:", fontSize = 11.sp, color = Color.Gray)
                }

                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text("Contraseña") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = salt,
                    onValueChange = { salt = it },
                    label = { Text("Salt") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = saveBiometric,
                        onCheckedChange = { saveBiometric = it }
                    )
                    Text("Registrar huella para descifrar automáticamente", fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(onClick = { if (pass.isNotBlank()) onSubmit(pass, salt, saveBiometric) }) {
                Text("Desbloquear")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun FilesSelectorDialog(
    activeFile: String,
    filesList: List<String>,
    pinnedFiles: List<String>,
    onTogglePinFile: (String) -> Unit,
    onDismiss: () -> Unit,
    onSelectFile: (String) -> Unit
) {
    var customPath by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(8.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Archivos de Bookmarks", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Cerrar") }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("ARCHIVO ACTIVO:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "📄 $activeFile",
                        fontFamily = DmMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("ARCHIVOS EN EL SERVIDOR WEBDAV:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filesList) { file ->
                        val isActive = file.equals(activeFile, ignoreCase = true)
                        val isPinned = pinnedFiles.contains(file)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (isActive) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectFile(file)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Checkbox(
                                        checked = isPinned,
                                        onCheckedChange = { onTogglePinFile(file) }
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (file.contains("enc", ignoreCase = true)) "🔒" else "📄", fontSize = 16.sp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = file,
                                        fontFamily = DmMonoFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        maxLines = 1
                                    )
                                }
                                if (isActive) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primary
                                    ) {
                                        Text("Activo", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("ABRIR ARCHIVO / RUTA PERSONALIZADA:", fontSize = 10.sp, color = Color.Gray)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = customPath,
                        onValueChange = { customPath = it },
                        placeholder = { Text("ej. bookmarks2.html") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (customPath.isNotBlank()) {
                                onSelectFile(customPath)
                                onDismiss()
                            }
                        }
                    ) {
                        Text("Abrir")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("Cerrar")
                }
            }
        }
    }
}



@Composable
fun MoveSelectedDialog(
    allFolders: List<Pair<BookmarkItem, Int>>,
    onDismiss: () -> Unit,
    onFolderSelect: (String?) -> Unit
) {
    var filter by remember { mutableStateOf("") }
    val filteredFolders = remember(filter, allFolders) {
        if (filter.isBlank()) allFolders else allFolders.filter { it.first.title.contains(filter, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mover a Carpeta", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text("Buscar carpeta de destino...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onFolderSelect(null); onDismiss() }
                        ) {
                            Text("📁 [Mover a Inicio / Raíz]", modifier = Modifier.padding(10.dp), fontWeight = FontWeight.Bold)
                        }
                    }

                    items(filteredFolders) { (folder, depth) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onFolderSelect(folder.id); onDismiss() }
                        ) {
                            Text(
                                "${"— ".repeat(depth)}📁 ${folder.title}",
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}



@Composable
fun AppearanceDialog(
    config: WebDavConfig,
    onDismiss: () -> Unit,
    onSaveConfig: (WebDavConfig) -> Unit
) {
    var fontSizePx by remember { mutableStateOf(config.fontSizePx.toFloat()) }
    var iconSizeDp by remember { mutableStateOf(config.iconSizeDp.toFloat()) }
    var selectedColor by remember { mutableStateOf(config.themeColor) }
    var darkModeOption by remember { mutableStateOf(config.isDarkMode) }
    var amoledDark by remember { mutableStateOf(config.amoledDark) }

    val colorOptions = listOf(
        Triple("blue", "Azul Clásico", Color(0xFF007AFF)),
        Triple("teal", "Turquesa", Color(0xFF2CA9BC)),
        Triple("green", "Esmeralda", Color(0xFF10B981)),
        Triple("purple", "Púrpura", Color(0xFF8B5CF6)),
        Triple("orange", "Ámbar", Color(0xFFFF9500)),
        Triple("red", "Carmín", Color(0xFFFF3B30)),
        Triple("graphite", "Grafito", Color(0xFF475569))
    )

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🎨 Personalizar Apariencia", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }

                // 1. Text size slider
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TAMAÑO DEL TEXTO", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${fontSizePx.toInt()} px",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Slider(
                        value = fontSizePx,
                        onValueChange = { fontSizePx = it },
                        valueRange = 12f..24f,
                        steps = 11,
                        modifier = Modifier.fillMaxWidth()
                    )
                    // Live preview of text size
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "Vista previa del enlace",
                                fontSize = fontSizePx.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = "https://ejemplo.com/articulo-tecnologia",
                                fontSize = (fontSizePx - 4).coerceAtLeast(10f).sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                // 2. Icon size slider
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TAMAÑO DE LOS ICONOS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${iconSizeDp.toInt()} dp",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Slider(
                        value = iconSizeDp,
                        onValueChange = { iconSizeDp = it },
                        valueRange = 16f..36f,
                        steps = 9,
                        modifier = Modifier.fillMaxWidth()
                    )
                    // Live preview of icon size
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(iconSizeDp.dp))
                            Icon(Icons.Default.Star, contentDescription = null, tint = GoldStar, modifier = Modifier.size(iconSizeDp.dp))
                            Icon(Icons.Default.Check, contentDescription = null, tint = GreenAccent, modifier = Modifier.size(iconSizeDp.dp))
                            Icon(Icons.Default.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(iconSizeDp.dp))
                        }
                    }
                }

                // 3. Theme color selector
                Column {
                    Text("COLOR PRINCIPAL DE LA APP", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        colorOptions.forEach { (colorKey, colorLabel, colorVal) ->
                            val isSel = selectedColor.equals(colorKey, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSel) colorVal.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                border = if (isSel) androidx.compose.foundation.BorderStroke(2.dp, colorVal) else null,
                                modifier = Modifier.clickable { selectedColor = colorKey }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .background(colorVal, shape = RoundedCornerShape(7.dp))
                                    )
                                    Text(
                                        text = colorLabel,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Dark mode & AMOLED
                Column {
                    Text("TEMA Y FONDO", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = darkModeOption == null, onClick = { darkModeOption = null })
                            Text("Sistema", fontSize = 12.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = darkModeOption == false, onClick = { darkModeOption = false })
                            Text("Claro", fontSize = 12.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = darkModeOption == true, onClick = { darkModeOption = true })
                            Text("Oscuro", fontSize = 12.sp)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Negro Puro AMOLED", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("Fondos 100% negros para pantallas OLED", fontSize = 10.sp, color = Color.Gray)
                        }
                        Switch(checked = amoledDark, onCheckedChange = { amoledDark = it })
                    }
                }

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(
                        onClick = {
                            fontSizePx = 15f
                            iconSizeDp = 22f
                            selectedColor = "blue"
                            darkModeOption = null
                            amoledDark = false
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Restablecer", fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            val updated = config.copy(
                                fontSizePx = fontSizePx.toInt(),
                                iconSizeDp = iconSizeDp.toInt(),
                                themeColor = selectedColor,
                                isDarkMode = darkModeOption,
                                amoledDark = amoledDark
                            )
                            onSaveConfig(updated)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Guardar Ajustes", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun GroupSelectedDialog(
    selectedCount: Int,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var groupName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🗂️ Agrupar / Desagrupar", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Aplica a $selectedCount elemento(s) seleccionado(s):",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = groupName,
                    onValueChange = { groupName = it },
                    label = { Text("Nombre del grupo") },
                    placeholder = { Text("Ej. Series (o vacío para desagrupar)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Nota: Si dejas el campo en blanco, se eliminarán los grupos asignados a los seleccionados.",
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(groupName); onDismiss() }) {
                Text(if (groupName.isBlank()) "Desagrupar" else "Agrupar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun DeleteConfirmDialog(
    selectedCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🗑️ Confirmar Eliminación", fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "¿Estás seguro de eliminar los $selectedCount elemento(s) seleccionado(s)? Esta acción eliminará los enlaces, carpetas o grupos y sus estadísticas asociadas.",
                fontSize = 13.sp
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = RedAccent)
            ) {
                Text("Eliminar", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
