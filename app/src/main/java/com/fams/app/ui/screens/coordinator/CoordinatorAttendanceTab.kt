package com.fams.app.ui.screens.coordinator

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fams.app.data.export.ReportExporter
import com.fams.app.domain.analytics.AcademicAnalytics
import com.fams.app.domain.analytics.StudentRiskSummary
import com.fams.app.domain.model.AttendanceRecord
import com.fams.app.domain.model.AttendanceStatus
import com.fams.app.domain.model.TeacherAttendanceRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.layout.RowScope

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoordinatorAttendanceTab(uiState: CoordinatorUiState, viewModel: CoordinatorViewModel) {
    val sectionMap = uiState.sections.associateBy { it.id }
    val selectedSectionName = when (uiState.attendanceSectionId) {
        "All" -> "All sections"
        else -> sectionMap[uiState.attendanceSectionId]?.name ?: "All sections"
    }

    var sectionMenuExpanded by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var audienceTab by remember { mutableIntStateOf(0) }
    var statusFilter by remember { mutableStateOf<AttendanceStatus?>(null) }
    val warnedStudentIds = remember { mutableStateListOf<String>() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        ReportExporter.exportAttendancePdf(
                            outputStream = stream,
                            sectionLabel = selectedSectionName,
                            dateLabel = uiState.attendanceDate,
                            records = uiState.attendanceRecords
                        )
                    } ?: error("Unable to open destination file.")
                }
            }
            val msg = if (result.isSuccess) "Attendance PDF saved"
            else "Export failed: ${result.exceptionOrNull()?.message}"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val excelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        ReportExporter.exportAttendanceExcel(
                            outputStream = stream,
                            sectionLabel = selectedSectionName,
                            dateLabel = uiState.attendanceDate,
                            records = uiState.attendanceRecords
                        )
                    } ?: error("Unable to open destination file.")
                }
            }
            val msg = if (result.isSuccess) "Attendance Excel (.xlsx) saved"
            else "Export failed: ${result.exceptionOrNull()?.message}"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    val filteredStudentRecords = remember(uiState.attendanceRecords, statusFilter, searchQuery) {
        uiState.attendanceRecords.filter { record ->
            val matchesStatus = statusFilter == null || record.status == statusFilter
            val matchesQuery = searchQuery.isBlank() ||
                record.studentName.contains(searchQuery, ignoreCase = true) ||
                record.subjectName.contains(searchQuery, ignoreCase = true)
            matchesStatus && matchesQuery
        }
    }

    val filteredTeacherRecords = remember(uiState.teacherAttendanceRecords, statusFilter, searchQuery) {
        uiState.teacherAttendanceRecords.filter { record ->
            val matchesStatus = statusFilter == null || record.status == statusFilter
            val matchesQuery = searchQuery.isBlank() ||
                record.teacherName.contains(searchQuery, ignoreCase = true) ||
                record.subjectName.contains(searchQuery, ignoreCase = true)
            matchesStatus && matchesQuery
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Attendance Monitoring", style = MaterialTheme.typography.titleLarge)
                        val dateSummary = uiState.attendanceDate.ifBlank { "All dates" }
                        Text(
                            "$selectedSectionName · $dateSummary",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showFilters = !showFilters }
                        ) {
                            Icon(
                                Icons.Default.Tune,
                                contentDescription = if (showFilters) "Hide filters" else "Show filters",
                                tint = if (showFilters || uiState.attendanceSectionId != "All" || uiState.attendanceDate.isNotBlank())
                                    MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = viewModel::loadAttendanceSummary,
                            enabled = !uiState.attendanceLoading
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh attendance")
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(if (audienceTab == 0) "Search student or subject" else "Search teacher or subject")
                    },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    }
                )

                AnimatedVisibility(visible = showFilters) {
                    Column(
                        modifier = Modifier.padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExposedDropdownMenuBox(
                                expanded = sectionMenuExpanded,
                                onExpandedChange = { sectionMenuExpanded = it },
                                modifier = Modifier.weight(1f)
                            ) {
                                OutlinedTextField(
                                    value = selectedSectionName,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Section") },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(sectionMenuExpanded) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().menuAnchor()
                                )
                                ExposedDropdownMenu(
                                    expanded = sectionMenuExpanded,
                                    onDismissRequest = { sectionMenuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("All sections") },
                                        onClick = {
                                            sectionMenuExpanded = false
                                            viewModel.updateAttendanceSection("All")
                                        }
                                    )
                                    uiState.sections.forEach { section ->
                                        DropdownMenuItem(
                                            text = { Text(section.name) },
                                            onClick = {
                                                sectionMenuExpanded = false
                                                viewModel.updateAttendanceSection(section.id)
                                            }
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { showDatePicker = true }
                            ) {
                                OutlinedTextField(
                                    value = uiState.attendanceDate,
                                    onValueChange = {},
                                    enabled = false,
                                    readOnly = true,
                                    label = { Text("Date") },
                                    placeholder = { Text("All dates") },
                                    trailingIcon = { Icon(Icons.Default.CalendarToday, contentDescription = null) },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        disabledTextColor = MaterialTheme.colorScheme.onSurface,
                                        disabledBorderColor = MaterialTheme.colorScheme.outline,
                                        disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        disabledPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val todayIso = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) }
                            FilterChip(
                                selected = uiState.attendanceDate == todayIso,
                                onClick = { viewModel.updateAttendanceDate(todayIso) },
                                label = { Text("Today") }
                            )
                            FilterChip(
                                selected = uiState.attendanceDate.isBlank(),
                                onClick = { viewModel.updateAttendanceDate("") },
                                label = { Text("All dates") }
                            )
                            Spacer(Modifier.weight(1f))
                            OutlinedButton(
                                onClick = {
                                    val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                                    pdfLauncher.launch("FAMS_Attendance_$date.pdf")
                                },
                                enabled = uiState.attendanceRecords.isNotEmpty(),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PDF")
                            }
                            OutlinedButton(
                                onClick = {
                                    val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                                    excelLauncher.launch("FAMS_Attendance_$date.xlsx")
                                },
                                enabled = uiState.attendanceRecords.isNotEmpty(),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Excel")
                            }
                        }
                    }
                }
            }
        }

        SecondaryTabRow(selectedTabIndex = audienceTab) {
            Tab(
                selected = audienceTab == 0,
                onClick = { audienceTab = 0; statusFilter = null },
                text = { Text("Students (${uiState.attendanceRecords.size})") }
            )
            Tab(
                selected = audienceTab == 1,
                onClick = { audienceTab = 1; statusFilter = null },
                text = { Text("Teachers (${uiState.teacherAttendanceRecords.size})") }
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (uiState.attendanceError != null) {
                item {
                    Text(
                        text = uiState.attendanceError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            if (audienceTab == 0) {
                val attendanceCount = uiState.attendanceRecords.size
                val presentCount = uiState.attendanceRecords.count { it.status == AttendanceStatus.PRESENT }
                val absentCount = uiState.attendanceRecords.count { it.status == AttendanceStatus.ABSENT }
                val lateCount = uiState.attendanceRecords.count { it.status == AttendanceStatus.LATE }
                val attendancePercentage = if (attendanceCount > 0) (presentCount.toFloat() / attendanceCount) * 100f else 0f

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SummaryCard(
                            title = "Entries",
                            value = attendanceCount.toString(),
                            icon = Icons.Default.Group,
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                        SummaryCard(
                            title = "Present",
                            value = presentCount.toString(),
                            icon = Icons.Default.CheckCircle,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        )
                        SummaryCard(
                            title = "Absent",
                            value = absentCount.toString(),
                            icon = Icons.Default.Warning,
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    }
                }

                item {
                    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Student Attendance Rate", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "$presentCount present · $lateCount late · $absentCount absent",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text("${attendancePercentage.toInt()}%", style = MaterialTheme.typography.headlineLarge)
                            LinearProgressIndicator(
                                progress = { (attendancePercentage / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth(),
                                color = when {
                                    attendancePercentage >= 80 -> MaterialTheme.colorScheme.primary
                                    attendancePercentage >= 60 -> Color(0xFFFFA000)
                                    else -> MaterialTheme.colorScheme.error
                                }
                            )
                        }
                    }
                }

                val atRiskStudents = AcademicAnalytics.summarizeStudentAttendanceRisk(uiState.attendanceRecords)
                    .filter { it.isAtRisk }

                if (atRiskStudents.isNotEmpty()) {
                    item {
                        Text("At-Risk Students (< 75%)", style = MaterialTheme.typography.titleMedium)
                    }
                    items(atRiskStudents, key = { "risk_${it.studentId}" }) { student ->
                        val isWarned = student.studentId in warnedStudentIds
                        AtRiskStudentRow(
                            student = student,
                            isWarned = isWarned,
                            onWarn = {
                                if (!isWarned) {
                                    warnedStudentIds.add(student.studentId)
                                    viewModel.sendAtRiskWarning(student)
                                }
                            }
                        )
                    }
                }

                item {
                    Text("Student Records (${filteredStudentRecords.size})", style = MaterialTheme.typography.titleMedium)
                }

                if (uiState.attendanceRecords.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = statusFilter == null,
                                onClick = { statusFilter = null },
                                label = { Text("All (${uiState.attendanceRecords.size})") }
                            )
                            FilterChip(
                                selected = statusFilter == AttendanceStatus.PRESENT,
                                onClick = { statusFilter = AttendanceStatus.PRESENT },
                                label = { Text("Present ($presentCount)") }
                            )
                            FilterChip(
                                selected = statusFilter == AttendanceStatus.LATE,
                                onClick = { statusFilter = AttendanceStatus.LATE },
                                label = { Text("Late ($lateCount)") }
                            )
                            FilterChip(
                                selected = statusFilter == AttendanceStatus.ABSENT,
                                onClick = { statusFilter = AttendanceStatus.ABSENT },
                                label = { Text("Absent ($absentCount)") }
                            )
                        }
                    }
                }

                if (uiState.attendanceLoading) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (filteredStudentRecords.isEmpty()) {
                    item {
                        val hasFilter = uiState.attendanceSectionId != "All" ||
                            uiState.attendanceDate.isNotBlank() ||
                            statusFilter != null ||
                            searchQuery.isNotBlank()
                        AttendanceEmptyState(
                            title = "No attendance records",
                            message = if (hasFilter) "No records match the selected filters."
                            else "Attendance records will appear here once sessions are recorded.",
                            showReset = hasFilter,
                            onReset = {
                                statusFilter = null
                                searchQuery = ""
                                viewModel.updateAttendanceSection("All")
                                viewModel.updateAttendanceDate("")
                            }
                        )
                    }
                } else {
                    items(
                        filteredStudentRecords,
                        key = { it.id.ifBlank { "${it.studentId}_${it.subjectId}_${it.date}_${it.sessionId}" } }
                    ) { record ->
                        AttendanceRecordRow(
                            record = record,
                            sectionName = sectionMap[record.sectionId]?.name ?: record.sectionId
                        )
                    }
                }
            } else {
                val teacherRecords = uiState.teacherAttendanceRecords
                val teacherPresent = teacherRecords.count { it.status == AttendanceStatus.PRESENT }
                val teacherLate = teacherRecords.count { it.status == AttendanceStatus.LATE }
                val teacherAbsent = teacherRecords.count { it.status == AttendanceStatus.ABSENT }

                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SummaryCard(
                            title = "Sessions",
                            value = teacherRecords.size.toString(),
                            icon = Icons.Default.Group,
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                        SummaryCard(
                            title = "Present",
                            value = teacherPresent.toString(),
                            icon = Icons.Default.CheckCircle,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        )
                        SummaryCard(
                            title = "Absent",
                            value = teacherAbsent.toString(),
                            icon = Icons.Default.Warning,
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    }
                }

                item {
                    Text("Teacher Attendance Records (${filteredTeacherRecords.size})", style = MaterialTheme.typography.titleMedium)
                }

                if (teacherRecords.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = statusFilter == null,
                                onClick = { statusFilter = null },
                                label = { Text("All (${teacherRecords.size})") }
                            )
                            FilterChip(
                                selected = statusFilter == AttendanceStatus.PRESENT,
                                onClick = { statusFilter = AttendanceStatus.PRESENT },
                                label = { Text("Present ($teacherPresent)") }
                            )
                            FilterChip(
                                selected = statusFilter == AttendanceStatus.LATE,
                                onClick = { statusFilter = AttendanceStatus.LATE },
                                label = { Text("Late ($teacherLate)") }
                            )
                            FilterChip(
                                selected = statusFilter == AttendanceStatus.ABSENT,
                                onClick = { statusFilter = AttendanceStatus.ABSENT },
                                label = { Text("Absent ($teacherAbsent)") }
                            )
                        }
                    }
                }

                if (uiState.attendanceLoading) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (filteredTeacherRecords.isEmpty()) {
                    item {
                        val hasFilter = statusFilter != null || searchQuery.isNotBlank()
                        AttendanceEmptyState(
                            title = "No teacher attendance records",
                            message = if (hasFilter) "No records match the selected filters."
                            else "Teacher attendance marked by class representatives will appear here.",
                            showReset = hasFilter,
                            onReset = {
                                statusFilter = null
                                searchQuery = ""
                            }
                        )
                    }
                } else {
                    items(
                        filteredTeacherRecords,
                        key = { it.id.ifBlank { "${it.teacherId}_${it.subjectId}_${it.date}" } }
                    ) { record ->
                        TeacherAttendanceRecordRow(
                            record = record,
                            sectionName = sectionMap[record.sectionId]?.name ?: record.sectionId
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = runCatching {
            LocalDate.parse(uiState.attendanceDate)
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        }.getOrNull()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val iso = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toString()
                            viewModel.updateAttendanceDate(iso)
                        }
                        showDatePicker = false
                    },
                    enabled = datePickerState.selectedDateMillis != null
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun AttendanceEmptyState(
    title: String,
    message: String,
    showReset: Boolean,
    onReset: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Default.EventAvailable,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (showReset) {
                TextButton(onClick = onReset) {
                    Text("Reset filters")
                }
            }
        }
    }
}

