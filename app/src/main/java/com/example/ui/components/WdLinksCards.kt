package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Workspaces
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.BookmarkGroup
import com.example.model.BookmarkItem
import com.example.parser.NetscapeBookmarkParser
import com.example.ui.HighlightTerm
import com.example.ui.SearchHighlightHelper
import com.example.ui.theme.DmMonoFontFamily
import com.example.ui.theme.GoldStar
import com.example.ui.theme.LocalAppFontSize
import com.example.ui.theme.LocalAppIconSize

private fun buildHighlightedText(
    text: String,
    terms: List<HighlightTerm>,
    highlightColor: Color
): AnnotatedString {
    if (text.isEmpty() || terms.isEmpty()) return AnnotatedString(text)
    val ranges = SearchHighlightHelper.computeHighlightRanges(text, terms)
    if (ranges.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        for (r in ranges) {
            if (r.first in text.indices && r.last in text.indices && r.first <= r.last) {
                addStyle(
                    style = SpanStyle(background = highlightColor),
                    start = r.first,
                    end = r.last + 1
                )
            }
        }
    }
}
object FastDateFormatter {
    fun format(timestamp: Long): String = com.example.ui.SafeDateFormatter.format(timestamp)
}

@Composable
fun SectionHeaderCard(title: String, count: Int) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "$count",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookmarkCard(
    item: BookmarkItem,
    position: Int,
    dateOverride: Long? = null,
    decodedTitle: String? = null,
    precomputedDateFormatted: String? = null,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isKeyboardFocused: Boolean = false,
    isPinned: Boolean,
    isFavorite: Boolean = false,
    isReadLater: Boolean = false,
    clicks: Int,
    rating: Int,
    viewMode: String, // "list", "articles", "moodboard"
    onCardClick: () -> Unit,
    onSelectToggle: () -> Unit,
    onEditClick: () -> Unit,
    onQuickMoveClick: () -> Unit,
    onQuickGroupClick: () -> Unit = {},
    onDeleteClick: () -> Unit,
    onPinToggle: () -> Unit,
    onFavoriteToggle: () -> Unit = {},
    onRatingChange: (Int) -> Unit,
    onMovePositionClick: () -> Unit,
    onReaderClick: () -> Unit,
    onReadLaterToggle: () -> Unit = {},
    highlightTerms: List<HighlightTerm> = emptyList()
) {
    val context = LocalContext.current
    val appFontSize = LocalAppFontSize.current
    val appIconSize = LocalAppIconSize.current
    var ratingMenuExpanded by remember { mutableStateOf(false) }
    var actionsMenuExpanded by remember { mutableStateOf(false) }

    val domain = remember(item.url) { FaviconCache.getHost(item.url) }
    val displayTitle = remember(decodedTitle, item.title) {
        (decodedTitle ?: NetscapeBookmarkParser.unescapeHtml(item.title)).ifBlank { "Sin título" }
    }
    val highlightBg = GoldStar.copy(alpha = 0.42f)
    val highlightedTitle = remember(displayTitle, highlightTerms, highlightBg) {
        buildHighlightedText(displayTitle, highlightTerms, highlightBg)
    }
    val highlightedUrl = remember(item.url, highlightTerms, highlightBg) {
        buildHighlightedText(item.url, highlightTerms, highlightBg)
    }
    val effectiveDate = dateOverride ?: item.dateAdded
    val dateFormatted = remember(precomputedDateFormatted, effectiveDate) {
        precomputedDateFormatted ?: FastDateFormatter.format(effectiveDate)
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val surface = MaterialTheme.colorScheme.surface

    val cardBorder = remember(isSelected, isKeyboardFocused, primaryColor, outlineVariant) {
        when {
            isSelected -> BorderStroke(1.5.dp, primaryColor)
            isKeyboardFocused -> BorderStroke(2.dp, primaryColor)
            else -> BorderStroke(0.8.dp, outlineVariant)
        }
    }

    val cardBg = remember(isSelected, isKeyboardFocused, primaryContainer, surface) {
        when {
            isSelected -> primaryContainer.copy(alpha = 0.25f)
            isKeyboardFocused -> primaryContainer.copy(alpha = 0.14f)
            else -> surface
        }
    }

    val bannerUrl = remember(item.articleImage, item.icon) {
        item.articleImage.takeIf { it.isNotBlank() }
            ?: item.icon.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
            ?: ""
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = cardBorder,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { if (isSelectionMode) onSelectToggle() else onCardClick() }
    ) {
        if (viewMode == "articles" || viewMode == "moodboard") {
            Column {
                if (bannerUrl.isNotBlank()) {
                    AsyncImage(
                        model = bannerUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    )
                }

                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isSelectionMode) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { onSelectToggle() },
                                colors = CheckboxDefaults.colors(checkedColor = primaryColor),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        PositionBadge(position) {
                            if (isSelectionMode) onSelectToggle() else onMovePositionClick()
                        }
                        BookmarkFavicon(item = item, size = 18.dp)
                        Text(
                            text = domain,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = highlightedTitle,
                        fontSize = appFontSize.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = if (viewMode == "moodboard") 3 else 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = highlightedUrl,
                        fontFamily = DmMonoFontFamily,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (item.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = item.description,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    val footerText = buildString {
                        if (clicks > 0) append("$clicks clics")
                        if (clicks > 0 && dateFormatted.isNotBlank()) append(" · ")
                        if (dateFormatted.isNotBlank()) append(dateFormatted)
                    }
                    if (footerText.isNotBlank()) {
                        Text(
                            text = footerText,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = outlineVariant, thickness = 0.8.dp)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box {
                            StarRatingBadge(rating) { ratingMenuExpanded = true }
                            RatingQuickPickerDropdown(
                                expanded = ratingMenuExpanded,
                                currentRating = rating,
                                onDismiss = { ratingMenuExpanded = false },
                                onSelect = onRatingChange
                            )
                        }
                        ClicksBadge(clicks)
                    }
                    FlowRow(
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        horizontalArrangement = Arrangement.spacedBy(0.dp, Alignment.End),
                        modifier = Modifier.weight(1f)
                    ) {
                        CardIconAction(
                            icon = if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isFavorite) "Quitar de Favoritos" else "Añadir a Favoritos",
                            tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = { if (isSelectionMode) onSelectToggle() else onFavoriteToggle() }
                        )
                        ReaderActionButton(
                            onClick = { if (isSelectionMode) onSelectToggle() else onReaderClick() }
                        )
                        ReadLaterActionButton(
                            isActive = isReadLater,
                            onClick = { if (isSelectionMode) onSelectToggle() else onReadLaterToggle() }
                        )
                        CardIconAction(
                            icon = Icons.Outlined.Workspaces,
                            contentDescription = "Agrupar enlace",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = { if (isSelectionMode) onSelectToggle() else onQuickGroupClick() }
                        )
                        CardIconAction(
                            icon = if (isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                            contentDescription = if (isPinned) "Desfijar" else "Fijar",
                            tint = if (isPinned) GoldStar else MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = { if (isSelectionMode) onSelectToggle() else onPinToggle() }
                        )
                        CardIconAction(
                            icon = Icons.Outlined.Edit,
                            contentDescription = "Editar",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = { if (isSelectionMode) onSelectToggle() else onEditClick() }
                        )
                        CardIconAction(
                            icon = Icons.AutoMirrored.Outlined.DriveFileMove,
                            contentDescription = "Mover a carpeta",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = { if (isSelectionMode) onSelectToggle() else onQuickMoveClick() }
                        )
                        CardIconAction(
                            icon = Icons.Default.Link,
                            contentDescription = "Copiar URL",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = { copyToClipboardWithToast(context, item.url) }
                        )
                        CardIconAction(
                            icon = Icons.Outlined.Delete,
                            contentDescription = "Eliminar",
                            tint = MaterialTheme.colorScheme.error,
                            onClick = { if (isSelectionMode) onSelectToggle() else onDeleteClick() }
                        )
                    }
                }
            }
        } else {
            // Mobile-first stacked List card with vertical 3-dots overflow menu on the right
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isSelectionMode) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onSelectToggle() },
                            colors = CheckboxDefaults.colors(checkedColor = primaryColor),
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .size(22.dp)
                        )
                    }

                    BookmarkFavicon(
                        item = item,
                        size = (appIconSize + 10).coerceAtLeast(32).dp
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = highlightedTitle,
                            fontSize = appFontSize.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = (appFontSize + 5).sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = highlightedUrl,
                            fontSize = (appFontSize - 2.5f).coerceAtLeast(11f).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (dateFormatted.isNotBlank() || isPinned) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isPinned) {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = "Fijado",
                                        tint = GoldStar,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                if (dateFormatted.isNotBlank()) {
                                    Text(
                                        text = dateFormatted,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { if (isSelectionMode) onSelectToggle() else actionsMenuExpanded = true },
                            modifier = Modifier.testTag("bookmark_more_menu_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Más opciones",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BookmarkOverflowMenu(
                            expanded = actionsMenuExpanded,
                            isPinned = isPinned,
                            onDismiss = { actionsMenuExpanded = false },
                            onQuickGroupClick = onQuickGroupClick,
                            onEditClick = onEditClick,
                            onQuickMoveClick = onQuickMoveClick,
                            onCopyUrlClick = { copyToClipboardWithToast(context, item.url) },
                            onPinToggle = onPinToggle,
                            onDeleteClick = onDeleteClick
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(
                    color = outlineVariant,
                    thickness = 0.8.dp,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))

                // Compact single-row footer: badges on the left, quick actions on the right
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PositionBadge(position) {
                            if (isSelectionMode) onSelectToggle() else onMovePositionClick()
                        }
                        Box {
                            StarRatingBadge(rating) { ratingMenuExpanded = true }
                            RatingQuickPickerDropdown(
                                expanded = ratingMenuExpanded,
                                currentRating = rating,
                                onDismiss = { ratingMenuExpanded = false },
                                onSelect = onRatingChange
                            )
                        }
                        ClicksBadge(clicks)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        FavoriteActionButton(
                            isFavorite = isFavorite,
                            onClick = { if (isSelectionMode) onSelectToggle() else onFavoriteToggle() }
                        )
                        ReaderActionButton(
                            onClick = { if (isSelectionMode) onSelectToggle() else onReaderClick() }
                        )
                        ReadLaterActionButton(
                            isActive = isReadLater,
                            onClick = { if (isSelectionMode) onSelectToggle() else onReadLaterToggle() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FolderCard(
    item: BookmarkItem,
    position: Int,
    childCount: Int,
    parentPath: String,
    decodedTitle: String? = null,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isKeyboardFocused: Boolean = false,
    onClick: () -> Unit,
    onSelectToggle: () -> Unit,
    onEditClick: () -> Unit,
    onQuickMoveClick: () -> Unit,
    onSuggestClick: () -> Unit = {},
    onDeleteClick: () -> Unit,
    highlightTerms: List<HighlightTerm> = emptyList()
) {
    val appFontSize = LocalAppFontSize.current
    val appIconSize = LocalAppIconSize.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val folderDisplayTitle = remember(decodedTitle, item.title) {
        decodedTitle ?: NetscapeBookmarkParser.unescapeHtml(item.title)
    }
    val highlightBg = GoldStar.copy(alpha = 0.42f)
    val highlightedFolderTitle = remember(folderDisplayTitle, highlightTerms, highlightBg) {
        buildHighlightedText(folderDisplayTitle, highlightTerms, highlightBg)
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                isKeyboardFocused -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.14f)
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(
            when {
                isKeyboardFocused -> 2.dp
                isSelected -> 1.5.dp
                else -> 0.8.dp
            },
            if (isSelected || isKeyboardFocused) primaryColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { if (isSelectionMode) onSelectToggle() else onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Left 4dp solid accent bar (.is-folder-card border-left: 4px solid var(--ac))
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(primaryColor)
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (isSelectionMode) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onSelectToggle() },
                            colors = CheckboxDefaults.colors(checkedColor = primaryColor),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    PositionBadge(position) { if (isSelectionMode) onSelectToggle() else onClick() }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size((appIconSize + 18).coerceAtLeast(40).dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = "Carpeta",
                                tint = primaryColor,
                                modifier = Modifier.size((appIconSize).coerceAtLeast(20).dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = highlightedFolderTitle,
                            fontSize = appFontSize.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (parentPath.isNotBlank()) {
                            Text(
                                text = "($parentPath)",
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "Carpeta",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    var folderMenuExpanded by remember { mutableStateOf(false) }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = childCount.toString(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { if (isSelectionMode) onSelectToggle() else folderMenuExpanded = true },
                            modifier = Modifier.testTag("folder_more_menu_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Más opciones de carpeta",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        DropdownMenu(
                            expanded = folderMenuExpanded,
                            onDismissRequest = { folderMenuExpanded = false },
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            DropdownMenuItem(
                                text = { Text("Sugerir enlaces") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Lightbulb,
                                        contentDescription = null,
                                        tint = GoldStar
                                    )
                                },
                                onClick = {
                                    folderMenuExpanded = false
                                    onSuggestClick()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Editar carpeta") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    folderMenuExpanded = false
                                    onEditClick()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Mover carpeta") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.DriveFileMove,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    folderMenuExpanded = false
                                    onQuickMoveClick()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Eliminar carpeta",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    folderMenuExpanded = false
                                    onDeleteClick()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupCard(
    group: BookmarkGroup,
    position: Int,
    decodedTitle: String? = null,
    isSelectionMode: Boolean,
    isSelected: Boolean = false,
    isKeyboardFocused: Boolean = false,
    selectedIds: Set<String>,
    onGroupSelectToggle: () -> Unit,
    clicksMap: Map<String, Int>,
    ratingsMap: Map<String, Int>,
    pinnedSet: Set<String>,
    favoritesSet: Set<String> = emptySet(),
    readLaterUrls: Set<String> = emptySet(),
    onSuggestClick: () -> Unit = {},
    onManageClick: () -> Unit = {},
    onSubItemClick: (BookmarkItem) -> Unit,
    onSubItemSelectToggle: (BookmarkItem) -> Unit,
    onSubItemEdit: (BookmarkItem) -> Unit,
    onSubItemQuickMove: (BookmarkItem) -> Unit,
    onSubItemQuickGroup: (BookmarkItem) -> Unit = {},
    onSubItemDelete: (BookmarkItem) -> Unit,
    onSubItemPinToggle: (String) -> Unit,
    onSubItemFavoriteToggle: (String) -> Unit = {},
    onSubItemRatingChange: (String, Int) -> Unit,
    onSubItemMovePosition: (BookmarkItem) -> Unit,
    onSubItemReaderClick: (BookmarkItem) -> Unit,
    onSubItemReadLaterToggle: (BookmarkItem) -> Unit = {}
) {
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val tealColor = MaterialTheme.colorScheme.secondary
    val isGroupSelected = isSelected || selectedIds.contains(group.id) ||
        (group.items.isNotEmpty() && group.items.all { selectedIds.contains(it.id) })
    val groupDisplayTitle = remember(decodedTitle, group.title) {
        decodedTitle ?: NetscapeBookmarkParser.unescapeHtml(group.title)
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isKeyboardFocused) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.14f)
            else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(
            when {
                isKeyboardFocused -> 2.dp
                isGroupSelected -> 1.5.dp
                else -> 0.8.dp
            },
            if (isGroupSelected || isKeyboardFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clickable {
                        if (isSelectionMode) onGroupSelectToggle() else expanded = !expanded
                    }
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .background(tealColor)
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isSelectionMode) {
                            Checkbox(
                                checked = isGroupSelected,
                                onCheckedChange = { onGroupSelectToggle() },
                                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        PositionBadge(position) {
                            if (isSelectionMode) onGroupSelectToggle() else expanded = !expanded
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Widgets,
                                    contentDescription = "Grupo",
                                    tint = tealColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = groupDisplayTitle,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Grupo de Enlaces",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        var groupMenuExpanded by remember { mutableStateOf(false) }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = tealColor
                        ) {
                            Text(
                                text = group.items.size.toString(),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { if (isSelectionMode) onGroupSelectToggle() else groupMenuExpanded = true },
                                modifier = Modifier.testTag("group_more_menu_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Más opciones de grupo",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            DropdownMenu(
                                expanded = groupMenuExpanded,
                                onDismissRequest = { groupMenuExpanded = false },
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Sugerir enlaces") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Lightbulb,
                                            contentDescription = null,
                                            tint = GoldStar
                                        )
                                    },
                                    onClick = {
                                        groupMenuExpanded = false
                                        onSuggestClick()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Gestionar grupo") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        groupMenuExpanded = false
                                        onManageClick()
                                    }
                                )
                            }
                        }
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (expanded) "Contraer" else "Expandir",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    group.items.forEachIndexed { subIndex, subItem ->
                        val subRating = ratingsMap[subItem.url] ?: 0
                        val subClicks = clicksMap[subItem.url] ?: 0
                        val subPinned = pinnedSet.contains(subItem.url)
                        val subFavorite = favoritesSet.contains(subItem.url)
                        val isSubSelected = selectedIds.contains(subItem.id)
                        var subRatingExpanded by remember { mutableStateOf(false) }
                        var subActionsExpanded by remember { mutableStateOf(false) }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                if (isSubSelected) 1.5.dp else 0.8.dp,
                                if (isSubSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isSelectionMode) onSubItemSelectToggle(subItem) else onSubItemClick(subItem)
                                }
                        ) {
                            Column(modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (isSelectionMode) {
                                        Checkbox(
                                            checked = isSubSelected,
                                            onCheckedChange = { onSubItemSelectToggle(subItem) },
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    BookmarkFavicon(item = subItem, size = 28.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = remember(subItem.title) { NetscapeBookmarkParser.unescapeHtml(subItem.title) },
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (subPinned) {
                                                Icon(
                                                    imageVector = Icons.Default.PushPin,
                                                    contentDescription = "Fijado",
                                                    tint = GoldStar,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                            Text(
                                                text = subItem.url,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Box {
                                        IconButton(
                                            onClick = { if (isSelectionMode) onSubItemSelectToggle(subItem) else subActionsExpanded = true },
                                            modifier = Modifier.testTag("bookmark_more_menu_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.MoreVert,
                                                contentDescription = "Más opciones",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        BookmarkOverflowMenu(
                                            expanded = subActionsExpanded,
                                            isPinned = subPinned,
                                            onDismiss = { subActionsExpanded = false },
                                            onQuickGroupClick = { onSubItemQuickGroup(subItem) },
                                            onEditClick = { onSubItemEdit(subItem) },
                                            onQuickMoveClick = { onSubItemQuickMove(subItem) },
                                            onCopyUrlClick = { copyToClipboardWithToast(context, subItem.url) },
                                            onPinToggle = { onSubItemPinToggle(subItem.url) },
                                            onDeleteClick = { onSubItemDelete(subItem) }
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        PositionBadge(subIndex + 1) { onSubItemMovePosition(subItem) }
                                        Box {
                                            StarRatingBadge(subRating) { subRatingExpanded = true }
                                            RatingQuickPickerDropdown(
                                                expanded = subRatingExpanded,
                                                currentRating = subRating,
                                                onDismiss = { subRatingExpanded = false },
                                                onSelect = { r -> onSubItemRatingChange(subItem.url, r) }
                                            )
                                        }
                                        ClicksBadge(subClicks)
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                                    ) {
                                        FavoriteActionButton(
                                            isFavorite = subFavorite,
                                            onClick = { onSubItemFavoriteToggle(subItem.url) }
                                        )
                                        ReaderActionButton(
                                            onClick = {
                                                if (isSelectionMode) onSubItemSelectToggle(subItem) else onSubItemReaderClick(subItem)
                                            }
                                        )
                                        ReadLaterActionButton(
                                            isActive = readLaterUrls.contains(subItem.url),
                                            onClick = {
                                                if (isSelectionMode) onSubItemSelectToggle(subItem) else onSubItemReadLaterToggle(subItem)
                                            }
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
}

@Composable
private fun RatingQuickPickerDropdown(
    expanded: Boolean,
    currentRating: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    if (!expanded) return
    DropdownMenu(
        expanded = true,
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
            (1..5).forEach { star ->
                IconButton(
                    onClick = {
                        onDismiss()
                        onSelect(star)
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (star <= currentRating) Icons.Default.Star else Icons.Outlined.StarBorder,
                        contentDescription = "$star estrellas",
                        tint = GoldStar,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun PositionBadge(position: Int, onClick: (() -> Unit)? = null) {
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = if (onClick != null) {
            Modifier
                .clip(RoundedCornerShape(7.dp))
                .clickable { onClick() }
        } else Modifier
    ) {
        Text(
            text = position.toString(),
            color = MaterialTheme.colorScheme.primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun ClicksBadge(clicks: Int) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.height(24.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Text(
                text = clicks.toString(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun StarRatingBadge(rating: Int, onClick: () -> Unit) {
    if (rating > 0) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = GoldStar,
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { onClick() }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = "$rating estrellas",
                    tint = Color(0xFFFFD54F),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = rating.toString(),
                    color = Color(0xFF0F172A),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    } else {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color.Transparent,
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable { onClick() }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.StarBorder,
                    contentDescription = "Valorar",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun FavoriteActionButton(
    isFavorite: Boolean,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag("favorite_item_btn")
    ) {
        Icon(
            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = if (isFavorite) "Quitar de Favoritos" else "Añadir a Favoritos",
            tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun BookmarkOverflowMenu(
    expanded: Boolean,
    isPinned: Boolean,
    onDismiss: () -> Unit,
    onQuickGroupClick: () -> Unit,
    onEditClick: () -> Unit,
    onQuickMoveClick: () -> Unit,
    onCopyUrlClick: () -> Unit,
    onPinToggle: () -> Unit,
    onDeleteClick: () -> Unit
) {
    if (!expanded) return
    DropdownMenu(
        expanded = true,
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        DropdownMenuItem(
            text = { Text("Agrupar enlace") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Workspaces,
                    contentDescription = null
                )
            },
            onClick = {
                onDismiss()
                onQuickGroupClick()
            }
        )
        DropdownMenuItem(
            text = { Text("Editar") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = null
                )
            },
            onClick = {
                onDismiss()
                onEditClick()
            }
        )
        DropdownMenuItem(
            text = { Text("Mover a carpeta") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.DriveFileMove,
                    contentDescription = null
                )
            },
            onClick = {
                onDismiss()
                onQuickMoveClick()
            }
        )
        DropdownMenuItem(
            text = { Text("Copiar URL") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Link,
                    contentDescription = null
                )
            },
            onClick = {
                onDismiss()
                onCopyUrlClick()
            }
        )
        DropdownMenuItem(
            text = { Text(if (isPinned) "Desfijar" else "Fijar") },
            leadingIcon = {
                Icon(
                    imageVector = if (isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                    contentDescription = null,
                    tint = if (isPinned) GoldStar else MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            onClick = {
                onDismiss()
                onPinToggle()
            }
        )
        HorizontalDivider()
        DropdownMenuItem(
            text = {
                Text(
                    text = "Eliminar",
                    color = MaterialTheme.colorScheme.error
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            onClick = {
                onDismiss()
                onDeleteClick()
            }
        )
    }
}

@Composable
private fun ReaderActionButton(
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .testTag("reader_mode_btn")
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "R",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ReadLaterActionButton(
    isActive: Boolean,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .testTag("read_later_item_btn")
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(32.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isActive) Icons.Filled.Schedule else Icons.Outlined.Schedule,
                    contentDescription = if (isActive) "Quitar de Leer después" else "Guardar en Leer después",
                    tint = if (isActive) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun CardIconAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.Transparent,
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

private fun copyToClipboardWithToast(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("URL", text))
    Toast.makeText(context, "Enlace copiado", Toast.LENGTH_SHORT).show()
}
