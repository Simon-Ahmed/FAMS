package com.fams.app.ui.screens.teacher

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fams.app.data.offline.NetworkMonitor
import com.fams.app.data.offline.OfflineSessionStore
import com.fams.app.data.repository.AcademicRepository
import com.fams.app.data.repository.AuthRepository
import com.fams.app.di.FirebaseModule
import com.fams.app.domain.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*

data class TeacherUiState(
    val currentUser: User? = null,
    val schedule: List<ScheduleEntry> = emptyList(),
    val todayClasses: List<ScheduleEntry> = emptyList(),
    val materials: List<Material> = emptyList(),
    val assignments: List<Assignment> = emptyList(),
    val submissions: List<Submission> = emptyList(),
    val quizzes: List<Quiz> = emptyList(),
    val quizSessions: List<QuizSession> = emptyList(),
    val grades: List<Grade> = emptyList(),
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
    private val authRepo: AuthRepository = AuthRepository()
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
            val today = schedule.filter { it.day.equals(todayName(), ignoreCase = true) }
            val notifications = repo.getNotifications(user.uid).getOrElse { emptyList() }
            val announcements = repo.getAnnouncements(user.uid, "teacher", "").getOrElse { emptyList() }
            val complaints = repo.getComplaintsForTeacher(user.uid).getOrElse { emptyList() }
            val chatThreads = repo.getChatThreads(user.uid).getOrElse { emptyList() }
            val quizzes = repo.getQuizzesForTeacher(user.uid).getOrElse { emptyList() }
            _state.value = _state.value.copy(
                schedule = schedule, todayClasses = today,
                notifications = notifications, announcements = announcements,
                complaints = complaints, chatThreads = chatThreads,
                quizzes = quizzes, isLoading = false
            )
        }
    }

    fun loadSectionData(sectionId: String) {
        viewModelScope.launch {
            val students = repo.getStudentsForSection(sectionId).getOrElse { emptyList() }
            val materials = repo.getMaterialsForSection(sectionId).getOrElse { emptyList() }
            val assignments = repo.getAssignmentsForSection(sectionId).getOrElse { emptyList() }
            val grades = repo.getGradesForSection(sectionId).getOrElse { emptyList() }
            _state.value = _state.value.copy(
                sectionStudents = students, materials = materials,
                assignments = assignments, grades = grades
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
            _state.value = _state.value.copy(isLoading = true)
            var finalMaterial = material

            if (material.attachmentType == "local" && material.fileUrl.startsWith("content://")) {
                repo.uploadFile(Uri.parse(material.fileUrl), "materials").fold(
                    onSuccess = { remoteUrl ->
                        finalMaterial = material.copy(fileUrl = remoteUrl, attachmentType = "url")
                    },
                    onFailure = {
                        _state.value = _state.value.copy(isLoading = false, errorMessage = "File upload failed: ${it.message}")
                        return@launch
                    }
                )
            }

            repo.addMaterial(finalMaterial).fold(
                onSuccess = {
                    val user = _state.value.currentUser ?: return@fold
                    loadSectionData(finalMaterial.sectionId)
                    _state.value = _state.value.copy(isLoading = false, successMessage = "Material uploaded")
                },
                onFailure = { _state.value = _state.value.copy(isLoading = false, errorMessage = it.message) }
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

    fun postAnnouncement(announcement: Announcement) {
        viewModelScope.launch {
            repo.postAnnouncement(announcement).fold(
                onSuccess = {
                    val user = _state.value.currentUser ?: return@fold
                    loadAll(user)
                    _state.value = _state.value.copy(successMessage = "Announcement posted")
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

    fun replyToAnnouncement(announcementId: String, reply: AnnouncementReply) {
        viewModelScope.launch {
            repo.replyToAnnouncement(announcementId, reply).fold(
                onSuccess = {
                    val user = _state.value.currentUser ?: return@fold
                    loadAll(user)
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

    fun triggerQuickAction(subTab: Int) {
        val firstSectionId = _state.value.schedule.firstOrNull()?.sectionId
        _state.value = _state.value.copy(
            quickActionTab = 2,
            quickActionSubTab = subTab,
            quickActionSectionId = firstSectionId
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
