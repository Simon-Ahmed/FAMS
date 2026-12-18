package com.fams.app.ui.screens.coordinator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fams.app.data.repository.ScheduleConfigRepository
import com.fams.app.data.repository.ScheduleDataRepository
import com.fams.app.data.repository.AcademicPeriodRepository
import com.fams.app.data.repository.AcademicStreamRepository
import com.fams.app.data.repository.SectionRepository
import com.fams.app.data.repository.UserRepository
import com.fams.app.domain.curriculum.DbuCurriculumPreset
import com.fams.app.domain.model.*
import com.fams.app.domain.scheduler.SchedulingEngine
import com.fams.app.domain.scheduler.SchedulingInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.ceil

data class ScheduleUiState(
    val academicPeriods: List<AcademicPeriod> = emptyList(),
    val activeAcademicPeriod: AcademicPeriod? = null,
    val academicStreams: List<AcademicStream> = emptyList(),
    val streamsByPeriodId: Map<String, List<AcademicStream>> = emptyMap(),
    val sectionsByPeriodId: Map<String, List<Section>> = emptyMap(),
    val subjects: List<Subject> = emptyList(),
    val rooms: List<Room> = emptyList(),
    val timeSlots: List<TimeSlot> = emptyList(),
    val teachers: List<User> = emptyList(),
    val sections: List<Section> = emptyList(),
    val teacherSubjects: List<TeacherSubject> = emptyList(),
    val unavailabilities: List<TeacherUnavailability> = emptyList(),
    val generatedEntries: List<ScheduleEntry> = emptyList(),
    val unscheduledWarnings: List<String> = emptyList(),
    val publishedEntries: List<ScheduleEntry> = emptyList(),
    val config: ScheduleConfig = ScheduleConfig(),
    val requirements: List<SubjectRequirement> = emptyList(),
    val maxClassesPerDay: Int = 4,
    val isLoading: Boolean = false,
    val isGenerating: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class ScheduleViewModel(
    private val repo: ScheduleDataRepository = ScheduleDataRepository(),
    private val academicPeriodRepository: AcademicPeriodRepository = AcademicPeriodRepository(),
    private val academicStreamRepository: AcademicStreamRepository = AcademicStreamRepository(),
    private val userRepo: UserRepository = UserRepository(),
    private val sectionRepo: SectionRepository = SectionRepository(),
    private val configRepo: ScheduleConfigRepository = ScheduleConfigRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScheduleUiState())
    val uiState: StateFlow<ScheduleUiState> = _uiState.asStateFlow()

    init { loadAll() }

    fun loadAll() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            val periodsResult = academicPeriodRepository.getAcademicPeriods()
            val activePeriodResult = academicPeriodRepository.getActiveAcademicPeriod()
            val periods = periodsResult.getOrElse { emptyList() }
            val activePeriod = activePeriodResult.getOrElse { null }
            val periodsForHierarchy = (periods + listOfNotNull(activePeriod)).distinctBy { it.id }
            val hierarchyResults = coroutineScope {
                periodsForHierarchy.map { period ->
                    async {
                        Triple(
                            period.id,
                            academicStreamRepository.getStreams(period.id),
                            sectionRepo.getSectionsForPeriod(period.id)
                        )
                    }
                }.awaitAll()
            }
            val streamsByPeriodId = hierarchyResults.associate { (periodId, result, _) ->
                periodId to result.getOrElse { emptyList() }
            }
            val sectionsByPeriodId = hierarchyResults.associate { (periodId, _, result) ->
                periodId to result.getOrElse { emptyList() }
            }
            val streams = activePeriod?.let { streamsByPeriodId[it.id] }.orEmpty()
            val subjects = repo.getSubjects().getOrElse { emptyList() }
            val rooms = repo.getRooms().getOrElse { emptyList() }
            val timeSlots = repo.getTimeSlots().getOrElse { emptyList() }
            val teachers = userRepo.getAllTeachers().getOrElse { emptyList() }
            val sections = activePeriod?.let { sectionsByPeriodId[it.id] }.orEmpty()
            val teacherSubjects = repo.getTeacherSubjects(activePeriod?.id).getOrElse { emptyList() }
            val unavailabilities = repo.getTeacherUnavailabilities().getOrElse { emptyList() }
            val published = repo.getPublishedSchedule(activePeriod?.id).getOrElse { emptyList() }
            val config = configRepo.getConfig().getOrElse { ScheduleConfig() }

            // Compute teacher requirements for each subject
            val requirements = computeRequirements(
                subjects, sections, streams, teacherSubjects, config.maxTeacherCreditHoursPerWeek
            )

            _uiState.value = _uiState.value.copy(
                academicPeriods = periods,
                activeAcademicPeriod = activePeriod,
                academicStreams = streams,
                streamsByPeriodId = streamsByPeriodId,
                sectionsByPeriodId = sectionsByPeriodId,
                subjects = subjects, rooms = rooms, timeSlots = timeSlots,
                teachers = teachers, sections = sections,
                teacherSubjects = teacherSubjects, unavailabilities = unavailabilities,
                publishedEntries = published, config = config,
                requirements = requirements, isLoading = false,
                errorMessage = periodsResult.exceptionOrNull()?.message
                    ?: activePeriodResult.exceptionOrNull()?.message
                    ?: hierarchyResults.mapNotNull {
                        it.second.exceptionOrNull()?.message
                            ?: it.third.exceptionOrNull()?.message
                    }.firstOrNull()
                    ?: _uiState.value.errorMessage
            )
        }
    }

    fun createAcademicStream(name: String, onCreated: () -> Unit = {}) {
        val periodId = _uiState.value.activeAcademicPeriod?.id
        if (periodId.isNullOrBlank()) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "Create and activate an academic year and term first."
            )
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            academicStreamRepository.createStream(periodId, name).fold(
                onSuccess = { stream ->
                    loadAll()
                    onCreated()
                    _uiState.value = _uiState.value.copy(
                        successMessage = "${stream.name} stream created for the active term."
                    )
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "Could not create stream."
                    )
                }
            )
        }
    }

    fun updateStreamSubjects(
        stream: AcademicStream,
        subjectIds: List<String>,
        onUpdated: () -> Unit = {}
    ) {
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
                    onUpdated()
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

    fun deleteAcademicStream(stream: AcademicStream, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            academicStreamRepository.deleteStream(stream).fold(
                onSuccess = {
                    loadAll()
                    onDeleted()
                    _uiState.value = _uiState.value.copy(
                        successMessage = "${stream.name} stream removed."
                    )
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        errorMessage = error.message ?: "Could not remove stream."
                    )
                }
            )
        }
    }

    fun createSection(
        name: String,
        capacity: Int,
        streamId: String,
        subjectIds: List<String> = emptyList(),
        onCreated: () -> Unit = {}
    ) {
        val state = _uiState.value
        val period = state.activeAcademicPeriod
        val stream = state.academicStreams.firstOrNull { it.id == streamId }
        if (period == null || stream == null) {
            _uiState.value = state.copy(
                errorMessage = "Create a stream for the active term before adding sections."
            )
            return
        }
        val totalCredits = state.subjects
            .filter { it.id in subjectIds }
            .sumOf { it.creditHours }
        if (totalCredits > 35) {
            _uiState.value = state.copy(
                errorMessage = "Course overload: $totalCredits credit hours exceeds the 35 credit-hour maximum."
            )
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            sectionRepo.createSection(name, capacity, period.id, stream, subjectIds).fold(
                onSuccess = { section ->
                    loadAll()
                    onCreated()
                    _uiState.value = _uiState.value.copy(
                        successMessage = "${section.name} added to ${stream.name}."
                    )
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "Could not create section."
                    )
                }
            )
        }
    }

    fun createAcademicPeriod(
        academicYear: String,
        termName: String,
        startDate: String,
        endDate: String
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            academicPeriodRepository.createAcademicPeriod(
                academicYear = academicYear,
                termName = termName,
                startDate = startDate,
                endDate = endDate
            ).fold(
                onSuccess = { created ->
                    val periods = academicPeriodRepository.getAcademicPeriods()
                        .getOrElse { emptyList() }
                    _uiState.value = _uiState.value.copy(
                        academicPeriods = periods,
                        isLoading = false,
                        successMessage = "${created.displayName} created. Activate it to use it."
                    )
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "Could not create academic period."
                    )
                }
            )
        }
    }

    fun activateAcademicPeriod(periodId: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            academicPeriodRepository.activateAcademicPeriod(periodId).fold(
                onSuccess = {
                    loadAll()
                    _uiState.value = _uiState.value.copy(
                        successMessage = "Academic period activated."
                    )
                },
                onFailure = { error ->
                    _uiState.value = _uiState.value.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "Could not activate academic period."
                    )
                }
            )
        }
    }

    /**
     * For each subject, calculates:
     * - How many sections one teacher can cover = floor(maxTeacherHours / subject.creditHours)
     * - Minimum teachers needed = ceil(sectionCount / sectionsPerTeacher)
     * - How many are currently assigned
     */
    private fun computeRequirements(
        subjects: List<Subject>,
        sections: List<Section>,
        streams: List<AcademicStream>,
        teacherSubjects: List<TeacherSubject>,
        maxTeacherHours: Int
    ): List<SubjectRequirement> {
        val streamById = streams.associateBy { it.id }
        return subjects.map { subject ->
            val applicableCount = sections.count { section ->
                subject.appliesTo(section, streamById[section.streamId])
            }
            val sectionsPerTeacher = if (subject.creditHours > 0)
                (maxTeacherHours / subject.creditHours).coerceAtLeast(1) else 1
            val minNeeded = if (applicableCount == 0) 0
            else ceil(applicableCount.toDouble() / sectionsPerTeacher).toInt()
            val assigned = teacherSubjects.count { it.subjectId == subject.id }
            SubjectRequirement(
                subject = subject,
                sectionCount = applicableCount,
                sectionsPerTeacher = sectionsPerTeacher,
                minTeachersNeeded = minNeeded,
                assignedTeacherCount = assigned,
                isSufficient = assigned >= minNeeded
            )
        }
    }

    fun seedDbuFreshmanCurriculum(semester: Int, onSeeded: () -> Unit = {}) {
        val periodId = _uiState.value.activeAcademicPeriod?.id
        if (periodId.isNullOrBlank()) {
            _uiState.value = _uiState.value.copy(
                errorMessage = "Create and activate an academic year and term first."
            )
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val existingStreamNames = _uiState.value.academicStreams
                .map { it.name.trim().lowercase() }.toMutableSet()
            val presetStreams = if (semester == 1) {
                DbuCurriculumPreset.semester1Streams
            } else {
                DbuCurriculumPreset.semester2Streams
            }
            var createdStreams = 0
            for (ps in presetStreams) {
                if (ps.name.trim().lowercase() !in existingStreamNames) {
                    val res = academicStreamRepository.createStream(
                        academicPeriodId = periodId,
                        name = ps.name,
                        parentTrack = ps.parentTrack,
                        stage = ps.stage,
                        requiresCoc = ps.requiresCoc,
                        quota = ps.quota
                    )
                    if (res.isSuccess) {
                        createdStreams++
                        existingStreamNames.add(ps.name.trim().lowercase())
                    }
                }
            }

            val existingSubjectKeys = _uiState.value.subjects
                .map { "${it.name.trim().lowercase()}_${it.parentTrack.value}_${it.semester}" }
                .toMutableSet()
            val presetSubjects = if (semester == 1) {
                DbuCurriculumPreset.semester1Subjects
            } else {
                DbuCurriculumPreset.semester2Subjects
            }
            var createdSubjects = 0
            for (subj in presetSubjects) {
                val key = "${subj.name.trim().lowercase()}_${subj.parentTrack.value}_${subj.semester}"
                if (key !in existingSubjectKeys) {
                    val res = repo.addSubject(
                        name = subj.name,
                        description = subj.description,
                        creditHours = subj.creditHours,
                        code = subj.code,
                        parentTrack = subj.parentTrack,
                        semester = subj.semester,
                        targetStreams = subj.targetStreams
                    )
                    if (res.isSuccess) {
                        createdSubjects++
                        existingSubjectKeys.add(key)
                    }
                }
            }
            loadAll()
            onSeeded()
            _uiState.value = _uiState.value.copy(
                successMessage = "Loaded Sem $semester DBU preset ($createdStreams streams, $createdSubjects courses added)."
            )
        }
    }

    // ── Config ────────────────────────────────────────────────────────────────

    fun saveConfig(maxStudentsPerSection: Int, maxTeacherHours: Int) {
        viewModelScope.launch {
            val config = ScheduleConfig(maxStudentsPerSection, maxTeacherHours)
            configRepo.saveConfig(config).fold(
                onSuccess = {
                    loadAll()
                    _uiState.value = _uiState.value.copy(successMessage = "Configuration saved")
                },
                onFailure = { _uiState.value = _uiState.value.copy(errorMessage = it.message) }
            )
        }
    }

    // ── Auto-create sections from student count ───────────────────────────────

    fun autoCreateSectionsFromStudents(totalStudents: Int) {
        viewModelScope.launch {
            val activePeriod = _uiState.value.activeAcademicPeriod
            val stream = _uiState.value.academicStreams.firstOrNull()
            if (activePeriod == null || stream == null) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = "Create a stream for the active term before creating sections."
                )
                return@launch
            }
            val maxPerSection = _uiState.value.config.maxStudentsPerSection
            if (maxPerSection <= 0) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = "Set max students per section in Config first.")
                return@launch
            }
            val sectionsNeeded = ceil(totalStudents.toDouble() / maxPerSection).toInt()
            _uiState.value = _uiState.value.copy(isLoading = true)
            var created = 0
            for (i in 0 until sectionsNeeded) {
                val name = "Section ${'A' + i}"
                val result = sectionRepo.createSection(name, maxPerSection, activePeriod.id, stream)
                if (result.isSuccess) created++
            }
            loadAll()
            _uiState.value = _uiState.value.copy(
                successMessage = "$created sections created (Section A–${'A' + sectionsNeeded - 1})"
            )
        }
    }

    // ── Subjects ──────────────────────────────────────────────────────────────

    fun addSubject(name: String, description: String, creditHours: Int) {
        viewModelScope.launch {
            repo.addSubject(name, description, creditHours).fold(
                onSuccess = { loadAll() },
                onFailure = { _uiState.value = _uiState.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun deleteSubject(id: String) {
        viewModelScope.launch { repo.deleteSubject(id); loadAll() }
    }

    fun deleteSubjects(ids: List<String>) {
        viewModelScope.launch {
            ids.forEach { repo.deleteSubject(it) }
            loadAll()
            _uiState.value = _uiState.value.copy(successMessage = "${ids.size} subjects deleted")
        }
    }

    // ── Rooms ─────────────────────────────────────────────────────────────────

    fun addRoom(name: String, capacity: Int) {
        viewModelScope.launch {
            repo.addRoom(name, capacity).fold(
                onSuccess = { loadAll() },
                onFailure = { _uiState.value = _uiState.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun deleteRoom(id: String) {
        viewModelScope.launch { repo.deleteRoom(id); loadAll() }
    }

    fun deleteRooms(ids: List<String>) {
        viewModelScope.launch {
            ids.forEach { repo.deleteRoom(it) }
            loadAll()
            _uiState.value = _uiState.value.copy(successMessage = "${ids.size} rooms deleted")
        }
    }

    // ── Time Slots ────────────────────────────────────────────────────────────

    fun addTimeSlot(day: String, startTime: String, endTime: String) {
        viewModelScope.launch {
            repo.addTimeSlot(day, startTime, endTime).fold(
                onSuccess = { loadAll() },
                onFailure = { _uiState.value = _uiState.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun autoGenerateTimeSlots(days: List<String>, startHour: Int, endHour: Int, durationMinutes: Int) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            var created = 0
            for (day in days) {
                var currentMinutes = startHour * 60
                val endMinutes = endHour * 60
                while (currentMinutes + durationMinutes <= endMinutes) {
                    val startStr = "%02d:%02d".format(currentMinutes / 60, currentMinutes % 60)
                    val endMin = currentMinutes + durationMinutes
                    val endStr = "%02d:%02d".format(endMin / 60, endMin % 60)
                    val result = repo.addTimeSlot(day, startStr, endStr)
                    if (result.isSuccess) created++
                    currentMinutes += durationMinutes
                }
            }
            loadAll()
            _uiState.value = _uiState.value.copy(successMessage = "$created time slots generated")
        }
    }

    fun deleteTimeSlot(id: String) {
        viewModelScope.launch { repo.deleteTimeSlot(id); loadAll() }
    }

    fun deleteTimeSlots(ids: List<String>) {
        viewModelScope.launch {
            ids.forEach { repo.deleteTimeSlot(it) }
            loadAll()
            _uiState.value = _uiState.value.copy(successMessage = "${ids.size} time slots deleted")
        }
    }

    // ── Unavailability ────────────────────────────────────────────────────────

    fun addUnavailability(teacherId: String, timeSlotId: String) {
        viewModelScope.launch { repo.addUnavailability(teacherId, timeSlotId); loadAll() }
    }

    fun removeUnavailability(id: String) {
        viewModelScope.launch { repo.removeUnavailability(id); loadAll() }
    }

    fun removeUnavailabilities(ids: List<String>) {
        viewModelScope.launch {
            ids.forEach { repo.removeUnavailability(it) }
            loadAll()
            _uiState.value = _uiState.value.copy(successMessage = "${ids.size} unavailabilities removed")
        }
    }

    // ── Teacher-Subject Assignment ────────────────────────────────────────────

    fun assignTeacherToSubject(teacherId: String, subjectId: String) {
        viewModelScope.launch {
            val academicPeriodId = _uiState.value.activeAcademicPeriod?.id
            if (academicPeriodId.isNullOrBlank()) {
                _uiState.value = _uiState.value.copy(
                    errorMessage = "Create and activate an academic year and term first."
                )
                return@launch
            }
            val exists = _uiState.value.teacherSubjects.any {
                it.teacherId == teacherId && it.subjectId == subjectId
            }
            if (exists) return@launch
            repo.assignTeacherSubject(teacherId, subjectId, academicPeriodId).fold(
                onSuccess = { loadAll() },
                onFailure = { _uiState.value = _uiState.value.copy(errorMessage = it.message) }
            )
        }
    }

    fun removeTeacherSubject(id: String) {
        viewModelScope.launch { repo.removeTeacherSubject(id); loadAll() }
    }

    fun removeTeacherSubjects(ids: List<String>) {
        viewModelScope.launch {
            ids.forEach { repo.removeTeacherSubject(it) }
            loadAll()
            _uiState.value = _uiState.value.copy(successMessage = "${ids.size} assignments removed")
        }
    }

    // ── Constraints ───────────────────────────────────────────────────────────

    fun setMaxClassesPerDay(value: Int) {
        _uiState.value = _uiState.value.copy(maxClassesPerDay = value)
    }

    // ── Generate Schedule ─────────────────────────────────────────────────────

    fun generateSchedule() {
        val state = _uiState.value
        if (state.activeAcademicPeriod == null) {
            _uiState.value = state.copy(
                errorMessage = "Create and activate an academic year and term first."
            )
            return
        }
        if (state.academicStreams.isEmpty()) {
            _uiState.value = state.copy(
                errorMessage = "Create at least one stream for the active term first."
            )
            return
        }
        // Validate requirements
        val insufficientSubjects = state.requirements.filter { !it.isSufficient }
        if (insufficientSubjects.isNotEmpty()) {
            val msg = insufficientSubjects.joinToString("\n") {
                "${it.subject.name}: needs ${it.minTeachersNeeded} teachers, has ${it.assignedTeacherCount}"
            }
            _uiState.value = state.copy(
                errorMessage = "Insufficient teachers:\n$msg"
            )
            return
        }
        if (state.sections.isEmpty()) {
            _uiState.value = state.copy(errorMessage = "No sections found. Create sections first.")
            return
        }
        if (state.rooms.isEmpty()) {
            _uiState.value = state.copy(errorMessage = "Add at least one room first.")
            return
        }
        if (state.timeSlots.isEmpty()) {
            _uiState.value = state.copy(errorMessage = "Add time slots first.")
            return
        }

        viewModelScope.launch {
            _uiState.value = state.copy(isGenerating = true, errorMessage = null)
            val input = SchedulingInput(
                sections = state.sections,
                subjects = state.subjects,
                teachers = state.teachers,
                rooms = state.rooms,
                timeSlots = state.timeSlots,
                teacherSubjects = state.teacherSubjects,
                unavailabilities = state.unavailabilities,
                streams = state.academicStreams,
                maxClassesPerDay = state.maxClassesPerDay,
                maxTeacherCreditHoursPerWeek = state.config.maxTeacherCreditHoursPerWeek
            )
            val result = SchedulingEngine.generate(input)
            _uiState.value = _uiState.value.copy(
                isGenerating = false,
                generatedEntries = result.entries,
                unscheduledWarnings = result.unscheduled,
                successMessage = if (result.success)
                    "Schedule generated: ${result.entries.size} sessions"
                else
                    "Partial schedule: ${result.unscheduled.size} items unscheduled"
            )
        }
    }

    // ── Publish ───────────────────────────────────────────────────────────────

    fun publishSchedule() {
        val state = _uiState.value
        val entries = state.generatedEntries
        if (entries.isEmpty()) {
            _uiState.value = state.copy(errorMessage = "Generate a schedule first.")
            return
        }
        val academicPeriod = state.activeAcademicPeriod
        if (academicPeriod == null) {
            _uiState.value = state.copy(
                errorMessage = "Create and activate an academic year and term first."
            )
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            repo.saveSchedule(entries, ScheduleStatus.PUBLISHED, academicPeriod).fold(
                onSuccess = {
                    loadAll()
                    _uiState.value = _uiState.value.copy(
                        generatedEntries = emptyList(),
                        successMessage = "Schedule published!"
                    )
                },
                onFailure = {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = it.message)
                }
            )
        }
    }

    fun discardGeneratedSchedule() {
        _uiState.value = _uiState.value.copy(
            generatedEntries = emptyList(),
            unscheduledWarnings = emptyList(),
            successMessage = "Draft schedule discarded"
        )
    }

    fun deletePublishedSchedule() {
        val academicPeriodId = _uiState.value.activeAcademicPeriod?.id
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            repo.deletePublishedSchedule(academicPeriodId).fold(
                onSuccess = {
                    loadAll()
                    _uiState.value = _uiState.value.copy(successMessage = "Published schedule deleted")
                },
                onFailure = {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = it.message)
                }
            )
        }
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(errorMessage = null, successMessage = null)
    }

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ScheduleViewModel() as T
        }
    }
}
