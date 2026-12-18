package com.fams.app.domain.model

enum class AcademicTrack(val value: String, val label: String) {
    NATURAL_SCIENCE("natural_science", "Natural Science"),
    SOCIAL_SCIENCE("social_science", "Social Science"),
    SHARED("shared", "Shared");

    companion object {
        fun fromString(value: String?): AcademicTrack =
            values().firstOrNull { it.value.equals(value, ignoreCase = true) } ?: SHARED
    }
}

data class AcademicStream(
    val id: String = "",
    val academicPeriodId: String = "",
    val name: String = "",
    val parentTrack: AcademicTrack = AcademicTrack.SHARED,
    val stage: Int = 1,
    val requiresCoc: Boolean = false,
    val quota: Int? = null,
    val subjectIds: List<String> = emptyList()
)
