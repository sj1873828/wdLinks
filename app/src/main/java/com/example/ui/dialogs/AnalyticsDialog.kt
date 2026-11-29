package com.example.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.BookmarkRepository
import com.example.model.BookmarkItem
import com.example.model.ClicksData
import com.example.ui.theme.GreenAccent
import java.net.URI
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private data class StatEntry(val name: String, val count: Int)

@Composable
fun AnalyticsDialog(
    tree: List<BookmarkItem>,
    allFoldersWithPath: List<BookmarkRepository.FolderWithPath>,
    clicksData: ClicksData,
    onDismiss: () -> Unit
) {
    var selectedRange by remember { mutableStateOf("1W") }
    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    var collectionDropdownExpanded by remember { mutableStateOf(false) }

    val ranges = listOf("1D", "1W", "1M", "1Y", "Max", "Custom")

    val selectedCollectionLabel = remember(selectedFolderId, allFoldersWithPath) {
        if (selectedFolderId == null) "📁 All collections"
        else "📁 " + (allFoldersWithPath.find { it.folder.id == selectedFolderId }?.fullPath ?: "Carpeta")
    }

    val stats = remember(tree, selectedFolderId, clicksData, allFoldersWithPath) {
        fun findFolder(nodes: List<BookmarkItem>, id: String): BookmarkItem? {
            for (n in nodes) {
                if (n.isFolder && n.id == id) return n
                if (n.isFolder) {
                    val found = findFolder(n.children, id)
                    if (found != null) return found
                }
            }
            return null
        }

        fun flattenLinks(nodes: List<BookmarkItem>): List<BookmarkItem> {
            val out = mutableListOf<BookmarkItem>()
            fun walk(list: List<BookmarkItem>) {
                list.forEach {
                    if (it.isFolder) walk(it.children) else out.add(it)
                }
            }
            walk(nodes)
            return out
        }

        val relevant = if (selectedFolderId != null) {
            val f = findFolder(tree, selectedFolderId!!)
            if (f != null) flattenLinks(listOf(f)) else emptyList()
        } else {
            flattenLinks(tree)
        }

        val folderNameMap = allFoldersWithPath.associate { it.folder.id to it.folder.title }
        var totalClicks = 0
        var uniqueClicks = 0
        val domainCounts = mutableMapOf<String, Int>()
        val folderCounts = mutableMapOf<String, Int>()

        relevant.forEach { b ->
            val c = clicksData.clicks[b.url] ?: 0
            totalClicks += c
            if (c > 0) uniqueClicks++
            val host = try {
                URI(b.url).host?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: "otros"
            } catch (_: Exception) {
                "otros"
            }
            val weight = if (c > 0) c else 1
            domainCounts[host] = (domainCounts[host] ?: 0) + weight
            val folderTitle = b.parentId?.let { folderNameMap[it] } ?: "Inicio"
            folderCounts[folderTitle] = (folderCounts[folderTitle] ?: 0) + weight
        }

        val topDomains = domainCounts.entries
            .map { StatEntry(it.key, it.value) }
            .sortedByDescending { it.count }
            .take(4)

        val topFolders = folderCounts.entries
            .map { StatEntry(it.key, it.value) }
            .sortedByDescending { it.count }
            .take(4)

        val topLinks = relevant
            .sortedByDescending { clicksData.clicks[it.url] ?: 0 }
            .take(5)
            .map { StatEntry(it.title.ifBlank { it.url }, clicksData.clicks[it.url] ?: 0) }
            .take(4)

        AnalyticsSnapshot(
            totalClicks = totalClicks,
            uniqueClicks = uniqueClicks,
            domainsCount = domainCounts.size,
            activeLinks = relevant.size,
            topDomains = topDomains,
            topFolders = topFolders,
            topLinks = topLinks
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "📊 Detailed Analytics",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }

                // Range tabs matching SPA
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ranges.forEach { range ->
                        val active = selectedRange == range
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedRange = range }
                        ) {
                            Text(
                                text = range,
                                color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Collection dropdown
                Box {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { collectionDropdownExpanded = true }
                            .testTag("analytics_collection_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedCollectionLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
                        }
                    }

                    DropdownMenu(
                        expanded = collectionDropdownExpanded,
                        onDismissRequest = { collectionDropdownExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.heightIn(max = 320.dp)
                    ) {
                        DropdownMenuItem(
                            text = { Text("📁 All collections", fontWeight = FontWeight.Bold) },
                            onClick = {
                                selectedFolderId = null
                                collectionDropdownExpanded = false
                            }
                        )
                        allFoldersWithPath.forEach { f ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "📁 ${f.fullPath}",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                onClick = {
                                    selectedFolderId = f.folder.id
                                    collectionDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                // 2x2 KPI Grid
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KpiCard("TOTAL CLICKS", stats.totalClicks.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                        KpiCard("UNIQUE CLICKS", stats.uniqueClicks.toString(), MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KpiCard("DOMINIOS", stats.domainsCount.toString(), GreenAccent, Modifier.weight(1f))
                        KpiCard("ACTIVE LINKS", stats.activeLinks.toString(), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                    }
                }

                // Cubic Bezier Click Performance chart
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Click Performance ($selectedRange)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        AnalyticsBezierChart(
                            range = selectedRange,
                            seed = maxOf(stats.totalClicks, stats.activeLinks),
                            primaryColor = MaterialTheme.colorScheme.primary,
                            surfaceColor = MaterialTheme.colorScheme.surface
                        )
                    }
                }

                // Top rankings bar lists
                AnalyticsBarSection("🌐 Top Dominios", stats.topDomains, MaterialTheme.colorScheme.primary, "🌐")
                AnalyticsBarSection("📁 Top Carpetas / Categorías", stats.topFolders, GreenAccent, "📁")
                AnalyticsBarSection("🔗 Top Enlaces Más Visitados", stats.topLinks, MaterialTheme.colorScheme.secondary, "🔗")
            }
        }
    }
}

private data class AnalyticsSnapshot(
    val totalClicks: Int,
    val uniqueClicks: Int,
    val domainsCount: Int,
    val activeLinks: Int,
    val topDomains: List<StatEntry>,
    val topFolders: List<StatEntry>,
    val topLinks: List<StatEntry>
)

@Composable
private fun KpiCard(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = valueColor
            )
        }
    }
}

