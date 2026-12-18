package com.fams.app.data.repository

import com.fams.app.di.FirebaseModule
import com.fams.app.domain.model.Section
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

class SectionRepository(
    private val firestore: FirebaseFirestore = FirebaseModule.firestore
) {

    suspend fun getSectionName(sectionId: String): Result<String?> = try {
        require(sectionId.isNotBlank()) { "Section ID is required." }
        val section = firestore.collection("sections").document(sectionId).get().await()
        Result.success(section.getString("name")?.takeIf { it.isNotBlank() })
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun getStreamName(sectionId: String, streamId: String): Result<String?> = try {
        val section = if (sectionId.isNotBlank()) {
            firestore.collection("sections").document(sectionId).get().await()
        } else {
            null
        }
        val resolvedStreamId = streamId.ifBlank {
            section?.getString("streamId").orEmpty()
        }
        if (resolvedStreamId.isBlank()) {
            Result.success(section?.getString("streamName")?.takeIf { it.isNotBlank() })
        } else {
            val stream = firestore.collection("academicStreams")
                .document(resolvedStreamId).get().await()
            val name = stream.getString("name")?.takeIf { it.isNotBlank() }
                ?: section?.getString("streamName")?.takeIf { it.isNotBlank() }
            if (name == null) {
                Result.failure(IllegalStateException("Stream record was not found."))
            } else {
                Result.success(name)
            }
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun getAllSections(): Result<List<Section>> = try {
        val snapshot = firestore.collection("sections").get().await()
        val sections = snapshot.documents.map { doc ->
            Section(
                id = doc.id,
                name = doc.getString("name") ?: "",
                maxCapacity = (doc.getLong("maxCapacity") ?: 30).toInt(),
                studentCount = (doc.getLong("studentCount") ?: 0).toInt(),
                academicPeriodId = doc.getString("academicPeriodId") ?: "",
                streamId = doc.getString("streamId") ?: "",
                streamName = doc.getString("streamName") ?: "",
                subjectIds = (doc.get("subjectIds") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
            )
        }
        Result.success(sections.sortedBy { it.name })
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun getSectionsForPeriod(academicPeriodId: String): Result<List<Section>> = try {
        require(academicPeriodId.isNotBlank()) { "Activate an academic term first." }
        val config = firestore.collection("config")
            .document("academicPeriod").get().await()
        val includeLegacySections =
            config.getString("legacyAcademicPeriodId") == academicPeriodId
        val snapshot = firestore.collection("sections").get().await()
        val sections = snapshot.documents.filter { document ->
            val sectionPeriodId = document.getString("academicPeriodId")
            sectionPeriodId == academicPeriodId ||
                (includeLegacySections && sectionPeriodId.isNullOrBlank())
        }.map { doc ->
            Section(
                id = doc.id,
                name = doc.getString("name") ?: "",
                maxCapacity = (doc.getLong("maxCapacity") ?: 30).toInt(),
                studentCount = (doc.getLong("studentCount") ?: 0).toInt(),
                academicPeriodId = doc.getString("academicPeriodId") ?: "",
                streamId = doc.getString("streamId") ?: "",
                streamName = doc.getString("streamName") ?: "",
                subjectIds = (doc.get("subjectIds") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
            )
        }
        Result.success(sections.sortedWith(compareBy<Section> { it.streamName }.thenBy { it.name }))
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun createSection(
        name: String,
        maxCapacity: Int,
        academicPeriodId: String,
        stream: com.fams.app.domain.model.AcademicStream,
        subjectIds: List<String> = emptyList()
    ): Result<Section> = try {
        require(academicPeriodId.isNotBlank()) { "Activate an academic term first." }
        require(stream.academicPeriodId == academicPeriodId) {
            "Select a stream belonging to the active academic term."
        }
        require(name.isNotBlank()) { "Section name is required." }
        require(maxCapacity > 0) { "Section capacity must be greater than zero." }
        val config = firestore.collection("config")
            .document("academicPeriod").get().await()
        val period = firestore.collection("academicPeriods")
            .document(academicPeriodId).get().await()
        val streamRecord = firestore.collection("academicStreams")
            .document(stream.id).get().await()
        require(config.getString("activePeriodId") == academicPeriodId &&
            period.getBoolean("isActive") == true
        ) {
            "Sections can only be created for the active academic term."
        }
        require(streamRecord.exists() &&
            streamRecord.getString("academicPeriodId") == academicPeriodId
        ) {
            "The selected stream does not belong to the active academic term."
        }
        val data = mapOf(
            "name" to name.trim(),
            "maxCapacity" to maxCapacity,
            "studentCount" to 0,
            "academicPeriodId" to academicPeriodId,
            "streamId" to stream.id,
            "streamName" to stream.name,
            "subjectIds" to subjectIds
        )
        val ref = firestore.collection("sections").add(data).await()
        Result.success(
            Section(
                id = ref.id,
                name = name.trim(),
                maxCapacity = maxCapacity,
                academicPeriodId = academicPeriodId,
                streamId = stream.id,
                streamName = stream.name,
                subjectIds = subjectIds
            )
        )
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateSection(id: String, name: String, maxCapacity: Int): Result<Unit> = try {
        firestore.collection("sections").document(id)
            .update(mapOf("name" to name, "maxCapacity" to maxCapacity)).await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteSection(id: String): Result<Unit> = try {
        firestore.collection("sections").document(id).delete().await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun incrementStudentCount(sectionId: String): Result<Unit> = try {
        val ref = firestore.collection("sections").document(sectionId)
        firestore.runTransaction { tx ->
            val snap = tx.get(ref)
            val current = (snap.getLong("studentCount") ?: 0).toInt()
            tx.update(ref, "studentCount", current + 1)
        }.await()
        Result.success(Unit)
    } catch (e: Exception) {
        Result.failure(e)
    }
}
