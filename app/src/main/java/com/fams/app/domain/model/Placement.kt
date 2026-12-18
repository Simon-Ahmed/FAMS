package com.fams.app.domain.model

enum class PlacementStage(val value: String, val label: String) {
    SEM2_STREAM("sem2_stream", "Semester 2 Stream Placement"),
    YEAR2_DEPARTMENT("year2_department", "Year 2 Department Placement");

    companion object {
        fun fromString(value: String?): PlacementStage =
            values().firstOrNull { it.value == value } ?: SEM2_STREAM
    }
}

enum class PlacementCycleStatus(val value: String, val label: String) {
    OPEN("open", "Open for Choices"),
    COC_PENDING("coc_pending", "COC & Scoring"),
    PUBLISHED("published", "Published");

    companion object {
        fun fromString(value: String?): PlacementCycleStatus =
            values().firstOrNull { it.value == value } ?: OPEN
    }
}

data class PlacementOption(
    val streamName: String = "",
    val parentTrack: AcademicTrack = AcademicTrack.NATURAL_SCIENCE,
    val requiresCoc: Boolean = false,
    val quota: Int? = null
)

data class PlacementCycle(
    val id: String = "",
    val academicPeriodId: String = "",
    val title: String = "",
    val stage: PlacementStage = PlacementStage.SEM2_STREAM,
    val deadline: String = "",
    val status: PlacementCycleStatus = PlacementCycleStatus.OPEN,
    val options: List<PlacementOption> = emptyList(),
    val createdAt: Long = 0L
)

data class PlacementApplication(
    val id: String = "",
    val cycleId: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val studentNumber: String = "",
    val parentTrack: AcademicTrack = AcademicTrack.NATURAL_SCIENCE,
    val rankedChoices: List<String> = emptyList(),
    val academicMark: Double = 0.0,
    val cocScore: Double? = null,
    val assignedOption: String = "",
    val status: String = "submitted", // "submitted", "placed", "unplaced"
    val updatedAt: Long = 0L
)
