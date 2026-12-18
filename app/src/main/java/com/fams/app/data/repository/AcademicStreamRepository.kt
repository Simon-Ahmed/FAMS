package com.fams.app.data.repository

import com.fams.app.di.FirebaseModule
import com.fams.app.domain.model.AcademicStream
import com.fams.app.domain.model.AcademicTrack
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class AcademicStreamRepository(
    private val firestore: FirebaseFirestore = FirebaseModule.firestore
) {
    private val streams = firestore.collection("academicStreams")

    suspend fun getStreams(academicPeriodId: String): Result<List<AcademicStream>> = try {
        require(academicPeriodId.isNotBlank()) { "Activate an academic term first." }
        val snapshot = streams
            .whereEqualTo("academicPeriodId", academicPeriodId)
            .get().await()
        Result.success(
            snapshot.documents.map { document ->
                val name = document.getString("name") ?: ""
                val inferredTrack = when {
                    name.contains("Natural", ignoreCase = true) -> AcademicTrack.NATURAL_SCIENCE
                    name.contains("Social", ignoreCase = true) -> AcademicTrack.SOCIAL_SCIENCE
                    else -> AcademicTrack.SHARED
                }
                AcademicStream(
                    id = document.id,
                    academicPeriodId = document.getString("academicPeriodId") ?: "",
                    name = name,
                    parentTrack = document.getString("parentTrack")
                        ?.let { AcademicTrack.fromString(it) }
                        ?: inferredTrack,
                    stage = (document.getLong("stage") ?: 1L).toInt(),
                    requiresCoc = document.getBoolean("requiresCoc") ?: false,
                    quota = document.getLong("quota")?.toInt(),
                    subjectIds = (document.get("subjectIds") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                )
            }.sortedBy { it.name }
        )
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun createStream(
        academicPeriodId: String,
        name: String,
        parentTrack: AcademicTrack? = null,
        stage: Int = 1,
        requiresCoc: Boolean = false,
        quota: Int? = null,
        subjectIds: List<String> = emptyList()
    ): Result<AcademicStream> {
        val normalizedName = name.trim()
        if (academicPeriodId.isBlank()) {
            return Result.failure(IllegalArgumentException("Activate an academic term first."))
        }
        if (normalizedName.isBlank()) {
            return Result.failure(IllegalArgumentException("Stream name is required."))
        }
        return try {
            val activePeriodConfig = firestore.collection("config")
                .document("academicPeriod").get().await()
            val activePeriod = firestore.collection("academicPeriods")
                .document(academicPeriodId).get().await()
            if (activePeriodConfig.getString("activePeriodId") != academicPeriodId ||
                activePeriod.getBoolean("isActive") != true
            ) {
                return Result.failure(
                    IllegalArgumentException("Streams can only be created for the active academic term.")
                )
            }
            val currentStreams = getStreams(academicPeriodId).getOrElse {
                return Result.failure(it)
            }
            if (currentStreams.any { it.name.equals(normalizedName, ignoreCase = true) }) {
                return Result.failure(
                    IllegalArgumentException("This stream already exists in the active term.")
                )
            }
            val resolvedTrack = parentTrack ?: when {
                normalizedName.contains("Natural", ignoreCase = true) -> AcademicTrack.NATURAL_SCIENCE
                normalizedName.contains("Social", ignoreCase = true) -> AcademicTrack.SOCIAL_SCIENCE
                else -> AcademicTrack.SHARED
            }
            val data = mutableMapOf<String, Any>(
                "academicPeriodId" to academicPeriodId,
                "name" to normalizedName,
                "parentTrack" to resolvedTrack.value,
                "stage" to stage,
                "requiresCoc" to requiresCoc,
                "subjectIds" to subjectIds,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (quota != null) {
                data["quota"] = quota
            }
            val reference = streams.add(data).await()
            Result.success(
                AcademicStream(
                    id = reference.id,
                    academicPeriodId = academicPeriodId,
                    name = normalizedName,
                    parentTrack = resolvedTrack,
                    stage = stage,
                    requiresCoc = requiresCoc,
                    quota = quota,
                    subjectIds = subjectIds
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateStreamSubjects(streamId: String, subjectIds: List<String>): Result<Unit> = try {
        require(streamId.isNotBlank()) { "Stream ID is required." }
        streams.document(streamId).update("subjectIds", subjectIds).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteStream(stream: AcademicStream): Result<Unit> = try {
        val sections = firestore.collection("sections")
            .whereEqualTo("streamId", stream.id)
            .limit(1)
            .get().await()
        require(sections.isEmpty) {
            "Move or delete this stream's sections before deleting the stream."
        }
        streams.document(stream.id).delete().await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
}
