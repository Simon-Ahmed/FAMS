package com.fams.app.data.repository

import android.net.Uri
import com.cloudinary.android.MediaManager
import com.cloudinary.android.callback.ErrorInfo
import com.cloudinary.android.callback.UploadCallback
import com.fams.app.data.offline.NetworkMonitor
import com.fams.app.di.FirebaseModule
import com.fams.app.domain.model.*
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.*
import kotlin.coroutines.resume

class AcademicRepository(
    private val db: FirebaseFirestore = FirebaseModule.firestore
) {
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private fun today() = dateFormat.format(Date())

    private fun cacheSource(): Source =
        if (NetworkMonitor.isOnline.value) Source.DEFAULT else Source.CACHE

    private suspend fun Query.getCacheAware(): QuerySnapshot = try {
        get(cacheSource()).await()
    } catch (_: Exception) {
        get(Source.CACHE).await()
    }

    private suspend fun DocumentReference.getCacheAware() = try {
        get(cacheSource()).await()
    } catch (_: Exception) {
        get(Source.CACHE).await()
    }

    private suspend fun latestPublishedSchedule(): DocumentSnapshot? {
        val periodConfig = db.collection("config")
            .document("academicPeriod").getCacheAware()
        val activePeriodId = periodConfig.getString("activePeriodId")
        val legacyPeriodId = periodConfig.getString("legacySchedulePeriodId")
        val schedules = db.collection("schedules")
            .whereEqualTo("status", "published").getCacheAware()

        return schedules.documents
            .filter { schedule ->
                val schedulePeriodId = schedule.getString("academicPeriodId")
                when {
                    activePeriodId.isNullOrBlank() -> schedulePeriodId.isNullOrBlank()
                    schedulePeriodId == activePeriodId -> true
                    legacyPeriodId == activePeriodId && schedulePeriodId.isNullOrBlank() -> true
                    else -> false
                }
            }
            .maxByOrNull { it.getLong("publishedAt") ?: 0L }
    }

    // ── Schedule entries for a teacher ───────────────────────────────────────

    suspend fun getScheduleForTeacher(teacherId: String): Result<List<ScheduleEntry>> {
        return try {
            val latest = latestPublishedSchedule() ?: return Result.success(emptyList())
            val entries = db.collection("schedules").document(latest.id)
                .collection("entries").whereEqualTo("teacherId", teacherId).getCacheAware()
            Result.success(entries.documents.map { mapEntry(it.id, latest.id, it.data) })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getScheduleForSection(sectionId: String): Result<List<ScheduleEntry>> {
        return try {
            val latest = latestPublishedSchedule() ?: return Result.success(emptyList())
            val entries = db.collection("schedules").document(latest.id)
                .collection("entries").whereEqualTo("sectionId", sectionId).getCacheAware()
            Result.success(entries.documents.map { mapEntry(it.id, latest.id, it.data) })
        } catch (e: Exception) { Result.failure(e) }
    }

    private fun mapEntry(id: String, scheduleId: String, data: Map<String, Any>?): ScheduleEntry {
        data ?: return ScheduleEntry(id = id, scheduleId = scheduleId)
        return ScheduleEntry(
            id = id, scheduleId = scheduleId,
            sectionId = data["sectionId"] as? String ?: "",
            sectionName = data["sectionName"] as? String ?: "",
            subjectId = data["subjectId"] as? String ?: "",
            subjectName = data["subjectName"] as? String ?: "",
            teacherId = data["teacherId"] as? String ?: "",
            teacherName = data["teacherName"] as? String ?: "",
            roomId = data["roomId"] as? String ?: "",
            roomName = data["roomName"] as? String ?: "",
            timeSlotId = data["timeSlotId"] as? String ?: "",
            day = data["day"] as? String ?: "",
            startTime = data["startTime"] as? String ?: "",
            endTime = data["endTime"] as? String ?: ""
        )
    }

    // ── Attendance ────────────────────────────────────────────────────────────

    suspend fun getStudentsForSection(sectionId: String): Result<List<User>> {
        return try {
            val snap = db.collection("users").get().await()
            val students = snap.documents.mapNotNull { doc ->
                val data = doc.data ?: return@mapNotNull null
                val role = data["role"] as? String ?: ""
                val sec = data["sectionId"] as? String ?: ""
                if ((role == "student" || role == "class_rep") && sec == sectionId) {
                    User(uid = doc.id,
                        fullName = data["fullName"] as? String ?: "",
                        email = data["email"] as? String ?: "",
                        role = UserRole.fromString(role),
                        sectionId = sec)
                } else null
            }.sortedBy { it.fullName }
            Result.success(students)
        } catch (e: Exception) { Result.failure(e) }
    }

    private fun attendanceDocId(
        studentId: String,
        sectionId: String,
        subjectId: String,
        date: String
    ): String = "${studentId}_${sectionId}_${subjectId}_${date}"
        .replace(Regex("[^A-Za-z0-9_-]"), "_")

    suspend fun submitAttendance(
        records: List<AttendanceRecord>,
        allowUpdate: Boolean = false
    ): Result<Unit> {
        if (records.isEmpty()) return Result.success(Unit)
        return try {
            val first = records.first()
            if (!allowUpdate) {
                val existing = db.collection("attendance")
                    .whereEqualTo("sectionId", first.sectionId)
                    .whereEqualTo("subjectId", first.subjectId)
                    .whereEqualTo("date", first.date)
                    .limit(1)
                    .get()
                    .await()
                if (!existing.isEmpty) {
                    return Result.failure(
                        Exception("Attendance already submitted for ${first.subjectName} on ${first.date}.")
                    )
                }
            }

            val batch = db.batch()
            records.forEach { r ->
                val docId = attendanceDocId(r.studentId, r.sectionId, r.subjectId, r.date)
                val ref = db.collection("attendance").document(docId)
                batch.set(ref, mapOf(
                    "studentId" to r.studentId, "studentName" to r.studentName,
                    "teacherId" to r.teacherId, "sectionId" to r.sectionId,
                    "subjectId" to r.subjectId, "subjectName" to r.subjectName,
                    "date" to r.date, "status" to r.status.value, "sessionId" to r.sessionId
                ))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getAttendanceForClassDate(
        sectionId: String,
        subjectId: String,
        date: String
    ): Result<List<AttendanceRecord>> {
        return try {
            val snap = db.collection("attendance")
                .whereEqualTo("sectionId", sectionId)
                .whereEqualTo("subjectId", subjectId)
                .whereEqualTo("date", date)
                .getCacheAware()
            Result.success(snap.documents.map { doc ->
                AttendanceRecord(
                    id = doc.id,
                    studentId = doc.getString("studentId") ?: "",
                    studentName = doc.getString("studentName") ?: "",
                    teacherId = doc.getString("teacherId") ?: "",
                    sectionId = doc.getString("sectionId") ?: "",
                    subjectId = doc.getString("subjectId") ?: "",
                    subjectName = doc.getString("subjectName") ?: "",
                    date = doc.getString("date") ?: "",
                    status = AttendanceStatus.from(doc.getString("status") ?: ""),
                    sessionId = doc.getString("sessionId") ?: ""
                )
            })
        } catch (e: Exception) { Result.failure(e) }
    }

    fun observeSessionCheckIns(sessionId: String): Flow<List<AttendanceRecord>> = callbackFlow {
        val registration = db.collection("attendance")
            .whereEqualTo("sessionId", sessionId)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                val records = snap.documents.map { doc ->
                    AttendanceRecord(
                        id = doc.id,
                        studentId = doc.getString("studentId") ?: "",
                        studentName = doc.getString("studentName") ?: "",
                        teacherId = doc.getString("teacherId") ?: "",
                        sectionId = doc.getString("sectionId") ?: "",
                        subjectId = doc.getString("subjectId") ?: "",
                        subjectName = doc.getString("subjectName") ?: "",
                        date = doc.getString("date") ?: "",
                        status = AttendanceStatus.from(doc.getString("status") ?: ""),
                        sessionId = doc.getString("sessionId") ?: ""
                    )
                }.sortedBy { it.studentName }
                trySend(records)
            }
        awaitClose { registration.remove() }
    }

    suspend fun finalizeQrSessionWithAbsents(
        session: AttendanceSession,
        sectionStudents: List<User>
    ): Result<Int> {
        return try {
            closeAttendanceSession(session.id)
            val existing = getAttendanceForClassDate(session.sectionId, session.subjectId, session.date)
                .getOrElse { emptyList() }
            val recordedIds = existing.map { it.studentId }.toSet()
            val missingStudents = sectionStudents.filter { it.uid !in recordedIds }
            if (missingStudents.isNotEmpty()) {
                val batch = db.batch()
                missingStudents.forEach { student ->
                    val docId = attendanceDocId(student.uid, session.sectionId, session.subjectId, session.date)
                    val ref = db.collection("attendance").document(docId)
                    batch.set(
                        ref,
                        mapOf(
                            "studentId" to student.uid,
                            "studentName" to student.fullName,
                            "teacherId" to session.teacherId,
                            "sectionId" to session.sectionId,
                            "subjectId" to session.subjectId,
                            "subjectName" to session.subjectName,
                            "date" to session.date,
                            "status" to AttendanceStatus.ABSENT.value,
                            "sessionId" to session.id
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(missingStudents.size)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun createAttendanceSession(
        teacherId: String,
        teacherName: String,
        sectionId: String,
        subjectId: String,
        subjectName: String,
        durationMinutes: Int = 15
    ): Result<AttendanceSession> {
        return try {
            val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            val rng = SecureRandom()
            val code = buildString { repeat(6) { append(chars[rng.nextInt(chars.length)]) } }
            val now = System.currentTimeMillis()
            val expiresAt = now + durationMinutes * 60_000L
            val date = today()
            val ref = db.collection("attendanceSessions").document()
            val data = mapOf(
                "code" to code,
                "teacherId" to teacherId,
                "teacherName" to teacherName,
                "sectionId" to sectionId,
                "subjectId" to subjectId,
                "subjectName" to subjectName,
                "date" to date,
                "createdAt" to now,
                "expiresAt" to expiresAt,
                "isActive" to true
            )
            ref.set(data).await()
            Result.success(
                AttendanceSession(
                    id = ref.id,
                    code = code,
                    teacherId = teacherId,
                    teacherName = teacherName,
                    sectionId = sectionId,
                    subjectId = subjectId,
                    subjectName = subjectName,
                    date = date,
                    createdAt = now,
                    expiresAt = expiresAt,
                    isActive = true
                )
            )
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun closeAttendanceSession(sessionId: String): Result<Unit> {
        if (sessionId.isBlank()) return Result.success(Unit)
        return try {
            db.collection("attendanceSessions").document(sessionId)
                .update("isActive", false).await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun checkInWithQrCode(rawInput: String, student: User): Result<AttendanceRecord> {
        if (!NetworkMonitor.isOnline.value) {
            return Result.failure(Exception("Internet connection is required for QR attendance check-in."))
        }
        val cleanCode = rawInput.trim()
            .removePrefix("FAMS_ATT:")
            .trim()
            .uppercase()
        if (cleanCode.isBlank()) {
            return Result.failure(Exception("Enter a valid attendance session code."))
        }
        return try {
            val snap = db.collection("attendanceSessions")
                .whereEqualTo("code", cleanCode)
                .whereEqualTo("isActive", true)
                .get()
                .await()
            val doc = snap.documents.maxByOrNull { it.getLong("createdAt") ?: 0L }
                ?: return Result.failure(Exception("Active attendance session not found for code $cleanCode."))

            val expiresAt = doc.getLong("expiresAt") ?: 0L
            if (System.currentTimeMillis() > expiresAt) {
                return Result.failure(Exception("This attendance session has expired."))
            }

            val sectionId = doc.getString("sectionId") ?: ""
            if (sectionId.isNotBlank() && student.sectionId.isNotBlank() && sectionId != student.sectionId) {
                return Result.failure(Exception("This session belongs to a different section."))
            }

            val subjectId = doc.getString("subjectId") ?: ""
            val subjectName = doc.getString("subjectName") ?: ""
            val teacherId = doc.getString("teacherId") ?: ""
            val date = doc.getString("date") ?: today()
            val docId = attendanceDocId(student.uid, sectionId, subjectId, date)
            val attRef = db.collection("attendance").document(docId)
            val existing = attRef.get().await()
            if (existing.exists()) {
                return Result.failure(Exception("Attendance already recorded for $subjectName on $date."))
            }

            val record = AttendanceRecord(
                id = docId,
                studentId = student.uid,
                studentName = student.fullName,
                teacherId = teacherId,
                sectionId = sectionId,
                subjectId = subjectId,
                subjectName = subjectName,
                date = date,
                status = AttendanceStatus.PRESENT,
                sessionId = doc.id
            )
            attRef.set(
                mapOf(
                    "studentId" to record.studentId,
                    "studentName" to record.studentName,
                    "teacherId" to record.teacherId,
                    "sectionId" to record.sectionId,
                    "subjectId" to record.subjectId,
                    "subjectName" to record.subjectName,
                    "date" to record.date,
                    "status" to record.status.value,
                    "sessionId" to record.sessionId
                )
            ).await()
            Result.success(record)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getAttendanceForStudent(studentId: String): Result<List<AttendanceRecord>> {
        return try {
            val snap = db.collection("attendance")
                .whereEqualTo("studentId", studentId).getCacheAware()
            Result.success(snap.documents.map { doc ->
                AttendanceRecord(
                    id = doc.id,
                    studentId = doc.getString("studentId") ?: "",
                    studentName = doc.getString("studentName") ?: "",
                    teacherId = doc.getString("teacherId") ?: "",
                    sectionId = doc.getString("sectionId") ?: "",
                    subjectId = doc.getString("subjectId") ?: "",
                    subjectName = doc.getString("subjectName") ?: "",
                    date = doc.getString("date") ?: "",
                    status = AttendanceStatus.from(doc.getString("status") ?: ""),
                    sessionId = doc.getString("sessionId") ?: ""
                )
            })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getAttendanceForSection(sectionId: String, date: String? = null): Result<List<AttendanceRecord>> {
        return try {
            var query: com.google.firebase.firestore.Query = db.collection("attendance")
            if (sectionId != "All") query = query.whereEqualTo("sectionId", sectionId)
            if (!date.isNullOrBlank()) query = query.whereEqualTo("date", date)
            val snap = query.getCacheAware()
            Result.success(snap.documents.map { doc ->
                AttendanceRecord(
                    id = doc.id,
                    studentId = doc.getString("studentId") ?: "",
                    studentName = doc.getString("studentName") ?: "",
                    teacherId = doc.getString("teacherId") ?: "",
                    sectionId = doc.getString("sectionId") ?: "",
                    subjectId = doc.getString("subjectId") ?: "",
                    subjectName = doc.getString("subjectName") ?: "",
                    date = doc.getString("date") ?: "",
                    status = AttendanceStatus.from(doc.getString("status") ?: ""),
                    sessionId = doc.getString("sessionId") ?: ""
                )
            })
        } catch (e: Exception) { Result.failure(e) }
    }

    private fun teacherAttendanceDocId(
        teacherId: String,
        sectionId: String,
        subjectId: String,
        date: String
    ): String = "${teacherId}_${sectionId}_${subjectId}_${date}"
        .replace(Regex("[^A-Za-z0-9_-]"), "_")

    suspend fun submitTeacherAttendance(record: TeacherAttendanceRecord): Result<Unit> {
        return try {
            val existing = db.collection("teacherAttendance")
                .whereEqualTo("teacherId", record.teacherId)
                .whereEqualTo("sectionId", record.sectionId)
                .whereEqualTo("subjectId", record.subjectId)
                .whereEqualTo("date", record.date)
                .limit(1)
                .get()
                .await()
            if (!existing.isEmpty) {
                return Result.failure(
                    Exception("Teacher attendance already marked for ${record.subjectName} on ${record.date}.")
                )
            }

            val docId = teacherAttendanceDocId(
                record.teacherId,
                record.sectionId,
                record.subjectId,
                record.date
            )
            db.collection("teacherAttendance").document(docId).set(mapOf(
                "teacherId" to record.teacherId, "teacherName" to record.teacherName,
                "sectionId" to record.sectionId, "subjectId" to record.subjectId,
                "subjectName" to record.subjectName, "date" to record.date,
                "status" to record.status.value, "markedByRepId" to record.markedByRepId
            )).await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getTeacherAttendanceForSection(sectionId: String, date: String? = null): Result<List<TeacherAttendanceRecord>> {
        return try {
            var query: com.google.firebase.firestore.Query = db.collection("teacherAttendance")
            if (sectionId != "All") query = query.whereEqualTo("sectionId", sectionId)
            if (!date.isNullOrBlank()) query = query.whereEqualTo("date", date)
            val snap = query.get().await()
            Result.success(snap.documents.map { doc ->
                TeacherAttendanceRecord(
                    id = doc.id,
                    teacherId = doc.getString("teacherId") ?: "",
                    teacherName = doc.getString("teacherName") ?: "",
                    sectionId = doc.getString("sectionId") ?: "",
                    subjectId = doc.getString("subjectId") ?: "",
                    subjectName = doc.getString("subjectName") ?: "",
                    date = doc.getString("date") ?: "",
                    status = AttendanceStatus.from(doc.getString("status") ?: ""),
                    markedByRepId = doc.getString("markedByRepId") ?: ""
                )
            })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getTeacherAttendanceForSection(sectionId: String): Result<List<TeacherAttendanceRecord>> {
        return try {
            val snap = db.collection("teacherAttendance")
                .whereEqualTo("sectionId", sectionId).get().await()
            Result.success(snap.documents.map { doc ->
                TeacherAttendanceRecord(
                    id = doc.id,
                    teacherId = doc.getString("teacherId") ?: "",
                    teacherName = doc.getString("teacherName") ?: "",
                    sectionId = doc.getString("sectionId") ?: "",
                    subjectId = doc.getString("subjectId") ?: "",
                    subjectName = doc.getString("subjectName") ?: "",
                    date = doc.getString("date") ?: "",
                    status = AttendanceStatus.from(doc.getString("status") ?: ""),
                    markedByRepId = doc.getString("markedByRepId") ?: ""
                )
            })
        } catch (e: Exception) { Result.failure(e) }
    }

    // ── Materials ─────────────────────────────────────────────────────────────

    suspend fun getMaterialsForSection(sectionId: String): Result<List<Material>> {
        return try {
            val snap = db.collection("materials")
                .whereEqualTo("sectionId", sectionId).getCacheAware()
            Result.success(snap.documents.map { doc ->
                Material(id = doc.id,
                    title = doc.getString("title") ?: "",
                    subjectId = doc.getString("subjectId") ?: "",
                    subjectName = doc.getString("subjectName") ?: "",
                    sectionId = doc.getString("sectionId") ?: "",
                    uploadedBy = doc.getString("uploadedBy") ?: "",
                    uploaderName = doc.getString("uploaderName") ?: "",
                    fileUrl = doc.getString("fileUrl") ?: "",
                    fileName = doc.getString("fileName") ?: "",
                    attachmentType = doc.getString("attachmentType") ?: "url",
                    uploadedAt = doc.getLong("uploadedAt") ?: 0L)
            }.sortedByDescending { it.uploadedAt })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun uploadFile(uri: Uri, folder: String, onProgress: ((Float) -> Unit)? = null): Result<String> =
        suspendCancellableCoroutine { continuation ->
            val requestId = MediaManager.get().upload(uri)
                .unsigned("fams_preset")
                .option("resource_type", "raw")
                .option("folder", folder)
                .callback(object : UploadCallback {
                    override fun onStart(requestId: String?) {
                        onProgress?.invoke(0f)
                    }
                    override fun onProgress(requestId: String?, bytes: Long, totalBytes: Long) {
                        if (totalBytes > 0) {
                            val progress = bytes.toFloat() / totalBytes.toFloat()
                            onProgress?.invoke(progress)
                        }
                    }
                    override fun onSuccess(requestId: String?, resultData: Map<*, *>?) {
                        onProgress?.invoke(1f)
                        val url = resultData?.get("secure_url") as? String
                        if (url != null) {
                            if (continuation.isActive) continuation.resume(Result.success(url))
                        } else if (continuation.isActive) {
                            continuation.resume(
                                Result.failure(Exception("Upload succeeded but no file URL was returned."))
                            )
                        }
                    }
                    override fun onError(requestId: String?, error: ErrorInfo?) {
                        if (continuation.isActive) {
                            val message = error?.description
                                ?.takeUnless { it.contains("Only upload_preset", ignoreCase = true) }
                                ?: "Upload was rejected. Allow raw/PDF uploads in the unsigned Cloudinary preset."
                            continuation.resume(Result.failure(Exception(message)))
                        }
                    }
                    override fun onReschedule(requestId: String?, error: ErrorInfo?) {}
                })
                .dispatch()

            continuation.invokeOnCancellation {
                MediaManager.get().cancelRequest(requestId)
            }
        }

    suspend fun addMaterial(material: Material): Result<String> {
        return try {
            val ref = db.collection("materials").add(mapOf(
                "title" to material.title, "subjectId" to material.subjectId,
                "subjectName" to material.subjectName, "sectionId" to material.sectionId,
                "uploadedBy" to material.uploadedBy, "uploaderName" to material.uploaderName,
                "fileUrl" to material.fileUrl, "fileName" to material.fileName,
                "attachmentType" to material.attachmentType,
                "uploadedAt" to System.currentTimeMillis()
            )).await()
            Result.success(ref.id)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun deleteMaterial(id: String): Result<Unit> {
        return try {
            db.collection("materials").document(id).delete().await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    // ── Assignments ───────────────────────────────────────────────────────────

    suspend fun getAssignmentsForSection(sectionId: String): Result<List<Assignment>> {
        return try {
            val snap = db.collection("assignments")
                .whereEqualTo("sectionId", sectionId).getCacheAware()
            Result.success(snap.documents.map { doc ->
                Assignment(id = doc.id,
                    title = doc.getString("title") ?: "",
                    description = doc.getString("description") ?: "",
                    subjectId = doc.getString("subjectId") ?: "",
                    subjectName = doc.getString("subjectName") ?: "",
                    sectionId = doc.getString("sectionId") ?: "",
                    teacherId = doc.getString("teacherId") ?: "",
                    deadline = doc.getLong("deadline") ?: 0L,
                    createdAt = doc.getLong("createdAt") ?: 0L)
            }.sortedByDescending { it.createdAt })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun createAssignment(assignment: Assignment): Result<String> {
        return try {
            val ref = db.collection("assignments").add(mapOf(
                "title" to assignment.title, "description" to assignment.description,
                "subjectId" to assignment.subjectId, "subjectName" to assignment.subjectName,
                "sectionId" to assignment.sectionId, "teacherId" to assignment.teacherId,
                "deadline" to assignment.deadline, "createdAt" to System.currentTimeMillis()
            )).await()
            notifySectionStudents(
                sectionId = assignment.sectionId,
                title = "New Assignment: ${assignment.subjectName}",
                body = assignment.title,
                type = "assignment",
                referenceId = ref.id
            )
            Result.success(ref.id)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getSubmissionsForAssignment(assignmentId: String): Result<List<Submission>> {
        return try {
            val snap = db.collection("submissions")
                .whereEqualTo("assignmentId", assignmentId).get().await()
            Result.success(snap.documents.map { doc ->
                Submission(id = doc.id,
                    assignmentId = doc.getString("assignmentId") ?: "",
                    studentId = doc.getString("studentId") ?: "",
                    studentName = doc.getString("studentName") ?: "",
                    textResponse = doc.getString("textResponse") ?: "",
                    fileUrl = doc.getString("fileUrl") ?: "",
                    fileName = doc.getString("fileName") ?: "",
                    attachmentType = doc.getString("attachmentType") ?: "url",
                    submittedAt = doc.getLong("submittedAt") ?: 0L,
                    grade = doc.getDouble("grade"),
                    feedback = doc.getString("feedback") ?: "")
            })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun submitAssignment(submission: Submission): Result<String> {
        return try {
            val ref = db.collection("submissions").add(mapOf(
                "assignmentId" to submission.assignmentId,
                "studentId" to submission.studentId,
                "studentName" to submission.studentName,
                "textResponse" to submission.textResponse,
                "fileUrl" to submission.fileUrl,
                "fileName" to submission.fileName,
                "attachmentType" to submission.attachmentType,
                "submittedAt" to System.currentTimeMillis()
            )).await()
            Result.success(ref.id)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun gradeSubmission(submissionId: String, grade: Double, feedback: String): Result<Unit> {
        return try {
            db.collection("submissions").document(submissionId)
                .update(mapOf("grade" to grade, "feedback" to feedback)).await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getStudentSubmission(assignmentId: String, studentId: String): Result<Submission?> {
        return try {
            val snap = db.collection("submissions")
                .whereEqualTo("assignmentId", assignmentId)
                .whereEqualTo("studentId", studentId).getCacheAware()
            if (snap.isEmpty) return Result.success(null)
            val doc = snap.documents.first()
            Result.success(Submission(id = doc.id,
                assignmentId = doc.getString("assignmentId") ?: "",
                studentId = doc.getString("studentId") ?: "",
                textResponse = doc.getString("textResponse") ?: "",
                fileUrl = doc.getString("fileUrl") ?: "",
                submittedAt = doc.getLong("submittedAt") ?: 0L,
                grade = doc.getDouble("grade"),
                feedback = doc.getString("feedback") ?: ""))
        } catch (e: Exception) { Result.failure(e) }
    }

    // ── Assessment Schemes (per Section + Subject) ────────────────────────────

    suspend fun getAssessmentSchemesForSection(sectionId: String): Result<List<SectionAssessmentScheme>> {
        return try {
            val snap = db.collection("assessmentSchemes")
                .whereEqualTo("sectionId", sectionId)
                .get()
                .await()
            val list = snap.documents.map { doc ->
                val rawItems = (doc.get("items") as? List<*>)?.mapNotNull { entry ->
                    val map = entry as? Map<*, *> ?: return@mapNotNull null
                    val name = (map["name"] as? String)?.trim().orEmpty()
                    if (name.isBlank()) return@mapNotNull null
                    val maxScore = (map["maxScore"] as? Number)?.toDouble() ?: 100.0
                    AssessmentTemplateItem(name = name, maxScore = maxScore)
                }.orEmpty()
                SectionAssessmentScheme(
                    id = doc.id,
                    sectionId = doc.getString("sectionId") ?: "",
                    subjectId = doc.getString("subjectId") ?: "",
                    subjectName = doc.getString("subjectName") ?: "",
                    teacherId = doc.getString("teacherId") ?: "",
                    items = rawItems,
                    updatedAt = doc.getLong("updatedAt") ?: 0L
                )
            }
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveAssessmentScheme(scheme: SectionAssessmentScheme): Result<Unit> {
        return try {
            val docId = "${scheme.sectionId}_${scheme.subjectId}"
            val data = mapOf(
                "sectionId" to scheme.sectionId,
                "subjectId" to scheme.subjectId,
                "subjectName" to scheme.subjectName,
                "teacherId" to scheme.teacherId,
                "items" to scheme.items.map { mapOf("name" to it.name, "maxScore" to it.maxScore) },
                "updatedAt" to System.currentTimeMillis()
            )
            db.collection("assessmentSchemes").document(docId).set(data).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ── Grades ────────────────────────────────────────────────────────────────

    private fun parseAssessments(doc: com.google.firebase.firestore.DocumentSnapshot): List<AssessmentItem> {
        val raw = doc.get("assessments") as? List<*> ?: return emptyList()
        return raw.mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            val name = (map["name"] as? String)?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            val score = (map["score"] as? Number)?.toDouble() ?: 0.0
            val maxScore = (map["maxScore"] as? Number)?.toDouble() ?: 100.0
            AssessmentItem(name = name, score = score, maxScore = maxScore)
        }
    }

    suspend fun getGradesForStudent(studentId: String): Result<List<Grade>> {
        return try {
            val snap = db.collection("grades").whereEqualTo("studentId", studentId).getCacheAware()
            Result.success(snap.documents.map { doc ->
                Grade(
                    id = doc.id,
                    studentId = doc.getString("studentId") ?: "",
                    studentName = doc.getString("studentName") ?: "",
                    subjectId = doc.getString("subjectId") ?: "",
                    subjectName = doc.getString("subjectName") ?: "",
                    teacherId = doc.getString("teacherId") ?: "",
                    value = doc.getDouble("value") ?: 0.0,
                    letterGrade = doc.getString("letterGrade") ?: "",
                    recordedAt = doc.getLong("recordedAt") ?: 0L,
                    assessments = parseAssessments(doc)
                )
            })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getGradesForSection(sectionId: String): Result<List<Grade>> {
        return try {
            val snap = db.collection("grades").whereEqualTo("sectionId", sectionId).get().await()
            Result.success(snap.documents.map { doc ->
                Grade(
                    id = doc.id,
                    studentId = doc.getString("studentId") ?: "",
                    studentName = doc.getString("studentName") ?: "",
                    subjectId = doc.getString("subjectId") ?: "",
                    subjectName = doc.getString("subjectName") ?: "",
                    teacherId = doc.getString("teacherId") ?: "",
                    value = doc.getDouble("value") ?: 0.0,
                    letterGrade = doc.getString("letterGrade") ?: "",
                    recordedAt = doc.getLong("recordedAt") ?: 0L,
                    assessments = parseAssessments(doc)
                )
            })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun saveGrade(grade: Grade, sectionId: String): Result<Unit> {
        return try {
            val existing = db.collection("grades")
                .whereEqualTo("studentId", grade.studentId)
                .whereEqualTo("subjectId", grade.subjectId).get().await()
            val letter = when {
                grade.value >= 90 -> "A+"; grade.value >= 85 -> "A"; grade.value >= 80 -> "A-"
                grade.value >= 75 -> "B+"; grade.value >= 70 -> "B"; grade.value >= 65 -> "B-"
                grade.value >= 60 -> "C+"; grade.value >= 55 -> "C"; grade.value >= 50 -> "C-"
                grade.value >= 45 -> "D"; else -> "F"
            }
            val assessmentMaps = grade.assessments.map { item ->
                mapOf(
                    "name" to item.name,
                    "score" to item.score,
                    "maxScore" to item.maxScore
                )
            }
            val data = mapOf(
                "studentId" to grade.studentId,
                "studentName" to grade.studentName,
                "subjectId" to grade.subjectId,
                "subjectName" to grade.subjectName,
                "teacherId" to grade.teacherId,
                "sectionId" to sectionId,
                "value" to grade.value,
                "letterGrade" to letter,
                "assessments" to assessmentMaps,
                "recordedAt" to System.currentTimeMillis()
            )
            if (existing.isEmpty) db.collection("grades").add(data).await()
            else db.collection("grades").document(existing.documents.first().id).set(data).await()
            createNotification(
                AppNotification(
                    userId = grade.studentId,
                    title = "Grade Recorded: ${grade.subjectName}",
                    body = "You received $letter (${grade.value.toInt()}%)",
                    type = "grade",
                    referenceId = grade.subjectId
                )
            )
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    // ── Complaints ────────────────────────────────────────────────────────────

    suspend fun submitComplaint(complaint: Complaint): Result<String> {
        return try {
            val ref = db.collection("complaints").add(mapOf(
                "studentId" to complaint.studentId, "studentName" to complaint.studentName,
                "category" to complaint.category.value, "title" to complaint.title,
                "description" to complaint.description, "status" to ComplaintStatus.OPEN.value,
                "targetTeacherId" to complaint.targetTeacherId,
                "createdAt" to System.currentTimeMillis(), "responses" to emptyList<Any>()
            )).await()
            Result.success(ref.id)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getComplaintsForStudent(studentId: String): Result<List<Complaint>> {
        return try {
            val snap = db.collection("complaints").whereEqualTo("studentId", studentId).get().await()
            Result.success(snap.documents.map { mapComplaint(it.id, it.data) })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getComplaintsForTeacher(teacherId: String): Result<List<Complaint>> {
        return try {
            val snap = db.collection("complaints").whereEqualTo("targetTeacherId", teacherId).get().await()
            Result.success(snap.documents.map { mapComplaint(it.id, it.data) })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun respondToComplaint(complaintId: String, response: ComplaintResponse, newStatus: ComplaintStatus): Result<Unit> {
        return try {
            val doc = db.collection("complaints").document(complaintId).get().await()
            @Suppress("UNCHECKED_CAST")
            val existing = (doc.get("responses") as? List<Map<String, Any>>) ?: emptyList()
            val newResp = mapOf("responderId" to response.responderId,
                "responderName" to response.responderName, "message" to response.message,
                "timestamp" to System.currentTimeMillis())
            db.collection("complaints").document(complaintId)
                .update(mapOf("responses" to existing + newResp, "status" to newStatus.value)).await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    private fun mapComplaint(id: String, data: Map<String, Any>?): Complaint {
        data ?: return Complaint(id = id)
        @Suppress("UNCHECKED_CAST")
        val responses = (data["responses"] as? List<Map<String, Any>>)?.map {
            ComplaintResponse(responderId = it["responderId"] as? String ?: "",
                responderName = it["responderName"] as? String ?: "",
                message = it["message"] as? String ?: "",
                timestamp = it["timestamp"] as? Long ?: 0L)
        } ?: emptyList()
        return Complaint(id = id, studentId = data["studentId"] as? String ?: "",
            studentName = data["studentName"] as? String ?: "",
            category = ComplaintCategory.from(data["category"] as? String ?: ""),
            title = data["title"] as? String ?: "", description = data["description"] as? String ?: "",
            status = ComplaintStatus.from(data["status"] as? String ?: ""),
            responses = responses, createdAt = data["createdAt"] as? Long ?: 0L,
            targetTeacherId = data["targetTeacherId"] as? String ?: "")
    }

    // ── Announcements ─────────────────────────────────────────────────────────

    suspend fun getAnnouncements(userId: String, role: String, sectionId: String): Result<List<Announcement>> {
        return try {
            val snap = db.collection("announcements").getCacheAware()
            val all = snap.documents.map { doc ->
                @Suppress("UNCHECKED_CAST")
                val replies = (doc.get("replies") as? List<Map<String, Any>>)?.map {
                    AnnouncementReply(authorId = it["authorId"] as? String ?: "",
                        authorName = it["authorName"] as? String ?: "",
                        message = it["message"] as? String ?: "",
                        timestamp = it["timestamp"] as? Long ?: 0L)
                } ?: emptyList()
                val targetSections = (doc.get("targetSections") as? List<*>)
                    ?.filterIsInstance<String>()
                    ?: emptyList()
                Announcement(id = doc.id, title = doc.getString("title") ?: "",
                    body = doc.getString("body") ?: "", authorId = doc.getString("authorId") ?: "",
                    authorName = doc.getString("authorName") ?: "",
                    targetRole = doc.getString("targetRole") ?: "all",
                    targetSections = targetSections,
                    createdAt = doc.getLong("createdAt") ?: 0L, replies = replies)
            }.filter { a ->
                a.targetRole == "all" || a.targetRole == role ||
                    a.targetRole == sectionId || sectionId in a.targetSections
            }
                .sortedByDescending { it.createdAt }
            Result.success(all)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun postAnnouncement(announcement: Announcement): Result<String> {
        return try {
            val targetSections = announcement.targetSections
                .filter { it.isNotBlank() }
                .distinct()
            if (announcement.targetRole == "sections" && targetSections.isEmpty()) {
                return Result.failure(IllegalArgumentException("Select at least one section."))
            }
            val ref = db.collection("announcements").add(mapOf(
                "title" to announcement.title, "body" to announcement.body,
                "authorId" to announcement.authorId, "authorName" to announcement.authorName,
                "targetRole" to announcement.targetRole,
                "targetSections" to targetSections,
                "createdAt" to System.currentTimeMillis(), "replies" to emptyList<Any>()
            )).await()
            notifyAnnouncementAudience(announcement.copy(targetSections = targetSections), ref.id)
            Result.success(ref.id)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun replyToAnnouncement(announcementId: String, reply: AnnouncementReply): Result<Unit> {
        return try {
            val doc = db.collection("announcements").document(announcementId).get().await()
            @Suppress("UNCHECKED_CAST")
            val existing = (doc.get("replies") as? List<Map<String, Any>>) ?: emptyList()
            val newReply = mapOf("authorId" to reply.authorId, "authorName" to reply.authorName,
                "message" to reply.message, "timestamp" to System.currentTimeMillis())
            db.collection("announcements").document(announcementId)
                .update("replies", existing + newReply).await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    // ── Notifications ─────────────────────────────────────────────────────────

    suspend fun createNotification(notification: AppNotification): Result<Unit> {
        if (notification.userId.isBlank()) return Result.success(Unit)
        return try {
            db.collection("notifications").add(mapOf(
                "userId" to notification.userId,
                "title" to notification.title,
                "body" to notification.body,
                "type" to notification.type,
                "referenceId" to notification.referenceId,
                "isRead" to false,
                "createdAt" to System.currentTimeMillis()
            )).await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    private suspend fun notifySectionStudents(
        sectionId: String,
        title: String,
        body: String,
        type: String,
        referenceId: String
    ) {
        if (sectionId.isBlank()) return
        try {
            val students = getStudentsForSection(sectionId).getOrElse { emptyList() }
            if (students.isEmpty()) return
            val batch = db.batch()
            val now = System.currentTimeMillis()
            students.forEach { student ->
                val ref = db.collection("notifications").document()
                batch.set(ref, mapOf(
                    "userId" to student.uid,
                    "title" to title,
                    "body" to body,
                    "type" to type,
                    "referenceId" to referenceId,
                    "isRead" to false,
                    "createdAt" to now
                ))
            }
            batch.commit().await()
        } catch (_: Exception) {
            // Best-effort notification delivery
        }
    }

    private suspend fun notifyAnnouncementAudience(announcement: Announcement, refId: String) {
        try {
            val snap = db.collection("users").get().await()
            val target = announcement.targetRole
            val recipients = snap.documents.mapNotNull { doc ->
                val uid = doc.id
                if (uid == announcement.authorId) return@mapNotNull null
                val role = doc.getString("role") ?: ""
                val sectionId = doc.getString("sectionId") ?: ""
                val matches = target == "all" || target == role ||
                    target == sectionId || sectionId in announcement.targetSections
                if (matches) uid else null
            }
            if (recipients.isEmpty()) return
            val now = System.currentTimeMillis()
            recipients.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { uid ->
                    val ref = db.collection("notifications").document()
                    batch.set(ref, mapOf(
                        "userId" to uid,
                        "title" to announcement.title,
                        "body" to "Posted by ${announcement.authorName}",
                        "type" to "announcement",
                        "referenceId" to refId,
                        "isRead" to false,
                        "createdAt" to now
                    ))
                }
                batch.commit().await()
            }
        } catch (_: Exception) {
            // Best-effort notification delivery
        }
    }

    suspend fun getNotifications(userId: String): Result<List<AppNotification>> {
        return try {
            val snap = db.collection("notifications").whereEqualTo("userId", userId).getCacheAware()
            Result.success(snap.documents.map { doc ->
                AppNotification(id = doc.id, userId = doc.getString("userId") ?: "",
                    title = doc.getString("title") ?: "", body = doc.getString("body") ?: "",
                    type = doc.getString("type") ?: "", referenceId = doc.getString("referenceId") ?: "",
                    isRead = doc.getBoolean("isRead") ?: false,
                    createdAt = doc.getLong("createdAt") ?: 0L)
            }.sortedByDescending { it.createdAt })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun markNotificationRead(id: String): Result<Unit> {
        return try {
            db.collection("notifications").document(id).update("isRead", true).await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    // ── Chat ──────────────────────────────────────────────────────────────────

    fun chatThreadId(uid1: String, uid2: String) = listOf(uid1, uid2).sorted().joinToString("_")

    suspend fun getChatThreads(userId: String): Result<List<ChatThread>> {
        return try {
            val snap = db.collection("chatThreads").whereArrayContains("participantIds", userId).getCacheAware()
            Result.success(snap.documents.map { doc ->
                @Suppress("UNCHECKED_CAST")
                val ids = doc.get("participantIds") as? List<String> ?: emptyList()
                @Suppress("UNCHECKED_CAST")
                val names = doc.get("participantNames") as? Map<String, String> ?: emptyMap()
                ChatThread(id = doc.id, participantIds = ids, participantNames = names,
                    lastMessage = doc.getString("lastMessage") ?: "",
                    lastMessageAt = doc.getLong("lastMessageAt") ?: 0L)
            }.sortedByDescending { it.lastMessageAt })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getMessages(threadId: String): Result<List<ChatMessage>> {
        return try {
            val snap = db.collection("chatThreads").document(threadId).collection("messages").getCacheAware()
            Result.success(snap.documents.map { doc ->
                ChatMessage(id = doc.id, senderId = doc.getString("senderId") ?: "",
                    senderName = doc.getString("senderName") ?: "",
                    receiverId = doc.getString("receiverId") ?: "",
                    message = doc.getString("message") ?: "",
                    timestamp = doc.getLong("timestamp") ?: 0L,
                    isRead = doc.getBoolean("isRead") ?: false,
                    deliveryState = if (doc.getBoolean("isRead") == true)
                        ChatDeliveryState.READ else ChatDeliveryState.SENT)
            }.sortedBy { it.timestamp })
        } catch (e: Exception) { Result.failure(e) }
    }

    fun observeMessages(threadId: String): Flow<List<ChatMessage>> = callbackFlow {
        val listener = db.collection("chatThreads")
            .document(threadId)
            .collection("messages")
            .orderBy("timestamp")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val messages = snapshot?.documents.orEmpty().map { doc ->
                    val isRead = doc.getBoolean("isRead") ?: false
                    ChatMessage(
                        id = doc.id,
                        senderId = doc.getString("senderId") ?: "",
                        senderName = doc.getString("senderName") ?: "",
                        receiverId = doc.getString("receiverId") ?: "",
                        message = doc.getString("message") ?: "",
                        timestamp = doc.getLong("timestamp") ?: 0L,
                        isRead = isRead,
                        deliveryState = if (isRead) ChatDeliveryState.READ else ChatDeliveryState.SENT
                    )
                }
                trySend(messages)
            }
        awaitClose { listener.remove() }
    }

    suspend fun markMessagesRead(threadId: String, readerId: String): Result<Unit> {
        return try {
            val unread = db.collection("chatThreads")
                .document(threadId)
                .collection("messages")
                .whereEqualTo("receiverId", readerId)
                .getCacheAware()
            val unreadDocuments = unread.documents.filter {
                it.getBoolean("isRead") != true
            }
            if (unreadDocuments.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            unreadDocuments.forEach { document ->
                batch.update(document.reference, "isRead", true)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        threadId: String,
        message: ChatMessage,
        otherUserName: String
    ): Result<ChatMessage> {
        if (!NetworkMonitor.isOnline.value) {
            return Result.failure(Exception("Internet connection is required to send chat messages."))
        }
        return try {
            val threadRef = db.collection("chatThreads").document(threadId)
            val now = System.currentTimeMillis()
            threadRef.set(
                mapOf(
                    "participantIds" to listOf(message.senderId, message.receiverId),
                    "participantNames" to mapOf(
                        message.senderId to message.senderName,
                        message.receiverId to otherUserName
                    ),
                    "lastMessage" to message.message,
                    "lastMessageAt" to now
                ),
                SetOptions.merge()
            ).await()
            val messageRef = threadRef.collection("messages").add(
                mapOf(
                    "senderId" to message.senderId,
                    "senderName" to message.senderName,
                    "receiverId" to message.receiverId,
                    "message" to message.message,
                    "timestamp" to now,
                    "isRead" to false
                )
            ).await()
            createNotification(
                AppNotification(
                    userId = message.receiverId,
                    title = "New message from ${message.senderName}",
                    body = message.message,
                    type = "chat",
                    referenceId = threadId
                )
            )
            Result.success(
                message.copy(
                    id = messageRef.id,
                    timestamp = now,
                    isRead = false,
                    deliveryState = ChatDeliveryState.SENT
                )
            )
        } catch (e: Exception) { Result.failure(e) }
    }

    // ── Quizzes ───────────────────────────────────────────────────────────────

    suspend fun getQuizzesForSection(sectionId: String): Result<List<Quiz>> {
        return try {
            val snap = db.collection("quizzes").whereEqualTo("sectionId", sectionId).getCacheAware()
            Result.success(snap.documents.map { mapQuiz(it.id, it.data) })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getQuizzesForTeacher(teacherId: String): Result<List<Quiz>> {
        return try {
            val snap = db.collection("quizzes").whereEqualTo("teacherId", teacherId).get().await()
            Result.success(snap.documents.map { mapQuiz(it.id, it.data) })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun createQuiz(quiz: Quiz): Result<String> {
        return try {
            val questions = quiz.questions.map { q ->
                mapOf("id" to q.id, "text" to q.text, "type" to q.type.value,
                    "options" to q.options, "correctAnswer" to q.correctAnswer)
            }
            val ref = db.collection("quizzes").add(mapOf("title" to quiz.title,
                "subjectId" to quiz.subjectId, "subjectName" to quiz.subjectName,
                "sectionId" to quiz.sectionId, "teacherId" to quiz.teacherId,
                "isAvailable" to quiz.isAvailable, "timerMode" to quiz.timerMode.value,
                "totalTimeSeconds" to quiz.totalTimeSeconds,
                "perQuestionSeconds" to quiz.perQuestionSeconds,
                "questions" to questions, "createdAt" to System.currentTimeMillis())).await()
            Result.success(ref.id)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun setQuizAvailability(quizId: String, available: Boolean): Result<Unit> {
        return try {
            db.collection("quizzes").document(quizId).update("isAvailable", available).await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun submitQuizSession(session: QuizSession): Result<Unit> {
        if (!NetworkMonitor.isOnline.value) {
            return Result.failure(Exception("Internet connection is required to submit a quiz."))
        }
        return try {
            db.collection("quizSessions").add(mapOf("quizId" to session.quizId,
                "studentId" to session.studentId, "studentName" to session.studentName,
                "answers" to session.answers, "score" to session.score,
                "maxScore" to session.maxScore, "submittedAt" to System.currentTimeMillis(),
                "completed" to true)).await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getQuizSessions(quizId: String): Result<List<QuizSession>> {
        return try {
            val snap = db.collection("quizSessions").whereEqualTo("quizId", quizId).get().await()
            Result.success(snap.documents.map { doc ->
                @Suppress("UNCHECKED_CAST")
                val answers = doc.get("answers") as? Map<String, String> ?: emptyMap()
                QuizSession(id = doc.id, quizId = doc.getString("quizId") ?: "",
                    studentId = doc.getString("studentId") ?: "",
                    studentName = doc.getString("studentName") ?: "",
                    answers = answers, score = doc.getDouble("score") ?: 0.0,
                    maxScore = doc.getDouble("maxScore") ?: 0.0,
                    submittedAt = doc.getLong("submittedAt") ?: 0L,
                    completed = doc.getBoolean("completed") ?: false)
            }.sortedByDescending { it.score })
        } catch (e: Exception) { Result.failure(e) }
    }

    private fun mapQuiz(id: String, data: Map<String, Any>?): Quiz {
        data ?: return Quiz(id = id)
        @Suppress("UNCHECKED_CAST")
        val questions = (data["questions"] as? List<Map<String, Any>>)?.map { q ->
            @Suppress("UNCHECKED_CAST")
            QuizQuestion(id = q["id"] as? String ?: "", text = q["text"] as? String ?: "",
                type = QuestionType.from(q["type"] as? String ?: ""),
                options = q["options"] as? List<String> ?: emptyList(),
                correctAnswer = q["correctAnswer"] as? String ?: "")
        } ?: emptyList()
        return Quiz(id = id, title = data["title"] as? String ?: "",
            subjectId = data["subjectId"] as? String ?: "",
            subjectName = data["subjectName"] as? String ?: "",
            sectionId = data["sectionId"] as? String ?: "",
            teacherId = data["teacherId"] as? String ?: "",
            isAvailable = data["isAvailable"] as? Boolean ?: false,
            timerMode = TimerMode.from(data["timerMode"] as? String ?: ""),
            totalTimeSeconds = (data["totalTimeSeconds"] as? Long ?: 1800L).toInt(),
            perQuestionSeconds = (data["perQuestionSeconds"] as? Long ?: 60L).toInt(),
            createdAt = data["createdAt"] as? Long ?: 0L, questions = questions)
    }
}

