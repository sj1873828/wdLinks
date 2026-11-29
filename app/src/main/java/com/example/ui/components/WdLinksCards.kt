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
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.BookmarkGroup
import com.example.model.BookmarkItem
import com.example.parser.NetscapeBookmarkParser
import com.example.ui.theme.DmMonoFontFamily
import com.example.ui.theme.GoldStar
import com.example.ui.theme.LocalAppFontSize
import com.example.ui.theme.LocalAppIconSize
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FastDateFormatter {
    private val esLocale = Locale("es")
    private val threadLocalFormat = ThreadLocal.withInitial {
        SimpleDateFormat("d MMM, yyyy", esLocale)
    }
    private val dateCache = object : android.util.LruCache<Long, String>(400) {}

    fun format(timestamp: Long): String {
        if (timestamp <= 0L) return ""
        synchronized(dateCache) {
            val cached = dateCache.get(timestamp)
            if (cached != null) return cached
        }
        val ms = if (timestamp < 10000000000L) timestamp * 1000L else timestamp
        val str = try {
            threadLocalFormat.get()?.format(Date(ms)) ?: ""
        } catch (_: Exception) {
            ""
        }
        synchronized(dateCache) {
            dateCache.put(timestamp, str)
        }
        return str
    }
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
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isPinned: Boolean,
    clicks: Int,
    rating: Int,
    viewMode: String, // "list", "articles", "moodboard"
    onCardClick: () -> Unit,
    onSelectToggle: () -> Unit,
    onEditClick: () -> Unit,
    onQuickMoveClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onPinToggle: () -> Unit,
    onRatingChange: (Int) -> Unit,
    onMovePositionClick: () -> Unit,
    onReaderClick: () -> Unit
) {
    val context = LocalContext.current
    val appFontSize = LocalAppFontSize.current
    val appIconSize = LocalAppIconSize.current
    var ratingMenuExpanded by remember { mutableStateOf(false) }

    val domain = remember(item.url) { FaviconCache.getHost(item.url) }
    val displayTitle = remember(item.title) { NetscapeBookmarkParser.unescapeHtml(item.title).ifBlank { "Sin título" } }
    val effectiveDate = dateOverride ?: item.dateAdded
    val dateFormatted = remember(effectiveDate) { FastDateFormatter.format(effectiveDate) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val surface = MaterialTheme.colorScheme.surface

    val cardBorder = remember(isSelected, primaryColor, outlineVariant) {
        if (isSelected) BorderStroke(1.5.dp, primaryColor)
        else BorderStroke(0.8.dp, outlineVariant)
    }

    val cardBg = remember(isSelected, primaryContainer, surface) {
        if (isSelected) primaryContainer.copy(alpha = 0.25f) else surface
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
                        text = displayTitle,
                        fontSize = appFontSize.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = if (viewMode == "moodboard") 3 else 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.url,
                        fontFamily = DmMonoFontFamily,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        ReaderActionButton(
                            onClick = { if (isSelectionMode) onSelectToggle() else onReaderClick() }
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
            // Mobile-first stacked List card matching SPA .bookmark-card on <= 640px
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                            text = displayTitle,
                            fontSize = appFontSize.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = (appFontSize + 5).sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.url,
                            fontSize = (appFontSize - 2.5f).coerceAtLeast(11f).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (dateFormatted.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = dateFormatted,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = outlineVariant, thickness = 0.8.dp)
                Spacer(modifier = Modifier.height(8.dp))

                // Bottom-right actions row matching SPA (.item-actions)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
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
                    ReaderActionButton(
                        onClick = { if (isSelectionMode) onSelectToggle() else onReaderClick() }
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
                        icon = if (isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (isPinned) "Desfijar" else "Fijar",
                        tint = if (isPinned) GoldStar else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { if (isSelectionMode) onSelectToggle() else onPinToggle() }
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
    }
}

@Composable
fun FolderCard(
    item: BookmarkItem,
    position: Int,
    childCount: Int,
    parentPath: String,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onSelectToggle: () -> Unit,
    onEditClick: () -> Unit,
    onQuickMoveClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val appFontSize = LocalAppFontSize.current
    val appIconSize = LocalAppIconSize.current
    val primaryColor = MaterialTheme.colorScheme.primary

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(
            if (isSelected) 1.5.dp else 0.8.dp,
            if (isSelected) primaryColor else MaterialTheme.colorScheme.outlineVariant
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
                            text = remember(item.title) { NetscapeBookmarkParser.unescapeHtml(item.title) },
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
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        Text(
                            text = childCount.toString(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }

                    CardIconAction(
                        icon = Icons.Outlined.Edit,
                        contentDescription = "Editar carpeta",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = onEditClick
                    )
                    CardIconAction(
                        icon = Icons.AutoMirrored.Outlined.DriveFileMove,
                        contentDescription = "Mover carpeta",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = onQuickMoveClick
                    )
                    CardIconAction(
                        icon = Icons.Outlined.Delete,
                        contentDescription = "Eliminar carpeta",
                        tint = MaterialTheme.colorScheme.error,
                        onClick = onDeleteClick
                    )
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
    isSelectionMode: Boolean,
    selectedIds: Set<String>,
    onGroupSelectToggle: () -> Unit,
    clicksMap: Map<String, Int>,
    ratingsMap: Map<String, Int>,
    pinnedSet: Set<String>,
    onSubItemClick: (BookmarkItem) -> Unit,
    onSubItemSelectToggle: (BookmarkItem) -> Unit,
    onSubItemEdit: (BookmarkItem) -> Unit,
    onSubItemQuickMove: (BookmarkItem) -> Unit,
    onSubItemDelete: (BookmarkItem) -> Unit,
    onSubItemPinToggle: (String) -> Unit,
    onSubItemRatingChange: (String, Int) -> Unit,
    onSubItemMovePosition: (BookmarkItem) -> Unit,
    onSubItemReaderClick: (BookmarkItem) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val tealColor = MaterialTheme.colorScheme.secondary
    val isGroupSelected = selectedIds.contains(group.id) ||
        (group.items.isNotEmpty() && group.items.all { selectedIds.contains(it.id) })

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(
            if (isGroupSelected) 1.5.dp else 0.8.dp,
            if (isGroupSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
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
                                text = remember(group.title) { NetscapeBookmarkParser.unescapeHtml(group.title) },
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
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
                        val isSubSelected = selectedIds.contains(subItem.id)
                        var subRatingExpanded by remember { mutableStateOf(false) }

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
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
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
                                        Text(
                                            text = subItem.url,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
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
                                    ReaderActionButton(
                                        onClick = {
                                            if (isSelectionMode) onSubItemSelectToggle(subItem) else onSubItemReaderClick(subItem)
                                        }
                                    )
                                    CardIconAction(
                                        icon = Icons.Outlined.Edit,
                                        contentDescription = "Editar",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        onClick = { onSubItemEdit(subItem) }
                                    )
                                    CardIconAction(
                                        icon = Icons.AutoMirrored.Outlined.DriveFileMove,
                                        contentDescription = "Mover",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        onClick = { onSubItemQuickMove(subItem) }
                                    )
                                    CardIconAction(
                                        icon = Icons.Default.Link,
                                        contentDescription = "Copiar URL",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        onClick = { copyToClipboardWithToast(context, subItem.url) }
                                    )
                                    CardIconAction(
                                        icon = if (subPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                        contentDescription = "Fijar",
                                        tint = if (subPinned) GoldStar else MaterialTheme.colorScheme.onSurfaceVariant,
                                        onClick = { onSubItemPinToggle(subItem.url) }
                                    )
                                    CardIconAction(
                                        icon = Icons.Outlined.Delete,
                                        contentDescription = "Eliminar",
                                        tint = MaterialTheme.colorScheme.error,
                                        onClick = { onSubItemDelete(subItem) }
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
private fun ReaderActionButton(
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier
            .size(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .testTag("reader_mode_btn")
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
