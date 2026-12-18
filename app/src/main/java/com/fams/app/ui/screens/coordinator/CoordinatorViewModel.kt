package com.fams.app.ui.screens.coordinator

import android.content.Context
import android.net.Uri
import androidx.compose.ui.geometry.isEmpty
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fams.app.data.repository.AcademicRepository
import com.fams.app.data.repository.AcademicPeriodRepository
import com.fams.app.data.repository.AcademicStreamRepository
import com.fams.app.data.repository.BulkImportRepository
import com.fams.app.data.repository.CreatedCredential
import com.fams.app.data.repository.ImportProgress
import com.fams.app.data.repository.ScheduleDataRepository
import com.fams.app.data.repository.SectionRepository
import com.fams.app.data.repository.UserRepository
import com.fams.app.domain.analytics.AcademicAnalytics
import com.fams.app.domain.analytics.StudentRiskSummary
import com.fams.app.domain.model.AppNotification
import com.fams.app.domain.model.AcademicPeriod
import com.fams.app.domain.model.AcademicStream
import com.fams.app.domain.model.AttendanceRecord
import com.fams.app.domain.model.AttendanceStatus
import com.fams.app.domain.model.Section
import com.fams.app.domain.model.Subject
import com.fams.app.domain.model.TeacherAttendanceRecord
import com.fams.app.domain.model.TeacherSubject
import com.fams.app.domain.model.User
import com.fams.app.domain.model.UserRole
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class CoordinatorUiState(
    val academicPeriods: List<AcademicPeriod> = emptyList(),
    val activeAcademicPeriod: AcademicPeriod? = null,
    val legacyAcademicPeriodId: String = "",
    val academicStreams: List<AcademicStream> = emptyList(),
    val students: List<User> = emptyList(),
    val teachers: List<User> = emptyList(),
    val sections: List<Section> = emptyList(),
    val subjects: List<Subject> = emptyList(),
    val teacherSubjects: List<TeacherSubject> = emptyList(),
    val attendanceRecords: List<AttendanceRecord> = emptyList(),
    val teacherAttendanceRecords: List<TeacherAttendanceRecord> = emptyList(),
    val attendanceSectionId: String = "All",
    val attendanceDate: String = "",
    val isLoading: Boolean = false,
    val attendanceLoading: Boolean = false,
    val errorMessage: String? = null,
    val attendanceError: String? = null,
    val successMessage: String? = null,
    val generatedCredential: Pair<String, String>? = null,
    val bulkCreatedCredentials: List<CreatedCredential> = emptyList(),
    val showBulkCredentialsDialog: Boolean = false,
    val importFailedRows: List<String> = emptyList(),
    val isImporting: Boolean = false,
    val importProgress: ImportProgress? = null,
    val scheduleStatus: String = "Not Published",
    val pendingComplaints: Int = 0,
    val attendanceRate: Float = 0f,
    val atRiskStudents: List<StudentRiskSummary> = emptyList(),
    val maxStudentsPerSection: Int = 30,
    // Filter State
    val searchQuery: String = "",
    val selectedSectionId: String = "All"
) {
    val academicStructureReady: Boolean
        get() = activeAcademicPeriod != null &&
            academicStreams.isNotEmpty() && sections.isNotEmpty() && subjects.isNotEmpty()

    val teacherAssignmentsReady: Boolean
        get() = teachers.isNotEmpty() && subjects.isNotEmpty() && subjects.all { subject ->
            teacherSubjects.any { assignment ->
                assignment.subjectId == subject.id &&
                    teachers.any { teacher -> teacher.uid == assignment.teacherId }
            }
        }

    val canProvisionTeachers: Boolean
        get() = academicStructureReady

    val canProvisionStudents: Boolean
        get() = academicStructureReady && teacherAssignmentsReady &&
            studentsNeedingSectionAssignment == 0

    val studentsNeedingSectionAssignment: Int
        get() {
            val activePeriodId = activeAcademicPeriod?.id ?: return 0
            val validSectionIds = sections.map { it.id }.toSet()
            return students.count { student ->
                val belongsToActivePeriod = student.academicPeriodId == activePeriodId ||
                    (student.academicPeriodId.isBlank() &&
                        legacyAcademicPeriodId == activePeriodId)
                belongsToActivePeriod && student.sectionId !in validSectionIds
            }
        }

    val studentsEnrolled: Boolean
        get() = students.any { student ->
            student.academicPeriodId == activeAcademicPeriod?.id ||
                (student.academicPeriodId.isBlank() &&
                    legacyAcademicPeriodId == activeAcademicPeriod?.id)
        } && studentsNeedingSectionAssignment == 0
}

