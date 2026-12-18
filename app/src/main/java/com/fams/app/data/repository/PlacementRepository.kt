package com.fams.app.data.repository

import com.fams.app.di.FirebaseModule
import com.fams.app.domain.model.AcademicStream
import com.fams.app.domain.model.AcademicTrack
import com.fams.app.domain.model.PlacementApplication
import com.fams.app.domain.model.PlacementCycle
import com.fams.app.domain.model.PlacementCycleStatus
import com.fams.app.domain.model.PlacementOption
import com.fams.app.domain.model.PlacementStage
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class PlacementRepository(
    private val firestore: FirebaseFirestore = FirebaseModule.firestore
) {
    private val cycles = firestore.collection("placementCycles")
    private val applications = firestore.collection("placementApplications")

    suspend fun getCycles(academicPeriodId: String? = null): Result<List<PlacementCycle>> = try {
        val snap = if (academicPeriodId.isNullOrBlank()) {
            cycles.get().await()
        } else {
            cycles.whereEqualTo("academicPeriodId", academicPeriodId).get().await()
        }
        Result.success(
            snap.documents.mapNotNull(::docToCycle).sortedByDescending { it.createdAt }
        )
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun getActiveCycle(): Result<PlacementCycle?> = try {
        val snap = cycles.get().await()
        val list = snap.documents.mapNotNull(::docToCycle).sortedByDescending { it.createdAt }
        val active = list.firstOrNull { it.status != PlacementCycleStatus.PUBLISHED } ?: list.firstOrNull()
        Result.success(active)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun createCycle(
        academicPeriodId: String,
        title: String,
        stage: PlacementStage,
        deadline: String,
        options: List<PlacementOption>
    ): Result<PlacementCycle> = try {
        val now = System.currentTimeMillis()
        val data = mapOf(
            "academicPeriodId" to academicPeriodId,
            "title" to title.trim(),
            "stage" to stage.value,
            "deadline" to deadline.trim(),
            "status" to PlacementCycleStatus.OPEN.value,
            "options" to options.map(::optionToMap),
            "createdAt" to now
        )
        val ref = cycles.add(data).await()
        Result.success(
            PlacementCycle(
                id = ref.id,
                academicPeriodId = academicPeriodId,
                title = title.trim(),
                stage = stage,
                deadline = deadline.trim(),
                status = PlacementCycleStatus.OPEN,
                options = options,
                createdAt = now
            )
        )
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateCycleStatus(cycleId: String, status: PlacementCycleStatus): Result<Unit> = try {
        cycles.document(cycleId).update("status", status.value).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateCycleOptions(cycleId: String, options: List<PlacementOption>): Result<Unit> = try {
        cycles.document(cycleId).update("options", options.map(::optionToMap)).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun getApplications(cycleId: String): Result<List<PlacementApplication>> = try {
        val snap = applications.whereEqualTo("cycleId", cycleId).get().await()
        Result.success(
            snap.documents.mapNotNull(::docToApplication).sortedBy { it.studentName.lowercase() }
        )
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun getStudentApplication(cycleId: String, studentId: String): Result<PlacementApplication?> = try {
        val docId = "${cycleId}_${studentId}"
        val doc = applications.document(docId).get().await()
        Result.success(if (doc.exists()) docToApplication(doc) else null)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun submitApplication(application: PlacementApplication): Result<PlacementApplication> = try {
        val now = System.currentTimeMillis()
        val docId = "${application.cycleId}_${application.studentId}"
        val data = mapOf(
            "cycleId" to application.cycleId,
            "studentId" to application.studentId,
            "studentName" to application.studentName,
            "studentNumber" to application.studentNumber,
            "parentTrack" to application.parentTrack.value,
            "rankedChoices" to application.rankedChoices,
            "academicMark" to application.academicMark,
            "cocScore" to application.cocScore,
            "assignedOption" to application.assignedOption,
            "status" to "submitted",
            "updatedAt" to now
        )
        applications.document(docId).set(data).await()
        Result.success(application.copy(id = docId, status = "submitted", updatedAt = now))
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateApplicantScores(
        applicationId: String,
        academicMark: Double,
        cocScore: Double?
    ): Result<Unit> = try {
        applications.document(applicationId).update(
            mapOf(
                "academicMark" to academicMark,
                "cocScore" to cocScore,
                "updatedAt" to System.currentTimeMillis()
            )
        ).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun publishPlacements(
        cycleId: String,
        updatedApplications: List<PlacementApplication>,
        streamsByName: Map<String, AcademicStream>
    ): Result<Unit> = try {
        val batch = firestore.batch()
        val now = System.currentTimeMillis()
        for (app in updatedApplications) {
            val appRef = applications.document(app.id)
            batch.update(
                appRef,
                mapOf(
                    "assignedOption" to app.assignedOption,
                    "status" to app.status,
                    "updatedAt" to now
                )
            )
            val matchedStream = streamsByName[app.assignedOption.trim().lowercase()]
            if (matchedStream != null && app.studentId.isNotBlank()) {
                val userRef = firestore.collection("users").document(app.studentId)
                batch.update(userRef, "streamId", matchedStream.id)
            }
        }
        batch.update(cycles.document(cycleId), "status", PlacementCycleStatus.PUBLISHED.value)
        batch.commit().await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun optionToMap(option: PlacementOption): Map<String, Any?> = mapOf(
        "streamName" to option.streamName,
        "parentTrack" to option.parentTrack.value,
        "requiresCoc" to option.requiresCoc,
        "quota" to option.quota
    )

    private fun docToCycle(doc: DocumentSnapshot): PlacementCycle {
        val rawOptions = (doc.get("options") as? List<*>)?.mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            PlacementOption(
                streamName = map["streamName"] as? String ?: "",
                parentTrack = AcademicTrack.fromString(map["parentTrack"] as? String),
                requiresCoc = map["requiresCoc"] as? Boolean ?: false,
                quota = (map["quota"] as? Number)?.toInt()
            )
        }.orEmpty()
        return PlacementCycle(
            id = doc.id,
            academicPeriodId = doc.getString("academicPeriodId") ?: "",
            title = doc.getString("title") ?: "",
            stage = PlacementStage.fromString(doc.getString("stage")),
            deadline = doc.getString("deadline") ?: "",
            status = PlacementCycleStatus.fromString(doc.getString("status")),
            options = rawOptions,
            createdAt = doc.getLong("createdAt") ?: 0L
        )
    }

    private fun docToApplication(doc: DocumentSnapshot): PlacementApplication {
        val choices = (doc.get("rankedChoices") as? List<*>)
            ?.mapNotNull { it as? String }
            .orEmpty()
        return PlacementApplication(
            id = doc.id,
            cycleId = doc.getString("cycleId") ?: "",
            studentId = doc.getString("studentId") ?: "",
            studentName = doc.getString("studentName") ?: "",
            studentNumber = doc.getString("studentNumber") ?: "",
            parentTrack = AcademicTrack.fromString(doc.getString("parentTrack")),
            rankedChoices = choices,
            academicMark = doc.getDouble("academicMark") ?: 0.0,
            cocScore = doc.getDouble("cocScore"),
            assignedOption = doc.getString("assignedOption") ?: "",
            status = doc.getString("status") ?: "submitted",
            updatedAt = doc.getLong("updatedAt") ?: 0L
        )
    }
}
