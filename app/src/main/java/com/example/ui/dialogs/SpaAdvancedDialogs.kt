package com.example.ui.dialogs

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.BookmarkRepository
import com.example.model.BookmarkItem
import com.example.ui.ImportProgressState
import com.example.ui.theme.DmMonoFontFamily
import com.example.ui.theme.GreenAccent
import kotlinx.coroutines.launch

@Composable
fun QuickMoveDialog(
    itemTitle: String,
    currentParentId: String?,
    allFoldersWithPath: List<BookmarkRepository.FolderWithPath>,
    excludedFolderIds: Set<String>,
    onDismiss: () -> Unit,
    onConfirmMove: (String?) -> Unit
) {
    var filter by remember { mutableStateOf("") }

    val availableFolders = remember(allFoldersWithPath, filter, excludedFolderIds) {
        val q = filter.trim()
        allFoldersWithPath.filter { f ->
            !excludedFolderIds.contains(f.folder.id) &&
                (q.isBlank() || f.fullPath.contains(q, ignoreCase = true) || f.folder.title.contains(q, ignoreCase = true))
        }
    }

    val confirmFirstValid: () -> Unit = {
        val firstValid = availableFolders.firstOrNull { it.folder.id != currentParentId }
        if (firstValid != null) {
            onConfirmMove(firstValid.folder.id)
            onDismiss()
        } else if (filter.isBlank() && currentParentId != null) {
            onConfirmMove(null)
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("📂 Mover a Carpeta", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(
                    text = itemTitle,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text("Filtrar carpeta destino...") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { confirmFirstValid() },
                        onDone = { confirmFirstValid() }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                confirmFirstValid()
                                true
                            } else false
                        }
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (filter.isBlank() || "inicio".contains(filter, ignoreCase = true) || "raiz".contains(filter, ignoreCase = true)) {
                        item(key = "root") {
                            val isCurrent = currentParentId == null
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(if (isCurrent) 0.55f else 1f)
                                    .clickable(enabled = !isCurrent) {
                                        onConfirmMove(null)
                                        onDismiss()
                                    }
                            ) {
                                Text(
                                    text = if (isCurrent) "📁 [Inicio / Raíz] (actual)" else "📁 [Inicio / Raíz]",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }

                    items(availableFolders, key = { it.folder.id }) { f ->
                        val isCurrent = f.folder.id == currentParentId
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (isCurrent) 0.55f else 1f)
                                .clickable(enabled = !isCurrent) {
                                    onConfirmMove(f.folder.id)
                                    onDismiss()
                                }
                        ) {
                            Text(
                                text = if (isCurrent) "📁 ${f.fullPath} (actual)" else "📁 ${f.fullPath}",
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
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
fun EncryptionManagerDialog(
    activeFile: String,
    isEncryptedLocally: Boolean,
    currentSalt: String,
    onDismiss: () -> Unit,
    onInspectRaw: suspend () -> Result<BookmarkRepository.RawFileInspection>,
    onApplyEncryption: (encrypt: Boolean, pass: String, salt: String) -> Unit
) {
    var pass by remember { mutableStateOf("") }
    var salt by remember { mutableStateOf(currentSalt.ifBlank { activeFile }) }
    var inspectionResult by remember { mutableStateOf<BookmarkRepository.RawFileInspection?>(null) }
    var inspectLoading by remember { mutableStateOf(false) }
    var inspectError by remember { mutableStateOf<String?>(null) }
    var showDecryptConfirm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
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
                    Text("🔐 Cifrado Floccus (AES-256)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }

                // Status banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isEncryptedLocally) GreenAccent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, if (isEncryptedLocally) GreenAccent else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isEncryptedLocally) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = null,
                            tint = if (isEncryptedLocally) GreenAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column {
                            Text(
                                text = if (isEncryptedLocally) "🔒 CIFRADO ACTIVO" else "🔓 TEXTO PLANO",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                color = if (isEncryptedLocally) GreenAccent else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Archivo: $activeFile",
                                fontFamily = DmMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = pass,
                    onValueChange = { pass = it },
                    label = { Text(if (isEncryptedLocally) "Nueva contraseña (Passphrase)" else "Contraseña de cifrado") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = salt,
                    onValueChange = { salt = it },
                    label = { Text("Salt (por defecto nombre de archivo)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = { onApplyEncryption(true, pass, salt) },
                    enabled = pass.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isEncryptedLocally) "Actualizar Contraseña y Cifrar" else "🔐 Cifrar y Guardar")
                }

                OutlinedButton(
                    onClick = {
                        inspectLoading = true
                        inspectError = null
                        scope.launch {
                            val res = onInspectRaw()
                            inspectLoading = false
                            if (res.isSuccess) inspectionResult = res.getOrNull()
                            else inspectError = res.exceptionOrNull()?.message ?: "Error al inspeccionar"
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (inspectLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("👁️ Inspeccionar Raw en Servidor")
                }

                if (inspectError != null) {
                    Text(inspectError ?: "", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }

                if (isEncryptedLocally) {
                    OutlinedButton(
                        onClick = { showDecryptConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Descifrar Permanentemente")
                    }
                }
            }
        }
    }

    if (showDecryptConfirm) {
        AlertDialog(
            onDismissRequest = { showDecryptConfirm = false },
            title = { Text("Descifrar Permanentemente") },
            text = { Text("El archivo '$activeFile' se subirá en texto plano Netscape HTML sin cifrado. ¿Continuar?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDecryptConfirm = false
                        onApplyEncryption(false, "", "")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Sí, descifrar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDecryptConfirm = false }) { Text("Cancelar") }
            }
        )
    }

    inspectionResult?.let { insp ->
        AlertDialog(
            onDismissRequest = { inspectionResult = null },
            title = {
                Text(
                    text = if (insp.isEncryptedOnServer) "🔒 Raw: Cifrado Floccus (${insp.totalChars} chars)"
                    else "📄 Raw: Texto Plano (${insp.totalChars} chars)",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    Text(
                        text = insp.rawPreview,
                        fontFamily = DmMonoFontFamily,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .padding(10.dp)
                            .verticalScroll(rememberScrollState())
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectionResult = null }) { Text("Cerrar") }
            }
        )
    }
}

@Composable
fun ImportLinksDialog(
    allFolders: List<Pair<BookmarkItem, Int>>,
    currentFolderId: String?,
    progressState: ImportProgressState,
    onDismiss: () -> Unit,
    onStartImport: (urlsText: String, targetFolderId: String?, newFolderName: String?) -> Unit
) {
    var urlsText by remember { mutableStateOf("") }
    var newFolderName by remember { mutableStateOf("") }
    var selectedFolderId by remember { mutableStateOf(currentFolderId) }
    var dropdownExpanded by remember { mutableStateOf(false) }

    val selectedFolderName = remember(selectedFolderId, allFolders) {
        allFolders.find { it.first.id == selectedFolderId }?.first?.title ?: "[Inicio / Raíz]"
    }

    Dialog(onDismissRequest = { if (!progressState.isImporting) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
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
                    Text("📥 Importar Links", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    if (!progressState.isImporting) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Cerrar")
                        }
                    }
                }

                OutlinedTextField(
                    value = urlsText,
                    onValueChange = { urlsText = it },
                    label = { Text("Lista de URLs (una por línea)") },
                    placeholder = { Text("https://ejemplo.com\nhttps://otro.com") },
                    enabled = !progressState.isImporting,
                    minLines = 5,
                    maxLines = 9,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Nueva Carpeta (opcional)") },
                    enabled = !progressState.isImporting,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (newFolderName.isBlank()) {
                    Text("Carpeta de destino:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box {
                        OutlinedButton(
                            onClick = { if (!progressState.isImporting) dropdownExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("📁 $selectedFolderName", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        androidx.compose.material3.DropdownMenu(
                            expanded = dropdownExpanded,
                            onDismissRequest = { dropdownExpanded = false },
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("📁 [Inicio / Raíz]") },
                                onClick = {
                                    selectedFolderId = null
                                    dropdownExpanded = false
                                }
                            )
                            allFolders.forEach { (f, depth) ->
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text("${"— ".repeat(depth)}📁 ${f.title}") },
                                    onClick = {
                                        selectedFolderId = f.id
                                        dropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                if (progressState.isImporting) {
                    val fraction = if (progressState.total > 0) progressState.current.toFloat() / progressState.total else 0f
                    val pct = (fraction * 100).toInt()
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Importando ${progressState.current}/${progressState.total} ($pct%)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                            if (progressState.currentUrl.isNotBlank()) {
                                Text(
                                    text = progressState.currentUrl,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !progressState.isImporting,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = { onStartImport(urlsText, selectedFolderId, newFolderName.trim().ifBlank { null }) },
                        enabled = !progressState.isImporting && urlsText.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Importar")
                    }
                }
            }
        }
    }
}

@Composable
fun ExtensionsDialog(
    extensions: List<Pair<String, String>>,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onOpenExtension: (String) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .padding(4.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🧩 Extensiones (*_EXT.html)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (extensions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No se encontraron archivos *_EXT.html en WebDAV.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(extensions, key = { it.first }) { (name, url) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onOpenExtension(url)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.Extension, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(name, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = url,
                                            fontFamily = DmMonoFontFamily,
                                            fontSize = 10.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text("Cerrar")
                }
            }
        }
    }
}

private data class TreeFolderRow(
    val folder: BookmarkItem,
    val depth: Int,
    val hasChildren: Boolean,
    val linkCount: Int
)

@Composable
fun TreeFolderExplorerDialog(
    tree: List<BookmarkItem>,
    countLinksInFolder: (BookmarkItem) -> Int,
    onDismiss: () -> Unit,
    onFolderSelect: (String?) -> Unit,
    onNewFolderClick: () -> Unit,
    onEditFolder: (BookmarkItem) -> Unit,
    onQuickMoveFolder: (BookmarkItem) -> Unit
) {
    var filter by remember { mutableStateOf("") }
    val collapsedMap = remember { mutableStateMapOf<String, Boolean>() }

    val visibleRows = remember(tree, filter, collapsedMap.toMap()) {
        val out = mutableListOf<TreeFolderRow>()
        val q = filter.trim()
        fun walk(nodes: List<BookmarkItem>, depth: Int) {
            nodes.forEach { n ->
                if (n.isFolder) {
                    val subFolders = n.children.filter { it.isFolder }
                    val matches = q.isBlank() || n.title.contains(q, ignoreCase = true)
                    if (matches) {
                        out.add(TreeFolderRow(n, depth, subFolders.isNotEmpty(), countLinksInFolder(n)))
                    }
                    if (subFolders.isNotEmpty() && (q.isNotBlank() || collapsedMap[n.id] != true)) {
                        walk(subFolders, depth + 1)
                    }
                }
            }
        }
        walk(tree, 0)
        out
    }

    val openFirstResult = {
        visibleRows.firstOrNull()?.let { first ->
            onFolderSelect(first.folder.id)
            onDismiss()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 540.dp)
                .padding(4.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("📁 Explorador de Carpetas", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    IconButton(onClick = onNewFolderClick) {
                        Icon(Icons.Default.Add, contentDescription = "Nueva Carpeta", tint = MaterialTheme.colorScheme.primary)
                    }
                }

                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text("Filtrar carpetas...") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { openFirstResult() },
                        onDone = { openFirstResult() }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                (event.key == Key.Enter || event.key == Key.NumPadEnter)
                            ) {
                                openFirstResult()
                                true
                            } else false
                        }
                )

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (filter.isBlank()) {
                        item(key = "root_item") {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onFolderSelect(null)
                                        onDismiss()
                                    }
                            ) {
                                Text(
                                    text = "🏠 [Directorio Raíz / Inicio]",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }

                    items(visibleRows, key = { it.folder.id }) { row ->
                        val isCollapsed = collapsedMap[row.folder.id] == true
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = (row.depth * 14).dp)
                                .clickable {
                                    onFolderSelect(row.folder.id)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (row.hasChildren && filter.isBlank()) {
                                    IconButton(
                                        onClick = { collapsedMap[row.folder.id] = !isCollapsed },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isCollapsed) Icons.Default.ChevronRight else Icons.Default.ExpandMore,
                                            contentDescription = "Expandir o contraer",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.width(8.dp))
                                }

                                Icon(
                                    imageVector = Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = row.folder.title,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface
                                ) {
                                    Text(
                                        text = "${row.linkCount}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onDismiss()
                                        onEditFolder(row.folder)
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Editar", modifier = Modifier.size(15.dp))
                                }
                                IconButton(
                                    onClick = {
                                        onDismiss()
                                        onQuickMoveFolder(row.folder)
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = "Mover", modifier = Modifier.size(15.dp))
                                }
                            }
                        }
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