@Composable
private fun RowScope.SummaryCard(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: Color
) {
    Card(
        modifier = Modifier.weight(1f),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = LocalContentColor.current)
            Text(value, style = MaterialTheme.typography.headlineSmall)
            Text(title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun AtRiskStudentRow(
    student: StudentRiskSummary,
    isWarned: Boolean,
    onWarn: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Row(
            modifier = Modifier.padding(14.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    student.studentName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    "${student.attendanceRate.toInt()}% (${student.presentCount}/${student.totalSessions} present)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            OutlinedButton(
                onClick = onWarn,
                enabled = !isWarned
            ) {
                Text(if (isWarned) "Warned" else "Warn")
            }
        }
    }
}

@Composable
private fun AttendanceRecordRow(record: AttendanceRecord, sectionName: String) {
    Card(modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 4.dp), shape = RoundedCornerShape(14.dp)) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(record.studentName, style = MaterialTheme.typography.titleSmall)
                Text("$sectionName • ${record.subjectName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(record.date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusChip(status = record.status)
        }
    }
}

@Composable
private fun TeacherAttendanceRecordRow(record: TeacherAttendanceRecord, sectionName: String) {
    Card(modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 4.dp), shape = RoundedCornerShape(14.dp)) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(record.teacherName, style = MaterialTheme.typography.titleSmall)
                Text("$sectionName • ${record.subjectName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(record.date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusChip(status = record.status)
        }
    }
}

@Composable
private fun StatusChip(status: AttendanceStatus) {
    val (color, label) = when (status) {
        AttendanceStatus.PRESENT -> MaterialTheme.colorScheme.primary to "Present"
        AttendanceStatus.LATE -> Color(0xFFFFA000) to "Late"
        AttendanceStatus.ABSENT -> MaterialTheme.colorScheme.error to "Absent"
    }
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = label,
            color = color,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center
        )
    }
}
