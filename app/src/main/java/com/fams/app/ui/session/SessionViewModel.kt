package com.fams.app.ui.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fams.app.data.repository.AuthRepository
import com.fams.app.data.repository.ProfileLookupResult
import com.fams.app.domain.model.User
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

enum class ProfileErrorReason {
    MISSING_PROFILE,
    INVALID_ROLE,
    NETWORK_OR_FIRESTORE_ERROR
}

sealed interface SessionState {
    data object Loading : SessionState
    data object Unauthenticated : SessionState
    data class Authenticated(val user: User) : SessionState
    data class ProfileError(
        val reason: ProfileErrorReason,
        val message: String
    ) : SessionState
}

/**
 * Activity-scoped session manager observing Firebase Auth state and resolving
 * the authenticated user's Firestore profile.
 */
class SessionViewModel(
    private val authRepository: AuthRepository = AuthRepository()
) : ViewModel() {

    private val _sessionState = MutableStateFlow<SessionState>(SessionState.Loading)
    val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.observeAuthUid().collectLatest { uid ->
                if (uid == null) {
                    _sessionState.value = SessionState.Unauthenticated
                } else {
                    loadProfile(uid)
                }
            }
        }
    }

    fun retryProfileLoad() {
        val uid = authRepository.getCurrentUid()
        if (uid == null) {
            _sessionState.value = SessionState.Unauthenticated
            return
        }
        viewModelScope.launch {
            loadProfile(uid)
        }
    }

    fun signOut() {
        authRepository.signOut()
    }

    private suspend fun loadProfile(uid: String) {
        _sessionState.value = SessionState.Loading
        _sessionState.value = when (val result = authRepository.loadUserProfile(uid)) {
            is ProfileLookupResult.Success -> SessionState.Authenticated(result.user)
            is ProfileLookupResult.MissingProfile -> SessionState.ProfileError(
                reason = ProfileErrorReason.MISSING_PROFILE,
                message = "User profile not found. Contact your coordinator."
            )
            is ProfileLookupResult.InvalidRole -> SessionState.ProfileError(
                reason = ProfileErrorReason.INVALID_ROLE,
                message = "Your account has an invalid role. Contact your coordinator."
            )
            is ProfileLookupResult.Error -> SessionState.ProfileError(
                reason = ProfileErrorReason.NETWORK_OR_FIRESTORE_ERROR,
                message = result.message
            )
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                SessionViewModel() as T
        }
    }
}
