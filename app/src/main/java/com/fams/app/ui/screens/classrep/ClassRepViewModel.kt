package com.fams.app.ui.screens.classrep

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fams.app.data.offline.NetworkMonitor
import com.fams.app.data.offline.OfflineSessionStore
import com.fams.app.data.repository.AcademicRepository
import com.fams.app.data.repository.AuthRepository
import com.fams.app.data.repository.SectionRepository
import com.fams.app.di.FirebaseModule
import com.fams.app.domain.model.*
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ktx.firestore
import com.google.firebase.ktx.Firebase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*

data class ClassRepUiState(
    val currentUser: User? = null,
    val sectionName: String? = null,
    val sectionNameError: String? = null,
    val streamName: String? = null,
    val streamNameError: String? = null,
    val schedule: List<ScheduleEntry> = emptyList(),
    val todayClasses: List<ScheduleEntry> = emptyList(),
    val announcements: List<Announcement> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
    val chatThreads: List<ChatThread> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val availableUsers: List<User> = emptyList(),
    val materials: List<Material> = emptyList(),
    val assignments: List<Assignment> = emptyList(),
    val mySubmissions: Map<String, Submission> = emptyMap(),
    val quizzes: List<Quiz> = emptyList(),
    val grades: List<Grade> = emptyList(),
    val attendanceRecords: List<AttendanceRecord> = emptyList(),
    val activeQuiz: Quiz? = null,
    val isLoading: Boolean = false,
    val uploadProgress: Float? = null,
    val isProfileSaving: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class ClassRepViewModel(
    private val repo: AcademicRepository = AcademicRepository(),
    private val authRepo: AuthRepository = AuthRepository(),
    private val sectionRepository: SectionRepository = SectionRepository()
) : ViewModel() {

    private val _state = MutableStateFlow(ClassRepUiState())
    val state: StateFlow<ClassRepUiState> = _state.asStateFlow()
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
            val schedule = repo.getScheduleForSection(user.sectionId).getOrElse { emptyList() }
            val sectionNameResult = if (user.sectionId.isBlank()) {
                Result.success(null)
            } else {
                sectionRepository.getSectionName(user.sectionId)
            }
            val scheduleSectionName = schedule.firstOrNull {
                it.sectionName.isNotBlank() && it.sectionName != user.sectionId
            }?.sectionName
            val sectionName = sectionNameResult.getOrNull()
                ?.takeIf { it.isNotBlank() && it != user.sectionId }
                ?: scheduleSectionName
            val sectionNameError = when {
                sectionName != null || user.sectionId.isBlank() -> null
                else -> sectionNameResult.exceptionOrNull()?.message
                    ?: "Section record was not found."
            }
            val streamNameResult = sectionRepository.getStreamName(
                user.sectionId,
                user.streamId
            )
            val streamName = streamNameResult.getOrNull()
            val streamNameError = if (
                streamName == null &&
                (user.streamId.isNotBlank() || user.sectionId.isNotBlank())
            ) {
                streamNameResult.exceptionOrNull()?.message ?: "Stream name unavailable."
            } else {
                null
            }
            val today = schedule.filter { it.day.equals(todayName(), ignoreCase = true) }
            val announcements = repo.getAnnouncements(user.uid, "class_rep", user.sectionId).getOrElse { emptyList() }
            val notifications = repo.getNotifications(user.uid).getOrElse { emptyList() }
            val chatThreads = repo.getChatThreads(user.uid).getOrElse { emptyList() }
            val materials = repo.getMaterialsForSection(user.sectionId).getOrElse { emptyList() }
            val assignments = repo.getAssignmentsForSection(user.sectionId).getOrElse { emptyList() }
            val grades = repo.getGradesForStudent(user.uid).getOrElse { emptyList() }
            val attendance = repo.getAttendanceForStudent(user.uid).getOrElse { emptyList() }
            val quizzes = repo.getQuizzesForSection(user.sectionId).getOrElse { emptyList() }
            val submissionsMap = mutableMapOf<String, Submission>()
            assignments.forEach { a ->
                repo.getStudentSubmission(a.id, user.uid).getOrNull()?.let { submissionsMap[a.id] = it }
            }
            _state.value = _state.value.copy(
                sectionName = sectionName,
                sectionNameError = sectionNameError,
                streamName = streamName,
                streamNameError = streamNameError,
                schedule = schedule, todayClasses = today,
                announcements = announcements,
                notifications = notifications, chatThreads = chatThreads,
                materials = materials, assignments = assignments,
                mySubmissions = submissionsMap, grades = grades,
                attendanceRecords = attendance, quizzes = quizzes, isLoading = false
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
            _state.value = _state.value.copy(messages = _state.value.messages + optimisticMessage)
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

    fun startQuiz(quiz: Quiz) { _state.value = _state.value.copy(activeQuiz = quiz) }

    fun submitQuiz(answers: Map<String, String>) {
        viewModelScope.launch {
            val user = _state.value.currentUser ?: return@launch
            val quiz = _state.value.activeQuiz ?: return@launch
            var score = 0.0
            quiz.questions.forEach { q ->
                if (q.type != QuestionType.SHORT_ANSWER &&
                    answers[q.id]?.trim()?.lowercase() == q.correctAnswer.trim().lowercase()) score++
            }
            val session = QuizSession(quizId = quiz.id, studentId = user.uid,
                studentName = user.fullName, answers = answers,
                score = score, maxScore = quiz.questions.size.toDouble())
            repo.submitQuizSession(session)
            _state.value = _state.value.copy(activeQuiz = null,
                successMessage = "Quiz submitted! Score: ${score.toInt()}/${quiz.questions.size}")
        }
    }

    fun submitAssignment(
        assignmentId: String,
        textResponse: String,
        fileUrl: String = "",
        fileName: String = "",
        attachmentType: String = "url"
    ) {
        viewModelScope.launch {
            val user = _state.value.currentUser ?: return@launch
            _state.value = _state.value.copy(isLoading = true, uploadProgress = 0f)

            var finalFileUrl = fileUrl
            var finalAttachmentType = attachmentType

            if (attachmentType == "local" && fileUrl.startsWith("content://")) {
                repo.uploadFile(Uri.parse(fileUrl), "submissions") { progress ->
                    _state.value = _state.value.copy(uploadProgress = progress)
                }.fold(
                    onSuccess = { remoteUrl ->
                        finalFileUrl = remoteUrl
                        finalAttachmentType = "url"
                    },
                    onFailure = {
                        _state.value = _state.value.copy(
                            isLoading = false,
                            uploadProgress = null,
                            errorMessage = "File upload failed: ${it.message}"
                        )
                        return@launch
                    }
                )
            }

            val sub = Submission(
                assignmentId = assignmentId,
                studentId = user.uid,
                studentName = user.fullName,
                textResponse = textResponse,
                fileUrl = finalFileUrl,
                fileName = fileName,
                attachmentType = finalAttachmentType
            )
            repo.submitAssignment(sub).fold(
                onSuccess = {
                    loadAll(user)
                    _state.value = _state.value.copy(
                        isLoading = false,
                        uploadProgress = null,
                        successMessage = "Submitted successfully"
                    )
                },
                onFailure = {
                    _state.value = _state.value.copy(
                        isLoading = false,
                        uploadProgress = null,
                        errorMessage = it.message
                    )
                }
            )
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

    fun postAnnouncement(announcement: Announcement) {
        viewModelScope.launch {
            try {
                Firebase.firestore.collection("announcements")
                    .add(announcement)
                    .await()
                _state.update { it.copy(successMessage = "Announcement posted successfully!") }
            } catch (e: Exception) {
                _state.update { it.copy(errorMessage = e.message) }
            }
        }
    }

    fun replyToAnnouncement(announcementId: String, reply: AnnouncementReply) {
        viewModelScope.launch {
            try {
                Firebase.firestore.collection("announcements")
                    .document(announcementId)
                    .update("replies", FieldValue.arrayUnion(reply))
                    .await()
                _state.update { it.copy(successMessage = "Reply added!") }
            } catch (e: Exception) {
                _state.update { it.copy(errorMessage = e.message) }
            }
        }
    }

    fun loadAvailableUsers() {
        viewModelScope.launch {
            // Class reps can chat with: teachers, coordinator
            val db = com.fams.app.di.FirebaseModule.firestore
            val snap = db.collection("users").get().await()
            val me = _state.value.currentUser?.uid ?: ""
            val users = snap.documents.mapNotNull { doc ->
                val role = doc.getString("role") ?: ""
                if (role in listOf("teacher", "coordinator") && doc.id != me) {
                    com.fams.app.data.repository.UserRepository().mapDocToUser(doc.id, doc.data)
                } else null
            }.sortedBy { it.fullName }
            _state.value = _state.value.copy(availableUsers = users)
        }
    }

    fun checkInWithQrCode(code: String) {
        viewModelScope.launch {
            val user = _state.value.currentUser ?: return@launch
            repo.checkInWithQrCode(code, user).fold(
                onSuccess = { record ->
                    val updated = repo.getAttendanceForStudent(user.uid)
                        .getOrElse { _state.value.attendanceRecords + record }
                    _state.value = _state.value.copy(
                        attendanceRecords = updated,
                        successMessage = "Checked in for ${record.subjectName}"
                    )
                },
                onFailure = { e ->
                    _state.value = _state.value.copy(
                        errorMessage = e.message ?: "QR check-in failed"
                    )
                }
            )
        }
    }

    fun clearMessages() { _state.value = _state.value.copy(errorMessage = null, successMessage = null) }

    fun updateProfile(fullName: String, phone: String) {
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
                phone = phone.trim()
            )

            try {
                if (NetworkMonitor.isOnline.value) {
                    FirebaseModule.firestore.collection("users").document(currentUser.uid)
                        .update(
                            mapOf(
                                "fullName" to updatedUser.fullName,
                                "phone" to updatedUser.phone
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

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ClassRepViewModel() as T
        }
    }
}