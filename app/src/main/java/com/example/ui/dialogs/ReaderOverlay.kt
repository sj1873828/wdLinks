package com.example.ui.dialogs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.reader.ReaderArticle
import com.example.reader.ReaderBlock
import com.example.ui.theme.DmMonoFontFamily

@Immutable
sealed class ReaderUiState {
    data object Closed : ReaderUiState()
    data class Loading(val url: String, val title: String) : ReaderUiState()
    data class Ready(val article: ReaderArticle) : ReaderUiState()
    data class Error(val url: String, val title: String, val message: String) : ReaderUiState()
}

@Composable
fun ReaderOverlay(
    state: ReaderUiState,
    onClose: () -> Unit,
    onOpenOriginal: (String) -> Unit
) {
    if (state is ReaderUiState.Closed) return

    val topTitle = when (state) {
        is ReaderUiState.Loading -> state.title
        is ReaderUiState.Ready -> state.article.title
        is ReaderUiState.Error -> state.title
        ReaderUiState.Closed -> ""
    }
    val currentUrl = when (state) {
        is ReaderUiState.Loading -> state.url
        is ReaderUiState.Ready -> state.article.url
        is ReaderUiState.Error -> state.url
        ReaderUiState.Closed -> ""
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(onBack = onClose)

        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Sticky Reader Topbar matching .reader-topbar
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.statusBarsPadding()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onClose() }
                                    .testTag("reader_back_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 8.dp, end = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ChevronLeft,
                                        contentDescription = "Volver a la lista",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Atrás",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            Text(
                                text = topTitle,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            if (currentUrl.isNotBlank()) {
                                IconButton(
                                    onClick = { onOpenOriginal(currentUrl) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = "Abrir original",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }

                // Body content
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    when (state) {
                        is ReaderUiState.Loading -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(34.dp),
                                    strokeWidth = 3.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "Extrayendo artículo con Readability...",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        is ReaderUiState.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "No se pudo abrir en modo lectura",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = state.message,
                                    fontSize = 14.sp,
                                    lineHeight = 22.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.widthIn(max = 420.dp)
                                )
                                Spacer(modifier = Modifier.height(18.dp))
                                Button(
                                    onClick = { onOpenOriginal(state.url) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                    modifier = Modifier.height(42.dp)
                                ) {
                                    Text(
                                        text = "Abrir original ↗",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        is ReaderUiState.Ready -> {
                            val article = state.article
                            val metaText = remember(article) {
                                listOfNotNull(
                                    article.byline.takeIf { it.isNotBlank() },
                                    article.siteName.takeIf { it.isNotBlank() },
                                    "${article.readingTimeMinutes} min lectura"
                                ).joinToString(" · ")
                            }

                            SelectionContainer {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .widthIn(max = 720.dp)
                                        .fillMaxWidth(),
                                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 24.dp, bottom = 70.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    item(key = "header") {
                                        Column {
                                            Text(
                                                text = article.title,
                                                fontSize = 26.sp,
                                                lineHeight = 32.sp,
                                                letterSpacing = (-0.5).sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.onBackground
                                            )
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Text(
                                                text = metaText,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(14.dp))
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        }
                                    }

                                    items(article.blocks) { block ->
                                        RenderReaderBlock(
                                            block = block,
                                            onOpenLink = onOpenOriginal
                                        )
                                    }

                                    item(key = "footer") {
                                        Column {
                                            Spacer(modifier = Modifier.height(14.dp))
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            Spacer(modifier = Modifier.height(12.dp))
                                            TextButton(
                                                onClick = { onOpenOriginal(article.url) },
                                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = "Abrir original ↗",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        ReaderUiState.Closed -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderReaderBlock(
    block: ReaderBlock,
    onOpenLink: (String) -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    when (block) {
        is ReaderBlock.Heading -> {
            val size = when (block.level) {
                1, 2 -> 22.sp
                3 -> 19.sp
                else -> 17.sp
            }
            Text(
                text = block.text,
                fontSize = size,
                lineHeight = (size.value * 1.3f).sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.3).sp,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        is ReaderBlock.Paragraph -> {
            if (block.links.isEmpty()) {
                Text(
                    text = block.text,
                    fontSize = 17.sp,
                    lineHeight = 29.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
            } else {
                val annotated = remember(block, primaryColor) {
                    buildAnnotatedString {
                        append(block.text)
                        block.links.forEach { lnk ->
                            if (lnk.start >= 0 && lnk.end <= block.text.length && lnk.start < lnk.end) {
                                addLink(
                                    url = LinkAnnotation.Url(
                                        url = lnk.url,
                                        styles = TextLinkStyles(
                                            style = SpanStyle(
                                                color = primaryColor,
                                                textDecoration = TextDecoration.Underline,
                                                fontWeight = FontWeight.Medium
                                            )
                                        ),
                                        linkInteractionListener = { onOpenLink(lnk.url) }
                                    ),
                                    start = lnk.start,
                                    end = lnk.end
                                )
                            }
                        }
                    }
                }
                Text(
                    text = annotated,
                    fontSize = 17.sp,
                    lineHeight = 29.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        is ReaderBlock.Quote -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .padding(vertical = 4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(primaryColor, RoundedCornerShape(2.dp))
                )
                Text(
                    text = block.text,
                    fontSize = 16.5.sp,
                    lineHeight = 27.sp,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 14.dp, top = 2.dp, bottom = 2.dp)
                )
            }
        }

        is ReaderBlock.CodeBlock -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = block.code,
                    fontFamily = DmMonoFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 19.5.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(14.dp)
                )
            }
        }

        is ReaderBlock.ListBlock -> {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 6.dp)
            ) {
                block.items.forEachIndexed { idx, li ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = if (block.ordered) "${idx + 1}." else "•",
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryColor
                        )
                        Text(
                            text = li,
                            fontSize = 16.5.sp,
                            lineHeight = 27.sp,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        is ReaderBlock.ImageBlock -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AsyncImage(
                    model = block.imageUrl,
                    contentDescription = block.caption.ifBlank { "Imagen del artículo" },
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
                if (block.caption.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = block.caption,
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        ReaderBlock.Divider -> {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }
}
