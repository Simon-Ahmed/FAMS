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

        return try {
            val payload = hashMapOf(
                "fullName" to trimmedName,
                "email" to normalizedEmail,
                "phone" to trimmedPhone,
                "role" to role.value,
                "studentId" to trimmedStudentId,
                "teacherId" to trimmedTeacherId,
                "specialization" to trimmedSpec,
                "sectionId" to trimmedSection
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
                    sectionId = trimmedSection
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
        sectionId: String
    ): Result<String> {
        return try {
            val tempPassword = generateTemporaryPassword()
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
            val secondaryAuth = FirebaseAuth.getInstance(secondaryApp)
            val uid = try {
                val authResult = secondaryAuth
                    .createUserWithEmailAndPassword(email, tempPassword)
                    .await()
                authResult.user?.uid ?: throw Exception("Failed to create Auth user.")
            } finally {
                secondaryAuth.signOut()
            }

            val userDoc = hashMapOf(
                "uid" to uid,
                "fullName" to fullName,
                "email" to email,
                "phone" to phone,
                "role" to role.value,
                "studentId" to studentId,
                "teacherId" to teacherId,
                "specialization" to specialization,
                "sectionId" to sectionId,
                "mustChangePassword" to true,
                "createdAt" to FieldValue.serverTimestamp()
            )
            firestore.collection("users").document(uid).set(userDoc).await()
            Result.success(tempPassword)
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
            firestore.collection("users").document(uid)
                .update("sectionId", sectionId).await()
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
            mustChangePassword = data["mustChangePassword"] as? Boolean ?: false
        )
    }
}
