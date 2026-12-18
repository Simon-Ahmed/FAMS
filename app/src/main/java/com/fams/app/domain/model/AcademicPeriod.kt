package com.fams.app.domain.model

data class AcademicPeriod(
    val id: String = "",
    val academicYear: String = "",
    val termName: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val isActive: Boolean = false
) {
    val displayName: String
        get() = "$academicYear - $termName"
}
