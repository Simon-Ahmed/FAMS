package com.fams.app.ui.screens.coordinator

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fams.app.domain.model.ScheduleEntry

private val WEEKDAY_ORDER = listOf(
    "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
)

@Composable
fun WeeklyGridView(
    entries: List<ScheduleEntry>,
    modifier: Modifier = Modifier
) {
    val days = remember(entries) {
        val base = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday")
        val extra = entries.map { it.day }.distinct()
            .filter { d -> base.none { it.equals(d, ignoreCase = true) } }
        (base + extra).sortedBy { d ->
            val idx = WEEKDAY_ORDER.indexOfFirst { it.equals(d, ignoreCase = true) }
            if (idx >= 0) idx else Int.MAX_VALUE
        }
    }
    val sections = remember(entries) {
        entries.map { it.sectionName }.distinct().sorted()
    }
    var selectedSection by remember(entries) { mutableStateOf("All") }
    var selectedDay by remember(entries) { mutableStateOf("All") }

    val filteredEntries = remember(entries, selectedSection, selectedDay) {
        entries
            .filter {
                (selectedSection == "All" || it.sectionName == selectedSection) &&
                    (selectedDay == "All" || it.day.equals(selectedDay, ignoreCase = true))
            }
            .sortedWith(
                compareBy<ScheduleEntry>(
                    { d -> WEEKDAY_ORDER.indexOfFirst { it.equals(d.day, ignoreCase = true) }.let { if (it >= 0) it else Int.MAX_VALUE } },
                    { it.startTime },
                    { it.sectionName }
                )
            )
    }

    if (entries.isEmpty()) {
        SchedulePreviewEmptyState()
        return
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (sections.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScheduleFilterChip(
                    label = "All sections",
                    selected = selectedSection == "All",
                    onClick = { selectedSection = "All" }
                )
                sections.forEach { section ->
                    ScheduleFilterChip(
                        label = section,
                        selected = selectedSection == section,
                        onClick = { selectedSection = section }
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val allCount = entries.count {
                selectedSection == "All" || it.sectionName == selectedSection
            }
            ScheduleFilterChip(
                label = "All days · $allCount",
                selected = selectedDay == "All",
                onClick = { selectedDay = "All" }
            )
            days.forEach { day ->
                val count = entries.count {
                    (selectedSection == "All" || it.sectionName == selectedSection) &&
                        it.day.equals(day, ignoreCase = true)
                }
                ScheduleFilterChip(
                    label = "${day.take(3)} · $count",
                    selected = selectedDay == day,
                    onClick = { selectedDay = day }
                )
            }
        }

        if (filteredEntries.isEmpty()) {
            SchedulePreviewEmptyState(
                title = if (selectedDay == "All") "No classes found" else "No classes on $selectedDay",
                message = "Try another day or section."
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectedDay == "All") {
                    val grouped = filteredEntries.groupBy { it.day }
                    grouped.forEach { (day, dayEntries) ->
                        Text(
                            "$day (${dayEntries.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        dayEntries.forEach { entry ->
                            SchedulePreviewCard(entry)
                        }
                    }
                } else {
                    filteredEntries.forEach { entry ->
                        SchedulePreviewCard(entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        shape = RoundedCornerShape(12.dp),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
        )
    )
}

@Composable
private fun SchedulePreviewCard(entry: ScheduleEntry) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        entry.startTime,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        entry.endTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    entry.subjectName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    entry.teacherName.ifBlank { "Teacher not assigned" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SchedulePreviewDetail(Icons.Default.Groups, entry.sectionName)
                    SchedulePreviewDetail(Icons.Default.Room, entry.roomName)
                }
            }
        }
    }
}

@Composable
private fun SchedulePreviewDetail(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String
) {
    if (value.isBlank()) return
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Text(
            value,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SchedulePreviewEmptyState(
    title: String = "No schedule to preview",
    message: String = "Generate a timetable to review it here."
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Default.CalendarMonth,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
