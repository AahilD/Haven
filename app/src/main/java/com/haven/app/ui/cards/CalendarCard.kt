package com.haven.app.ui.cards

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haven.app.data.model.CalendarEvent
import com.haven.app.ui.dashboard.CalendarUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun CalendarCard(
    state: CalendarUiState,
    size: CardSize,
    onResize: (CardSize) -> Unit,
    onFetchMonth: suspend (Int) -> List<CalendarEvent>
) {
    var selectedDate by remember { mutableStateOf<Date?>(null) }
    val currentMonthEvents = (state as? CalendarUiState.Success)?.events.orEmpty()

    // Events for whichever month is currently displayed in the LARGE (month grid) view —
    // offset 0 reuses the already-loaded current-month data, other offsets are fetched on demand.
    var monthOffset by remember { mutableStateOf(0) }
    var navigatedMonthEvents by remember { mutableStateOf(currentMonthEvents) }
    var isFetchingMonth by remember { mutableStateOf(false) }
    var monthFetchError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(monthOffset, currentMonthEvents) {
        if (monthOffset == 0) {
            navigatedMonthEvents = currentMonthEvents
            monthFetchError = null
        } else {
            isFetchingMonth = true
            monthFetchError = null
            runCatching { onFetchMonth(monthOffset) }
                .onSuccess { navigatedMonthEvents = it }
                .onFailure { monthFetchError = it.message ?: "Couldn't load this month" }
            isFetchingMonth = false
        }
    }
    val displayedEvents = if (size == CardSize.LARGE) navigatedMonthEvents else currentMonthEvents

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(300)),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column {
            when (state) {
                is CalendarUiState.NotConnected -> CalendarNotConnected()
                is CalendarUiState.Loading      -> CalendarDayView(emptyList(), onDayClick = { selectedDate = it })
                is CalendarUiState.Error        -> CalendarDayView(emptyList(), onDayClick = { selectedDate = it })
                is CalendarUiState.Success      -> when (size) {
                    CardSize.SMALL  -> CalendarDayView(state.events, onDayClick = { selectedDate = it })
                    CardSize.MEDIUM -> CalendarWeekView(state.events, onDayClick = { selectedDate = it })
                    CardSize.LARGE  -> CalendarMonthView(
                        events = navigatedMonthEvents,
                        monthOffset = monthOffset,
                        onOffsetChange = { monthOffset = it },
                        onDayClick = { selectedDate = it },
                        isLoading = isFetchingMonth,
                        error = monthFetchError
                    )
                }
            }
            if (state !is CalendarUiState.NotConnected) {
                ResizeHandle(currentSize = size, onResize = onResize)
            }
        }
    }

    selectedDate?.let { date ->
        DayEventsDialog(
            date = date,
            events = displayedEvents.filter { it.startTime.isSameDay(date) },
            onDismiss = { selectedDate = null }
        )
    }
}

