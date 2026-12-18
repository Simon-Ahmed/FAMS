package com.fams.app.ui.screens.teacher

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fams.app.data.offline.NetworkMonitor
import com.fams.app.data.offline.OfflineSessionStore
import com.fams.app.data.repository.AcademicPeriodRepository
import com.fams.app.data.repository.AcademicStreamRepository
import com.fams.app.data.repository.AcademicRepository
import com.fams.app.data.repository.AuthRepository
import com.fams.app.data.repository.SectionRepository
import com.fams.app.di.FirebaseModule
import com.fams.app.domain.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*

data class TeacherClassSection(
    val sectionId: String,
    val sectionName: String,
    val academicYear: String,
    val streamKey: String,
    val streamName: String,
    val subjectNames: List<String>
)

data class TeacherUiState(
    val currentUser: User? = null,
    val schedule: List<ScheduleEntry> = emptyList(),
    val classSections: List<TeacherClassSection> = emptyList(),
    val classGroupingError: String? = null,
    val todayClasses: List<ScheduleEntry> = emptyList(),
    val materials: List<Material> = emptyList(),
    val assignments: List<Assignment> = emptyList(),
    val submissions: List<Submission> = emptyList(),
    val quizzes: List<Quiz> = emptyList(),
    val quizSessions: List<QuizSession> = emptyList(),
    val grades: List<Grade> = emptyList(),
    val assessmentSchemes: List<SectionAssessmentScheme> = emptyList(),
    val complaints: List<Complaint> = emptyList(),
    val announcements: List<Announcement> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
    val chatThreads: List<ChatThread> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val sectionStudents: List<User> = emptyList(),
    val availableUsers: List<User> = emptyList(),  // users this teacher can chat with
    val activeQrSession: AttendanceSession? = null,
    val qrSessionCheckIns: List<AttendanceRecord> = emptyList(),
    val todayClassAttendance: List<AttendanceRecord> = emptyList(),
    val isLoading: Boolean = false,
    val uploadProgress: Float? = null,
    val isProfileSaving: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    // Navigation state for quick actions
    val quickActionTab: Int? = null,       // which bottom tab to jump to
    val quickActionSubTab: Int? = null,    // which sub-tab inside Classes
    val quickActionSectionId: String? = null
)

