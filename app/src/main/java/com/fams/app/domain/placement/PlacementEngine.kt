package com.fams.app.domain.placement

import com.fams.app.domain.model.AcademicTrack
import com.fams.app.domain.model.PlacementApplication
import com.fams.app.domain.model.PlacementCycle
import com.fams.app.domain.model.PlacementOption
import com.fams.app.domain.model.PlacementStage

data class OptionPlacementSummary(
    val option: PlacementOption,
    val placedCount: Int,
    val cutoffScore: Double?
)

data class PlacementRunResult(
    val updatedApplications: List<PlacementApplication>,
    val summaries: List<OptionPlacementSummary>,
    val placedCount: Int,
    val unplacedCount: Int
)

/**
 * Deterministic placement allocator for DBU's 2-stage placement workflow:
 * - Sem 2 Social Science: Law applicants take COC and compete for quota (default 80);
 *   non-applicants & overflow go directly to "Other Social Science".
 * - Sem 2 Natural Science: COC-gated programs rank by composite (mark + COC) & priority;
 *   non-COC options ("Other Natural Science", "Engineering") rank by mark & priority.
 * - Year 2 Department: Computing requires COC + mark + priority; all other departments place by mark + priority.
 */
object PlacementEngine {

    fun defaultOptionsForStage(stage: PlacementStage): List<PlacementOption> = when (stage) {
        PlacementStage.SEM2_STREAM -> listOf(
            PlacementOption("Law", AcademicTrack.SOCIAL_SCIENCE, requiresCoc = true, quota = 80),
            PlacementOption("Other Social Science", AcademicTrack.SOCIAL_SCIENCE, requiresCoc = false, quota = null),
            PlacementOption("Medicine", AcademicTrack.NATURAL_SCIENCE, requiresCoc = true, quota = 60),
            PlacementOption("Pharmacy", AcademicTrack.NATURAL_SCIENCE, requiresCoc = true, quota = 60),
            PlacementOption("Medical Lab", AcademicTrack.NATURAL_SCIENCE, requiresCoc = true, quota = 60),
            PlacementOption("Health Officer", AcademicTrack.NATURAL_SCIENCE, requiresCoc = true, quota = 60),
            PlacementOption("Health Informatics", AcademicTrack.NATURAL_SCIENCE, requiresCoc = true, quota = 60),
            PlacementOption("Computing", AcademicTrack.NATURAL_SCIENCE, requiresCoc = true, quota = 120),
            PlacementOption("Engineering", AcademicTrack.NATURAL_SCIENCE, requiresCoc = false, quota = null),
            PlacementOption("Other Natural Science", AcademicTrack.NATURAL_SCIENCE, requiresCoc = false, quota = null)
        )
        PlacementStage.YEAR2_DEPARTMENT -> listOf(
            // Social Science Year 2 departments (mark + interest + quota, no COC)
            PlacementOption("Economics", AcademicTrack.SOCIAL_SCIENCE, requiresCoc = false, quota = 80),
            PlacementOption("Management", AcademicTrack.SOCIAL_SCIENCE, requiresCoc = false, quota = 80),
            PlacementOption("Accounting & Finance", AcademicTrack.SOCIAL_SCIENCE, requiresCoc = false, quota = 80),
            PlacementOption("Political Science & IR", AcademicTrack.SOCIAL_SCIENCE, requiresCoc = false, quota = 60),
            // Natural Science Year 2 departments (Computing requires COC; others by mark + quota)
            PlacementOption("Computer Science", AcademicTrack.NATURAL_SCIENCE, requiresCoc = true, quota = 80),
            PlacementOption("Software Engineering", AcademicTrack.NATURAL_SCIENCE, requiresCoc = true, quota = 80),
            PlacementOption("Information Systems", AcademicTrack.NATURAL_SCIENCE, requiresCoc = true, quota = 60),
            PlacementOption("Civil Engineering", AcademicTrack.NATURAL_SCIENCE, requiresCoc = false, quota = 100),
            PlacementOption("Electrical Engineering", AcademicTrack.NATURAL_SCIENCE, requiresCoc = false, quota = 100),
            PlacementOption("Mechanical Engineering", AcademicTrack.NATURAL_SCIENCE, requiresCoc = false, quota = 100),
            PlacementOption("Applied Sciences", AcademicTrack.NATURAL_SCIENCE, requiresCoc = false, quota = null)
        )
    }

