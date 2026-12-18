package com.fams.app.ui.screens.teacher

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fams.app.domain.analytics.AcademicAnalytics
import com.fams.app.domain.model.*
import com.fams.app.ui.components.QrCodeGenerator
import com.fams.app.ui.components.attendanceStatusPresentation
import com.fams.app.ui.util.FileHelper
import java.text.SimpleDateFormat
import java.util.*

// ── Attendance ────────────────────────────────────────────────────────────────

@Composable
fun AttendanceTab(state: TeacherUiState, viewModel: TeacherViewModel, sectionId: String) {
    val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    val todaySubjects = state.schedule.filter { it.sectionId == sectionId }
    var selectedEntry by remember { mutableStateOf<ScheduleEntry?>(null) }
    val attendanceMap = remember { mutableStateMapOf<String, AttendanceStatus>() }

    LaunchedEffect(selectedEntry, state.todayClassAttendance, state.sectionStudents) {
        if (selectedEntry != null) {
            val existingByStudent = state.todayClassAttendance.associateBy { it.studentId }
            state.sectionStudents.forEach { s ->
                attendanceMap[s.uid] = existingByStudent[s.uid]?.status ?: AttendanceStatus.PRESENT
            }
        }
    }

    if (selectedEntry == null) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "Take attendance",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Choose a class to mark students or start a QR session.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (todaySubjects.isEmpty()) {
                item {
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
                                "No classes assigned",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "Attendance can be taken when a class is added to your schedule.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
            items(todaySubjects) { entry ->
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    onClick = {
                        selectedEntry = entry
                        viewModel.loadTodayClassAttendance(sectionId, entry.subjectId, today)
                    }
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Icon(
                                    Icons.Default.MenuBook,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    entry.subjectName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${entry.day} · ${entry.startTime}–${entry.endTime}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    selectedEntry = entry
                                    viewModel.loadTodayClassAttendance(sectionId, entry.subjectId, today)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Default.HowToReg,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Mark manually")
                            }
                            FilledTonalButton(
                                onClick = { viewModel.startQrSession(entry) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.Default.QrCode2,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Start QR")
                            }
                        }
                    }
                }
            }
        }
    } else {
        val entry = selectedEntry!!
        val existingByStudent = state.todayClassAttendance.associateBy { it.studentId }
        val hasExistingToday = existingByStudent.isNotEmpty()
        val presentCount = attendanceMap.values.count { it == AttendanceStatus.PRESENT }
        val lateCount = attendanceMap.values.count { it == AttendanceStatus.LATE }
        val absentCount = attendanceMap.values.count { it == AttendanceStatus.ABSENT }
        val markedCount = presentCount + lateCount + absentCount
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { selectedEntry = null }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        entry.subjectName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (hasExistingToday) {
                        Text(
                            "Existing attendance loaded · edit mode",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Text(
                            "$markedCount of ${state.sectionStudents.size} students marked",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    AttendanceCountSummary("Present", presentCount, Color(0xFF16A34A))
                    AttendanceCountSummary("Late", lateCount, Color(0xFFF59E0B))
                    AttendanceCountSummary("Absent", absentCount, MaterialTheme.colorScheme.error)
                }
            }
            LazyColumn(modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.sectionStudents) { student ->
                    val status = attendanceMap[student.uid] ?: AttendanceStatus.PRESENT
                    val existingRec = existingByStudent[student.uid]
                    val viaQr = existingRec != null && !existingRec.sessionId.endsWith(today)
                    val statusPresentation = attendanceStatusPresentation(status)
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = statusPresentation.color.copy(alpha = 0.14f)
                                ) {
                                    Icon(
                                        statusPresentation.icon,
                                        contentDescription = null,
                                        tint = statusPresentation.color,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        student.fullName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        if (viaQr) "Checked in via QR" else "Tap a status below",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (viaQr) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    AttendanceStatus.PRESENT,
                                    AttendanceStatus.LATE,
                                    AttendanceStatus.ABSENT
                                ).forEach { studentStatus ->
                                    val presentation = attendanceStatusPresentation(studentStatus)
                                    FilterChip(
                                        selected = status == studentStatus,
                                        onClick = { attendanceMap[student.uid] = studentStatus },
                                        label = {
                                            Text(
                                                presentation.label,
                                                modifier = Modifier.fillMaxWidth(),
                                                textAlign = TextAlign.Center
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                presentation.icon,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = presentation.color.copy(alpha = 0.16f),
                                            selectedLabelColor = presentation.color,
                                            selectedLeadingIconColor = presentation.color
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = status == studentStatus,
                                            borderColor = MaterialTheme.colorScheme.outline,
                                            selectedBorderColor = presentation.color
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Button(
                onClick = {
                    val records = state.sectionStudents.map { student ->
                        AttendanceRecord(
                            studentId = student.uid,
                            studentName = student.fullName,
                            teacherId = state.currentUser?.uid ?: "",
                            sectionId = sectionId,
                            subjectId = entry.subjectId,
                            subjectName = entry.subjectName,
                            date = today,
                            status = attendanceMap[student.uid] ?: AttendanceStatus.PRESENT,
                            sessionId = existingByStudent[student.uid]?.sessionId
                                ?.ifBlank { "${entry.subjectId}_$today" }
                                ?: "${entry.subjectId}_$today"
                        )
                    }
                    viewModel.submitAttendance(records, allowUpdate = hasExistingToday)
                    selectedEntry = null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                enabled = state.sectionStudents.isNotEmpty()
            ) {
                Text(if (hasExistingToday) "Update Attendance" else "Submit Attendance")
            }
        }
    }

    state.activeQrSession?.let { session ->
        val qrBitmap = remember(session.code) {
            QrCodeGenerator.generateBitmap("FAMS_ATT:${session.code}", 512)
        }
        val expiresText = remember(session.expiresAt) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(session.expiresAt))
        }
        AlertDialog(
            onDismissRequest = { viewModel.closeQrSession() },
            icon = {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        Icons.Default.QrCode2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            },
            title = { Text("QR attendance") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        session.subjectName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Attendance QR Code",
                            modifier = Modifier.size(200.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "SESSION CODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                session.code,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = {
                            if (state.sectionStudents.isEmpty()) 0f else
                                (state.qrSessionCheckIns.size.toFloat() / state.sectionStudents.size)
                                    .coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "${state.qrSessionCheckIns.size} of ${state.sectionStudents.size} checked in · expires $expiresText",
                        style = MaterialTheme.typography.labelMedium
                    )
                    if (state.qrSessionCheckIns.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            state.qrSessionCheckIns.take(5).forEach { rec ->
                                Text("• ${rec.studentName}", style = MaterialTheme.typography.bodySmall)
                            }
                            if (state.qrSessionCheckIns.size > 5) {
                                Text("...and ${state.qrSessionCheckIns.size - 5} more",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { viewModel.closeQrSession() }) { Text("Close Only") }
            },
            confirmButton = {
                Button(onClick = { viewModel.finalizeQrSessionWithAbsents() }) {
                    Text("Close & Mark Absent")
                }
            }
        )
    }
}

@Composable
private fun AttendanceCountSummary(label: String, count: Int, color: Color) {
    Column(
        modifier = Modifier.padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            count.toString(),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ── Materials ─────────────────────────────────────────────────────────────────

@Composable
fun MaterialsTab(state: TeacherUiState, viewModel: TeacherViewModel, sectionId: String) {
    val context = LocalContext.current
    var showAddDialog by remember { mutableStateOf(false) }
    val mats = state.materials.filter { it.sectionId == sectionId }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text("Materials (${mats.size})", style = MaterialTheme.typography.titleMedium) }
            items(mats) { mat ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically) {
                        Row(modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.PictureAsPdf, null,
                                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(mat.title, style = MaterialTheme.typography.titleSmall)
                                Text(mat.subjectName, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (mat.fileName.isNotBlank()) {
                                    Text(
                                        text = "File: ${mat.fileName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (mat.fileUrl.isNotBlank()) {
                                IconButton(onClick = {
                                    FileHelper.openFileOrUrl(context, mat.fileUrl, mat.attachmentType)
                                }) {
                                    Icon(
                                        imageVector = if (mat.attachmentType == "local") Icons.Default.InsertDriveFile else Icons.Default.OpenInNew,
                                        contentDescription = "Open Material",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            IconButton(onClick = { viewModel.deleteMaterial(mat.id, sectionId) }) {
                                Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(onClick = { showAddDialog = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)) { Icon(Icons.Default.Add, null) }
    }
    if (showAddDialog) {
        val subjects = state.schedule.filter { it.sectionId == sectionId }.map { it.subjectId to it.subjectName }.distinct()

        // Auto-dismiss dialog when upload succeeds
        LaunchedEffect(state.successMessage) {
            if (state.successMessage == "Material uploaded") {
                showAddDialog = false
            }
        }

        AddMaterialDialog(
            subjects = subjects,
            isLoading = state.isLoading,
            uploadProgress = state.uploadProgress,
            onDismiss = { showAddDialog = false },
            onConfirm = { title, subId, subName, fileUrl, fileName, attachmentType ->
                viewModel.addMaterial(
                    Material(
                        title = title,
                        subjectId = subId,
                        subjectName = subName,
                        sectionId = sectionId,
                        uploadedBy = state.currentUser?.uid ?: "",
                        uploaderName = state.currentUser?.fullName ?: "",
                        fileUrl = fileUrl,
                        fileName = fileName,
                        attachmentType = attachmentType
                    )
                )
            }
        )
    }
}

@Composable
fun AddMaterialDialog(
    subjects: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onConfirm: (title: String, subjectId: String, subjectName: String, fileUrl: String, fileName: String, attachmentType: String) -> Unit,
    isLoading: Boolean = false,
    uploadProgress: Float? = null
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf(subjects.firstOrNull()) }
    var attachmentType by remember { mutableStateOf("url") } // "url" or "local"
    var webUrl by remember { mutableStateOf("") }
    var selectedFileUri by remember { mutableStateOf<String>("") }
    var selectedFileName by remember { mutableStateOf<String>("") }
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
        onDismissRequest = onDismiss,
        title = { Text("Add Course Material") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorMessage = null },
                    label = { Text("Material Title") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Text("Subject:", style = MaterialTheme.typography.labelMedium)
                subjects.forEach { (id, name) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = sel?.first == id, onClick = { sel = id to name })
                        Text(name, style = MaterialTheme.typography.bodyMedium)
                    }
                }

                HorizontalDivider()

                Text("Attachment Method:", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = attachmentType == "url",
                        onClick = { attachmentType = "url"; errorMessage = null },
                        label = { Text("Shareable Web URL") },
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
                        label = { Text("Web URL (Google Drive / Web link)") },
                        placeholder = { Text("https://drive.google.com/...") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Text(
                        text = "ℹ️ Shared web URLs are openable by all students in your class.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            text = "Selected: $selectedFileName",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = "ℹ️ Local files selected via SAF remain openable on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isLoading) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (uploadProgress != null) {
                            LinearProgressIndicator(
                                progress = { uploadProgress },
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                                strokeCap = StrokeCap.Round
                            )
                            Text(
                                text = "Uploading: ${(uploadProgress * 100).toInt()}%",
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
                enabled = !isLoading,
                onClick = {
                    val s = sel ?: run {
                        errorMessage = "Please select a subject."
                        return@Button
                    }
                    if (title.isBlank()) {
                        errorMessage = "Please enter a material title."
                        return@Button
                    }
                    if (attachmentType == "url") {
                        if (webUrl.isBlank()) {
                            errorMessage = "Please enter a web URL."
                            return@Button
                        }
                        if (!FileHelper.isValidHttpUrl(webUrl)) {
                            errorMessage = "Enter a valid URL starting with http:// or https://"
                            return@Button
                        }
                        onConfirm(title, s.first, s.second, webUrl.trim(), "Shared Link", "url")
                    } else {
                        if (selectedFileUri.isBlank()) {
                            errorMessage = "Please select a local file."
                            return@Button
                        }
                        onConfirm(title, s.first, s.second, selectedFileUri, selectedFileName, "local")
                    }
                }
            ) {
                Text("Add Material")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// ── Assignments ───────────────────────────────────────────────────────────────

@Composable
fun AssignmentsTab(state: TeacherUiState, viewModel: TeacherViewModel, sectionId: String) {
    var showCreate by remember { mutableStateOf(false) }
    var selectedAssignment by remember { mutableStateOf<Assignment?>(null) }
    val assignments = state.assignments.filter { it.sectionId == sectionId }

    if (selectedAssignment == null) {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text("Assignments (${assignments.size})", style = MaterialTheme.typography.titleMedium) }
                items(assignments) { a ->
                    Card(modifier = Modifier.fillMaxWidth(), onClick = {
                        selectedAssignment = a; viewModel.loadSubmissions(a.id)
                    }) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(a.title, style = MaterialTheme.typography.titleMedium)
                            Text(a.subjectName, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary)
                            Text("Due: ${SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(a.deadline))}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            FloatingActionButton(onClick = { showCreate = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)) { Icon(Icons.Default.Add, null) }
        }
    } else {
        val a = selectedAssignment!!
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { selectedAssignment = null }) { Icon(Icons.Default.ArrowBack, null) }
                Text(a.title, style = MaterialTheme.typography.titleMedium)
            }
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text("Submissions (${state.submissions.size})", style = MaterialTheme.typography.titleMedium) }
                items(state.submissions) { sub ->
                    SubmissionCard(sub, onGrade = { g, f -> viewModel.gradeSubmission(sub.id, g, f) })
                }
            }
        }
    }

    if (showCreate) {
        val subjects = state.schedule.filter { it.sectionId == sectionId }.map { it.subjectId to it.subjectName }.distinct()
        CreateAssignmentDialog(subjects = subjects, onDismiss = { showCreate = false },
            onConfirm = { title, desc, subId, subName, deadline ->
                viewModel.createAssignment(Assignment(title = title, description = desc,
                    subjectId = subId, subjectName = subName, sectionId = sectionId,
                    teacherId = state.currentUser?.uid ?: "", deadline = deadline))
                showCreate = false
            })
    }
}

@Composable
fun SubmissionCard(sub: Submission, onGrade: (Double, String) -> Unit) {
    val context = LocalContext.current
    var showGrade by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(sub.studentName, style = MaterialTheme.typography.titleSmall)
                if (sub.grade != null) Badge { Text("${sub.grade.toInt()}") }
                else TextButton(onClick = { showGrade = true }) { Text("Grade") }
            }
            if (sub.textResponse.isNotBlank()) {
                Text(sub.textResponse, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (sub.fileUrl.isNotBlank()) {
                OutlinedButton(
                    onClick = { FileHelper.openFileOrUrl(context, sub.fileUrl, sub.attachmentType) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = if (sub.attachmentType == "local") Icons.Default.InsertDriveFile else Icons.Default.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (sub.fileName.isNotBlank()) "Open ${sub.fileName}" else "Open Attachment",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            if (sub.feedback.isNotBlank()) {
                Text("Feedback: ${sub.feedback}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
    }
    if (showGrade) GradeDialog(onDismiss = { showGrade = false },
        onConfirm = { g, f -> onGrade(g, f); showGrade = false })
}

@Composable
fun GradeDialog(onDismiss: () -> Unit, onConfirm: (Double, String) -> Unit) {
    var grade by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Grade Submission") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = grade, onValueChange = { grade = it },
                    label = { Text("Grade (0-100)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = feedback, onValueChange = { feedback = it },
                    label = { Text("Feedback") }, modifier = Modifier.fillMaxWidth(), maxLines = 3)
            }
        },
        confirmButton = {
            Button(onClick = { grade.toDoubleOrNull()?.let { onConfirm(it, feedback) } }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun CreateAssignmentDialog(subjects: List<Pair<String,String>>, onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, Long) -> Unit) {
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var sel by remember { mutableStateOf(subjects.firstOrNull()) }
    var days by remember { mutableStateOf("7") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Create Assignment") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it },
                    label = { Text("Title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it },
                    label = { Text("Description") }, modifier = Modifier.fillMaxWidth(), maxLines = 3)
                OutlinedTextField(value = days, onValueChange = { days = it },
                    label = { Text("Days until deadline") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                subjects.forEach { (id, name) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = sel?.first == id, onClick = { sel = id to name })
                        Text(name)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val s = sel ?: return@Button
                val deadline = System.currentTimeMillis() + (days.toLongOrNull() ?: 7L) * 86400000L
                if (title.isNotBlank()) onConfirm(title, desc, s.first, s.second, deadline)
            }) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ── Quizzes ───────────────────────────────────────────────────────────────────

@Composable
fun QuizzesTab(state: TeacherUiState, viewModel: TeacherViewModel, sectionId: String) {
    var showCreate by remember { mutableStateOf(false) }
    var selectedQuiz by remember { mutableStateOf<Quiz?>(null) }
    val quizzes = state.quizzes.filter { it.sectionId == sectionId }

    if (showCreate) {
        val subjects = state.schedule
            .filter { it.sectionId == sectionId }
            .map { it.subjectId to it.subjectName }
            .distinct()
        CreateQuizScreen(
            subjects = subjects,
            sectionId = sectionId,
            teacherId = state.currentUser?.uid ?: "",
            onDismiss = { showCreate = false },
            onConfirm = { quiz ->
                viewModel.createQuiz(quiz)
                showCreate = false
            }
        )
        return
    }

    if (selectedQuiz == null) {
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text("Quizzes (${quizzes.size})", style = MaterialTheme.typography.titleMedium) }
                if (quizzes.isEmpty()) {
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Quiz, null, modifier = Modifier.size(40.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(8.dp))
                                Text("No quizzes yet. Tap + to create one.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                items(quizzes) { quiz ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(quiz.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${quiz.questions.size} questions • ${quiz.subjectName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        if (quiz.timerMode == TimerMode.TOTAL)
                                            "Total: ${quiz.totalTimeSeconds / 60} min"
                                        else "${quiz.perQuestionSeconds}s per question",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Row(verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(if (quiz.isAvailable) "Live" else "Hidden",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (quiz.isAvailable) MaterialTheme.colorScheme.primary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant)
                                        Switch(checked = quiz.isAvailable,
                                            onCheckedChange = { viewModel.setQuizAvailability(quiz.id, it) })
                                    }
                                    TextButton(onClick = {
                                        selectedQuiz = quiz
                                        viewModel.loadQuizSessions(quiz.id)
                                    }) { Text("Results") }
                                }
                            }
                        }
                    }
                }
            }
            FloatingActionButton(onClick = { showCreate = true },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                Icon(Icons.Default.Add, null)
            }
        }
    } else {
        // Results / leaderboard view
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { selectedQuiz = null }) { Icon(Icons.Default.ArrowBack, null) }
                Column {
                    Text("${selectedQuiz!!.title} — Results", style = MaterialTheme.typography.titleMedium)
                    Text("${state.quizSessions.size} submissions",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.quizSessions.isEmpty()) {
                    item { Text("No submissions yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                itemsIndexed(state.quizSessions.sortedByDescending { it.score }) { index, session ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text("#${index + 1}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = when (index) {
                                        0 -> androidx.compose.ui.graphics.Color(0xFFFFD700)
                                        1 -> androidx.compose.ui.graphics.Color(0xFFC0C0C0)
                                        2 -> androidx.compose.ui.graphics.Color(0xFFCD7F32)
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    })
                                Text(session.studentName, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text("${session.score.toInt()} / ${session.maxScore.toInt()}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

// ── Grades & Assessments ──────────────────────────────────────────────────────

private val DEFAULT_ASSESSMENT_TEMPLATE = listOf(
    AssessmentTemplateItem("Mid Exam", 30.0),
    AssessmentTemplateItem("Assignment", 20.0),
    AssessmentTemplateItem("Final Exam", 50.0)
)

@Composable
fun GradesTab(state: TeacherUiState, viewModel: TeacherViewModel, sectionId: String) {
    val subjects = remember(state.schedule, sectionId) {
        state.schedule.filter { it.sectionId == sectionId }
            .map { it.subjectId to it.subjectName }
            .distinct()
    }
    var selectedSubjectId by remember(subjects) {
        mutableStateOf(subjects.firstOrNull()?.first.orEmpty())
    }
    val selectedSubject = subjects.firstOrNull { it.first == selectedSubjectId } ?: subjects.firstOrNull()

    val activeScheme = state.assessmentSchemes.firstOrNull {
        it.sectionId == sectionId && it.subjectId == selectedSubject?.first
    }
    val templateItems = activeScheme?.items?.takeIf { it.isNotEmpty() } ?: DEFAULT_ASSESSMENT_TEMPLATE

    var showDesignDialog by remember { mutableStateOf(false) }
    var selStudent by remember { mutableStateOf<User?>(null) }
    var existingGrade by remember { mutableStateOf<Grade?>(null) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Assessments & Grades", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Design the assessment structure once for the section, then enter each student's marks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (subjects.size > 1) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    subjects.forEach { (subId, subName) ->
                        FilterChip(
                            selected = selectedSubject?.first == subId,
                            onClick = { selectedSubjectId = subId },
                            label = { Text(subName) }
                        )
                    }
                }
            }
        }

        if (selectedSubject != null) {
            item {
                val totalWeight = templateItems.sumOf { it.maxScore }
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Section Assessment Design",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${selectedSubject.second} • Total Weight: ${formatMark(totalWeight)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            FilledTonalButton(
                                onClick = { showDesignDialog = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Design")
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            templateItems.forEach { item ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                ) {
                                    Text(
                                        "${item.name} (${formatMark(item.maxScore)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.sectionStudents.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Text(
                        "No students enrolled in this section yet.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (selectedSubject != null) {
            items(state.sectionStudents, key = { it.uid }) { student ->
                val grade = state.grades.find {
                    it.studentId == student.uid && it.subjectId == selectedSubject.first
                }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(student.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (student.studentId.isNotBlank()) {
                                    Text(
                                        student.studentId,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (grade != null) {
                                    Text(
                                        "${grade.value.toInt()}% (${grade.letterGrade})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                TextButton(onClick = {
                                    selStudent = student
                                    existingGrade = grade
                                }) {
                                    Text(if (grade != null) "Edit Marks" else "Enter Marks")
                                }
                            }
                        }

                        if (grade != null && grade.assessments.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                grade.assessments.forEach { item ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            "${item.name}: ${formatMark(item.score)}/${formatMark(item.maxScore)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDesignDialog && selectedSubject != null) {
        SectionAssessmentDesignDialog(
            subjectName = selectedSubject.second,
            initialItems = templateItems,
            onDismiss = { showDesignDialog = false },
            onSave = { items ->
                viewModel.saveAssessmentScheme(
                    sectionId = sectionId,
                    subjectId = selectedSubject.first,
                    subjectName = selectedSubject.second,
                    items = items
                )
                showDesignDialog = false
            }
        )
    }

    if (selStudent != null && selectedSubject != null) {
        StudentMarksDialog(
            studentName = selStudent!!.fullName,
            subjectName = selectedSubject.second,
            templateItems = templateItems,
            existingGrade = existingGrade,
            onDismiss = { selStudent = null },
            onSave = { totalPercent, items ->
                viewModel.saveGrade(
                    Grade(
                        studentId = selStudent!!.uid,
                        studentName = selStudent!!.fullName,
                        subjectId = selectedSubject.first,
                        subjectName = selectedSubject.second,
                        teacherId = state.currentUser?.uid ?: "",
                        value = totalPercent,
                        assessments = items
                    ),
                    sectionId
                )
                selStudent = null
            }
        )
    }
}

private data class EditableTemplateRow(
    val id: Int,
    var name: String,
    var maxScoreText: String
)

private fun formatMark(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.US, "%.1f", value)

@Composable
private fun SectionAssessmentDesignDialog(
    subjectName: String,
    initialItems: List<AssessmentTemplateItem>,
    onDismiss: () -> Unit,
    onSave: (List<AssessmentTemplateItem>) -> Unit
) {
    var nextRowId by remember { mutableIntStateOf(100) }
    val rows = remember(initialItems) {
        mutableStateListOf<EditableTemplateRow>().apply {
            initialItems.forEachIndexed { idx, item ->
                add(EditableTemplateRow(idx, item.name, formatMark(item.maxScore)))
            }
        }
    }
    var newName by remember { mutableStateOf("") }
    var newMax by remember { mutableStateOf("10") }
    var showAddForm by remember { mutableStateOf(false) }

    val totalWeight = rows.sumOf { (it.maxScoreText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Design Section Assessments", style = MaterialTheme.typography.titleMedium)
                Text(
                    "$subjectName • Applies to all students in section",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rows.forEachIndexed { idx, row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = row.name,
                            onValueChange = { rows[idx] = row.copy(name = it) },
                            label = { Text("Assessment") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f)
                        )
                        OutlinedTextField(
                            value = row.maxScoreText,
                            onValueChange = { rows[idx] = row.copy(maxScoreText = it) },
                            label = { Text("Max") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(0.75f)
                        )
                        if (rows.size > 1) {
                            IconButton(
                                onClick = { rows.removeAt(idx) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                if (showAddForm) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Add Assessment Component", style = MaterialTheme.typography.labelLarge)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("Quiz", "Lab Exam", "Project", "Test", "Presentation").forEach { preset ->
                                    AssistChip(
                                        onClick = { newName = preset },
                                        label = { Text(preset) }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = newName,
                                    onValueChange = { newName = it },
                                    label = { Text("Name") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.4f)
                                )
                                OutlinedTextField(
                                    value = newMax,
                                    onValueChange = { newMax = it },
                                    label = { Text("Max") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(0.8f)
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { showAddForm = false }) { Text("Cancel") }
                                Button(
                                    onClick = {
                                        val trimmed = newName.trim()
                                        if (trimmed.isNotBlank()) {
                                            rows.add(EditableTemplateRow(nextRowId++, trimmed, newMax.ifBlank { "10" }))
                                            newName = ""
                                            newMax = "10"
                                            showAddForm = false
                                        }
                                    },
                                    enabled = newName.isNotBlank() && (newMax.toDoubleOrNull() ?: 0.0) > 0.0
                                ) { Text("Add") }
                            }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = { showAddForm = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Assessment (Quiz, Lab Exam, etc.)")
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Total Weight", style = MaterialTheme.typography.labelLarge)
                        Text(
                            "${formatMark(totalWeight)} pts",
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
                    val valid = rows.mapNotNull { row ->
                        val name = row.name.trim()
                        val max = row.maxScoreText.toDoubleOrNull() ?: 0.0
                        if (name.isNotBlank() && max > 0.0) AssessmentTemplateItem(name, max) else null
                    }
                    if (valid.isNotEmpty()) onSave(valid)
                },
                enabled = totalWeight > 0.0 && rows.any { it.name.isNotBlank() }
            ) {
                Text("Save Design")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun StudentMarksDialog(
    studentName: String,
    subjectName: String,
    templateItems: List<AssessmentTemplateItem>,
    existingGrade: Grade?,
    onDismiss: () -> Unit,
    onSave: (Double, List<AssessmentItem>) -> Unit
) {
    val scoreTexts = remember(templateItems, existingGrade) {
        mutableStateListOf<String>().apply {
            val existingByName = existingGrade?.assessments.orEmpty()
                .associateBy { it.name.trim().lowercase() }
            templateItems.forEach { item ->
                val matched = existingByName[item.name.trim().lowercase()]
                add(matched?.let { formatMark(it.score) } ?: "")
            }
        }
    }

    val parsedItems = templateItems.mapIndexed { idx, item ->
        val raw = scoreTexts.getOrNull(idx)?.toDoubleOrNull() ?: 0.0
        AssessmentItem(
            name = item.name,
            score = raw.coerceIn(0.0, item.maxScore),
            maxScore = item.maxScore
        )
    }
    val totalEarned = parsedItems.sumOf { it.score }
    val totalMax = parsedItems.sumOf { it.maxScore }
    val percentage = if (totalMax > 0.0) ((totalEarned / totalMax) * 100.0).coerceIn(0.0, 100.0) else 0.0
    val letter = AcademicAnalytics.scoreToLetter(percentage)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(studentName, style = MaterialTheme.typography.titleMedium)
                Text(
                    subjectName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                templateItems.forEachIndexed { idx, item ->
                    OutlinedTextField(
                        value = scoreTexts[idx],
                        onValueChange = { scoreTexts[idx] = it },
                        label = { Text("${item.name} (out of ${formatMark(item.maxScore)})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Total Score", style = MaterialTheme.typography.labelLarge)
                            Text(
                                "${formatMark(totalEarned)} / ${formatMark(totalMax)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Text(
                            "${percentage.toInt()}% ($letter)",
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
                onClick = { onSave(percentage, parsedItems) },
                enabled = totalMax > 0.0
            ) {
                Text("Save Marks")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