@Composable
private fun AnalyticsBezierChart(
    range: String,
    seed: Int,
    primaryColor: Color,
    surfaceColor: Color
) {
    val pointsCount = when (range) {
        "1D" -> 6
        "1W" -> 7
        "1M" -> 10
        else -> 8
    }
    val values = remember(pointsCount, seed) {
        List(pointsCount) { i ->
            val factor = sin((i.toDouble() / (pointsCount - 1)) * PI) * 0.5 + 0.5
            (15.0 + factor * 60.0 + ((i * 13 + seed) % 25)).roundToInt()
        }
    }
    val maxVal = (values.maxOrNull() ?: 100).coerceAtLeast(100).toFloat()

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(120.dp)
    ) {
        val padX = 16.dp.toPx()
        val padY = 14.dp.toPx()
        val usableW = (size.width - padX * 2).coerceAtLeast(1f)
        val usableH = (size.height - padY * 2).coerceAtLeast(1f)

        val coords = values.mapIndexed { idx, v ->
            val x = padX + (idx.toFloat() / (pointsCount - 1)) * usableW
            val y = size.height - padY - (v / maxVal) * usableH
            Offset(x, y)
        }

        val linePath = Path().apply {
            moveTo(coords.first().x, coords.first().y)
            for (i in 0 until coords.size - 1) {
                val p0 = coords[i]
                val p1 = coords[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
        }

        val areaPath = Path().apply {
            addPath(linePath)
            lineTo(coords.last().x, size.height)
            lineTo(coords.first().x, size.height)
            close()
        }

        drawPath(
            path = areaPath,
            brush = Brush.verticalGradient(
                colors = listOf(primaryColor.copy(alpha = 0.34f), primaryColor.copy(alpha = 0.02f))
            )
        )
        drawPath(
            path = linePath,
            color = primaryColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )

        coords.forEach { pt ->
            drawCircle(color = surfaceColor, radius = 5.dp.toPx(), center = pt)
            drawCircle(color = primaryColor, radius = 3.2.dp.toPx(), center = pt)
        }
    }
}

@Composable
private fun AnalyticsBarSection(
    title: String,
    items: List<StatEntry>,
    fillColor: Color,
    iconEmoji: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (items.isEmpty()) {
                Text(
                    text = "Sin datos",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                val maxVal = (items.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)
                val sumVal = items.sumOf { it.count }.coerceAtLeast(1)
                items.forEach { entry ->
                    val pct = ((entry.count.toFloat() / sumVal) * 100f).roundToInt()
                    val fraction = (entry.count.toFloat() / maxVal).coerceIn(0.12f, 1f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(iconEmoji, fontSize = 13.sp)
                        Text(
                            text = entry.name,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1.2f)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1.4f)
                                .height(20.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surface)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(fillColor),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Text(
                                    text = "${entry.count}",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                            }
                        }
                        Text(
                            text = "$pct%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(34.dp)
                        )
                    }
                }
            }
        }
    }
}
