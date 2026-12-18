package com.fams.app.ui.screens.coordinator

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fams.app.data.repository.AcademicPeriodRepository
import com.fams.app.data.repository.AcademicStreamRepository
import com.fams.app.data.repository.PlacementRepository
import com.fams.app.domain.model.AcademicPeriod
import com.fams.app.domain.model.AcademicStream
import com.fams.app.domain.model.PlacementApplication
import com.fams.app.domain.model.PlacementCycle
import com.fams.app.domain.model.PlacementCycleStatus
import com.fams.app.domain.model.PlacementOption
import com.fams.app.domain.model.PlacementStage
import com.fams.app.domain.placement.PlacementEngine
import com.fams.app.domain.placement.PlacementRunResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class PlacementUiState(
    val activePeriod: AcademicPeriod? = null,
    val streams: List<AcademicStream> = emptyList(),
    val cycles: List<PlacementCycle> = emptyList(),
    val selectedCycle: PlacementCycle? = null,
    val applications: List<PlacementApplication> = emptyList(),
    val previewResult: PlacementRunResult? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class PlacementViewModel(
    private val placementRepo: PlacementRepository = PlacementRepository(),
    private val periodRepo: AcademicPeriodRepository = AcademicPeriodRepository(),
    private val streamRepo: AcademicStreamRepository = AcademicStreamRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlacementUiState())
    val uiState: StateFlow<PlacementUiState> = _uiState.asStateFlow()

    init {
        loadAll()
    }

    fun loadAll() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val period = periodRepo.getActiveAcademicPeriod().getOrNull()
            val streams = if (period != null) {
                streamRepo.getStreams(period.id).getOrElse { emptyList() }
            } else emptyList()
            val cycles = placementRepo.getCycles(period?.id).getOrElse { emptyList() }
            val currentSelectedId = _uiState.value.selectedCycle?.id
            val selected = cycles.firstOrNull { it.id == currentSelectedId } ?: cycles.firstOrNull()
            val apps = if (selected != null) {
                placementRepo.getApplications(selected.id).getOrElse { emptyList() }
            } else emptyList()

            _uiState.value = _uiState.value.copy(
                activePeriod = period,
                streams = streams,
                cycles = cycles,
                selectedCycle = selected,
                applications = apps,
                previewResult = null,
                isLoading = false
            )
        }
    }

    fun selectCycle(cycle: PlacementCycle) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                selectedCycle = cycle,
                previewResult = null,
                isLoading = true
            )
            val apps = placementRepo.getApplications(cycle.id).getOrElse { emptyList() }
            _uiState.value = _uiState.value.copy(applications = apps, isLoading = false)
        }
    }

    fun createCycle(title: String, stage: PlacementStage, deadline: String) {
        val period = _uiState.value.activePeriod
        if (period == null) {
            _uiState.value = _uiState.value.copy(errorMessage = "Activate an academic term first.")
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val options = PlacementEngine.defaultOptionsForStage(stage)
            placementRepo.createCycle(period.id, title, stage, deadline, options).fold(
                onSuccess = { cycle ->
                    _uiState.value = _uiState.value.copy(
                        selectedCycle = cycle,
                        successMessage = "Placement cycle created."
                    )
                    loadAll()
                },
                onFailure = {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = it.message)
                }
            )
        }
    }

    fun updateCycleStatus(status: PlacementCycleStatus) {
        val cycle = _uiState.value.selectedCycle ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            placementRepo.updateCycleStatus(cycle.id, status).fold(
                onSuccess = {
                    _uiState.value = _uiState.value.copy(successMessage = "Cycle status updated to ${status.label}.")
                    loadAll()
                },
                onFailure = {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = it.message)
                }
            )
        }
    }

    fun updateOptionQuota(optionName: String, quota: Int?, requiresCoc: Boolean) {
        val cycle = _uiState.value.selectedCycle ?: return
        val updatedOptions = cycle.options.map { opt ->
            if (opt.streamName == optionName) opt.copy(quota = quota, requiresCoc = requiresCoc) else opt
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            placementRepo.updateCycleOptions(cycle.id, updatedOptions).fold(
                onSuccess = {
                    _uiState.value = _uiState.value.copy(
                        selectedCycle = cycle.copy(options = updatedOptions),
                        previewResult = null,
                        successMessage = "$optionName settings updated."
                    )
                    loadAll()
                },
                onFailure = {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = it.message)
                }
            )
        }
    }

    fun updateApplicantScores(applicationId: String, academicMark: Double, cocScore: Double?) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            placementRepo.updateApplicantScores(applicationId, academicMark, cocScore).fold(
                onSuccess = {
                    _uiState.value = _uiState.value.copy(
                        previewResult = null,
                        successMessage = "Scores saved."
                    )
                    loadAll()
                },
                onFailure = {
                    _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = it.message)
                }
            )
        }
    }

    fun runPreview() {
        val cycle = _uiState.value.selectedCycle ?: return
        val apps = _uiState.value.applications
        if (apps.isEmpty()) {
            _uiState.value = _uiState.value.copy(errorMessage = "No student applications submitted yet.")
            return
        }
        val result = PlacementEngine.runPlacement(cycle, apps)
        _uiState.value = _uiState.value.copy(
            previewResult = result,
            successMessage = "Preview ready: ${result.placedCount} placed, ${result.unplacedCount} unplaced."
        )
    }

    fun publishPlacements() {
        val cycle = _uiState.value.selectedCycle ?: return
        val preview = _uiState.value.previewResult ?: PlacementEngine.runPlacement(cycle, _uiState.value.applications)
        val streamsByName = _uiState.value.streams.associateBy { it.name.trim().lowercase() }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            placementRepo.publishPlacements(cycle.id, preview.updatedApplications, streamsByName).fold(
                onSuccess = {
                    _uiState.value = _uiState.value.copy(
                        previewResult = null,
                        successMessage = "Placements published for ${preview.placedCount} students!"
                    )
                    loadAll()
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
            override fun <T : ViewModel> create(modelClass: Class<T>): T = PlacementViewModel() as T
        }
    }
}
