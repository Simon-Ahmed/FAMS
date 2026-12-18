package com.fams.app.ui.screens.student

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fams.app.data.offline.NetworkMonitor
import com.fams.app.data.offline.OfflineSessionStore
import com.fams.app.data.repository.AcademicRepository
import com.fams.app.data.repository.NotesRepository
import com.fams.app.data.repository.PlacementRepository
import com.fams.app.data.repository.TodoRepository
import com.fams.app.data.repository.UniversityInfoRepository
import com.fams.app.data.repository.AuthRepository
import com.fams.app.data.repository.SectionRepository
import com.fams.app.di.FirebaseModule
import com.fams.app.domain.analytics.AcademicAnalytics
import com.fams.app.domain.model.*
import com.fams.app.domain.model.ChatMessage
import com.fams.app.domain.model.ChatThread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*

data class StudentUiState(
    val currentUser: User? = null,
    val sectionName: String? = null,
    val sectionNameError: String? = null,
    val streamName: String? = null,
    val streamNameError: String? = null,
    val schedule: List<ScheduleEntry> = emptyList(),
    val todayClasses: List<ScheduleEntry> = emptyList(),
    val materials: List<Material> = emptyList(),
    val assignments: List<Assignment> = emptyList(),
    val mySubmissions: Map<String, Submission> = emptyMap(),
    val quizzes: List<Quiz> = emptyList(),
    val grades: List<Grade> = emptyList(),
    val attendanceRecords: List<AttendanceRecord> = emptyList(),
    val complaints: List<Complaint> = emptyList(),
    val announcements: List<Announcement> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
    val chatThreads: List<ChatThread> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val availableUsers: List<User> = emptyList(),
    val notes: List<com.fams.app.domain.model.Note> = emptyList(),
    val todos: List<com.fams.app.domain.model.TodoItem> = emptyList(),
    val uniInfo: List<com.fams.app.domain.model.UniversityInfo> = emptyList(),
    val activeQuiz: Quiz? = null,
    val quizSessions: List<QuizSession> = emptyList(),
    val activePlacementCycle: PlacementCycle? = null,
    val myPlacementApplication: PlacementApplication? = null,
    val isLoading: Boolean = false,
    val uploadProgress: Float? = null,
    val isProfileSaving: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class StudentViewModel(
    private val repo: AcademicRepository = AcademicRepository(),
    private val authRepo: AuthRepository = AuthRepository(),
    private val sectionRepository: SectionRepository = SectionRepository()
) : ViewModel() {

    private val notesRepo = NotesRepository()
    private val todoRepo = TodoRepository()
    private val uniRepo = UniversityInfoRepository()
    private val placementRepo = PlacementRepository()

    private val _state = MutableStateFlow(StudentUiState())
    val state: StateFlow<StudentUiState> = _state.asStateFlow()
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
            val materials = repo.getMaterialsForSection(user.sectionId).getOrElse { emptyList() }
            val assignments = repo.getAssignmentsForSection(user.sectionId).getOrElse { emptyList() }
            val grades = repo.getGradesForStudent(user.uid).getOrElse { emptyList() }
            val attendance = repo.getAttendanceForStudent(user.uid).getOrElse { emptyList() }
            val complaints = repo.getComplaintsForStudent(user.uid).getOrElse { emptyList() }
            val announcements = repo.getAnnouncements(user.uid, "student", user.sectionId).getOrElse { emptyList() }
            val notifications = repo.getNotifications(user.uid).getOrElse { emptyList() }
            val quizzes = repo.getQuizzesForSection(user.sectionId).getOrElse { emptyList() }
            val chatThreads = repo.getChatThreads(user.uid).getOrElse { emptyList() }
            val notes = notesRepo.getNotes(user.uid).getOrElse { emptyList() }
            val todos = todoRepo.getTodos(user.uid).getOrElse { emptyList() }
            val uniInfo = uniRepo.getInfo().getOrElse { emptyList() }
            val activeCycle = placementRepo.getActiveCycle().getOrNull()
            val myPlacementApp = if (activeCycle != null) {
                placementRepo.getStudentApplication(activeCycle.id, user.uid).getOrNull()
            } else null

            // Load my submissions for each assignment
            val submissionsMap = mutableMapOf<String, Submission>()
            assignments.forEach { a ->
                repo.getStudentSubmission(a.id, user.uid).getOrNull()?.let {
                    submissionsMap[a.id] = it
                }
            }

            // Load quiz sessions for this student across all quizzes
            val quizSessions = mutableListOf<QuizSession>()
            quizzes.forEach { quiz ->
                repo.getQuizSessions(quiz.id).getOrNull()
                    ?.filter { it.studentId == user.uid }
                    ?.let { quizSessions.addAll(it) }
            }

            // Ensure deadline reminder notifications exist for unsubmitted assignments due within 72h
            val assessment = AcademicAnalytics.evaluateAssessmentProgress(
                assignments = assignments,
                submissions = submissionsMap,
                quizzes = quizzes,
                quizSessions = quizSessions
            )
            val existingReminderIds = notifications
                .filter { it.type == "deadline_reminder" }
                .map { it.referenceId }
                .toSet()
            var createdReminder = false
            assessment.dueSoonAssignments.forEach { a ->
                if (a.id !in existingReminderIds) {
                    val dueText = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(a.deadline))
                    repo.createNotification(
                        AppNotification(
                            userId = user.uid,
                            title = "Upcoming Deadline: ${a.title}",
                            body = "${a.subjectName} is due $dueText",
                            type = "deadline_reminder",
                            referenceId = a.id
                        )
                    )
                    createdReminder = true
                }
            }
            val finalNotifications = if (createdReminder) {
                repo.getNotifications(user.uid).getOrElse { notifications }
            } else notifications

            _state.value = _state.value.copy(
                sectionName = sectionName,
                sectionNameError = sectionNameError,
                streamName = streamName,
                streamNameError = streamNameError,
                schedule = schedule, todayClasses = today,
                materials = materials, assignments = assignments,
                mySubmissions = submissionsMap, grades = grades,
                attendanceRecords = attendance, complaints = complaints,
                announcements = announcements, notifications = finalNotifications,
                quizzes = quizzes, quizSessions = quizSessions,
                chatThreads = chatThreads, notes = notes, todos = todos, uniInfo = uniInfo,
                activePlacementCycle = activeCycle,
                myPlacementApplication = myPlacementApp,
                isLoading = false
            )
        }
    }

    fun addNote(title: String, body: String) {
        viewModelScope.launch {
            val user = _state.value.currentUser ?: return@launch
            val note = com.fams.app.domain.model.Note(userId = user.uid, title = title, body = body, createdAt = System.currentTimeMillis())
            notesRepo.addNote(note).fold(
                onSuccess = { loadNotes(user.uid) },
                onFailure = { _state.value = _state.value.copy(errorMessage = it.message) }
            )
        }
    }

    private fun loadNotes(userId: String) {
        viewModelScope.launch {
            val notes = notesRepo.getNotes(userId).getOrElse { emptyList() }
            _state.value = _state.value.copy(notes = notes)
        }
    }

    fun addTodo(title: String) {
        viewModelScope.launch {
            val user = _state.value.currentUser ?: return@launch
            val todo = com.fams.app.domain.model.TodoItem(userId = user.uid, title = title, timestamp = System.currentTimeMillis())
            todoRepo.addTodo(todo).fold(
                onSuccess = { loadTodos(user.uid) },
                onFailure = { _state.value = _state.value.copy(errorMessage = it.message) }
            )
        }
    }

    private fun loadTodos(userId: String) {
        viewModelScope.launch {
            val todos = todoRepo.getTodos(userId).getOrElse { emptyList() }
            _state.value = _state.value.copy(todos = todos)
        }
    }

    fun toggleTodo(id: String, done: Boolean) {
        viewModelScope.launch {
            val user = _state.value.currentUser ?: return@launch
            todoRepo.toggleDone(id, done).fold(
                onSuccess = { loadTodos(user.uid) },
                onFailure = { _state.value = _state.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun deleteTodo(id: String) {
        viewModelScope.launch {
            val user = _state.value.currentUser ?: return@launch
            todoRepo.deleteTodo(id).fold(
                onSuccess = { loadTodos(user.uid) },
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

    fun loadAvailableUsers() {
        viewModelScope.launch {
            val user = _state.value.currentUser ?: return@launch
            val schedule = _state.value.schedule
            val teacherIds = schedule.map { it.teacherId }.distinct()
            val teachersResult = com.fams.app.data.repository.UserRepository().getAllTeachers().getOrElse { emptyList() }
            val relevantTeachers = teachersResult.filter { it.uid in teacherIds || teacherIds.isEmpty() }

            val studentsResult = com.fams.app.data.repository.UserRepository().getAllStudents().getOrElse { emptyList() }
            val sectionStudents = studentsResult.filter { it.sectionId == user.sectionId && it.uid != user.uid }

            val combined = (relevantTeachers + sectionStudents).distinctBy { it.uid }
            _state.value = _state.value.copy(availableUsers = combined)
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
                        successMessage = "Assignment submitted successfully"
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

    fun submitComplaint(category: ComplaintCategory, title: String, description: String, targetTeacherId: String) {
        viewModelScope.launch {
            val user = _state.value.currentUser ?: return@launch
            val complaint = Complaint(studentId = user.uid, studentName = user.fullName,
                category = category, title = title, description = description,
                targetTeacherId = targetTeacherId)
            repo.submitComplaint(complaint).fold(
                onSuccess = {
                    loadAll(user)
                    _state.value = _state.value.copy(successMessage = "Complaint submitted")
                },
                onFailure = { _state.value = _state.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun startQuiz(quiz: Quiz) {
        if (!NetworkMonitor.isOnline.value) {
            _state.value = _state.value.copy(
                errorMessage = "Internet connection is required to take a quiz."
            )
            return
        }
        _state.value = _state.value.copy(activeQuiz = quiz)
    }

    fun submitQuiz(answers: Map<String, String>) {
        viewModelScope.launch {
            val user = _state.value.currentUser ?: return@launch
            val quiz = _state.value.activeQuiz ?: return@launch
            var score = 0.0
            quiz.questions.forEach { q ->
                if (q.type != QuestionType.SHORT_ANSWER) {
                    if (answers[q.id]?.trim()?.lowercase() == q.correctAnswer.trim().lowercase()) score++
                }
            }
            val session = QuizSession(quizId = quiz.id, studentId = user.uid,
                studentName = user.fullName, answers = answers,
                score = score, maxScore = quiz.questions.size.toDouble())
            repo.submitQuizSession(session).fold(
                onSuccess = {
                    // Reload all sessions for this quiz to show leaderboard
                    val allSessions = repo.getQuizSessions(quiz.id).getOrElse { emptyList() }
                    val updatedSessions = (_state.value.quizSessions
                        .filter { it.quizId != quiz.id } + allSessions)
                    _state.value = _state.value.copy(
                        activeQuiz = null,
                        quizSessions = updatedSessions,
                        successMessage = "Quiz submitted! Score: ${score.toInt()}/${quiz.questions.size}"
                    )
                },
                onFailure = { _state.value = _state.value.copy(errorMessage = it.message) }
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

    fun replyToAnnouncement(announcementId: String, message: String) {
        viewModelScope.launch {
            val user = _state.value.currentUser ?: return@launch
            repo.replyToAnnouncement(announcementId,
                AnnouncementReply(authorId = user.uid, authorName = user.fullName, message = message))
            loadAll(user)
        }
    }

    fun clearMessages() {
        _state.value = _state.value.copy(errorMessage = null, successMessage = null)
    }

    fun submitPlacementChoices(rankedChoices: List<String>) {
        val user = _state.value.currentUser ?: return
        val cycle = _state.value.activePlacementCycle ?: return
        val streamText = _state.value.streamName.orEmpty()
        val track = when {
            streamText.contains("Social", ignoreCase = true) ||
                streamText.contains("Law", ignoreCase = true) -> AcademicTrack.SOCIAL_SCIENCE
            else -> AcademicTrack.NATURAL_SCIENCE
        }
        val grades = _state.value.grades
        val mark = if (grades.isNotEmpty()) grades.map { it.value }.average() else 0.0

        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true)
            val app = PlacementApplication(
                cycleId = cycle.id,
                studentId = user.uid,
                studentName = user.fullName,
                studentNumber = user.studentId,
                parentTrack = track,
                rankedChoices = rankedChoices,
                academicMark = mark,
                cocScore = _state.value.myPlacementApplication?.cocScore
            )
            placementRepo.submitApplication(app).fold(
                onSuccess = { saved ->
                    _state.value = _state.value.copy(
                        isLoading = false,
                        myPlacementApplication = saved,
                        successMessage = "Placement choices submitted!"
                    )
                },
                onFailure = {
                    _state.value = _state.value.copy(isLoading = false, errorMessage = it.message)
                }
            )
        }
    }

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
            override fun <T : ViewModel> create(modelClass: Class<T>): T = StudentViewModel() as T
        }
    }
}
