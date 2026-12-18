package com.fams.app.ui.screens.student

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fams.app.data.export.ReportExporter
import com.fams.app.domain.analytics.AcademicAnalytics
import com.fams.app.domain.analytics.AcademicStanding
import com.fams.app.domain.model.*
import com.fams.app.ui.components.FamsStatCard
import com.fams.app.ui.components.QrCheckInDialog
import com.fams.app.ui.components.AttendanceOverviewCard
import com.fams.app.ui.components.AttendanceHistory
import com.fams.app.ui.components.PdfViewerDialog
import com.fams.app.ui.i18n.LocalAppStrings
import com.fams.app.ui.shared.courses.AcademicCoursesScreen
import com.fams.app.ui.shared.schedule.AcademicScheduleScreen
import com.fams.app.ui.util.FileHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

// ── Home Screen ───────────────────────────────────────────────────────────────

@Composable
fun StudentHomeScreen(
    state: StudentUiState,
    viewModel: StudentViewModel,
    onNavigateToTab: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPlacementWizard by remember { mutableStateOf(false) }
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
        state.activePlacementCycle?.let { cycle ->
            item {
                StudentPlacementBanner(
                    cycle = cycle,
                    application = state.myPlacementApplication,
                    onOpenWizard = { showPlacementWizard = true }
                )
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FamsStatCard(
                    Modifier
                        .weight(1f)
                        .clickable { onNavigateToTab(1) },
                    Icons.Default.Today,
                    "Today's Classes",
                    state.todayClasses.size.toString(),
                    MaterialTheme.colorScheme.primaryContainer
                )
                FamsStatCard(
                    Modifier
                        .weight(1f)
                        .clickable { onNavigateToTab(2) },
                    Icons.Default.BarChart,
                    "Attendance",
                    "${attendanceRate.toInt()}%",
                    MaterialTheme.colorScheme.secondaryContainer
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FamsStatCard(
                    Modifier
                        .weight(1f)
                        .clickable { onNavigateToTab(2) },
                    Icons.Default.Assignment,
                    "Pending",
                    upcoming.size.toString(),
                    MaterialTheme.colorScheme.tertiaryContainer
                )
                FamsStatCard(
                    Modifier.weight(1f),
                    Icons.Default.Grade,
                    "GPA (4.0)",
                    riskAlert.gpa?.let { String.format("%.2f", it) } ?: "--",
                    MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Today's Classes", style = MaterialTheme.typography.titleMedium)
                if (state.schedule.isNotEmpty()) {
                    TextButton(
                        onClick = { onNavigateToTab(1) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("Full Schedule")
                    }
                }
            }
        }
        if (state.todayClasses.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No classes scheduled for today.",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(state.todayClasses, key = { it.id.ifBlank { "${it.day}_${it.startTime}_${it.subjectId}" } }) { entry ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToTab(1) }
                ) {
                    Row(
                        modifier = Modifier
                            .padding(12.dp)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.subjectName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${entry.teacherName.ifBlank { "Teacher TBA" }} • ${entry.startTime}–${entry.endTime}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (entry.roomName.isNotBlank()) {
                            Text(
                                entry.roomName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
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

    if (showPlacementWizard && state.activePlacementCycle != null) {
        StudentPlacementWizardDialog(
            cycle = state.activePlacementCycle,
            streamName = state.streamName,
            existingApplication = state.myPlacementApplication,
            onDismiss = { showPlacementWizard = false },
            onSubmit = { choices ->
                viewModel.submitPlacementChoices(choices)
                showPlacementWizard = false
            }
        )
    }
}

// ── Schedule Screen ───────────────────────────────────────────────────────────

@Composable
fun StudentScheduleScreen(state: StudentUiState) {
    AcademicScheduleScreen(
        schedule = state.schedule,
        todayClasses = state.todayClasses,
        isLoading = state.isLoading
    )
}

// ── Courses Screen ────────────────────────────────────────────────────────────

@Composable
fun StudentCoursesScreen(state: StudentUiState, viewModel: StudentViewModel) {
    AcademicCoursesScreen(
        schedule = state.schedule,
        tabLabels = listOf("Materials", "Assignments", "Quizzes", "Grades", "Attendance")
    ) { course, selectedTab ->
        when (selectedTab) {
            0 -> StudentMaterialsTab(state, course.id)
            1 -> StudentAssignmentsTab(state, viewModel, course.id)
            2 -> StudentQuizzesTab(state, viewModel, course.id)
            3 -> StudentGradesTab(state, course.id)
            4 -> StudentAttendanceTab(state, viewModel, course.id)
        }
    }
}

@Composable
fun StudentMaterialsTab(state: StudentUiState, subjectId: String) {
    val context = LocalContext.current
    val mats = state.materials.filter { it.subjectId == subjectId }
    var pdfAttachment by remember { mutableStateOf<Pair<String, String>?>(null) }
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
                            onClick = {
                                if (mat.fileName.endsWith(".pdf", ignoreCase = true) ||
                                    mat.fileUrl.endsWith(".pdf", ignoreCase = true)
                                ) {
                                    pdfAttachment = mat.fileUrl to mat.fileName
                                } else {
                                    FileHelper.openFileOrUrl(context, mat.fileUrl, mat.attachmentType)
                                }
                            },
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

                    pdfAttachment?.let { (url, name) ->
                        PdfViewerDialog(
                            url = url,
                            fileName = name,
                            onDismiss = { pdfAttachment = null }
                        )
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
        // Auto-dismiss dialog when upload succeeds
        LaunchedEffect(state.successMessage) {
            if (state.successMessage == "Assignment submitted successfully") {
                showSubmitDialog = null
            }
        }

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

                    if (state.isLoading) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (state.uploadProgress != null) {
                                LinearProgressIndicator(
                                    progress = { state.uploadProgress ?: 0f },
                                    modifier = Modifier.fillMaxWidth().height(8.dp),
                                    strokeCap = StrokeCap.Round
                                )
                                Text(
                                    text = "Uploading: ${(state.uploadProgress!! * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                CircularProgressIndicator()
                                Text(
                                    text = "Processing...",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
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
                    enabled = !state.isLoading,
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
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Assessments & Grades", style = MaterialTheme.typography.titleMedium) }
        if (grades.isEmpty()) item { Text("No grades recorded yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(grades, key = { it.id.ifBlank { it.subjectId } }) { grade ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(grade.subjectName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(grade.recordedAt)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${grade.value.toInt()}%",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                grade.letterGrade,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (grade.assessments.isNotEmpty()) {
                        HorizontalDivider()
                        Text(
                            "Assessment Breakdown",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        grade.assessments.forEach { item ->
                            val scoreText = if (item.score % 1.0 == 0.0) item.score.toInt().toString()
                            else String.format(Locale.US, "%.1f", item.score)
                            val maxText = if (item.maxScore % 1.0 == 0.0) item.maxScore.toInt().toString()
                            else String.format(Locale.US, "%.1f", item.maxScore)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(item.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "$scoreText / $maxText",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StudentAttendanceTab(state: StudentUiState, viewModel: StudentViewModel, subjectId: String) {
    val records = state.attendanceRecords.filter { it.subjectId == subjectId }
    var showQrDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            AttendanceOverviewCard(
                records = records,
                onCheckIn = { showQrDialog = true }
            )
        }
        item {
            AttendanceHistory(records = records)
        }
    }

    if (showQrDialog) {
        QrCheckInDialog(
            onDismiss = { showQrDialog = false },
            onSubmitCode = { viewModel.checkInWithQrCode(it) }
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
