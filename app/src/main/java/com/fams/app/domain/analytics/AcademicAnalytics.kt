package com.fams.app.domain.analytics

import com.fams.app.domain.model.Assignment
import com.fams.app.domain.model.AttendanceRecord
import com.fams.app.domain.model.AttendanceStatus
import com.fams.app.domain.model.Grade
import com.fams.app.domain.model.Quiz
import com.fams.app.domain.model.QuizSession
import com.fams.app.domain.model.Submission

enum class AcademicStanding(val label: String) {
    DEANS_LIST("Dean's List"),
    GOOD_STANDING("Good Standing"),
    ACADEMIC_WARNING("Academic Warning"),
    NO_GRADES("No Grades Yet")
}

data class SubjectPerformance(
    val subjectId: String,
    val subjectName: String,
    val attendanceRate: Float?,
    val attendedCount: Int,
    val totalSessions: Int,
    val latestGrade: Grade?
)

data class StudentRiskSummary(
    val studentId: String,
    val studentName: String,
    val sectionId: String,
    val attendanceRate: Float,
    val presentCount: Int,
    val totalSessions: Int,
    val isAtRisk: Boolean
)

data class AssessmentSummary(
    val averageQuizPercent: Double?,
    val averageAssignmentPercent: Double?,
    val missedAssignmentsCount: Int,
    val dueSoonAssignments: List<Assignment>,
    val completedQuizzesCount: Int,
    val totalAvailableQuizzes: Int
)

data class StudentRiskAlert(
    val overallAttendanceRate: Float?,
    val gpa: Double?,
    val standing: AcademicStanding,
    val lowAttendanceSubjects: List<SubjectPerformance>,
    val missedAssignmentsCount: Int = 0,
    val averageQuizPercent: Double? = null,
    val averageAssignmentPercent: Double? = null
) {
    val isAtRisk: Boolean
        get() = standing == AcademicStanding.ACADEMIC_WARNING ||
            (overallAttendanceRate != null && overallAttendanceRate < AcademicAnalytics.ATTENDANCE_RISK_THRESHOLD) ||
            lowAttendanceSubjects.isNotEmpty() ||
            missedAssignmentsCount > 0 ||
            (averageQuizPercent != null && averageQuizPercent < AcademicAnalytics.ASSESSMENT_RISK_THRESHOLD) ||
            (averageAssignmentPercent != null && averageAssignmentPercent < AcademicAnalytics.ASSESSMENT_RISK_THRESHOLD)
}

/**
 * Shared academic analytics helper for GPA calculation, academic standing,
 * per-subject summaries, assessment trends, and attendance risk detection.
 */
object AcademicAnalytics {
    const val ATTENDANCE_RISK_THRESHOLD = 75f
    const val GPA_RISK_THRESHOLD = 2.0
    const val ASSESSMENT_RISK_THRESHOLD = 50.0
    const val DEADLINE_REMINDER_WINDOW_MS = 72L * 60L * 60L * 1000L

    fun scoreToLetter(score: Double): String = when {
        score >= 90 -> "A+"
        score >= 85 -> "A"
        score >= 80 -> "A-"
        score >= 75 -> "B+"
        score >= 70 -> "B"
        score >= 65 -> "B-"
        score >= 60 -> "C+"
        score >= 55 -> "C"
        score >= 50 -> "C-"
        score >= 45 -> "D"
        else -> "F"
    }

    fun letterToPoints(letter: String): Double = when (letter.trim().uppercase()) {
        "A+", "A" -> 4.0
        "A-" -> 3.75
        "B+" -> 3.5
        "B" -> 3.0
        "B-" -> 2.75
        "C+" -> 2.5
        "C" -> 2.0
        "C-" -> 1.75
        "D" -> 1.0
        else -> 0.0
    }

    fun calculateGpa(grades: List<Grade>): Double {
        if (grades.isEmpty()) return 0.0
        return grades.map { grade ->
            val letter = grade.letterGrade.ifBlank { scoreToLetter(grade.value) }
            letterToPoints(letter)
        }.average()
    }

    fun determineStanding(grades: List<Grade>, gpa: Double = calculateGpa(grades)): AcademicStanding {
        if (grades.isEmpty()) return AcademicStanding.NO_GRADES
        return when {
            gpa >= 3.5 -> AcademicStanding.DEANS_LIST
            gpa >= GPA_RISK_THRESHOLD -> AcademicStanding.GOOD_STANDING
            else -> AcademicStanding.ACADEMIC_WARNING
        }
    }

    fun calculateAttendanceRate(records: List<AttendanceRecord>): Float {
        if (records.isEmpty()) return 0f
        val presentCount = records.count { it.status == AttendanceStatus.PRESENT }
        return (presentCount.toFloat() / records.size) * 100f
    }

