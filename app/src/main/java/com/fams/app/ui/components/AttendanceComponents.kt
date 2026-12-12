package com.fams.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fams.app.domain.model.AttendanceRecord
import com.fams.app.domain.model.AttendanceStatus

@Composable
fun AttendanceOverviewCard(
    records: List<AttendanceRecord>,
    onCheckIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val present = records.count { it.status == AttendanceStatus.PRESENT }
    val late = records.count { it.status == AttendanceStatus.LATE }
    val absent = records.count { it.status == AttendanceStatus.ABSENT }
    val rate = if (records.isEmpty()) 0f else
        ((present + late).toFloat() / records.size * 100f).coerceIn(0f, 100f)
    val statusColor = attendanceRateColor(rate)

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "Attendance overview",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (records.isEmpty()) "No records yet" else "${records.size} recorded classes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(onClick = onCheckIn) {
                    Icon(
                        Icons.Default.QrCodeScanner,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Check in")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${rate.toInt()}%",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor
                    )
                    Text(
                        attendanceRateLabel(rate),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AttendanceCountRow(Icons.Default.CheckCircle, "Present", present, Color(0xFF16A34A))
                    AttendanceCountRow(Icons.Default.Schedule, "Late", late, Color(0xFFF59E0B))
                    AttendanceCountRow(Icons.Default.Cancel, "Absent", absent, MaterialTheme.colorScheme.error)
                }
            }

            LinearProgressIndicator(
                progress = { (rate / 100f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = statusColor,
                trackColor = statusColor.copy(alpha = 0.16f)
            )
        }
    }
}

@Composable
private fun AttendanceCountRow(
    icon: ImageVector,
    label: String,
    count: Int,
    color: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.bodySmall)
        }
        Text(count.toString(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AttendanceHistory(
    records: List<AttendanceRecord>,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            "Attendance history",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        if (records.isEmpty()) {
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
                        Icons.Default.EventBusy,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "No attendance records",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "Your attendance will appear here after a class is recorded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            records.sortedByDescending { it.date }.forEach { record ->
                AttendanceRecordCard(record)
            }
        }
    }
}

@Composable
private fun AttendanceRecordCard(record: AttendanceRecord) {
    val status = attendanceStatusPresentation(record.status)

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = status.color.copy(alpha = 0.14f)
            ) {
                Icon(
                    status.icon,
                    contentDescription = null,
                    tint = status.color,
                    modifier = Modifier.padding(10.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    record.date,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    record.subjectName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SuggestionChip(
                onClick = {},
                label = { Text(status.label) },
                colors = SuggestionChipDefaults.suggestionChipColors(
                    containerColor = status.color.copy(alpha = 0.14f),
                    labelColor = status.color
                )
            )
        }
    }
}

data class AttendanceStatusPresentation(
    val label: String,
    val icon: ImageVector,
    val color: Color
)

fun attendanceStatusPresentation(status: AttendanceStatus): AttendanceStatusPresentation =
    when (status) {
        AttendanceStatus.PRESENT -> AttendanceStatusPresentation(
            "Present",
            Icons.Default.CheckCircle,
            Color(0xFF16A34A)
        )
        AttendanceStatus.ABSENT -> AttendanceStatusPresentation(
            "Absent",
            Icons.Default.Cancel,
            Color(0xFFDC2626)
        )
        AttendanceStatus.LATE -> AttendanceStatusPresentation(
            "Late",
            Icons.Default.Schedule,
            Color(0xFFF59E0B)
        )
    }

fun attendanceRateColor(rate: Float): Color =
    when {
        rate >= 80f -> Color(0xFF16A34A)
        rate >= 60f -> Color(0xFFF59E0B)
        else -> Color(0xFFDC2626)
    }

fun attendanceRateLabel(rate: Float): String =
    when {
        rate >= 80f -> "On track"
        rate >= 60f -> "Needs attention"
        else -> "At risk"
    }