@Composable
private fun DayEventsDialog(date: Date, events: List<CalendarEvent>, onDismiss: () -> Unit) {
    val dayFmt = remember { SimpleDateFormat("EEEE, MMM d", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
        title = { Text(dayFmt.format(date)) },
        text = {
            if (events.isEmpty()) {
                Text(
                    text = "No events on this day.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(events.sortedBy { it.startTime }) { event ->
                        Column {
                            Text(
                                text = event.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${timeFmt.format(event.startTime)} – ${timeFmt.format(event.endTime)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (!event.location.isNullOrBlank()) {
                                Text(
                                    text = event.location,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    )
}

@Composable
private fun CalendarNotConnected() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = "Calendar",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Connect Google in Settings",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ── SMALL: today's date + next event ─────────────────────────────────────────

@Composable
private fun CalendarDayView(events: List<CalendarEvent>, onDayClick: (Date) -> Unit) {
    val today = Calendar.getInstance()
    val todayEvents = events.filter { it.startTime.isToday() }
    val nextEvent = todayEvents.minByOrNull { it.startTime }
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val dayFmt = remember { SimpleDateFormat("EEEE, MMM d", Locale.getDefault()) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onDayClick(today.time) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = dayFmt.format(today.time),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${today.get(Calendar.DAY_OF_MONTH)}",
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                lineHeight = 40.sp
            )
            Text(
                text = "${todayEvents.size} event${if (todayEvents.size != 1) "s" else ""} today",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (nextEvent != null) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Next",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = nextEvent.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = timeFmt.format(nextEvent.startTime),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

// ── MEDIUM: 7-day strip with event dots ──────────────────────────────────────

@Composable
private fun CalendarWeekView(events: List<CalendarEvent>, onDayClick: (Date) -> Unit) {
    val today = Calendar.getInstance()
    val dayLetters = listOf("S", "M", "T", "W", "T", "F", "S")
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    // Build the 7-day window starting from today
    val days = (0 until 7).map { offset ->
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) }
    }

    Column(modifier = Modifier.padding(16.dp)) {
        Text(
            text = "This Week",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(12.dp))

        // Day strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            days.forEach { cal ->
                val dayEvents = events.filter { it.startTime.isSameDay(cal.time) }
                val isToday = cal.isSameDay(today)
                DayCell(
                    letter = dayLetters[cal.get(Calendar.DAY_OF_WEEK) - 1],
                    dayNum = cal.get(Calendar.DAY_OF_MONTH),
                    hasEvents = dayEvents.isNotEmpty(),
                    isToday = isToday,
                    onClick = { onDayClick(cal.time) }
                )
            }
        }

        // Today's events list
        val todayEvents = events.filter { it.startTime.isToday() }
        if (todayEvents.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            todayEvents.take(3).forEach { event ->
                EventRow(event, timeFmt)
                Spacer(Modifier.height(4.dp))
            }
            if (todayEvents.size > 3) {
                Text(
                    text = "+${todayEvents.size - 3} more",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DayCell(letter: String, dayNum: Int, hasEvents: Boolean, isToday: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp, horizontal = 4.dp)
    ) {
        Text(
            text = letter,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(
                    if (isToday) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$dayNum",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                color = if (isToday) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        // Event dot
        Box(
            modifier = Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(
                    if (hasEvents) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surface
                )
        )
    }
}

@Composable
private fun EventRow(event: CalendarEvent, timeFmt: SimpleDateFormat) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Text(
            text = event.title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = timeFmt.format(event.startTime),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ── LARGE: full month grid ────────────────────────────────────────────────────

@Composable
private fun CalendarMonthView(
    events: List<CalendarEvent>,
    monthOffset: Int,
    onOffsetChange: (Int) -> Unit,
    onDayClick: (Date) -> Unit,
    isLoading: Boolean = false,
    error: String? = null
) {
    val today = Calendar.getInstance()
    val monthFmt = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }

    // Build full month grid for the currently displayed month
    val monthStart = remember(monthOffset) {
        Calendar.getInstance().apply {
            add(Calendar.MONTH, monthOffset)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val daysInMonth = monthStart.getActualMaximum(Calendar.DAY_OF_MONTH)
    // Day of week the month starts on (0 = Sun)
    val startOffset = monthStart.get(Calendar.DAY_OF_WEEK) - 1

    Column(modifier = Modifier.padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = { onOffsetChange(monthOffset - 1) }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Previous month",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = monthFmt.format(monthStart.time),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            IconButton(onClick = { onOffsetChange(monthOffset + 1) }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Next month",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (isLoading) {
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Couldn't load this month: $error",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        Spacer(Modifier.height(12.dp))

        // Day-of-week headers
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa").forEach { label ->
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        // Calendar grid — 6 rows × 7 cols
        val totalCells = 42
        val cells = (0 until totalCells).map { index ->
            val dayNum = index - startOffset + 1
            if (dayNum in 1..daysInMonth) dayNum else null
        }

        cells.chunked(7).forEach { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                week.forEach { dayNum ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .let { m -> if (dayNum != null) m.clickable {
                                val cal = (monthStart.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, dayNum) }
                                onDayClick(cal.time)
                            } else m },
                        contentAlignment = Alignment.Center
                    ) {
                        if (dayNum != null) {
                            val cal = (monthStart.clone() as Calendar).apply {
                                set(Calendar.DAY_OF_MONTH, dayNum)
                            }
                            val hasEvents = events.any { it.startTime.isSameDay(cal.time) }
                            val isToday = cal.isSameDay(today)

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isToday) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surface
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$dayNum",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isToday) MaterialTheme.colorScheme.onPrimary
                                                else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (hasEvents) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surface
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── Date helpers ──────────────────────────────────────────────────────────────

private fun Date.isToday(): Boolean {
    val today = Calendar.getInstance()
    val cal = Calendar.getInstance().apply { time = this@isToday }
    return today.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
            today.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR)
}

private fun Date.isSameDay(other: Date): Boolean {
    val a = Calendar.getInstance().apply { time = this@isSameDay }
    val b = Calendar.getInstance().apply { time = other }
    return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}

private fun Calendar.isSameDay(other: Calendar): Boolean {
    return get(Calendar.YEAR) == other.get(Calendar.YEAR) &&
            get(Calendar.DAY_OF_YEAR) == other.get(Calendar.DAY_OF_YEAR)
}
