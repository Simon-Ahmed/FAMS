package com.fams.app.domain.curriculum

import com.fams.app.domain.model.AcademicTrack

data class PresetStream(
    val name: String,
    val parentTrack: AcademicTrack,
    val stage: Int,
    val requiresCoc: Boolean = false,
    val quota: Int? = null
)

data class PresetSubject(
    val code: String = "",
    val name: String,
    val creditHours: Int = 3,
    val parentTrack: AcademicTrack,
    val semester: Int,
    val targetStreams: List<String> = emptyList(),
    val description: String = ""
)

/**
 * Official Debre Birhan University (DBU) Freshman Curriculum & Stream Structure
 * for Semester 1 (Entry) and Semester 2 (Post-COC / Stream Split).
 */
object DbuCurriculumPreset {

    val semester1Streams = listOf(
        PresetStream("Natural Science", AcademicTrack.NATURAL_SCIENCE, stage = 1),
        PresetStream("Social Science", AcademicTrack.SOCIAL_SCIENCE, stage = 1)
    )

    val semester2Streams = listOf(
        // Social Science Sem 2
        PresetStream("Other Social Science", AcademicTrack.SOCIAL_SCIENCE, stage = 2, requiresCoc = false),
        PresetStream("Law", AcademicTrack.SOCIAL_SCIENCE, stage = 2, requiresCoc = true, quota = 80),
        // Natural Science Sem 2
        PresetStream("Other Natural Science", AcademicTrack.NATURAL_SCIENCE, stage = 2, requiresCoc = false),
        PresetStream("Engineering", AcademicTrack.NATURAL_SCIENCE, stage = 2, requiresCoc = false),
        PresetStream("Computing", AcademicTrack.NATURAL_SCIENCE, stage = 2, requiresCoc = true),
        PresetStream("Pharmacy", AcademicTrack.NATURAL_SCIENCE, stage = 2, requiresCoc = true),
        PresetStream("Health Informatics", AcademicTrack.NATURAL_SCIENCE, stage = 2, requiresCoc = true),
        PresetStream("Medical Lab", AcademicTrack.NATURAL_SCIENCE, stage = 2, requiresCoc = true),
        PresetStream("Health Officer", AcademicTrack.NATURAL_SCIENCE, stage = 2, requiresCoc = true),
        PresetStream("Medicine", AcademicTrack.NATURAL_SCIENCE, stage = 2, requiresCoc = true)
    )

    val semester1Subjects = listOf(
        // Natural Science — Sem 1
        PresetSubject(name = "Mathematics for Natural Science", creditHours = 3, parentTrack = AcademicTrack.NATURAL_SCIENCE, semester = 1),
        PresetSubject(name = "Critical Thinking", creditHours = 3, parentTrack = AcademicTrack.NATURAL_SCIENCE, semester = 1),
        PresetSubject(name = "General Physics", creditHours = 3, parentTrack = AcademicTrack.NATURAL_SCIENCE, semester = 1),
        PresetSubject(name = "Geography of Ethiopia and the Horn", creditHours = 3, parentTrack = AcademicTrack.NATURAL_SCIENCE, semester = 1),
        PresetSubject(name = "General Psychology", creditHours = 3, parentTrack = AcademicTrack.NATURAL_SCIENCE, semester = 1),
        PresetSubject(name = "Social Anthropology", creditHours = 2, parentTrack = AcademicTrack.NATURAL_SCIENCE, semester = 1),
        PresetSubject(name = "Communicative English Language Skills I", creditHours = 3, parentTrack = AcademicTrack.NATURAL_SCIENCE, semester = 1),

        // Social Science — Sem 1
        PresetSubject(name = "Economics", creditHours = 3, parentTrack = AcademicTrack.SOCIAL_SCIENCE, semester = 1),
        PresetSubject(name = "Critical Thinking", creditHours = 3, parentTrack = AcademicTrack.SOCIAL_SCIENCE, semester = 1),
        PresetSubject(name = "History of Ethiopia and the Horn", creditHours = 3, parentTrack = AcademicTrack.SOCIAL_SCIENCE, semester = 1),
        PresetSubject(name = "Emerging Technology", creditHours = 3, parentTrack = AcademicTrack.SOCIAL_SCIENCE, semester = 1),
        PresetSubject(name = "General Psychology", creditHours = 3, parentTrack = AcademicTrack.SOCIAL_SCIENCE, semester = 1),
        PresetSubject(name = "Sport Science", creditHours = 2, parentTrack = AcademicTrack.SOCIAL_SCIENCE, semester = 1),
        PresetSubject(name = "Communicative English Language Skills I", creditHours = 3, parentTrack = AcademicTrack.SOCIAL_SCIENCE, semester = 1)
    )

