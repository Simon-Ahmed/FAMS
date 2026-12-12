package com.fams.app.ui.screens.teacher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fams.app.data.repository.AcademicRepository
import com.fams.app.data.repository.AuthRepository
import com.fams.app.domain.analytics.AcademicAnalytics
import com.fams.app.domain.analytics.StudentRiskSummary
import com.fams.app.domain.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TeacherAnalyticsUiState(
    val selectedSectionId: String = "All",
    val sections: List<Pair<String, String>> = emptyList(), // ID to Name
    val attendanceRecords: List<AttendanceRecord> = emptyList(),
    val grades: List<Grade> = emptyList(),
    val sectionStudents: List<User> = emptyList(),
    val atRiskStudents: List<StudentRiskSummary> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class TeacherAnalyticsViewModel(
    private val repo: AcademicRepository = AcademicRepository(),
    private val authRepo: AuthRepository = AuthRepository()
) : ViewModel() {

    private val _state = MutableStateFlow(TeacherAnalyticsUiState())
    val state: StateFlow<TeacherAnalyticsUiState> = _state.asStateFlow()

    init {
        loadInitialData()
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isLoading = true)
            val user = authRepo.getCurrentUser() ?: return@launch
            
            // Get sections assigned to this teacher from their schedule
            val schedule = repo.getScheduleForTeacher(user.uid).getOrNull() ?: emptyList()
            val sections = schedule.map { it.sectionId to it.sectionName }.distinct()
            
            _state.value = _state.value.copy(sections = sections, isLoading = false)
            
            if (sections.isNotEmpty()) {
                selectSection(sections.first().first)
            }
        }
    }

    fun selectSection(sectionId: String) {
        _state.value = _state.value.copy(selectedSectionId = sectionId, isLoading = true)
        viewModelScope.launch {
            val attendance = repo.getAttendanceForSection(sectionId).getOrNull() ?: emptyList()
            val grades = repo.getGradesForSection(sectionId).getOrNull() ?: emptyList()
            val students = repo.getStudentsForSection(sectionId).getOrNull() ?: emptyList()
            
            val atRisk = AcademicAnalytics.summarizeStudentAttendanceRisk(attendance)
                .filter { it.isAtRisk }

            _state.value = _state.value.copy(
                attendanceRecords = attendance,
                grades = grades,
                sectionStudents = students,
                atRiskStudents = atRisk,
                isLoading = false
            )
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = TeacherAnalyticsViewModel() as T
        }
    }
}
