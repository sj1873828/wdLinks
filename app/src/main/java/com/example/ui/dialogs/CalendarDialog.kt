package com.example.ui.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.BookmarkItem
import com.example.model.ClicksData
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val TealCalendarAccent = Color(0xFF0EA5E9)

private data class CalendarCell(
    val dayNum: Int,
    val isoKey: String,
    val displayTitle: String,
    val isCurrentMonth: Boolean,
    val isToday: Boolean,
    val count: Int
)

private fun normalizeEpochMs(rawTs: Long): Long {
    if (rawTs <= 0L) return 0L
    return if (rawTs < 10000000000L) rawTs * 1000L else rawTs
}

@Composable
fun CalendarDialog(
    bookmarks: List<BookmarkItem>,
    clicksData: ClicksData,
    selectedCalendarIso: String?,
    calendarMode: String,
    onModeChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSelectDate: (isoKey: String, displayTitle: String) -> Unit,
    onEmptyDayClick: (mode: String) -> Unit
) {
    val initCal = remember { Calendar.getInstance() }
    var viewYear by remember { mutableIntStateOf(initCal.get(Calendar.YEAR)) }
    var viewMonth by remember { mutableIntStateOf(initCal.get(Calendar.MONTH)) }

    val isClicksMode = calendarMode == "clicks"
    val activeAccent = if (isClicksMode) TealCalendarAccent else MaterialTheme.colorScheme.primary
    val activeSoftBg = if (isClicksMode) {
        TealCalendarAccent.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
    }

    val monthNames = remember {
        listOf(
            "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
            "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
        )
    }
    val dayHeaders = remember { listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom") }

    val isoFormatter = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

    val dateCountsMap = remember(bookmarks, clicksData, calendarMode) {
        val map = mutableMapOf<String, Int>()
        if (isClicksMode) {
            bookmarks.forEach { b ->
                val rawLog = clicksData.clickLog[b.url]
                val timestamps: List<Long> = when {
                    !rawLog.isNullOrEmpty() -> rawLog
                    (clicksData.clicks[b.url] ?: 0) > 0 && (clicksData.dates[b.url] ?: 0L) > 0L ->
                        listOf(clicksData.dates[b.url]!!)
                    else -> emptyList()
                }
                val distinctDays = timestamps
                    .mapNotNull { ts ->
                        val ms = normalizeEpochMs(ts)
                        if (ms > 0L) isoFormatter.format(Date(ms)) else null
                    }
                    .toSet()
                distinctDays.forEach { dayKey ->
                    map[dayKey] = (map[dayKey] ?: 0) + 1
                }
            }
        } else {
            bookmarks.forEach { b ->
                val rawTs = if (b.dateAdded > 0L) b.dateAdded else (clicksData.dates[b.url] ?: 0L)
                val ms = normalizeEpochMs(rawTs)
                if (ms > 0L) {
                    val key = isoFormatter.format(Date(ms))
                    map[key] = (map[key] ?: 0) + 1
                }
            }
        }
        map
    }

    val todayKey = remember { isoFormatter.format(Date()) }

    val cells = remember(viewYear, viewMonth, dateCountsMap) {
        val list = mutableListOf<CalendarCell>()
        val cal = Calendar.getInstance().apply {
            set(viewYear, viewMonth, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        // Convert Calendar.DAY_OF_WEEK (1=Sun..7=Sat) to 0=Mon..6=Sun
        val firstDayIdx = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val daysInCurrent = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

        val prevCal = (cal.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
        val daysInPrev = prevCal.getActualMaximum(Calendar.DAY_OF_MONTH)

        for (i in firstDayIdx - 1 downTo 0) {
            val d = daysInPrev - i
            prevCal.set(Calendar.DAY_OF_MONTH, d)
            val key = isoFormatter.format(prevCal.time)
            list.add(
                CalendarCell(
                    dayNum = d,
                    isoKey = key,
                    displayTitle = "$d de ${monthNames[prevCal.get(Calendar.MONTH)]} ${prevCal.get(Calendar.YEAR)}",
                    isCurrentMonth = false,
                    isToday = key == todayKey,
                    count = dateCountsMap[key] ?: 0
                )
            )
        }

        for (d in 1..daysInCurrent) {
            cal.set(Calendar.DAY_OF_MONTH, d)
            val key = isoFormatter.format(cal.time)
            list.add(
                CalendarCell(
                    dayNum = d,
                    isoKey = key,
                    displayTitle = "$d de ${monthNames[viewMonth]} $viewYear",
                    isCurrentMonth = true,
                    isToday = key == todayKey,
                    count = dateCountsMap[key] ?: 0
                )
            )
        }

        val remainder = if (list.size % 7 == 0) 0 else 7 - (list.size % 7)
        val nextCal = Calendar.getInstance().apply {
            set(viewYear, viewMonth, 1)
            add(Calendar.MONTH, 1)
        }
        for (d in 1..remainder) {
            nextCal.set(Calendar.DAY_OF_MONTH, d)
            val key = isoFormatter.format(nextCal.time)
            list.add(
                CalendarCell(
                    dayNum = d,
                    isoKey = key,
                    displayTitle = "$d de ${monthNames[nextCal.get(Calendar.MONTH)]} ${nextCal.get(Calendar.YEAR)}",
                    isCurrentMonth = false,
                    isToday = key == todayKey,
                    count = dateCountsMap[key] ?: 0
                )
            )
        }
        list
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "📅 Calendario de Enlaces",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Mode Switch: 📥 Agregados / 👆 Clics
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CalendarModeTab(
                            text = "📥 Agregados",
                            selected = !isClicksMode,
                            activeColor = MaterialTheme.colorScheme.primary,
                            onClick = { onModeChange("added") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cal_mode_added_btn")
                        )
                        CalendarModeTab(
                            text = "👆 Clics",
                            selected = isClicksMode,
                            activeColor = TealCalendarAccent,
                            onClick = { onModeChange("clicks") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cal_mode_clicks_btn")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = if (isClicksMode) {
                        "Días en los que hiciste clic en algún enlace"
                    } else {
                        "Días en los que se agregaron enlaces"
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Month navigation
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (viewMonth == 0) {
                                    viewMonth = 11
                                    viewYear--
                                } else {
                                    viewMonth--
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.ChevronLeft,
                                contentDescription = "Mes anterior",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Text(
                        text = "${monthNames[viewMonth]} $viewYear",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (viewMonth == 11) {
                                    viewMonth = 0
                                    viewYear++
                                } else {
                                    viewMonth++
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Mes siguiente",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(modifier = Modifier.fillMaxWidth()) {
                    dayHeaders.forEach { d ->
                        Text(
                            text = d,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    cells.chunked(7).forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            week.forEach { cell ->
                                val isSelected = selectedCalendarIso == cell.isoKey
                                val bgColor = when {
                                    isSelected -> activeAccent
                                    cell.count > 0 -> activeSoftBg
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                }
                                val borderColor = if (cell.isToday && !isSelected) activeAccent else Color.Transparent

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .alpha(if (cell.isCurrentMonth) 1f else 0.35f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(bgColor)
                                        .border(
                                            width = if (cell.isToday && !isSelected) 1.5.dp else 0.dp,
                                            color = borderColor,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            if (cell.count > 0) {
                                                onSelectDate(cell.isoKey, cell.displayTitle)
                                                onDismiss()
                                            } else {
                                                onEmptyDayClick(calendarMode)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = cell.dayNum.toString(),
                                        fontSize = 13.sp,
                                        fontWeight = if (cell.count > 0 || isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = when {
                                            isSelected -> Color.White
                                            cell.count > 0 -> activeAccent
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    if (cell.count > 0) {
                                        Text(
                                            text = cell.count.toString(),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (isSelected) Color.White else activeAccent,
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .padding(bottom = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Text(
                        text = "Cerrar",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarModeTab(
    text: String,
    selected: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) activeColor else Color.Transparent,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(vertical = 8.dp)
        ) {
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