class TeacherViewModel(
    private val repo: AcademicRepository = AcademicRepository(),
    private val authRepo: AuthRepository = AuthRepository(),
    private val sectionRepository: SectionRepository = SectionRepository(),
    private val academicPeriodRepository: AcademicPeriodRepository = AcademicPeriodRepository(),
    private val academicStreamRepository: AcademicStreamRepository = AcademicStreamRepository()
) : ViewModel() {

    private val _state = MutableStateFlow(TeacherUiState())
    val state: StateFlow<TeacherUiState> = _state.asStateFlow()

    private var qrObserverJob: kotlinx.coroutines.Job? = null
    private var messageObserverJob: kotlinx.coroutines.Job? = null

    private val dayFormat = SimpleDateFormat("EEEE", Locale.getDefault())
    private fun todayName() = dayFormat.format(Date())

    init { loadCurrentUser() }

    private fun loadCurrentUser() {
        viewModelScope.launch {
            val user = authRepo.getCurrentUser() ?: return@launch
            _state.value = _state.value.copy(currentUser = user)
            loadAll(user)
        }
    }

    private fun loadAll(user: User) {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true)
            val schedule = repo.getScheduleForTeacher(user.uid).getOrElse { emptyList() }
            val sectionsResult = sectionRepository.getAllSections()
            val periodsResult = academicPeriodRepository.getAcademicPeriods()
            val activePeriodResult = academicPeriodRepository.getActiveAcademicPeriod()
            val legacyPeriodResult = if (activePeriodResult.getOrNull() == null) {
                academicPeriodRepository.getLegacyAcademicPeriodId()
            } else {
                null
            }
            val activePeriodId = activePeriodResult.getOrNull()?.id
                ?: legacyPeriodResult?.getOrNull().orEmpty()
            val sectionById = sectionsResult.getOrElse { emptyList() }.associateBy { it.id }
            val periodsById = periodsResult.getOrElse { emptyList() }.associateBy { it.id }
            val scheduledSectionIds = schedule.map { it.sectionId }
                .filter { it.isNotBlank() }
                .toSet()
            val sectionPeriodIds = scheduledSectionIds.mapNotNull { sectionId ->
                sectionById[sectionId]?.academicPeriodId
                    ?.ifBlank { activePeriodId }
                    ?.takeIf { it.isNotBlank() }
            }.distinct()
            val streamNamesById = mutableMapOf<String, String>()
            var streamMetadataError: String? = null
            sectionPeriodIds.forEach { periodId ->
                academicStreamRepository.getStreams(periodId).fold(
                    onSuccess = { streams ->
                        streams.forEach { stream -> streamNamesById[stream.id] = stream.name }
                    },
                    onFailure = { error ->
                        if (streamMetadataError == null) {
                            streamMetadataError = error.message
                        }
                    }
                )
            }
            val needsPeriodFallback = scheduledSectionIds.any { sectionId ->
                sectionById[sectionId]?.academicPeriodId.isNullOrBlank()
            }
            val needsStreamNameLookup = scheduledSectionIds.any { sectionId ->
                val section = sectionById[sectionId]
                section != null && section.streamId.isNotBlank() && section.streamName.isBlank()
            }
            val periodError = if (needsPeriodFallback) {
                activePeriodResult.exceptionOrNull()?.message
                    ?: legacyPeriodResult?.exceptionOrNull()?.message
            } else {
                null
            }
            val classGroupingError = sectionsResult.exceptionOrNull()?.message
                ?: periodsResult.exceptionOrNull()?.message
                ?: periodError
                ?: if (needsStreamNameLookup) streamMetadataError else null
            val classSections = schedule
                .filter { it.sectionId.isNotBlank() }
                .groupBy { it.sectionId }
                .map { (sectionId, entries) ->
                    val section = sectionById[sectionId]
                    val periodId = section?.academicPeriodId
                        ?.ifBlank { activePeriodId }
                        .orEmpty()
                    val academicYear = periodsById[periodId]?.academicYear
                        ?.takeIf { it.isNotBlank() }
                        ?: "Academic year unavailable"
                    val streamName = section?.streamName?.takeIf { it.isNotBlank() }
                        ?: section?.streamId?.let(streamNamesById::get)?.takeIf { it.isNotBlank() }
                        ?: when {
                            section == null -> "Stream unavailable"
                            section.streamId.isBlank() -> "Stream not assigned"
                            else -> "Stream unavailable"
                        }
                    TeacherClassSection(
                        sectionId = sectionId,
                        sectionName = section?.name?.takeIf { it.isNotBlank() }
                            ?: entries.first().sectionName.takeIf { it.isNotBlank() }
                            ?: "Section name unavailable",
                        academicYear = academicYear,
                        streamKey = section?.streamId?.takeIf { it.isNotBlank() } ?: streamName,
                        streamName = streamName,
                        subjectNames = entries.map { it.subjectName }
                            .filter { it.isNotBlank() }
                            .distinct()
                    )
                }
            val today = schedule.filter { it.day.equals(todayName(), ignoreCase = true) }
            val notifications = repo.getNotifications(user.uid).getOrElse { emptyList() }
            val complaints = repo.getComplaintsForTeacher(user.uid).getOrElse { emptyList() }
            val chatThreads = repo.getChatThreads(user.uid).getOrElse { emptyList() }
            val quizzes = repo.getQuizzesForTeacher(user.uid).getOrElse { emptyList() }
            _state.value = _state.value.copy(
                schedule = schedule,
                classSections = classSections,
                classGroupingError = classGroupingError,
                todayClasses = today,
                notifications = notifications,
                complaints = complaints, chatThreads = chatThreads,
                quizzes = quizzes, isLoading = false
            )
        }
    }

    fun loadSectionData(sectionId: String) {
        viewModelScope.launch {
            val user = _state.value.currentUser ?: return@launch
            _state.value = _state.value.copy(announcements = emptyList(), errorMessage = null)
            val students = repo.getStudentsForSection(sectionId).getOrElse { emptyList() }
            val materials = repo.getMaterialsForSection(sectionId).getOrElse { emptyList() }
            val assignments = repo.getAssignmentsForSection(sectionId).getOrElse { emptyList() }
            val grades = repo.getGradesForSection(sectionId).getOrElse { emptyList() }
            val schemes = repo.getAssessmentSchemesForSection(sectionId).getOrElse { emptyList() }
            val announcementsResult = repo.getAnnouncements(user.uid, "teacher", sectionId)
            _state.value = _state.value.copy(
                sectionStudents = students, materials = materials,
                assignments = assignments, grades = grades,
                assessmentSchemes = schemes,
                announcements = announcementsResult.getOrElse { emptyList() },
                errorMessage = announcementsResult.exceptionOrNull()?.message
            )
        }
    }

    fun updateProfile(fullName: String, phone: String, specialization: String) {
        val currentUser = _state.value.currentUser ?: return
        val trimmedName = fullName.trim()
        if (trimmedName.isBlank()) {
            _state.value = _state.value.copy(errorMessage = "Full name cannot be blank.")
            return
        }

        viewModelScope.launch {
            _state.value = _state.value.copy(
                isProfileSaving = true,
                errorMessage = null,
                successMessage = null
            )
            val updatedUser = currentUser.copy(
                fullName = trimmedName,
                phone = phone.trim(),
                specialization = specialization.trim()
            )

            try {
                if (NetworkMonitor.isOnline.value) {
                    FirebaseModule.firestore.collection("users").document(currentUser.uid)
                        .update(
                            mapOf(
                                "fullName" to updatedUser.fullName,
                                "phone" to updatedUser.phone,
                                "specialization" to updatedUser.specialization
                            )
                        )
                        .await()
                }
                OfflineSessionStore.saveProfileOnly(updatedUser)
                _state.value = _state.value.copy(
                    currentUser = updatedUser,
                    isProfileSaving = false,
                    successMessage = "Profile updated successfully."
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isProfileSaving = false,
                    errorMessage = e.message ?: "Failed to update profile."
                )
            }
        }
    }

    fun loadSubmissions(assignmentId: String) {
        viewModelScope.launch {
            val subs = repo.getSubmissionsForAssignment(assignmentId).getOrElse { emptyList() }
            _state.value = _state.value.copy(submissions = subs)
        }
    }

    fun loadQuizSessions(quizId: String) {
        viewModelScope.launch {
            val sessions = repo.getQuizSessions(quizId).getOrElse { emptyList() }
            _state.value = _state.value.copy(quizSessions = sessions)
        }
    }

    fun loadTodayClassAttendance(sectionId: String, subjectId: String, date: String) {
        viewModelScope.launch {
            val existing = repo.getAttendanceForClassDate(sectionId, subjectId, date)
                .getOrElse { emptyList() }
            _state.value = _state.value.copy(todayClassAttendance = existing)
        }
    }

    fun submitAttendance(records: List<AttendanceRecord>, allowUpdate: Boolean = false) {
        viewModelScope.launch {
            repo.submitAttendance(records, allowUpdate = allowUpdate).fold(
                onSuccess = {
                    _state.value = _state.value.copy(
                        successMessage = if (allowUpdate) "Attendance updated" else "Attendance saved"
                    )
                },
                onFailure = { _state.value = _state.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun startQrSession(entry: ScheduleEntry) {
        val user = _state.value.currentUser ?: return
        viewModelScope.launch {
            repo.createAttendanceSession(
                teacherId = user.uid,
                teacherName = user.fullName,
                sectionId = entry.sectionId,
                subjectId = entry.subjectId,
                subjectName = entry.subjectName
            ).fold(
                onSuccess = { session ->
                    qrObserverJob?.cancel()
                    _state.value = _state.value.copy(
                        activeQrSession = session,
                        qrSessionCheckIns = emptyList(),
                        successMessage = "QR session ${session.code} started"
                    )
                    qrObserverJob = viewModelScope.launch {
                        repo.observeSessionCheckIns(session.id).collect { checkIns ->
                            _state.value = _state.value.copy(qrSessionCheckIns = checkIns)
                        }
                    }
                },
                onFailure = { e ->
                    _state.value = _state.value.copy(errorMessage = e.message ?: "Failed to start QR session")
                }
            )
        }
    }

    fun closeQrSession() {
        val session = _state.value.activeQrSession ?: return
        qrObserverJob?.cancel()
        viewModelScope.launch {
            repo.closeAttendanceSession(session.id)
            _state.value = _state.value.copy(activeQrSession = null, qrSessionCheckIns = emptyList())
        }
    }

    fun finalizeQrSessionWithAbsents() {
        val session = _state.value.activeQrSession ?: return
        val students = _state.value.sectionStudents
        qrObserverJob?.cancel()
        viewModelScope.launch {
            repo.finalizeQrSessionWithAbsents(session, students).fold(
                onSuccess = { absentCount ->
                    _state.value = _state.value.copy(
                        activeQrSession = null,
                        qrSessionCheckIns = emptyList(),
                        successMessage = "Session closed; $absentCount absent student(s) recorded"
                    )
                },
                onFailure = { e ->
                    _state.value = _state.value.copy(
                        activeQrSession = null,
                        qrSessionCheckIns = emptyList(),
                        errorMessage = e.message ?: "Failed to finalize session"
                    )
                }
            )
        }
    }

    fun addMaterial(material: Material) {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true, uploadProgress = 0f)
            var finalMaterial = material

            if (material.attachmentType == "local" && material.fileUrl.startsWith("content://")) {
                repo.uploadFile(Uri.parse(material.fileUrl), "materials") { progress ->
                    _state.value = _state.value.copy(uploadProgress = progress)
                }.fold(
                    onSuccess = { remoteUrl ->
                        finalMaterial = material.copy(fileUrl = remoteUrl, attachmentType = "url")
                    },
                    onFailure = {
                        _state.value = _state.value.copy(isLoading = false, uploadProgress = null, errorMessage = "File upload failed: ${it.message}")
                        return@launch
                    }
                )
            }

            repo.addMaterial(finalMaterial).fold(
                onSuccess = {
                    val user = _state.value.currentUser ?: return@fold
                    loadSectionData(finalMaterial.sectionId)
                    _state.value = _state.value.copy(isLoading = false, uploadProgress = null, successMessage = "Material uploaded")
                },
                onFailure = { _state.value = _state.value.copy(isLoading = false, uploadProgress = null, errorMessage = it.message) }
            )
        }
    }

    fun deleteMaterial(id: String, sectionId: String) {
        viewModelScope.launch {
            repo.deleteMaterial(id)
            loadSectionData(sectionId)
        }
    }

    fun createAssignment(assignment: Assignment) {
        viewModelScope.launch {
            repo.createAssignment(assignment).fold(
                onSuccess = {
                    loadSectionData(assignment.sectionId)
                    _state.value = _state.value.copy(successMessage = "Assignment created")
                },
                onFailure = { _state.value = _state.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun gradeSubmission(submissionId: String, grade: Double, feedback: String) {
        viewModelScope.launch {
            repo.gradeSubmission(submissionId, grade, feedback).fold(
                onSuccess = { _state.value = _state.value.copy(successMessage = "Grade saved") },
                onFailure = { _state.value = _state.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun createQuiz(quiz: Quiz) {
        viewModelScope.launch {
            repo.createQuiz(quiz).fold(
                onSuccess = {
                    val user = _state.value.currentUser ?: return@fold
                    loadAll(user)
                    _state.value = _state.value.copy(successMessage = "Quiz created")
                },
                onFailure = { _state.value = _state.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun setQuizAvailability(quizId: String, available: Boolean) {
        viewModelScope.launch {
            repo.setQuizAvailability(quizId, available)
            val user = _state.value.currentUser ?: return@launch
            loadAll(user)
        }
    }

    fun saveAssessmentScheme(
        sectionId: String,
        subjectId: String,
        subjectName: String,
        items: List<AssessmentTemplateItem>
    ) {
        val teacherId = _state.value.currentUser?.uid ?: ""
        viewModelScope.launch {
            val scheme = SectionAssessmentScheme(
                id = "${sectionId}_${subjectId}",
                sectionId = sectionId,
                subjectId = subjectId,
                subjectName = subjectName,
                teacherId = teacherId,
                items = items
            )
            repo.saveAssessmentScheme(scheme).fold(
                onSuccess = {
                    loadSectionData(sectionId)
                    _state.value = _state.value.copy(successMessage = "Assessment structure saved for section")
                },
                onFailure = { _state.value = _state.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun saveGrade(grade: Grade, sectionId: String) {
        viewModelScope.launch {
            repo.saveGrade(grade, sectionId).fold(
                onSuccess = {
                    loadSectionData(sectionId)
                    _state.value = _state.value.copy(successMessage = "Grade saved")
                },
                onFailure = { _state.value = _state.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun respondToComplaint(complaintId: String, response: ComplaintResponse, status: ComplaintStatus) {
        viewModelScope.launch {
            repo.respondToComplaint(complaintId, response, status).fold(
                onSuccess = {
                    val user = _state.value.currentUser ?: return@fold
                    loadAll(user)
                    _state.value = _state.value.copy(successMessage = "Response sent")
                },
                onFailure = { _state.value = _state.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun postAnnouncement(announcement: Announcement, sectionId: String) {
        viewModelScope.launch {
            repo.postAnnouncement(announcement).fold(
                onSuccess = {
                    val user = _state.value.currentUser ?: return@fold
                    val current = _state.value
                    val announcementsResult = repo.getAnnouncements(user.uid, "teacher", sectionId)
                    val notificationsResult = repo.getNotifications(user.uid)
                    val refreshError = announcementsResult.exceptionOrNull()
                        ?: notificationsResult.exceptionOrNull()
                    _state.value = current.copy(
                        announcements = announcementsResult.getOrElse { current.announcements },
                        notifications = notificationsResult.getOrElse { current.notifications },
                        successMessage = if (refreshError == null) "Announcement posted" else null,
                        errorMessage = refreshError?.let {
                            "Announcement posted, but refresh failed: ${it.message ?: "Please try again."}"
                        }
                    )
                },
                onFailure = { _state.value = _state.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun sendMessage(receiverId: String, receiverName: String, message: String) {
        viewModelScope.launch {
            val user = _state.value.currentUser ?: return@launch
            val threadId = repo.chatThreadId(user.uid, receiverId)
            val localId = "local_${System.nanoTime()}"
            val optimisticMessage = ChatMessage(
                id = localId,
                senderId = user.uid,
                senderName = user.fullName,
                receiverId = receiverId,
                message = message,
                timestamp = System.currentTimeMillis(),
                deliveryState = ChatDeliveryState.SENDING
            )
            _state.value = _state.value.copy(
                messages = _state.value.messages + optimisticMessage
            )
            repo.sendMessage(threadId, optimisticMessage, receiverName).fold(
                onSuccess = { sentMessage ->
                    val msgs = _state.value.messages.map {
                        if (it.id == localId) sentMessage else it
                    }
                    val threads = repo.getChatThreads(user.uid).getOrElse { _state.value.chatThreads }
                    _state.value = _state.value.copy(messages = msgs, chatThreads = threads)
                },
                onFailure = { e ->
                    val msgs = _state.value.messages.map {
                        if (it.id == localId) it.copy(deliveryState = ChatDeliveryState.FAILED) else it
                    }
                    _state.value = _state.value.copy(
                        messages = msgs,
                        errorMessage = e.message ?: "Failed to send message"
                    )
                }
            )
        }
    }

    fun loadMessages(otherUserId: String) {
        messageObserverJob?.cancel()
        viewModelScope.launch {
            val user = _state.value.currentUser ?: return@launch
            val threadId = repo.chatThreadId(user.uid, otherUserId)
            repo.markMessagesRead(threadId, user.uid)
            messageObserverJob = viewModelScope.launch {
                repo.observeMessages(threadId).collect { messages ->
                    _state.value = _state.value.copy(messages = messages)
                }
            }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            repo.markNotificationRead(id)
            val user = _state.value.currentUser ?: return@launch
            val notifs = repo.getNotifications(user.uid).getOrElse { emptyList() }
            _state.value = _state.value.copy(notifications = notifs)
        }
    }

    fun replyToAnnouncement(announcementId: String, reply: AnnouncementReply, sectionId: String) {
        viewModelScope.launch {
            repo.replyToAnnouncement(announcementId, reply).fold(
                onSuccess = {
                    val user = _state.value.currentUser ?: return@fold
                    val current = _state.value
                    val announcementsResult = repo.getAnnouncements(user.uid, "teacher", sectionId)
                    _state.value = current.copy(
                        announcements = announcementsResult.getOrElse { current.announcements },
                        errorMessage = announcementsResult.exceptionOrNull()?.message
                    )
                },
                onFailure = { _state.value = _state.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun loadAvailableUsers() {
        viewModelScope.launch {
            val db = com.fams.app.di.FirebaseModule.firestore
            val snap = db.collection("users").get().await()
            val me = _state.value.currentUser?.uid ?: ""
            val users = snap.documents.mapNotNull { doc ->
                val role = doc.getString("role") ?: ""
                if (role in listOf("teacher", "class_rep", "coordinator") && doc.id != me) {
                    com.fams.app.data.repository.UserRepository().mapDocToUser(doc.id, doc.data)
                } else null
            }.sortedBy { it.fullName }
            _state.value = _state.value.copy(availableUsers = users)
        }
    }

    fun clearMessages() {
        _state.value = _state.value.copy(errorMessage = null, successMessage = null)
    }

    fun triggerQuickAction(subTab: Int, sectionId: String? = null) {
        val targetSectionId = sectionId ?: _state.value.schedule.firstOrNull()?.sectionId
        _state.value = _state.value.copy(
            quickActionTab = 2,
            quickActionSubTab = subTab,
            quickActionSectionId = targetSectionId
        )
    }

    fun navigateToTab(tab: Int) {
        _state.value = _state.value.copy(
            quickActionTab = tab,
            quickActionSubTab = null,
            quickActionSectionId = null
        )
    }

    fun clearQuickAction() {
        _state.value = _state.value.copy(
            quickActionTab = null,
            quickActionSubTab = null,
            quickActionSectionId = null
        )
    }

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = TeacherViewModel() as T
        }
    }
}