    val semester2Subjects = listOf(
        // Social Science Common — Sem 2
        PresetSubject(code = "FLEn 1012", name = "Communicative English Language Skills II", creditHours = 3, parentTrack = AcademicTrack.SOCIAL_SCIENCE, semester = 2),
        PresetSubject(code = "Anth 1012", name = "Social Anthropology", creditHours = 2, parentTrack = AcademicTrack.SOCIAL_SCIENCE, semester = 2),
        PresetSubject(code = "MGMT 1012", name = "Entrepreneurship", creditHours = 3, parentTrack = AcademicTrack.SOCIAL_SCIENCE, semester = 2),
        PresetSubject(code = "SNIE 1012", name = "Inclusiveness", creditHours = 2, parentTrack = AcademicTrack.SOCIAL_SCIENCE, semester = 2),
        PresetSubject(code = "GeES 1011", name = "Geography of Ethiopia and the Horn", creditHours = 3, parentTrack = AcademicTrack.SOCIAL_SCIENCE, semester = 2),
        PresetSubject(code = "GlTr 1012", name = "Global Trends", creditHours = 2, parentTrack = AcademicTrack.SOCIAL_SCIENCE, semester = 2),
        PresetSubject(code = "Math 1041", name = "Mathematics for Social Sciences", creditHours = 3, parentTrack = AcademicTrack.SOCIAL_SCIENCE, semester = 2),

        // Social Science Program-Specific — Sem 2
        PresetSubject(
            code = "MCiE 1012",
            name = "Moral & Civic Education",
            creditHours = 2,
            parentTrack = AcademicTrack.SOCIAL_SCIENCE,
            semester = 2,
            targetStreams = listOf("Other Social Science")
        ),
        PresetSubject(
            code = "Laws 1012",
            name = "Introduction to Law and the Ethiopian Legal System",
            creditHours = 3,
            parentTrack = AcademicTrack.SOCIAL_SCIENCE,
            semester = 2,
            targetStreams = listOf("Law")
        ),

        // Natural Science Common — Sem 2
        PresetSubject(name = "Moral and Civic Education", creditHours = 2, parentTrack = AcademicTrack.NATURAL_SCIENCE, semester = 2),
        PresetSubject(name = "Physical Fitness", creditHours = 2, parentTrack = AcademicTrack.NATURAL_SCIENCE, semester = 2),
        PresetSubject(name = "History of the Horn and Ethiopia", creditHours = 3, parentTrack = AcademicTrack.NATURAL_SCIENCE, semester = 2),
        PresetSubject(name = "Communicative English Language Skills II", creditHours = 3, parentTrack = AcademicTrack.NATURAL_SCIENCE, semester = 2),
        PresetSubject(name = "Introduction to Emerging Technology", creditHours = 3, parentTrack = AcademicTrack.NATURAL_SCIENCE, semester = 2),
        PresetSubject(name = "Economics", creditHours = 3, parentTrack = AcademicTrack.NATURAL_SCIENCE, semester = 2),
        PresetSubject(name = "General Biology", creditHours = 3, parentTrack = AcademicTrack.NATURAL_SCIENCE, semester = 2),
        PresetSubject(name = "General Chemistry", creditHours = 3, parentTrack = AcademicTrack.NATURAL_SCIENCE, semester = 2),

        // Natural Science Program-Specific — Sem 2
        PresetSubject(
            name = "Physiology I",
            creditHours = 3,
            parentTrack = AcademicTrack.NATURAL_SCIENCE,
            semester = 2,
            targetStreams = listOf("Medical Lab", "Health Officer", "Medicine")
        ),
        PresetSubject(
            name = "Anatomy and Histology",
            creditHours = 3,
            parentTrack = AcademicTrack.NATURAL_SCIENCE,
            semester = 2,
            targetStreams = listOf("Medical Lab", "Health Officer", "Medicine")
        ),
        PresetSubject(
            name = "Entrepreneurship",
            creditHours = 3,
            parentTrack = AcademicTrack.NATURAL_SCIENCE,
            semester = 2,
            targetStreams = listOf("Computing", "Engineering")
        ),
        PresetSubject(
            name = "Computer Programming",
            creditHours = 3,
            parentTrack = AcademicTrack.NATURAL_SCIENCE,
            semester = 2,
            targetStreams = listOf("Computing", "Engineering")
        ),
        PresetSubject(
            name = "Applied Mathematics I",
            creditHours = 4,
            parentTrack = AcademicTrack.NATURAL_SCIENCE,
            semester = 2,
            targetStreams = listOf("Computing", "Engineering")
        )
    )
}
