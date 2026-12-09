package com.fams.app.ui.screens.student

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fams.app.data.export.ReportExporter
import com.fams.app.domain.analytics.AcademicAnalytics
import com.fams.app.domain.analytics.AcademicStanding
import com.fams.app.domain.model.*
import com.fams.app.ui.components.AccessibilitySettingsCard
import com.fams.app.ui.components.FamsStatCard
import com.fams.app.ui.i18n.LocalAppStrings
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.fams.app.ui.util.FileHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

// ── Home Screen ───────────────────────────────────────────────────────────────

@Composable
fun StudentHomeScreen(state: StudentUiState, viewModel: StudentViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val riskAlert = AcademicAnalytics.evaluateStudentRisk(
        grades = state.grades,
        attendance = state.attendanceRecords,
        assignments = state.assignments,
        submissions = state.mySubmissions,
        quizzes = state.quizzes,
        quizSessions = state.quizSessions
    )
    val assessment = AcademicAnalytics.evaluateAssessmentProgress(
        assignments = state.assignments,
        submissions = state.mySubmissions,
        quizzes = state.quizzes,
        quizSessions = state.quizSessions
    )
    val subjectSummaries = AcademicAnalytics.summarizeBySubject(state.grades, state.attendanceRecords)
    val attendanceRate = riskAlert.overallAttendanceRate ?: 0f
    val upcoming = state.assignments.filter { it.deadline > System.currentTimeMillis() }
        .sortedBy { it.deadline }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        ReportExporter.exportStudentTranscriptPdf(
                            outputStream = stream,
                            student = state.currentUser,
                            grades = state.grades,
                            attendance = state.attendanceRecords
                        )
                    } ?: error("Unable to open destination file.")
                }
            }
            val msg = if (result.isSuccess) "Transcript PDF saved"
            else "Export failed: ${result.exceptionOrNull()?.message}"
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Text("Hello, ${state.currentUser?.fullName?.split(" ")?.firstOrNull() ?: "Student"}!",
                style = MaterialTheme.typography.headlineSmall)
            Text(SimpleDateFormat("EEEE, MMM d", Locale.getDefault()).format(Date()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FamsStatCard(Modifier.weight(1f), Icons.Default.Today, "Today's Classes",
                    state.todayClasses.size.toString(), MaterialTheme.colorScheme.primaryContainer)
                FamsStatCard(Modifier.weight(1f), Icons.Default.BarChart, "Attendance",
                    "${attendanceRate.toInt()}%", MaterialTheme.colorScheme.secondaryContainer)
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FamsStatCard(Modifier.weight(1f), Icons.Default.Assignment, "Pending",
                    upcoming.size.toString(), MaterialTheme.colorScheme.tertiaryContainer)
                FamsStatCard(Modifier.weight(1f), Icons.Default.Grade, "GPA (4.0)",
                    riskAlert.gpa?.let { String.format("%.2f", it) } ?: "--",
                    MaterialTheme.colorScheme.surfaceVariant)
            }
        }

        item {
            val containerColor = when {
                riskAlert.isAtRisk -> MaterialTheme.colorScheme.errorContainer
                riskAlert.standing == AcademicStanding.DEANS_LIST -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            val contentColor = when {
                riskAlert.isAtRisk -> MaterialTheme.colorScheme.onErrorContainer
                riskAlert.standing == AcademicStanding.DEANS_LIST -> MaterialTheme.colorScheme.onPrimaryContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = containerColor)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (riskAlert.isAtRisk) Icons.Default.Warning else Icons.Default.School,
                        contentDescription = null,
                        tint = contentColor
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Academic Standing: ${riskAlert.standing.label}",
                            style = MaterialTheme.typography.titleSmall,
                            color = contentColor
                        )
                        if (riskAlert.isAtRisk) {
                            val reasons = buildList {
                                if (riskAlert.overallAttendanceRate != null &&
                                    riskAlert.overallAttendanceRate < AcademicAnalytics.ATTENDANCE_RISK_THRESHOLD) {
                                    add("Overall attendance is ${riskAlert.overallAttendanceRate.toInt()}% (below 75%)")
                                }
                                if (riskAlert.standing == AcademicStanding.ACADEMIC_WARNING) {
                                    add("GPA is below 2.00")
                                }
                                if (riskAlert.lowAttendanceSubjects.isNotEmpty()) {
                                    add("Low attendance in ${riskAlert.lowAttendanceSubjects.joinToString { it.subjectName }}")
                                }
                                if (riskAlert.missedAssignmentsCount > 0) {
                                    add("${riskAlert.missedAssignmentsCount} missed assignment(s)")
                                }
                                if (riskAlert.averageQuizPercent != null &&
                                    riskAlert.averageQuizPercent < AcademicAnalytics.ASSESSMENT_RISK_THRESHOLD) {
                                    add("Quiz avg ${riskAlert.averageQuizPercent.toInt()}% (below 50%)")
                                }
                                if (riskAlert.averageAssignmentPercent != null &&
                                    riskAlert.averageAssignmentPercent < AcademicAnalytics.ASSESSMENT_RISK_THRESHOLD) {
                                    add("Assignment avg ${riskAlert.averageAssignmentPercent.toInt()}% (below 50%)")
                                }
                            }
                            Text(
                                text = reasons.joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = contentColor
                            )
                        } else {
                            Text(
                                text = "Attendance, assessments, and academic standing are on track.",
                                style = MaterialTheme.typography.bodySmall,
                                color = contentColor
                            )
                        }
                    }
                }
            }
        }

        if (assessment.totalAvailableQuizzes > 0 || assessment.dueSoonAssignments.isNotEmpty() ||
            assessment.averageQuizPercent != null || assessment.averageAssignmentPercent != null) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Assessment & Deadline Status", style = MaterialTheme.typography.titleSmall)
                        val quizAvgText = assessment.averageQuizPercent?.let { "${it.toInt()}%" } ?: "--"
                        val assignAvgText = assessment.averageAssignmentPercent?.let { "${it.toInt()}%" } ?: "--"
                        Text(
                            text = "Quizzes: ${assessment.completedQuizzesCount}/${assessment.totalAvailableQuizzes} (Avg $quizAvgText)  •  Assignment Avg: $assignAvgText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (assessment.dueSoonAssignments.isNotEmpty()) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                text = "Due within 72 hours (${assessment.dueSoonAssignments.size}):",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            assessment.dueSoonAssignments.take(3).forEach { a ->
                                val dueStr = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(a.deadline))
                                Text(
                                    text = "• ${a.title} (${a.subjectName}) — $dueStr",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        if (subjectSummaries.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Subject Performance", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = {
                        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                        pdfLauncher.launch("FAMS_Transcript_$date.pdf")
                    }) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export PDF")
                    }
                }
            }
            items(subjectSummaries) { subj ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(subj.subjectName, style = MaterialTheme.typography.titleSmall)
                            val attText = subj.attendanceRate?.let {
                                "Attendance: ${it.toInt()}% (${subj.attendedCount}/${subj.totalSessions})"
                            } ?: "No attendance yet"
                            Text(
                                text = attText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (subj.attendanceRate != null &&
                                    subj.attendanceRate < AcademicAnalytics.ATTENDANCE_RISK_THRESHOLD)
                                    MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (subj.latestGrade != null) {
                            val letter = subj.latestGrade.letterGrade.ifBlank {
                                AcademicAnalytics.scoreToLetter(subj.latestGrade.value)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(letter, style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary)
                                Text("${subj.latestGrade.value.toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            Text("--", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item { Text("Today's Schedule", style = MaterialTheme.typography.titleMedium) }
        if (state.todayClasses.isEmpty()) {
            item { Card(modifier = Modifier.fillMaxWidth()) {
                Text("No classes today", modifier = Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        } else {
            items(state.todayClasses) { entry ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.width(60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(entry.startTime, style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary)
                            Text(entry.endTime, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.subjectName, style = MaterialTheme.typography.titleMedium)
                            Text("${entry.teacherName} • ${entry.roomName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item { Text("Upcoming Deadlines", style = MaterialTheme.typography.titleMedium) }
        items(upcoming.take(3)) { a ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(a.title, style = MaterialTheme.typography.titleSmall)
                        Text(a.subjectName, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary)
                    }
                    Text(SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(a.deadline)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error)
                }
            }
        }

        item { Text("Announcements", style = MaterialTheme.typography.titleMedium) }
        items(state.announcements.take(3)) { ann ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(ann.title, style = MaterialTheme.typography.titleSmall)
                    Text(ann.body, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    Text("— ${ann.authorName}", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

// ── Schedule Screen ───────────────────────────────────────────────────────────

@Composable
fun StudentScheduleScreen(state: StudentUiState) {
    val days = listOf("Monday","Tuesday","Wednesday","Thursday","Friday")
    var selectedDay by remember { mutableStateOf("Monday") }
    val dayEntries = state.schedule.filter { it.day == selectedDay }.sortedBy { it.startTime }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            days.forEach { day ->
                FilterChip(selected = selectedDay == day, onClick = { selectedDay = day },
                    label = { Text(day.take(3)) })
            }
        }
        if (dayEntries.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No classes on $selectedDay", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(dayEntries) { entry ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Column(modifier = Modifier.width(64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(entry.startTime, style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary)
                                Text(entry.endTime, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.subjectName, style = MaterialTheme.typography.titleMedium)
                                Text(entry.teacherName, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AssistChip(onClick = {}, label = { Text(entry.roomName) },
                                        leadingIcon = { Icon(Icons.Default.Room, null, Modifier.size(14.dp)) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── Courses Screen ────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentCoursesScreen(state: StudentUiState, viewModel: StudentViewModel) {
    val subjects = state.schedule.map { it.subjectId to it.subjectName }.distinct()
    var selectedSubject by remember { mutableStateOf<Pair<String,String>?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) }

    if (selectedSubject == null) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text("My Courses", style = MaterialTheme.typography.titleMedium) }
            items(subjects) { (id, name) ->
                Card(modifier = Modifier.fillMaxWidth(), onClick = { selectedSubject = id to name }) {
                    Row(modifier = Modifier.padding(16.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(name, style = MaterialTheme.typography.titleMedium)
                            val teacher = state.schedule.find { it.subjectId == id }?.teacherName ?: ""
                            if (teacher.isNotBlank())
                                Text(teacher, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Default.ChevronRight, null)
                    }
                }
            }
        }
    } else {
        val (subId, subName) = selectedSubject!!
        Column(modifier = Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                IconButton(onClick = { selectedSubject = null }) { Icon(Icons.Default.ArrowBack, null) }
                Text(subName, style = MaterialTheme.typography.titleLarge)
            }
            ScrollableTabRow(selectedTabIndex = selectedTab) {
                listOf("Materials","Assignments","Quizzes","Grades","Attendance").forEachIndexed { i, t ->
                    Tab(selected = selectedTab == i, onClick = { selectedTab = i }, text = { Text(t) })
                }
            }
            when (selectedTab) {
                0 -> StudentMaterialsTab(state, subId)
                1 -> StudentAssignmentsTab(state, viewModel, subId)
                2 -> StudentQuizzesTab(state, viewModel, subId)
                3 -> StudentGradesTab(state, subId)
                4 -> StudentAttendanceTab(state, viewModel, subId)
            }
        }
    }
}

@Composable
fun StudentMaterialsTab(state: StudentUiState, subjectId: String) {
    val context = LocalContext.current
    val mats = state.materials.filter { it.subjectId == subjectId }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Materials (${mats.size})", style = MaterialTheme.typography.titleMedium) }
        if (mats.isEmpty()) item { Text("No materials uploaded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(mats) { mat ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mat.title, style = MaterialTheme.typography.titleSmall)
                            Text("By ${mat.uploaderName}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (mat.fileName.isNotBlank()) {
                                Text(
                                    text = "📁 ${mat.fileName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }

                    if (mat.fileUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = { FileHelper.openFileOrUrl(context, mat.fileUrl, mat.attachmentType) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = if (mat.attachmentType == "local") Icons.Default.InsertDriveFile else Icons.Default.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Download / Open", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StudentAssignmentsTab(state: StudentUiState, viewModel: StudentViewModel, subjectId: String) {
    val context = LocalContext.current
    val assignments = state.assignments.filter { it.subjectId == subjectId }
    var showSubmitDialog by remember { mutableStateOf<Assignment?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Assignments (${assignments.size})", style = MaterialTheme.typography.titleMedium) }
        items(assignments) { a ->
            val submission = state.mySubmissions[a.id]
            val isPast = a.deadline < System.currentTimeMillis()
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(a.title, style = MaterialTheme.typography.titleMedium)
                        when {
                            submission?.grade != null -> Badge { Text("${submission.grade.toInt()}") }
                            submission != null -> AssistChip(onClick = {}, label = { Text("Submitted") })
                            isPast -> AssistChip(onClick = {}, label = { Text("Missed") },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer))
                            else -> Button(onClick = { showSubmitDialog = a },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) { Text("Submit") }
                        }
                    }
                    if (a.description.isNotBlank())
                        Text(a.description, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Due: ${SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date(a.deadline))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPast) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    
                    if (submission != null && submission.fileUrl.isNotBlank()) {
                        OutlinedButton(
                            onClick = { FileHelper.openFileOrUrl(context, submission.fileUrl, submission.attachmentType) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = if (submission.attachmentType == "local") Icons.Default.InsertDriveFile else Icons.Default.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (submission.fileName.isNotBlank()) "View ${submission.fileName}" else "View Submitted File",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    if (submission?.feedback?.isNotBlank() == true)
                        Text("Feedback: ${submission.feedback}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    showSubmitDialog?.let { a ->
        var text by remember { mutableStateOf("") }
        var attachmentType by remember { mutableStateOf("url") } // "url" or "local"
        var webUrl by remember { mutableStateOf("") }
        var selectedFileUri by remember { mutableStateOf("") }
        var selectedFileName by remember { mutableStateOf("") }
        var errorMessage by remember { mutableStateOf<String?>(null) }

        val filePickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                try {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) { }
                selectedFileUri = uri.toString()
                selectedFileName = FileHelper.getFileNameFromUri(context, uri)
                errorMessage = null
            }
        }

        AlertDialog(
            onDismissRequest = { showSubmitDialog = null },
            title = { Text("Submit Assignment: ${a.title}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it; errorMessage = null },
                        label = { Text("Text Answer / Notes") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 4
                    )

                    HorizontalDivider()

                    Text("Attachment Option (Optional):", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = attachmentType == "url",
                            onClick = { attachmentType = "url"; errorMessage = null },
                            label = { Text("Web URL") },
                            leadingIcon = { Icon(Icons.Default.Link, null, Modifier.size(16.dp)) }
                        )
                        FilterChip(
                            selected = attachmentType == "local",
                            onClick = { attachmentType = "local"; errorMessage = null },
                            label = { Text("Local File") },
                            leadingIcon = { Icon(Icons.Default.AttachFile, null, Modifier.size(16.dp)) }
                        )
                    }

                    if (attachmentType == "url") {
                        OutlinedTextField(
                            value = webUrl,
                            onValueChange = { webUrl = it; errorMessage = null },
                            label = { Text("File URL (Google Drive / Web link)") },
                            placeholder = { Text("https://drive.google.com/...") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    } else {
                        Button(
                            onClick = {
                                filePickerLauncher.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "application/msword",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "image/*",
                                        "*/*"
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.AttachFile, null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (selectedFileName.isBlank()) "Choose File from Device" else "Change File")
                        }
                        if (selectedFileName.isNotBlank()) {
                            Text(
                                text = "Attached: $selectedFileName",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (errorMessage != null) {
                        Text(
                            text = errorMessage!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val fileUrl: String
                        val fileName: String
                        if (attachmentType == "url") {
                            if (webUrl.isNotBlank() && !FileHelper.isValidHttpUrl(webUrl)) {
                                errorMessage = "Enter a valid URL starting with http:// or https://"
                                return@Button
                            }
                            fileUrl = webUrl.trim()
                            fileName = if (webUrl.isNotBlank()) "Submitted Link" else ""
                        } else {
                            fileUrl = selectedFileUri
                            fileName = selectedFileName
                        }

                        if (text.isBlank() && fileUrl.isBlank()) {
                            errorMessage = "Provide an answer text or attach a file/URL."
                            return@Button
                        }

                        viewModel.submitAssignment(a.id, text, fileUrl, fileName, attachmentType)
                        showSubmitDialog = null
                    }
                ) {
                    Text("Submit")
                }
            },
            dismissButton = { TextButton(onClick = { showSubmitDialog = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun StudentQuizzesTab(state: StudentUiState, viewModel: StudentViewModel, subjectId: String) {
    val quizzes = state.quizzes.filter { it.subjectId == subjectId && it.isAvailable }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Available Quizzes", style = MaterialTheme.typography.titleMedium) }
        if (quizzes.isEmpty()) item { Text("No quizzes available.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(quizzes) { quiz ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(quiz.title, style = MaterialTheme.typography.titleMedium)
                    Text("${quiz.questions.size} questions • ${quiz.timerMode.value} timer",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { viewModel.startQuiz(quiz) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Start Quiz")
                    }
                }
            }
        }
    }
}

@Composable
fun StudentGradesTab(state: StudentUiState, subjectId: String) {
    val grades = state.grades.filter { it.subjectId == subjectId }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Grades", style = MaterialTheme.typography.titleMedium) }
        if (grades.isEmpty()) item { Text("No grades recorded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(grades) { grade ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(grade.subjectName, style = MaterialTheme.typography.titleSmall)
                        Text(SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(grade.recordedAt)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${grade.value.toInt()}", style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.primary)
                        Text(grade.letterGrade, style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
fun StudentAttendanceTab(state: StudentUiState, viewModel: StudentViewModel, subjectId: String) {
    val records = state.attendanceRecords.filter { it.subjectId == subjectId }
    val present = records.count { it.status == AttendanceStatus.PRESENT }
    val rate = if (records.isEmpty()) 0f else present.toFloat() / records.size * 100f
    var showQrDialog by remember { mutableStateOf(false) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Attendance Rate", style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(onClick = { showQrDialog = true }) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("QR Check-In")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${rate.toInt()}%", style = MaterialTheme.typography.headlineMedium,
                            color = when { rate >= 80 -> MaterialTheme.colorScheme.primary
                                rate >= 60 -> androidx.compose.ui.graphics.Color(0xFFFFA000)
                                else -> MaterialTheme.colorScheme.error })
                        Text("$present / ${records.size} classes",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { (rate / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth())
                }
            }
        }
        items(records.sortedByDescending { it.date }) { record ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(record.date, style = MaterialTheme.typography.bodyMedium)
                    val (color, label) = when (record.status) {
                        AttendanceStatus.PRESENT -> MaterialTheme.colorScheme.primary to "Present"
                        AttendanceStatus.ABSENT -> MaterialTheme.colorScheme.error to "Absent"
                        AttendanceStatus.LATE -> androidx.compose.ui.graphics.Color(0xFFFFA000) to "Late"
                    }
                    Text(label, style = MaterialTheme.typography.labelMedium, color = color)
                }
            }
        }
    }

    if (showQrDialog) {
        val context = LocalContext.current
        var sessionCode by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showQrDialog = false },
            title = { Text("QR Attendance Check-In") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val options = GmsBarcodeScannerOptions.Builder()
                                .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                                .enableAutoZoom()
                                .build()
                            GmsBarcodeScanning.getClient(context, options)
                                .startScan()
                                .addOnSuccessListener { barcode ->
                                    val raw = barcode.rawValue ?: ""
                                    if (raw.isNotBlank()) {
                                        viewModel.checkInWithQrCode(raw)
                                        showQrDialog = false
                                    }
                                }
                                .addOnFailureListener { e ->
                                    Toast.makeText(
                                        context,
                                        "Camera scan unavailable: ${e.message}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Scan QR Code with Camera")
                    }
                    Text("Or enter the 6-character session code:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = sessionCode,
                        onValueChange = { sessionCode = it.uppercase() },
                        label = { Text("Session Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.checkInWithQrCode(sessionCode)
                        showQrDialog = false
                    },
                    enabled = sessionCode.isNotBlank()
                ) { Text("Check In") }
            },
            dismissButton = {
                TextButton(onClick = { showQrDialog = false }) { Text("Cancel") }
            }
        )
    }
}

// ── Notifications Screen ──────────────────────────────────────────────────────

@Composable
fun StudentNotificationsScreen(state: StudentUiState, viewModel: StudentViewModel) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("Notifications", style = MaterialTheme.typography.titleMedium)
                val unread = state.notifications.count { !it.isRead }
                if (unread > 0) Badge { Text(unread.toString()) }
            }
        }
        if (state.notifications.isEmpty()) {
            item { Text("No notifications.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(state.notifications) { notif ->
            Card(modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (!notif.isRead) MaterialTheme.colorScheme.primaryContainer
                                     else MaterialTheme.colorScheme.surface)) {
                Row(modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(notif.title, style = MaterialTheme.typography.titleSmall)
                        Text(notif.body, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(SimpleDateFormat("MMM d HH:mm", Locale.getDefault()).format(Date(notif.createdAt)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!notif.isRead) {
                        TextButton(onClick = { viewModel.markNotificationRead(notif.id) }) { Text("Read") }
                    }
                }
            }
        }
    }
}

// ── Profile Screen ────────────────────────────────────────────────────────────

@Composable
fun StudentProfileScreen(state: StudentUiState, onSignOut: () -> Unit,
    onThemeToggle: () -> Unit, isDarkTheme: Boolean) {
    val user = state.currentUser
    val gpa = if (state.grades.isEmpty()) 0.0 else state.grades.map { it.value }.average()
    val attendanceRate = if (state.attendanceRecords.isEmpty()) 0f
        else state.attendanceRecords.count { it.status == AttendanceStatus.PRESENT }.toFloat() /
             state.attendanceRecords.size * 100f

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.AccountCircle, null,
                    modifier = Modifier.size(80.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                Text(user?.fullName ?: "Student", style = MaterialTheme.typography.headlineSmall)
                Text("Student", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Profile Information", style = MaterialTheme.typography.titleMedium)
                    HorizontalDivider()
                    ProfileInfoRow(Icons.Default.Email, "Email", user?.email ?: "")
                    ProfileInfoRow(Icons.Default.Phone, "Phone", user?.phone.takeIf { !it.isNullOrBlank() } ?: "Not set")
                    ProfileInfoRow(Icons.Default.Badge, "Student ID", user?.studentId.takeIf { !it.isNullOrBlank() } ?: "Not set")
                    ProfileInfoRow(Icons.Default.Group, "Section",
                        state.schedule.firstOrNull()?.sectionName ?: user?.sectionId ?: "Not assigned")
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Academic Summary", style = MaterialTheme.typography.titleMedium)
                    HorizontalDivider()
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val profileGpa = if (state.grades.isEmpty()) null else AcademicAnalytics.calculateGpa(state.grades)
                            Text(profileGpa?.let { String.format("%.2f", it) } ?: "--",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary)
                            Text("GPA (4.0)", style = MaterialTheme.typography.labelSmall)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${attendanceRate.toInt()}%", style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary)
                            Text("Attendance", style = MaterialTheme.typography.labelSmall)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(state.grades.size.toString(), style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary)
                            Text("Grades", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        item {
            val strings = LocalAppStrings.current
            Card(modifier = Modifier.fillMaxWidth()) {
                ListItem(headlineContent = { Text(strings.darkMode) },
                    leadingContent = { Icon(if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode, null) },
                    trailingContent = { Switch(checked = isDarkTheme, onCheckedChange = { onThemeToggle() }) })
            }
        }
        item { AccessibilitySettingsCard() }
        item {
            val strings = LocalAppStrings.current
            Button(onClick = onSignOut, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                Icon(Icons.Default.Logout, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(strings.signOut)
            }
        }
    }
}

@Composable
fun ProfileInfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