    fun runPlacement(
        cycle: PlacementCycle,
        applications: List<PlacementApplication>
    ): PlacementRunResult {
        val optionByName = cycle.options.associateBy { it.streamName.lowercase() }
        val remainingQuota = cycle.options.associate {
            it.streamName.lowercase() to (it.quota ?: Int.MAX_VALUE)
        }.toMutableMap()
        val scoresByOption = mutableMapOf<String, MutableList<Double>>()
        val assigned = mutableMapOf<String, String>()

        val socialApps = applications.filter { it.parentTrack == AcademicTrack.SOCIAL_SCIENCE }
        val naturalApps = applications.filter { it.parentTrack != AcademicTrack.SOCIAL_SCIENCE }

        if (cycle.stage == PlacementStage.SEM2_STREAM) {
            // Social Science Sem 2: Law (COC + quota) vs Other Social Science (direct)
            val lawKey = "law"
            val otherSocialKey = "other social science"
            val lawApplicants = socialApps
                .filter { app -> app.rankedChoices.any { it.equals("Law", ignoreCase = true) } }
                .sortedByDescending { compositeScore(it, requiresCoc = true) }

            val lawQuota = remainingQuota[lawKey] ?: 80
            var lawFilled = 0
            for (app in lawApplicants) {
                if (lawFilled < lawQuota && (app.cocScore ?: -1.0) >= 0.0) {
                    val score = compositeScore(app, requiresCoc = true)
                    assigned[app.id] = optionByName[lawKey]?.streamName ?: "Law"
                    scoresByOption.getOrPut(lawKey) { mutableListOf() }.add(score)
                    lawFilled++
                }
            }
            remainingQuota[lawKey] = (lawQuota - lawFilled).coerceAtLeast(0)

            val otherSocialName = optionByName[otherSocialKey]?.streamName ?: "Other Social Science"
            for (app in socialApps) {
                if (app.id !in assigned) {
                    assigned[app.id] = otherSocialName
                    scoresByOption.getOrPut(otherSocialKey) { mutableListOf() }.add(app.academicMark)
                }
            }
        } else {
            allocateByPriority(
                apps = socialApps,
                optionByName = optionByName,
                remainingQuota = remainingQuota,
                scoresByOption = scoresByOption,
                assigned = assigned
            )
        }

        // Natural Science (both Sem 2 & Year 2): allocate by priority, mark + COC (when required), and quota
        allocateByPriority(
            apps = naturalApps,
            optionByName = optionByName,
            remainingQuota = remainingQuota,
            scoresByOption = scoresByOption,
            assigned = assigned
        )

        // Fallback for Sem 2 Natural Science unplaced -> Other Natural Science if available
        if (cycle.stage == PlacementStage.SEM2_STREAM) {
            val fallbackKey = "other natural science"
            val fallbackOption = optionByName[fallbackKey]
            if (fallbackOption != null) {
                for (app in naturalApps) {
                    if (app.id !in assigned && (remainingQuota[fallbackKey] ?: 0) > 0) {
                        assigned[app.id] = fallbackOption.streamName
                        remainingQuota[fallbackKey] = (remainingQuota[fallbackKey] ?: 1) - 1
                        scoresByOption.getOrPut(fallbackKey) { mutableListOf() }.add(app.academicMark)
                    }
                }
            }
        }

        val updatedApps = applications.map { app ->
            val target = assigned[app.id].orEmpty()
            app.copy(
                assignedOption = target,
                status = if (target.isNotBlank()) "placed" else "unplaced"
            )
        }

        val summaries = cycle.options.map { opt ->
            val optScores = scoresByOption[opt.streamName.lowercase()].orEmpty()
            OptionPlacementSummary(
                option = opt,
                placedCount = optScores.size,
                cutoffScore = optScores.minOrNull()
            )
        }

        return PlacementRunResult(
            updatedApplications = updatedApps,
            summaries = summaries,
            placedCount = updatedApps.count { it.status == "placed" },
            unplacedCount = updatedApps.count { it.status != "placed" }
        )
    }

    private fun allocateByPriority(
        apps: List<PlacementApplication>,
        optionByName: Map<String, PlacementOption>,
        remainingQuota: MutableMap<String, Int>,
        scoresByOption: MutableMap<String, MutableList<Double>>,
        assigned: MutableMap<String, String>
    ) {
        val maxRanks = apps.maxOfOrNull { it.rankedChoices.size } ?: 0
        for (rankIndex in 0 until maxRanks) {
            val candidatesByOption = apps
                .filter { it.id !in assigned && rankIndex < it.rankedChoices.size }
                .groupBy { it.rankedChoices[rankIndex].lowercase() }

            for ((optKey, candidates) in candidatesByOption) {
                val option = optionByName[optKey] ?: continue
                var seats = remainingQuota[optKey] ?: 0
                if (seats <= 0) continue

                val sorted = candidates.sortedByDescending {
                    compositeScore(it, requiresCoc = option.requiresCoc)
                }
                for (app in sorted) {
                    if (seats <= 0) break
                    if (option.requiresCoc && app.cocScore == null) continue
                    val score = compositeScore(app, requiresCoc = option.requiresCoc)
                    assigned[app.id] = option.streamName
                    scoresByOption.getOrPut(optKey) { mutableListOf() }.add(score)
                    seats--
                }
                remainingQuota[optKey] = seats
            }
        }
    }

    fun compositeScore(app: PlacementApplication, requiresCoc: Boolean): Double {
        return if (requiresCoc) {
            (app.academicMark * 0.5) + ((app.cocScore ?: 0.0) * 0.5)
        } else {
            app.academicMark
        }
    }
}
