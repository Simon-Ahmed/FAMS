package com.fams.app.data.repository

import com.fams.app.data.offline.NetworkMonitor
import com.fams.app.di.FirebaseModule
import com.fams.app.domain.model.User
import com.fams.app.domain.model.UserRole
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.security.SecureRandom

class UserRepository(
    private val firestore: FirebaseFirestore = FirebaseModule.firestore,
    private val functions: FirebaseFunctions = FirebaseModule.functions
) {

    suspend fun getAllStudents(): Result<List<User>> {
        return try {
            val snapshot = firestore.collection("users").get().await()
            val users = snapshot.documents.mapNotNull { mapDocToUser(it.id, it.data) }
                .filter { it.role == UserRole.STUDENT || it.role == UserRole.CLASS_REP }
            Result.success(users.sortedBy { it.fullName })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun getAllTeachers(): Result<List<User>> {
        return try {
            val snapshot = firestore.collection("users").get().await()
            val users = snapshot.documents.mapNotNull { mapDocToUser(it.id, it.data) }
                .filter { it.role == UserRole.TEACHER }
            Result.success(users.sortedBy { it.fullName })
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun createUser(
        fullName: String,
        email: String,
        phone: String,
        role: UserRole,
        studentId: String = "",
        teacherId: String = "",
        specialization: String = "",
        sectionId: String = ""
    ): Result<String> {
        if (!NetworkMonitor.isOnline.value) {
            return Result.failure(Exception("Internet connection is required for user registration."))
        }
        val normalizedEmail = email.trim().lowercase()
        val trimmedName = fullName.trim()
        val trimmedPhone = phone.trim()
        val trimmedStudentId = studentId.trim()
        val trimmedTeacherId = teacherId.trim()
        val trimmedSpec = specialization.trim()
        val trimmedSection = sectionId.trim()
        var activePeriodId = ""
        var streamId = ""

        return try {
            activePeriodId = firestore.collection("config")
                .document("academicPeriod").get().await()
                .getString("activePeriodId").orEmpty()
            streamId = if (role == UserRole.STUDENT && trimmedSection.isNotBlank()) {
                firestore.collection("sections").document(trimmedSection).get().await()
                    .getString("streamId").orEmpty()
            } else {
                ""
            }
            val payload = hashMapOf(
                "fullName" to trimmedName,
                "email" to normalizedEmail,
                "phone" to trimmedPhone,
                "role" to role.value,
                "studentId" to trimmedStudentId,
                "teacherId" to trimmedTeacherId,
                "specialization" to trimmedSpec,
                "sectionId" to trimmedSection,
                "academicPeriodId" to activePeriodId,
                "streamId" to streamId
            )
            val result = functions
                .getHttpsCallable("createUserAccount")
                .call(payload)
                .await()

            val data = result.getData() as? Map<*, *>
            val tempPassword = data?.get("temporaryPassword") as? String
                ?: return Result.failure(Exception("Temporary password was not returned by server."))
            Result.success(tempPassword)
        } catch (e: FirebaseFunctionsException) {
            if (e.code == FirebaseFunctionsException.Code.NOT_FOUND ||
                e.code == FirebaseFunctionsException.Code.UNIMPLEMENTED
            ) {
                createUserViaSecondaryApp(
                    fullName = trimmedName,
                    email = normalizedEmail,
                    phone = trimmedPhone,
                    role = role,
                    studentId = trimmedStudentId,
                    teacherId = trimmedTeacherId,
                    specialization = trimmedSpec,
                    sectionId = trimmedSection,
                    academicPeriodId = activePeriodId,
                    streamId = streamId
                )
            } else {
                Result.failure(e)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Spark-plan fallback when Cloud Functions are not deployed:
     * creates the Auth user on a secondary FirebaseApp so the coordinator stays signed in,
     * then writes the Firestore profile document.
     */
    private suspend fun createUserViaSecondaryApp(
        fullName: String,
        email: String,
        phone: String,
        role: UserRole,
        studentId: String,
        teacherId: String,
        specialization: String,
        sectionId: String,
        academicPeriodId: String,
        streamId: String
    ): Result<String> {
        var secondaryAuth: FirebaseAuth? = null
        var temporaryPassword = ""
        var authUserCreated = false
        return try {
            validateProvisioningReadiness(role, sectionId).getOrElse {
                return Result.failure(it)
            }
            val identifier = if (role == UserRole.STUDENT) studentId else teacherId
            ensureIdentifierAvailable(role, identifier)
            temporaryPassword = generateTemporaryPassword()
            val primaryApp = FirebaseApp.getInstance()
            val secondaryApp = try {
                FirebaseApp.getInstance("ProvisioningApp")
            } catch (_: IllegalStateException) {
                FirebaseApp.initializeApp(
                    primaryApp.applicationContext,
                    primaryApp.options,
                    "ProvisioningApp"
                )
            }
            val auth = FirebaseAuth.getInstance(secondaryApp)
            secondaryAuth = auth
            val uid = try {
                val authResult = auth
                    .createUserWithEmailAndPassword(email, temporaryPassword)
                    .await()
                authUserCreated = true
                authResult.user?.uid ?: throw Exception("Failed to create Auth user.")
            } finally {
                auth.signOut()
            }

            val studentIdKey = if (
                role == UserRole.STUDENT && studentId.isNotBlank()
            ) {
                identifierKey(studentId)
            } else {
                ""
            }
            val teacherIdKey = if (
                role == UserRole.TEACHER && teacherId.isNotBlank()
            ) {
                identifierKey(teacherId)
            } else {
                ""
            }
            val userDoc = hashMapOf(
                "uid" to uid,
                "fullName" to fullName,
                "email" to email,
                "phone" to phone,
                "role" to role.value,
                "studentId" to studentId,
                "studentIdKey" to studentIdKey,
                "teacherId" to teacherId,
                "teacherIdKey" to teacherIdKey,
                "specialization" to specialization,
                "sectionId" to sectionId,
                "academicPeriodId" to academicPeriodId,
                "streamId" to streamId,
                "mustChangePassword" to true,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val userRef = firestore.collection("users").document(uid)
            val reservationRef = when {
                studentIdKey.isNotBlank() ->
                    firestore.collection("studentIdRegistry").document(studentIdKey)
                teacherIdKey.isNotBlank() ->
                    firestore.collection("teacherIdRegistry").document(teacherIdKey)
                else -> null
            }
            val reservation = when {
                studentIdKey.isNotBlank() -> mapOf(
                    "uid" to uid,
                    "studentId" to studentId,
                    "normalizedIdentifier" to normalizeIdentifier(studentId),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                teacherIdKey.isNotBlank() -> mapOf(
                    "uid" to uid,
                    "teacherId" to teacherId,
                    "normalizedIdentifier" to normalizeIdentifier(teacherId),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                else -> null
            }

            firestore.runTransaction { transaction ->
                if (reservationRef != null && reservation != null) {
                    if (transaction.get(reservationRef).exists()) {
                        val label = if (studentIdKey.isNotBlank()) "Student ID" else "Teacher ID"
                        throw IllegalArgumentException("$label is already in use.")
                    }
                    transaction.set(reservationRef, reservation)
                }
                transaction.set(userRef, userDoc)
            }.await()
            Result.success(temporaryPassword)
        } catch (e: Exception) {
            var cleanupFailure: Exception? = null
            if (authUserCreated) {
                try {
                    val auth = requireNotNull(secondaryAuth)
                    auth.signInWithEmailAndPassword(email, temporaryPassword).await()
                    val createdUser = auth.currentUser
                        ?: throw IllegalStateException("Temporary Auth user could not be signed in.")
                    createdUser.delete().await()
                } catch (cleanupError: Exception) {
                    cleanupFailure = cleanupError
                } finally {
                    secondaryAuth?.signOut()
                }
            }
            if (cleanupFailure != null) {
                Result.failure(
                    IllegalStateException(
                        "Profile creation failed and the temporary Auth account could not be removed: " +
                            cleanupFailure.message,
                        e
                    )
                )
            } else {
                Result.failure(e)
            }
        }
    }

    private suspend fun ensureIdentifierAvailable(role: UserRole, identifier: String) {
        val normalizedIdentifier = normalizeIdentifier(identifier)
        if (normalizedIdentifier.isBlank()) return

        val query = when (role) {
            UserRole.STUDENT -> firestore.collection("users")
                .whereIn("role", listOf(UserRole.STUDENT.value, UserRole.CLASS_REP.value))
            UserRole.TEACHER -> firestore.collection("users")
                .whereEqualTo("role", UserRole.TEACHER.value)
            else -> return
        }
        val field = if (role == UserRole.STUDENT) "studentId" else "teacherId"
        val alreadyUsed = query.get().await().documents.any { document ->
            normalizeIdentifier(document.getString(field).orEmpty()) == normalizedIdentifier
        }
        if (alreadyUsed) {
            val label = if (role == UserRole.STUDENT) "Student ID" else "Teacher ID"
            throw IllegalArgumentException("$label is already in use.")
        }
    }

    private fun normalizeIdentifier(identifier: String): String =
        identifier.trim().lowercase()

    private fun identifierKey(identifier: String): String {
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest(normalizeIdentifier(identifier).toByteArray(Charsets.UTF_8))
        val hexDigits = "0123456789abcdef"
        return buildString(bytes.size * 2) {
            bytes.forEach { byte ->
                val value = byte.toInt() and 0xff
                append(hexDigits[value ushr 4])
                append(hexDigits[value and 0x0f])
            }
        }
    }

    private suspend fun validateProvisioningReadiness(
        role: UserRole,
        sectionId: String
    ): Result<Unit> {
        return try {
            val activePeriodConfig = firestore.collection("config")
                .document("academicPeriod").get().await()
            val activePeriodId = activePeriodConfig.getString("activePeriodId")
            if (activePeriodId.isNullOrBlank()) {
                return Result.failure(
                    Exception("Create and activate an academic year and term before provisioning accounts.")
                )
            }
            val activePeriod = firestore.collection("academicPeriods")
                .document(activePeriodId).get().await()
            if (!activePeriod.exists() || activePeriod.getBoolean("isActive") != true) {
                return Result.failure(
                    Exception("Create and activate an academic year and term before provisioning accounts.")
                )
            }

            val legacyPeriodId = activePeriodConfig.getString("legacyAcademicPeriodId")
            val allSections = firestore.collection("sections").get().await()
            val sections = allSections.documents.filter { section ->
                val sectionPeriodId = section.getString("academicPeriodId")
                sectionPeriodId == activePeriodId ||
                    (sectionPeriodId.isNullOrBlank() && legacyPeriodId == activePeriodId)
            }
            if (sections.isEmpty()) {
                return Result.failure(Exception("Create at least one section before provisioning accounts."))
            }
            val streams = firestore.collection("academicStreams")
                .whereEqualTo("academicPeriodId", activePeriodId)
                .get().await()
            if (streams.isEmpty) {
                return Result.failure(Exception("Create at least one stream for the active term first."))
            }

            val subjects = firestore.collection("subjects").get().await()
            if (subjects.isEmpty) {
                return Result.failure(Exception("Add at least one course before provisioning accounts."))
            }

            if (role == UserRole.STUDENT) {
                val selectedSection = sections.firstOrNull { it.id == sectionId }
                if (sectionId.isBlank() || selectedSection == null) {
                    return Result.failure(Exception("Select a valid section to enroll the student."))
                }
                val sectionPeriodId = selectedSection.getString("academicPeriodId")
                val legacySection = sectionPeriodId.isNullOrBlank() &&
                    legacyPeriodId == activePeriodId
                val sectionStreamId = selectedSection.getString("streamId")
                if (!legacySection &&
                    (sectionStreamId.isNullOrBlank() ||
                        streams.documents.none { it.id == sectionStreamId })
                ) {
                    return Result.failure(
                        Exception("The selected section must belong to a stream in the active term.")
                    )
                }

                val teachers = firestore.collection("users")
                    .whereEqualTo("role", UserRole.TEACHER.value)
                    .get().await()
                val teacherIds = teachers.documents.map { it.id }.toSet()
                val assignments = firestore.collection("teacherSubjects").get().await()
                val assignedSubjectIds = assignments.documents
                    .filter { document ->
                        val assignmentPeriodId = document.getString("academicPeriodId")
                        val matchesPeriod = assignmentPeriodId == activePeriodId ||
                            (assignmentPeriodId.isNullOrBlank() &&
                                legacyPeriodId == activePeriodId)
                        matchesPeriod && document.getString("teacherId") in teacherIds
                    }
                    .mapNotNull { it.getString("subjectId") }
                    .toSet()
                val unassignedSubjects = subjects.documents.filterNot { it.id in assignedSubjectIds }
                if (unassignedSubjects.isNotEmpty()) {
                    val names = unassignedSubjects.map { it.getString("name") ?: it.id }
                    return Result.failure(
                        Exception("Assign at least one teacher to every course before provisioning students: ${names.joinToString()}.")
                    )
                }

                val existingStudents = firestore.collection("users")
                    .whereIn("role", listOf(UserRole.STUDENT.value, UserRole.CLASS_REP.value))
                    .get().await()
                val sectionIds = sections.map { it.id }.toSet()
                val termStudents = existingStudents.documents.filter { student ->
                    val studentPeriodId = student.getString("academicPeriodId")
                    studentPeriodId == activePeriodId ||
                        (studentPeriodId.isNullOrBlank() && legacyPeriodId == activePeriodId)
                }
                val unassignedStudents = termStudents.filter {
                    it.getString("sectionId") !in sectionIds
                }
                if (unassignedStudents.isNotEmpty()) {
                    return Result.failure(
                        Exception("Assign all existing students to valid sections before provisioning more accounts.")
                    )
                }
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun generateTemporaryPassword(): String {
        val upper = "ABCDEFGHJKLMNPQRSTUVWXYZ"
        val lower = "abcdefghijkmnopqrstuvwxyz"
        val digits = "23456789"
        val symbols = "!@#$%&*?"
        val all = upper + lower + digits + symbols
        val rng = SecureRandom()
        val chars = mutableListOf(
            upper[rng.nextInt(upper.length)],
            lower[rng.nextInt(lower.length)],
            digits[rng.nextInt(digits.length)],
            symbols[rng.nextInt(symbols.length)]
        )
        repeat(8) { chars.add(all[rng.nextInt(all.length)]) }
        chars.shuffle(rng)
        return chars.joinToString("")
    }

    suspend fun deleteUser(uid: String): Result<Unit> {
        return try {
            val userRef = firestore.collection("users").document(uid)
            firestore.runTransaction { transaction ->
                val userSnapshot = transaction.get(userRef)
                if (!userSnapshot.exists()) return@runTransaction true

                val studentKey = userSnapshot.getString("studentIdKey").orEmpty()
                val teacherKey = userSnapshot.getString("teacherIdKey").orEmpty()
                val studentReservationRef = studentKey.takeIf { it.isNotBlank() }?.let {
                    firestore.collection("studentIdRegistry").document(it)
                }
                val teacherReservationRef = teacherKey.takeIf { it.isNotBlank() }?.let {
                    firestore.collection("teacherIdRegistry").document(it)
                }
                val studentReservation = studentReservationRef?.let(transaction::get)
                val teacherReservation = teacherReservationRef?.let(transaction::get)

                if (studentReservation?.exists() == true &&
                    studentReservation.getString("uid") != uid
                ) {
                    throw IllegalStateException("Student ID reservation does not match the user.")
                }
                if (teacherReservation?.exists() == true &&
                    teacherReservation.getString("uid") != uid
                ) {
                    throw IllegalStateException("Teacher ID reservation does not match the user.")
                }

                if (studentReservation?.exists() == true) {
                    transaction.delete(requireNotNull(studentReservationRef))
                }
                if (teacherReservation?.exists() == true) {
                    transaction.delete(requireNotNull(teacherReservationRef))
                }
                transaction.delete(userRef)
                true
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun promoteToClassRep(uid: String): Result<Unit> {
        if (!NetworkMonitor.isOnline.value) {
            return Result.failure(Exception("Internet connection is required for role changes."))
        }
        return try {
            firestore.collection("users").document(uid)
                .update("role", UserRole.CLASS_REP.value).await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun demoteToStudent(uid: String): Result<Unit> {
        if (!NetworkMonitor.isOnline.value) {
            return Result.failure(Exception("Internet connection is required for role changes."))
        }
        return try {
            firestore.collection("users").document(uid)
                .update("role", UserRole.STUDENT.value).await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun moveStudentToSection(uid: String, sectionId: String): Result<Unit> {
        if (!NetworkMonitor.isOnline.value) {
            return Result.failure(Exception("Internet connection is required to move sections."))
        }
        return try {
            val section = firestore.collection("sections").document(sectionId).get().await()
            if (!section.exists()) {
                return Result.failure(IllegalArgumentException("The selected section no longer exists."))
            }
            val periodConfig = firestore.collection("config")
                .document("academicPeriod").get().await()
            val activePeriodId = periodConfig.getString("activePeriodId")
            val sectionPeriodId = section.getString("academicPeriodId")
            val isCurrentPeriodSection = sectionPeriodId == activePeriodId ||
                (sectionPeriodId.isNullOrBlank() &&
                    periodConfig.getString("legacyAcademicPeriodId") == activePeriodId)
            if (!isCurrentPeriodSection) {
                return Result.failure(
                    IllegalArgumentException("Select a section from the active academic term.")
                )
            }
            firestore.collection("users").document(uid)
                .update(
                    mapOf(
                        "sectionId" to sectionId,
                        "academicPeriodId" to section.getString("academicPeriodId").orEmpty(),
                        "streamId" to section.getString("streamId").orEmpty()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    fun mapDocToUser(id: String, data: Map<String, Any>?): User? {
        data ?: return null
        return User(
            uid = id,
            fullName = data["fullName"] as? String ?: "",
            email = data["email"] as? String ?: "",
            phone = data["phone"] as? String ?: "",
            role = when (data["role"] as? String) {
                "coordinator" -> UserRole.COORDINATOR
                "teacher" -> UserRole.TEACHER
                "class_rep" -> UserRole.CLASS_REP
                else -> UserRole.STUDENT
            },
            sectionId = data["sectionId"] as? String ?: "",
            specialization = data["specialization"] as? String ?: "",
            studentId = data["studentId"] as? String ?: "",
            teacherId = data["teacherId"] as? String ?: "",
            mustChangePassword = data["mustChangePassword"] as? Boolean ?: false,
            academicPeriodId = data["academicPeriodId"] as? String ?: "",
            streamId = data["streamId"] as? String ?: ""
        )
    }
}
