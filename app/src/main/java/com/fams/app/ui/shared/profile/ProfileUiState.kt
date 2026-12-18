package com.fams.app.ui.shared.profile

import com.fams.app.domain.model.User

data class ProfileUiState(
    val user: User? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
    val showEditDialog: Boolean = false,
    val editFullName: String = "",
    val editPhone: String = "",
    val editSpecialization: String = "",
    val editSectionId: String = ""
)