class CoordinatorViewModel(
    private val userRepository: UserRepository = UserRepository(),
    private val academicPeriodRepository: AcademicPeriodRepository = AcademicPeriodRepository(),
    private val academicStreamRepository: AcademicStreamRepository = AcademicStreamRepository(),
    private val sectionRepository: SectionRepository = SectionRepository(),
    private val scheduleRepository: ScheduleDataRepository = ScheduleDataRepository(),
    private val academicRepository: AcademicRepository = AcademicRepository(),
    private val bulkImportRepository: BulkImportRepository = BulkImportRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(CoordinatorUiState(attendanceDate = todayDate()))
    val uiState: StateFlow<CoordinatorUiState> = _uiState.asStateFlow()

    init { loadAll() }

    fun loadAll(onComplete: (() -> Unit)? = null) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val students = userRepository.getAllStudents().getOrElse { emptyList() }
            val teachers = userRepository.getAllTeachers().getOrElse { emptyList() }
            val subjects = scheduleRepository.getSubjects().getOrElse { emptyList() }
            val academicPeriodsResult = academicPeriodRepository.getAcademicPeriods()
            val activePeriodResult = academicPeriodRepository.getActiveAcademicPeriod()
            val legacyPeriodResult = academicPeriodRepository.getLegacyAcademicPeriodId()
            val academicPeriods = academicPeriodsResult.getOrElse { emptyList() }
            val activeAcademicPeriod = activePeriodResult.getOrElse { null }
            val legacyAcademicPeriodId = legacyPeriodResult.getOrElse { "" }.orEmpty()
            val academicStreams = activeAcademicPeriod?.let {
                academicStreamRepository.getStreams(it.id).getOrElse { emptyList() }
            } ?: emptyList()
            val sections = activeAcademicPeriod?.let {
                sectionRepository.getSectionsForPeriod(it.id).getOrElse { emptyList() }
            } ?: emptyList()
            val teacherSubjects = scheduleRepository.getTeacherSubjects(activeAcademicPeriod?.id)
                .getOrElse { emptyList() }

            val firestore = com.fams.app.di.FirebaseModule.firestore

            val scheduleStatus = when {
                activeAcademicPeriod == null -> "No Active Term"
                else -> scheduleRepository.getPublishedSchedule(activeAcademicPeriod.id)
                    .fold(
                        onSuccess = { if (it.isEmpty()) "Not Published" else "Published" },
                        onFailure = { "Unknown" }
                    )
            }

            val pendingComplaints = try {
                val snap = firestore?.collection("complaints")?.whereEqualTo("status", "open")?.get()?.await()
                snap?.size() ?: 0
            } catch (_: Exception) { 0 }

            val allAttendanceRecords = try {
                val snap = firestore?.collection("attendance")?.get()?.await()
                snap?.documents?.map { doc ->
                    AttendanceRecord(
                        id = doc.id,
                        studentId = doc.getString("studentId") ?: "",
                        studentName = doc.getString("studentName") ?: "",
                        teacherId = doc.getString("teacherId") ?: "",
                        sectionId = doc.getString("sectionId") ?: "",
                        subjectId = doc.getString("subjectId") ?: "",
                        subjectName = doc.getString("subjectName") ?: "",
                        date = doc.getString("date") ?: "",
                        status = AttendanceStatus.from(doc.getString("status") ?: ""),
                        sessionId = doc.getString("sessionId") ?: ""
                    )
                } ?: emptyList()
            } catch (_: Exception) { emptyList() }

            val attendanceRate = AcademicAnalytics.calculateAttendanceRate(allAttendanceRecords)
            val atRiskStudents = AcademicAnalytics.summarizeStudentAttendanceRisk(allAttendanceRecords)
                .filter { it.isAtRisk }

            val maxStudentsPerSection = try {
                val doc = firestore?.collection("config")?.document("sections")?.get()?.await()
                (doc?.getLong("maxStudentsPerSection") ?: 30L).toInt()
            } catch (_: Exception) { 30 }

            _uiState.value = _uiState.value.copy(
                academicPeriods = academicPeriods,
                activeAcademicPeriod = activeAcademicPeriod,
                legacyAcademicPeriodId = legacyAcademicPeriodId,
                academicStreams = academicStreams,
                students = students,
                teachers = teachers,
                sections = sections,
                subjects = subjects,
                teacherSubjects = teacherSubjects,
                scheduleStatus = scheduleStatus,
                pendingComplaints = pendingComplaints,
                attendanceRate = attendanceRate,
                atRiskStudents = atRiskStudents,
                maxStudentsPerSection = maxStudentsPerSection,
                isLoading = false,
                errorMessage = academicPeriodsResult.exceptionOrNull()?.message
                    ?: activePeriodResult.exceptionOrNull()?.message
                    ?: legacyPeriodResult.exceptionOrNull()?.message
                    ?: _uiState.value.errorMessage
            )
            loadAttendanceSummary()
            onComplete?.invoke()
        }
    }

    private fun todayDate(): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())

    fun updateAttendanceSection(sectionId: String) {
        _uiState.value = _uiState.value.copy(attendanceSectionId = sectionId)
        loadAttendanceSummary()
    }

    fun updateAttendanceDate(date: String) {
        _uiState.value = _uiState.value.copy(attendanceDate = date)
        loadAttendanceSummary()
    }

    fun sendAtRiskWarning(student: StudentRiskSummary) {
        viewModelScope.launch {
            val result = academicRepository.createNotification(
                AppNotification(
                    userId = student.studentId,
                    title = "Attendance Warning",
                    body = "Your attendance is ${student.attendanceRate.toInt()}% (${student.presentCount}/${student.totalSessions}), which is below the 75% requirement.",
                    type = "attendance_warning",
                    referenceId = student.sectionId
                )
            )
            result.fold(
                onSuccess = {
                    _uiState.value = _uiState.value.copy(
                        successMessage = "Attendance warning sent to ${student.studentName}"
                    )
                },
                onFailure = { e ->
                    _uiState.value = _uiState.value.copy(
                        errorMessage = e.message ?: "Failed to send warning"
                    )
                }
            )
        }
    }

    fun loadAttendanceSummary() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(attendanceLoading = true, attendanceError = null)
            val state = _uiState.value
            val dateFilter = state.attendanceDate.takeIf { it.isNotBlank() }
            var failureMessage: String? = null
            val studentAttendance = academicRepository.getAttendanceForSection(state.attendanceSectionId, dateFilter)
                .getOrElse {
                    failureMessage = it.message
                    emptyList()
                }
            val teacherAttendance = academicRepository.getTeacherAttendanceForSection(state.attendanceSectionId, dateFilter)
                .getOrElse {
                    failureMessage = failureMessage ?: it.message
                    emptyList()
                }
            _uiState.value = _uiState.value.copy(
                attendanceRecords = studentAttendance,
                teacherAttendanceRecords = teacherAttendance,
                attendanceLoading = false,
                attendanceError = failureMessage
            )
        }
    }

    // ── Search & Filter Logic ────────────────────────────────────────────────

    fun updateSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun updateSelectedSection(sectionId: String) {
        _uiState.value = _uiState.value.copy(selectedSectionId = sectionId)
    }

    val filteredStudents: List<User>
        get() {
            val state = _uiState.value
            return state.students.filter { student ->
                val matchesSearch = student.fullName.contains(state.searchQuery, ignoreCase = true) ||
                        (student.studentId?.contains(state.searchQuery, ignoreCase = true) == true)

                val matchesSection = if (state.selectedSectionId == "All") true
                else student.sectionId == state.selectedSectionId

                matchesSearch && matchesSection
            }.sortedBy { it.fullName }
        }

    // ── Add Users ─────────────────────────────────────────────────────────────

    fun addStudent(fullName: String, email: String, phone: String, studentId: String, sectionId: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            userRepository.createUser(
                fullName = fullName, email = email, phone = phone,
                role = UserRole.STUDENT, studentId = studentId, sectionId = sectionId
            ).fold(
                onSuccess = { password ->
                    if (sectionId.isNotBlank()) sectionRepository.incrementStudentCount(sectionId)
                    loadAll()
                    _uiState.value = _uiState.value.copy(generatedCredential = Pair(email, password))
                },
                onFailure = {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = it.message)
                }
            )
        }
    }

    fun addTeacher(fullName: String, email: String, phone: String, teacherId: String, specialization: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            userRepository.createUser(
                fullName = fullName, email = email, phone = phone,
                role = UserRole.TEACHER, teacherId = teacherId, specialization = specialization
            ).fold(
                onSuccess = { password ->
                    loadAll()
                    _uiState.value = _uiState.value.copy(generatedCredential = Pair(email, password))
                },
                onFailure = {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = it.message)
                }
            )
        }
    }

    // ── Sections ──────────────────────────────────────────────────────────────

    fun updateStreamSubjects(stream: AcademicStream, subjectIds: List<String>) {
        val totalCredits = _uiState.value.subjects
            .filter { it.id in subjectIds }
            .sumOf { it.creditHours }
        if (totalCredits > 35) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "Course overload: $totalCredits credit hours exceeds the 35 credit-hour maximum."
            )
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            academicStreamRepository.updateStreamSubjects(stream.id, subjectIds).fold(
                onSuccess = {
                    loadAll()
                    _uiState.value = _uiState.value.copy(
                        successMessage = "Updated ${stream.name} courses (${subjectIds.size} courses, $totalCredits cr)."
                    )
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "Could not update stream courses."
                    )
                }
            )
        }
    }

    fun addSection(
        name: String,
        maxCapacity: Int,
        streamId: String,
        subjectIds: List<String> = emptyList()
    ) {
        viewModelScope.launch {
            val state = _uiState.value
            val period = state.activeAcademicPeriod
            val stream = state.academicStreams.firstOrNull { it.id == streamId }
            if (period == null || stream == null) {
                _uiState.value = state.copy(
                    errorMessage = "Create a stream for the active term before adding sections."
                )
                return@launch
            }
            val totalCredits = state.subjects
                .filter { it.id in subjectIds }
                .sumOf { it.creditHours }
            if (totalCredits > 35) {
                _uiState.value = state.copy(
                    errorMessage = "Course overload: $totalCredits credit hours exceeds the 35 credit-hour maximum."
                )
                return@launch
            }
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            sectionRepository.createSection(name, maxCapacity, period.id, stream, subjectIds).fold(
                onSuccess = {
                    loadAll()
                    _uiState.value = _uiState.value.copy(
                        successMessage = "Section '$name' created in ${stream.name}"
                    )
                },
                onFailure = {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = it.message)
                }
            )
        }
    }

    fun autoGenerateSections(count: Int, maxCapacity: Int, streamId: String) {
        viewModelScope.launch {
            val state = _uiState.value
            val period = state.activeAcademicPeriod
            val stream = state.academicStreams.firstOrNull { it.id == streamId }
            if (period == null || stream == null) {
                _uiState.value = state.copy(
                    errorMessage = "Create a stream for the active term before adding sections."
                )
                return@launch
            }
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            var created = 0
            for (i in 0 until count) {
                val name = "Section ${'A' + i}"
                if (sectionRepository.createSection(name, maxCapacity, period.id, stream).isSuccess) created++
            }
            loadAll()
            _uiState.value = _uiState.value.copy(successMessage = "$created sections generated")
        }
    }

    fun deleteSection(id: String) {
        viewModelScope.launch { sectionRepository.deleteSection(id); loadAll() }
    }

    fun deleteSections(ids: List<String>) {
        viewModelScope.launch {
            ids.forEach { sectionRepository.deleteSection(it) }
            loadAll()
            _uiState.value = _uiState.value.copy(successMessage = "${ids.size} sections deleted")
        }
    }

    fun setMaxStudentsPerSection(max: Int) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(maxStudentsPerSection = max)
            try {
                com.fams.app.di.FirebaseModule.firestore
                    ?.collection("config")?.document("sections")
                    ?.set(mapOf("maxStudentsPerSection" to max))?.await()
            } catch (_: Exception) {}
        }
    }

    fun assignTeacherToSubject(teacherId: String, subjectId: String) {
        viewModelScope.launch {
            val academicPeriodId = _uiState.value.activeAcademicPeriod?.id
            if (academicPeriodId.isNullOrBlank()) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = "Create and activate an academic year and term first."
                )
                return@launch
            }
            if (_uiState.value.teacherSubjects.any { it.teacherId == teacherId && it.subjectId == subjectId }) return@launch
            scheduleRepository.assignTeacherSubject(teacherId, subjectId, academicPeriodId).fold(
                onSuccess = {
                    loadAll()
                    _uiState.value = _uiState.value.copy(successMessage = "Teacher assigned to subject")
                },
                onFailure = { _uiState.value = _uiState.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun autoAssignStudentsToSections() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val state = _uiState.value
            val activePeriod = state.activeAcademicPeriod
            if (activePeriod == null) {
                _uiState.value = state.copy(
                    isLoading = false,
                    errorMessage = "Create and activate an academic term first."
                )
                return@launch
            }
            val legacyPeriodId = academicPeriodRepository.getLegacyAcademicPeriodId()
                .getOrElse {
                    _uiState.value = state.copy(
                        isLoading = false,
                        errorMessage = it.message ?: "Could not load legacy term mapping."
                    )
                    return@launch
                }
            val sections = sectionRepository.getSectionsForPeriod(activePeriod.id)
                .getOrElse {
                    _uiState.value = state.copy(
                        isLoading = false,
                        errorMessage = it.message ?: "Could not load active-term sections."
                    )
                    return@launch
                }.sortedBy { it.name }
            val sectionIds = sections.map { it.id }.toSet()
            val unassigned = state.students.filter { student ->
                val belongsToActivePeriod = student.academicPeriodId == activePeriod.id ||
                    (student.academicPeriodId.isBlank() && legacyPeriodId == activePeriod.id)
                belongsToActivePeriod && student.sectionId !in sectionIds
            }.sortedBy { it.fullName.lowercase() }

            if (unassigned.isEmpty()) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    successMessage = "All active-term students already have valid sections."
                )
                return@launch
            }

            if (sections.isEmpty()) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = "No sections found. Create sections first."
                )
                return@launch
            }

            val sectionFill = sections.associate { it.id to it.studentCount }.toMutableMap()
            var assigned = 0
            var failed = 0

            for (student in unassigned) {
                val target = sections.firstOrNull { (sectionFill[it.id] ?: 0) < it.maxCapacity } ?: break
                userRepository.moveStudentToSection(student.uid, target.id).fold(
                    onSuccess = {
                        sectionFill[target.id] = (sectionFill[target.id] ?: 0) + 1
                        assigned++
                        if (sectionRepository.incrementStudentCount(target.id).isFailure) {
                            failed++
                        }
                    },
                    onFailure = { failed++ }
                )
            }

            loadAll()
            _uiState.value = _uiState.value.copy(
                successMessage = buildString {
                    append("$assigned students assigned to active-term sections.")
                    val remaining = unassigned.size - assigned
                    if (remaining > 0) append(" $remaining still need placement.")
                    if (failed > 0) append(" $failed updates failed; check section counts.")
                }
            )
        }
    }

    // ── Student Management ────────────────────────────────────────────────────

    fun deleteUsers(uids: List<String>) {
        viewModelScope.launch {
            var deletedCount = 0
            var failedCount = 0
            uids.forEach { uid ->
                userRepository.deleteUser(uid).fold(
                    onSuccess = { deletedCount++ },
                    onFailure = { failedCount++ }
                )
            }
            loadAll()
            _uiState.value = _uiState.value.copy(
                successMessage = if (failedCount == 0) "$deletedCount users deleted" else null,
                errorMessage = if (failedCount == 0) {
                    null
                } else {
                    "$deletedCount users deleted; $failedCount failed to delete."
                }
            )
        }
    }

    fun promoteToClassRep(uid: String) {
        viewModelScope.launch {
            userRepository.promoteToClassRep(uid)
            loadAll()
            _uiState.value = _uiState.value.copy(successMessage = "Student promoted to Class Rep")
        }
    }

    fun demoteToStudent(uid: String) {
        viewModelScope.launch {
            userRepository.demoteToStudent(uid)
            loadAll()
            _uiState.value = _uiState.value.copy(successMessage = "Class Rep demoted to Student")
        }
    }

    fun moveStudentToSection(uid: String, sectionId: String) {
        viewModelScope.launch {
            userRepository.moveStudentToSection(uid, sectionId)
            loadAll()
            _uiState.value = _uiState.value.copy(successMessage = "Student moved to new section")
        }
    }

    // ── Bulk Import ───────────────────────────────────────────────────────────

    fun bulkImportStudents(context: Context, uri: Uri, sectionId: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isImporting = true,
                importProgress = ImportProgress(),
                errorMessage = null,
                importFailedRows = emptyList(),
                bulkCreatedCredentials = emptyList(),
                showBulkCredentialsDialog = false
            )
            try {
                val result = bulkImportRepository.importStudents(
                    context,
                    uri,
                    sectionId,
                    onProgress = { progress ->
                        _uiState.value = _uiState.value.copy(importProgress = progress)
                    }
                )
                val msg = buildString {
                    append("${result.successCount} students imported.")
                    if (result.failedRows.isNotEmpty()) {
                        append(" ${result.failedRows.size} issues.")
                    }
                }
                loadAll {
                    _uiState.value = _uiState.value.copy(
                        isImporting = false,
                        successMessage = msg,
                        importFailedRows = result.failedRows,
                        bulkCreatedCredentials = result.createdCredentials,
                        showBulkCredentialsDialog = result.createdCredentials.isNotEmpty()
                    )
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _uiState.value = _uiState.value.copy(
                    isImporting = false,
                    isLoading = false,
                    importProgress = null,
                    errorMessage = error.message ?: "Could not import students."
                )
            }
        }
    }

    fun bulkImportTeachers(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isImporting = true,
                importProgress = ImportProgress(),
                errorMessage = null,
                importFailedRows = emptyList(),
                bulkCreatedCredentials = emptyList(),
                showBulkCredentialsDialog = false
            )
            try {
                val result = bulkImportRepository.importTeachers(
                    context,
                    uri,
                    onProgress = { progress ->
                        _uiState.value = _uiState.value.copy(importProgress = progress)
                    }
                )
                val msg = buildString {
                    append("${result.successCount} teachers imported.")
                    if (result.failedRows.isNotEmpty()) {
                        append(" ${result.failedRows.size} issues.")
                    }
                }
                loadAll {
                    _uiState.value = _uiState.value.copy(
                        isImporting = false,
                        successMessage = msg,
                        importFailedRows = result.failedRows,
                        bulkCreatedCredentials = result.createdCredentials,
                        showBulkCredentialsDialog = result.createdCredentials.isNotEmpty()
                    )
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _uiState.value = _uiState.value.copy(
                    isImporting = false,
                    isLoading = false,
                    importProgress = null,
                    errorMessage = error.message ?: "Could not import teachers."
                )
            }
        }
    }

    fun dismissBulkCredentialsDialog() {
        _uiState.value = _uiState.value.copy(showBulkCredentialsDialog = false)
    }

    fun clearImportErrors() {
        _uiState.value = _uiState.value.copy(importFailedRows = emptyList())
    }

    // ── Messages ──────────────────────────────────────────────────────────────

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(
            errorMessage = null,
            successMessage = null,
            generatedCredential = null
        )
    }

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                CoordinatorViewModel() as T
        }
    }
}