    fun summarizeBySubject(
        grades: List<Grade>,
        attendance: List<AttendanceRecord>
    ): List<SubjectPerformance> {
        val gradesBySubject = grades.groupBy { it.subjectId.ifBlank { it.subjectName } }
        val attendanceBySubject = attendance.groupBy { it.subjectId.ifBlank { it.subjectName } }
        val keys = (gradesBySubject.keys + attendanceBySubject.keys).distinct()

        return keys.map { key ->
            val subjectGrades = gradesBySubject[key].orEmpty()
            val subjectAttendance = attendanceBySubject[key].orEmpty()
            val latestGrade = subjectGrades.maxByOrNull { it.recordedAt }
            val name = latestGrade?.subjectName?.takeIf { it.isNotBlank() }
                ?: subjectAttendance.firstOrNull { it.subjectName.isNotBlank() }?.subjectName
                ?: key
            val present = subjectAttendance.count { it.status == AttendanceStatus.PRESENT }
            val rate = if (subjectAttendance.isEmpty()) null else calculateAttendanceRate(subjectAttendance)

            SubjectPerformance(
                subjectId = latestGrade?.subjectId?.ifBlank { key } ?: subjectAttendance.firstOrNull()?.subjectId ?: key,
                subjectName = name,
                attendanceRate = rate,
                attendedCount = present,
                totalSessions = subjectAttendance.size,
                latestGrade = latestGrade
            )
        }.sortedBy { it.subjectName }
    }

    fun evaluateAssessmentProgress(
        assignments: List<Assignment>,
        submissions: Map<String, Submission>,
        quizzes: List<Quiz>,
        quizSessions: List<QuizSession>,
        nowMillis: Long = System.currentTimeMillis()
    ): AssessmentSummary {
        val completedSessions = quizSessions.filter { it.completed && it.maxScore > 0.0 }
        val avgQuiz = if (completedSessions.isEmpty()) null else {
            completedSessions.map { (it.score / it.maxScore) * 100.0 }.average()
        }
        val gradedSubmissions = submissions.values.mapNotNull { it.grade }
        val avgAssignment = if (gradedSubmissions.isEmpty()) null else gradedSubmissions.average()

        val missed = assignments.count { a -> a.deadline < nowMillis && submissions[a.id] == null }
        val dueSoon = assignments.filter { a ->
            submissions[a.id] == null &&
                a.deadline in nowMillis..(nowMillis + DEADLINE_REMINDER_WINDOW_MS)
        }.sortedBy { it.deadline }

        val availableQuizzes = quizzes.count { it.isAvailable }
        val completedQuizIds = completedSessions.map { it.quizId }.toSet()

        return AssessmentSummary(
            averageQuizPercent = avgQuiz,
            averageAssignmentPercent = avgAssignment,
            missedAssignmentsCount = missed,
            dueSoonAssignments = dueSoon,
            completedQuizzesCount = completedQuizIds.size,
            totalAvailableQuizzes = availableQuizzes
        )
    }

    fun evaluateStudentRisk(
        grades: List<Grade>,
        attendance: List<AttendanceRecord>,
        assignments: List<Assignment> = emptyList(),
        submissions: Map<String, Submission> = emptyMap(),
        quizzes: List<Quiz> = emptyList(),
        quizSessions: List<QuizSession> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): StudentRiskAlert {
        val gpa = if (grades.isEmpty()) null else calculateGpa(grades)
        val standing = determineStanding(grades, gpa ?: 0.0)
        val overallAttendance = if (attendance.isEmpty()) null else calculateAttendanceRate(attendance)
        val lowSubjects = summarizeBySubject(grades, attendance)
            .filter { it.attendanceRate != null && it.attendanceRate < ATTENDANCE_RISK_THRESHOLD }
        val assessment = evaluateAssessmentProgress(assignments, submissions, quizzes, quizSessions, nowMillis)

        return StudentRiskAlert(
            overallAttendanceRate = overallAttendance,
            gpa = gpa,
            standing = standing,
            lowAttendanceSubjects = lowSubjects,
            missedAssignmentsCount = assessment.missedAssignmentsCount,
            averageQuizPercent = assessment.averageQuizPercent,
            averageAssignmentPercent = assessment.averageAssignmentPercent
        )
    }

    fun summarizeStudentAttendanceRisk(
        records: List<AttendanceRecord>,
        threshold: Float = ATTENDANCE_RISK_THRESHOLD
    ): List<StudentRiskSummary> {
        return records
            .filter { it.studentId.isNotBlank() }
            .groupBy { it.studentId }
            .map { (studentId, studentRecords) ->
                val present = studentRecords.count { it.status == AttendanceStatus.PRESENT }
                val total = studentRecords.size
                val rate = calculateAttendanceRate(studentRecords)
                val latest = studentRecords.lastOrNull()
                StudentRiskSummary(
                    studentId = studentId,
                    studentName = latest?.studentName?.ifBlank { "Student" } ?: "Student",
                    sectionId = latest?.sectionId ?: "",
                    attendanceRate = rate,
                    presentCount = present,
                    totalSessions = total,
                    isAtRisk = total > 0 && rate < threshold
                )
            }
            .sortedWith(compareBy<StudentRiskSummary> { it.attendanceRate }.thenBy { it.studentName })
    }
}
