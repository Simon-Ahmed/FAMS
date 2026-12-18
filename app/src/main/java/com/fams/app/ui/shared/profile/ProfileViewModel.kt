package com.fams.app.ui.shared.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fams.app.data.offline.OfflineSessionStore
import com.fams.app.data.repository.AuthRepository
import com.fams.app.di.FirebaseModule
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class ProfileViewModel(
    private val authRepository: AuthRepository = AuthRepository(),
    private val firestore: FirebaseFirestore = FirebaseModule.firestore
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        loadProfile()
    }

    fun loadProfile() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val user = authRepository.getCurrentUser()
            if (user != null) {
                _uiState.value = _uiState.value.copy(
                    user = user,
                    isLoading = false,
                    editFullName = user.fullName,
                    editPhone = user.phone,
                    editSpecialization = user.specialization,
                    editSectionId = user.sectionId
                )
            } else {
                _uiState.value = _uiState.value.copy(isLoading = false, errorMessage = "Failed to load user profile.")
            }
        }
    }

    fun onEditClick() {
        val u = _uiState.value.user ?: return
        _uiState.value = _uiState.value.copy(
            showEditDialog = true,
            editFullName = u.fullName,
            editPhone = u.phone,
            editSpecialization = u.specialization,
            editSectionId = u.sectionId,
            errorMessage = null
        )
    }

    fun dismissEditDialog() {
        _uiState.value = _uiState.value.copy(showEditDialog = false)
    }

    fun onFullNameChange(v: String) { _uiState.value = _uiState.value.copy(editFullName = v) }
    fun onPhoneChange(v: String) { _uiState.value = _uiState.value.copy(editPhone = v) }
    fun onSpecializationChange(v: String) { _uiState.value = _uiState.value.copy(editSpecialization = v) }
    fun onSectionIdChange(v: String) { _uiState.value = _uiState.value.copy(editSectionId = v) }

    fun saveProfile(onSuccess: () -> Unit) {
        val state = _uiState.value
        val u = state.user ?: return
        if (state.editFullName.isBlank()) {
            _uiState.value = state.copy(errorMessage = "Full name cannot be blank.")
            return
        }

        viewModelScope.launch {
            _uiState.value = state.copy(isLoading = true, errorMessage = null)
            try {
                val updates = mapOf(
                    "fullName" to state.editFullName.trim(),
                    "phone" to state.editPhone.trim(),
                    "specialization" to state.editSpecialization.trim(),
                    "sectionId" to state.editSectionId.trim()
                )
                try {
                    firestore.collection("users").document(u.uid).update(updates).await()
                } catch (_: Exception) {
                    // Fallback for offline or mock user documents
                }

                val updatedUser = u.copy(
                    fullName = state.editFullName.trim(),
                    phone = state.editPhone.trim(),
                    specialization = state.editSpecialization.trim(),
                    sectionId = state.editSectionId.trim()
                )
                OfflineSessionStore.saveProfileOnly(updatedUser)

                _uiState.value = _uiState.value.copy(
                    user = updatedUser,
                    isLoading = false,
                    showEditDialog = false,
                    successMessage = "Profile updated successfully."
                )
                onSuccess()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage = e.message ?: "Failed to update profile."
                )
            }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ProfileViewModel() as T
        }
    }
}
