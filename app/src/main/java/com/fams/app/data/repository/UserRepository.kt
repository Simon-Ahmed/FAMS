package com.fams.app.data.repository

import com.fams.app.di.FirebaseModule
import com.fams.app.domain.model.User
import com.fams.app.domain.model.UserRole
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.tasks.await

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
        return try {
            val payload = hashMapOf(
                "fullName" to fullName.trim(),
                "email" to email.trim().lowercase(),
                "phone" to phone.trim(),
                "role" to role.value,
                "studentId" to studentId.trim(),
                "teacherId" to teacherId.trim(),
                "specialization" to specialization.trim(),
                "sectionId" to sectionId.trim()
            )
            val result = functions
                .getHttpsCallable("createUserAccount")
                .call(payload)
                .await()

            val data = result.getData() as? Map<*, *>
            val tempPassword = data?.get("temporaryPassword") as? String
                ?: return Result.failure(Exception("Temporary password was not returned by server."))
            Result.success(tempPassword)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun promoteToClassRep(uid: String): Result<Unit> {
        return try {
            firestore.collection("users").document(uid)
                .update("role", UserRole.CLASS_REP.value).await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun demoteToStudent(uid: String): Result<Unit> {
        return try {
            firestore.collection("users").document(uid)
                .update("role", UserRole.STUDENT.value).await()
            Result.success(Unit)
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun moveStudentToSection(uid: String, sectionId: String): Result<Unit> {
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
