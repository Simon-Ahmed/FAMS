package com.fams.app.ui.screens.teacher

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fams.app.data.export.ReportExporter
import com.fams.app.domain.analytics.AcademicAnalytics
import com.fams.app.domain.model.AttendanceRecord
import com.fams.app.domain.model.AttendanceStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class ReportFormat(val label: String, val mimeType: String, val extension: String) {
    PDF("PDF", "application/pdf", "pdf"),
    EXCEL("Excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "xlsx")
}

private enum class AttendanceFilter(val label: String) {
    ALL("All statuses"),
    PRESENT("Present"),
    ABSENT("Absent"),
    LATE("Late")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherAnalyticsScreen(
    viewModel: TeacherAnalyticsViewModel = viewModel(factory = TeacherAnalyticsViewModel.Factory)
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingExport by remember {
        mutableStateOf<PendingAttendanceExport?>(null)
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val export = pendingExport ?: return@rememberLauncherForActivityResult
        pendingExport = null
        uri ?: return@rememberLauncherForActivityResult
        exportAttendance(
            context = context,
            scope = scope,
            uri = uri,
            sectionName = export.sectionName,
            dateLabel = export.dateLabel,
            records = export.records,
            asExcel = false
        )
    }
    val excelLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        val export = pendingExport ?: return@rememberLauncherForActivityResult
        pendingExport = null
        uri ?: return@rememberLauncherForActivityResult
        exportAttendance(
            context = context,
            scope = scope,
            uri = uri,
            sectionName = export.sectionName,
            dateLabel = export.dateLabel,
            records = export.records,
            asExcel = true
        )
    }

    val selectedSectionName = state.sections
        .find { it.first == state.selectedSectionId }
        ?.second
        ?: "Select section"

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Academic insights",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Review attendance and grade performance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = { showExportDialog = true },
                    enabled = state.sections.isNotEmpty()
                ) {
                    Icon(
                        Icons.Default.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Download")
                }
            }

            SectionSelector(
                sections = state.sections,
                selectedSectionId = state.selectedSectionId,
                onSectionSelected = viewModel::selectSection
            )
        }

        if (state.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                item {
                    val rate = AcademicAnalytics.calculateAttendanceRate(state.attendanceRecords)
                    val presentCount = state.attendanceRecords.count { it.status == AttendanceStatus.PRESENT }
                    val lateCount = state.attendanceRecords.count { it.status == AttendanceStatus.LATE }
                    val absentCount = state.attendanceRecords.count { it.status == AttendanceStatus.ABSENT }
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        "Section attendance",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "$presentCount present · $lateCount late · $absentCount absent",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    "${rate.toInt()}%",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (rate / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            )
                        }
                    }
                }

                if (state.atRiskStudents.isNotEmpty()) {
                    item {
                        Text(
                            "At-risk students",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    items(state.atRiskStudents) { student ->
                        ElevatedCard(
                            colors = CardDefaults.elevatedCardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            ),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                Modifier
                                    .padding(16.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        student.studentName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        "Attendance: ${student.attendanceRate.toInt()}%",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Icon(
                                    Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                item {
                    Text(
                        "Grade distribution",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                item {
                    if (state.grades.isEmpty()) {
                        AnalyticsEmptyState("No grades recorded for this section.")
                    } else {
                        val letterOrder = listOf("A+", "A", "A-", "B+", "B", "B-", "C+", "C", "C-", "D", "F")
                        val distribution = state.grades
                            .groupBy {
                                it.letterGrade.ifEmpty {
                                    AcademicAnalytics.scoreToLetter(it.value)
                                }
                            }
                            .mapValues { it.value.size }
                            .toList()
                            .sortedBy { (letter, _) ->
                                letterOrder.indexOf(letter).let { if (it >= 0) it else Int.MAX_VALUE }
                            }
                        val avgScore = state.grades.map { it.value }.average()

                        ElevatedCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(
                                Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${state.grades.size} graded entries",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "Avg: ${String.format(Locale.US, "%.1f", avgScore)}%",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                HorizontalDivider()
                                distribution.forEach { (letter, count) ->
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(letter, style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            count.toString(),
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { count.toFloat() / state.grades.size },
                                        modifier = Modifier.fillMaxWidth(),
                                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    )
                                }
                            }
                        }
                    }
                }

                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }

    if (showExportDialog) {
        DownloadReportDialog(
            sectionName = selectedSectionName,
            records = state.attendanceRecords,
            onDismiss = { showExportDialog = false },
            onExport = { format, filteredRecords, dateLabel ->
                showExportDialog = false
                val date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                val safeSection = selectedSectionName.replace(Regex("[^A-Za-z0-9_-]"), "_")
                val fileName = "FAMS_${safeSection}_${date}.${format.extension}"
                pendingExport = PendingAttendanceExport(
                    sectionName = selectedSectionName,
                    dateLabel = dateLabel,
                    records = filteredRecords
                )
                when (format) {
                    ReportFormat.PDF -> pdfLauncher.launch(fileName)
                    ReportFormat.EXCEL -> excelLauncher.launch(fileName)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SectionSelector(
    sections: List<Pair<String, String>>,
    selectedSectionId: String,
    onSectionSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = sections.find { it.first == selectedSectionId }?.second
        ?: "Select section"

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        OutlinedTextField(
            value = selectedName,
            onValueChange = {},
            readOnly = true,
            label = { Text("Section") },
            leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            sections.forEach { (id, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        onSectionSelected(id)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DownloadReportDialog(
    sectionName: String,
    records: List<AttendanceRecord>,
    onDismiss: () -> Unit,
    onExport: (ReportFormat, List<AttendanceRecord>, String) -> Unit
) {
    var selectedSubject by remember { mutableStateOf("All") }
    var selectedStatus by remember { mutableStateOf(AttendanceFilter.ALL) }
    var selectedFormat by remember { mutableStateOf(ReportFormat.PDF) }
    var startDate by remember { mutableStateOf<LocalDate?>(null) }
    var endDate by remember { mutableStateOf<LocalDate?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val subjects = remember(records) {
        records.map { it.subjectId to it.subjectName }.distinct()
    }
    val filteredRecords = remember(records, selectedSubject, selectedStatus, startDate, endDate) {
        records.filter { record ->
            val subjectMatches = selectedSubject == "All" || record.subjectId == selectedSubject
            val statusMatches = when (selectedStatus) {
                AttendanceFilter.ALL -> true
                AttendanceFilter.PRESENT -> record.status == AttendanceStatus.PRESENT
                AttendanceFilter.ABSENT -> record.status == AttendanceStatus.ABSENT
                AttendanceFilter.LATE -> record.status == AttendanceStatus.LATE
            }
            val recordDate = runCatching { LocalDate.parse(record.date) }.getOrNull()
            val startMatches = startDate == null || (recordDate != null && !recordDate.isBefore(startDate))
            val endMatches = endDate == null || (recordDate != null && !recordDate.isAfter(endDate))
            subjectMatches && statusMatches && startMatches && endMatches
        }
    }
    val subjectName = subjects.find { it.first == selectedSubject }?.second ?: "All subjects"
    val dateLabel = when {
        startDate != null && endDate != null ->
            "${startDate!!.format(DateTimeFormatter.ISO_LOCAL_DATE)} to ${
                endDate!!.format(DateTimeFormatter.ISO_LOCAL_DATE)
            }"
        startDate != null -> "From ${startDate!!.format(DateTimeFormatter.ISO_LOCAL_DATE)}"
        endDate != null -> "Until ${endDate!!.format(DateTimeFormatter.ISO_LOCAL_DATE)}"
        else -> "All dates"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.FilterAlt, contentDescription = null) },
        title = { Text("Download report") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Choose filters for your report.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                ReportSelector(
                    label = "Subject",
                    selectedLabel = subjectName,
                    options = listOf("All" to "All subjects") + subjects,
                    onSelected = { selectedSubject = it }
                )

                ReportSelector(
                    label = "Status",
                    selectedLabel = selectedStatus.label,
                    options = AttendanceFilter.entries.map { it.name to it.label },
                    onSelected = {
                        selectedStatus = AttendanceFilter.valueOf(it)
                    }
                )

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.DateRange, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(dateLabel)
                }

                ReportSelector(
                    label = "Format",
                    selectedLabel = selectedFormat.label,
                    options = ReportFormat.entries.map { it.name to it.label },
                    onSelected = {
                        selectedFormat = ReportFormat.valueOf(it)
                    }
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Records to export",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            filteredRecords.size.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onExport(selectedFormat, filteredRecords, dateLabel)
                },
                enabled = filteredRecords.isNotEmpty()
            ) {
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Download")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )

    if (showDatePicker) {
        AttendanceDateRangeDialog(
            initialStart = startDate,
            initialEnd = endDate,
            onDismiss = { showDatePicker = false },
            onConfirm = { start, end ->
                startDate = start
                endDate = end
                showDatePicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportSelector(
    label: String,
    selectedLabel: String,
    options: List<Pair<String, String>>,
    onSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it }
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        onSelected(value)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttendanceDateRangeDialog(
    initialStart: LocalDate?,
    initialEnd: LocalDate?,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate?, LocalDate?) -> Unit
) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialStart?.toEpochMillis(),
        initialSelectedEndDateMillis = initialEnd?.toEpochMillis()
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(
                        state.selectedStartDateMillis?.toLocalDate(),
                        state.selectedEndDateMillis?.toLocalDate()
                    )
                }
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onConfirm(null, null) }) {
                    Text("Clear")
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        },
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false // Allows the dialog to be full-screen on small devices
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false),
            color = MaterialTheme.colorScheme.surface
        ) {
            DateRangePicker(
                state = state,
                modifier = Modifier.heightIn(max = 500.dp), // Constrain height for budget screens
                title = {
                    Text(
                        "Select report dates",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                headline = {
                    DateRangePickerDefaults.DateRangePickerHeadline(
                        selectedStartDateMillis = state.selectedStartDateMillis,
                        selectedEndDateMillis = state.selectedEndDateMillis,
                        displayMode = state.displayMode,
                        dateFormatter = DatePickerDefaults.dateFormatter(),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            )
        }
    }
}

@Composable
private fun AnalyticsEmptyState(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            message,
            modifier = Modifier.padding(20.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun LocalDate.toEpochMillis(): Long =
    atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toLocalDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

private data class PendingAttendanceExport(
    val sectionName: String,
    val dateLabel: String,
    val records: List<AttendanceRecord>
)

private fun exportAttendance(
    context: android.content.Context,
    scope: kotlinx.coroutines.CoroutineScope,
    uri: android.net.Uri,
    sectionName: String,
    dateLabel: String,
    records: List<AttendanceRecord>,
    asExcel: Boolean
) {
    scope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    if (asExcel) {
                        ReportExporter.exportAttendanceExcel(
                            outputStream = stream,
                            sectionLabel = sectionName,
                            dateLabel = dateLabel,
                            records = records
                        )
                    } else {
                        ReportExporter.exportAttendancePdf(
                            outputStream = stream,
                            sectionLabel = sectionName,
                            dateLabel = dateLabel,
                            records = records
                        )
                    }
                }
            }
        }
        Toast.makeText(
            context,
            if (result.isSuccess) "Report downloaded" else "Download failed",
            Toast.LENGTH_SHORT
        ).show()
    }
}
