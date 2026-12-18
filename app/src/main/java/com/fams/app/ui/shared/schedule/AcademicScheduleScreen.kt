package com.fams.app.ui.shared.schedule

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fams.app.domain.model.ScheduleEntry
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val scheduleDays = listOf(
    "Monday",
    "Tuesday",
    "Wednesday",
    "Thursday",
    "Friday",
    "Saturday",
    "Sunday"
)

@Composable
fun AcademicScheduleScreen(
    schedule: List<ScheduleEntry>,
    todayClasses: List<ScheduleEntry>,
    isLoading: Boolean
) {
    val today = remember {
        SimpleDateFormat("EEEE", Locale.getDefault()).format(Calendar.getInstance().time)
    }
    val availableDays = remember(schedule) {
        scheduleDays.filter { day ->
            schedule.any { it.day.equals(day, ignoreCase = true) }
        }
    }
    var selectedDay by remember(availableDays) {
        mutableStateOf(
            availableDays.firstOrNull { it.equals(today, ignoreCase = true) }
                ?: availableDays.firstOrNull()
                ?: "Monday"
        )
    }
    val dayEntries = remember(schedule, selectedDay) {
        if (selectedDay == "All") {
            schedule.sortedWith(
                compareBy<ScheduleEntry>(
                    { entry -> scheduleDays.indexOfFirst { it.equals(entry.day, ignoreCase = true) }.let { if (it >= 0) it else Int.MAX_VALUE } },
                    { it.startTime }
                )
            )
        } else {
            schedule
                .filter { it.day.equals(selectedDay, ignoreCase = true) }
                .sortedBy { it.startTime }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScheduleSummary(
            classCount = schedule.size,
            todayCount = todayClasses.size,
            subjectCount = schedule.map { it.subjectId }.distinct().size
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (availableDays.size > 1) {
                FilterChip(
                    selected = selectedDay == "All",
                    onClick = { selectedDay = "All" },
                    label = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "All",
                                fontWeight = if (selectedDay == "All") FontWeight.Bold else FontWeight.Medium
                            )
                            Text(
                                "${schedule.size} classes",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
            availableDays.forEach { day ->
                val count = schedule.count { it.day.equals(day, ignoreCase = true) }
                val isToday = day.equals(today, ignoreCase = true)
                FilterChip(
                    selected = selectedDay == day,
                    onClick = { selectedDay = day },
                    label = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                day.take(3),
                                fontWeight = if (selectedDay == day) FontWeight.Bold else FontWeight.Medium
                            )
                            Text(
                                "$count ${if (count == 1) "class" else "classes"}",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    },
                    leadingIcon = if (isToday) {
                        {
                            Icon(
                                Icons.Default.Today,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else null,
                    shape = RoundedCornerShape(14.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
        }

        when {
            isLoading -> ScheduleLoadingState()
            schedule.isEmpty() -> ScheduleEmptyState(
                title = "No schedule available",
                message = "Your published class schedule will appear here."
            )
            dayEntries.isEmpty() -> ScheduleEmptyState(
                title = "No classes on $selectedDay",
                message = "Choose another day to view your timetable."
            )
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    selectedDay,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${dayEntries.size} ${if (dayEntries.size == 1) "class" else "classes"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selectedDay.equals(today, ignoreCase = true)) {
                                AssistChip(
                                    onClick = {},
                                    label = { Text("Today") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.Today,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        labelColor = MaterialTheme.colorScheme.primary,
                                        leadingIconContentColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }
                    }

                    if (selectedDay == "All") {
                        val grouped = dayEntries.groupBy { it.day }
                        grouped.forEach { (day, entriesForDay) ->
                            item(key = "header_$day") {
                                Text(
                                    "$day (${entriesForDay.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                            itemsIndexed(
                                entriesForDay,
                                key = { idx, e -> e.id.ifBlank { "${day}_${e.startTime}_${e.subjectId}_$idx" } }
                            ) { index, entry ->
                                ScheduleTimelineCard(
                                    entry = entry,
                                    isToday = day.equals(today, ignoreCase = true),
                                    isFirst = index == 0,
                                    isLast = index == entriesForDay.lastIndex
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            dayEntries,
                            key = { idx, e -> e.id.ifBlank { "${selectedDay}_${e.startTime}_${e.subjectId}_$idx" } }
                        ) { index, entry ->
                            ScheduleTimelineCard(
                                entry = entry,
                                isToday = selectedDay.equals(today, ignoreCase = true),
                                isFirst = index == 0,
                                isLast = index == dayEntries.lastIndex
                            )
                        }
                    }

                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }
}

@Composable
private fun ScheduleSummary(classCount: Int, todayCount: Int, subjectCount: Int) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Column {
                    Text(
                        "My timetable",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Plan your week at a glance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ScheduleMetric(classCount.toString(), "Classes")
                ScheduleMetric(subjectCount.toString(), "Subjects")
                ScheduleMetric(todayCount.toString(), "Today")
            }
        }
    }
}

@Composable
private fun ScheduleMetric(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ScheduleTimelineCard(
    entry: ScheduleEntry,
    isToday: Boolean,
    isFirst: Boolean,
    isLast: Boolean
) {
    val timeState = remember(entry, isToday) {
        if (isToday) scheduleTimeState(entry.startTime, entry.endTime) else null
    }
    val accentColor = when (timeState) {
        ScheduleTimeState.IN_PROGRESS -> Color(0xFF16A34A)
        ScheduleTimeState.UPCOMING -> MaterialTheme.colorScheme.primary
        ScheduleTimeState.COMPLETED -> MaterialTheme.colorScheme.onSurfaceVariant
        null -> MaterialTheme.colorScheme.primary
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.width(54.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!isFirst) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(16.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                )
            } else {
                Spacer(Modifier.height(16.dp))
            }
            Surface(
                modifier = Modifier.size(12.dp),
                shape = RoundedCornerShape(50),
                color = accentColor
            ) {}
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .weight(1f)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                )
            }
        }

        ElevatedCard(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (isLast) 0.dp else 4.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            entry.subjectName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "${entry.startTime} – ${entry.endTime}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = accentColor,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    timeState?.let {
                        SuggestionChip(
                            onClick = {},
                            label = { Text(it.label) },
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = accentColor.copy(alpha = 0.14f),
                                labelColor = accentColor
                            )
                        )
                    }
                }

                HorizontalDivider()

                ScheduleDetail(
                    icon = Icons.Default.Person,
                    label = "Teacher",
                    value = entry.teacherName.ifBlank { "Not specified" }
                )
                ScheduleDetail(
                    icon = Icons.Default.Room,
                    label = "Room",
                    value = entry.roomName.ifBlank { "Not specified" }
                )
            }
        }
    }
}

@Composable
private fun ScheduleDetail(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun ScheduleLoadingState() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(12.dp))
        Text(
            "Loading your schedule...",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ScheduleEmptyState(title: String, message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Icon(
                Icons.Default.EventBusy,
                contentDescription = null,
                modifier = Modifier
                    .size(72.dp)
                    .padding(18.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

private enum class ScheduleTimeState(val label: String) {
    IN_PROGRESS("In progress"),
    UPCOMING("Upcoming"),
    COMPLETED("Completed")
}

private fun scheduleTimeState(startTime: String, endTime: String): ScheduleTimeState {
    val now = Calendar.getInstance()
    val nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    val startMinutes = parseScheduleMinutes(startTime)
    val endMinutes = parseScheduleMinutes(endTime)

    return when {
        startMinutes == null || endMinutes == null -> ScheduleTimeState.UPCOMING
        nowMinutes in startMinutes until endMinutes -> ScheduleTimeState.IN_PROGRESS
        nowMinutes < startMinutes -> ScheduleTimeState.UPCOMING
        else -> ScheduleTimeState.COMPLETED
    }
}

private fun parseScheduleMinutes(time: String): Int? {
    val normalized = time.trim().uppercase(Locale.getDefault())
    listOf("h:mm a", "H:mm", "HH:mm").forEach { pattern ->
        runCatching {
            val parsed = SimpleDateFormat(pattern, Locale.getDefault()).parse(normalized)
            if (parsed != null) {
                val calendar = Calendar.getInstance()
                calendar.time = parsed
                return calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
            }
        }
    }
    return null
}
