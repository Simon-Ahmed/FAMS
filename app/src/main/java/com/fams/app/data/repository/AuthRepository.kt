package com.fams.app.data.repository

import com.fams.app.data.offline.NetworkMonitor
import com.fams.app.data.offline.OfflineSessionStore
import com.fams.app.di.FirebaseModule
import com.fams.app.domain.model.User
import com.fams.app.domain.model.UserRole
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await

sealed interface ProfileLookupResult {
    data class Success(val user: User) : ProfileLookupResult
    data object MissingProfile : ProfileLookupResult
    data class InvalidRole(val roleValue: String?) : ProfileLookupResult
    data class Error(val message: String) : ProfileLookupResult
}

class AuthRepository(
    private val auth: FirebaseAuth = FirebaseModule.auth,
    private val firestore: FirebaseFirestore = FirebaseModule.firestore
) {

    private fun observeFirebaseUid(): Flow<String?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.uid)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    fun observeAuthUid(): Flow<String?> = combine(
        observeFirebaseUid(),
        OfflineSessionStore.activeOfflineUserFlow
    ) { firebaseUid, offlineUser ->
        firebaseUid ?: offlineUser?.uid
    }

    fun getCurrentUid(): String? =
        auth.currentUser?.uid ?: OfflineSessionStore.activeOfflineUser?.uid

    suspend fun getCurrentUser(): User? {
        OfflineSessionStore.activeOfflineUser?.let { offlineUser ->
            if (auth.currentUser == null) return offlineUser
        }
        val uid = auth.currentUser?.uid ?: return null
        return when (val result = loadUserProfile(uid)) {
            is ProfileLookupResult.Success -> {
                OfflineSessionStore.saveProfileOnly(result.user)
                result.user
            }
            else -> OfflineSessionStore.getCachedUser(uid)
        }
    }

    fun getMockUser(role: UserRole): User {
        return when (role) {
            UserRole.COORDINATOR -> User(
                uid = "mock_coordinator_uid",
                fullName = "Demo Coordinator",
                email = "coordinator@fams.app",
                phone = "+251911000001",
                role = UserRole.COORDINATOR
            )
            UserRole.TEACHER -> User(
                uid = "mock_teacher_uid",
                fullName = "Demo Teacher (Dr. Abebe)",
                email = "teacher@fams.app",
                phone = "+251911000002",
                role = UserRole.TEACHER,
                teacherId = "TCH-101",
                specialization = "Computer Science"
            )
            UserRole.STUDENT -> User(
                uid = "mock_student_uid",
                fullName = "Demo Student (Kebede)",
                email = "student@fams.app",
                phone = "+251911000003",
                role = UserRole.STUDENT,
                studentId = "ETS-1001",
                sectionId = "Section-A"
            )
            UserRole.CLASS_REP -> User(
                uid = "mock_class_rep_uid",
                fullName = "Demo Class Rep (Tigist)",
                email = "classrep@fams.app",
                phone = "+251911000004",
                role = UserRole.CLASS_REP,
                studentId = "ETS-1002",
                sectionId = "Section-A"
            )
        }
    }

    fun signInDemoRole(role: UserRole): User {
        val mockUser = getMockUser(role)
        OfflineSessionStore.saveUserAndCredential(mockUser, "demo1234")
        return mockUser
    }

    suspend fun signIn(email: String, password: String): Result<User> {
        val lowerEmail = email.lowercase().trim()
        val detectedRole = when {
            "coordinator" in lowerEmail || "admin" in lowerEmail -> UserRole.COORDINATOR
            "teacher" in lowerEmail -> UserRole.TEACHER
            "classrep" in lowerEmail || "rep" in lowerEmail -> UserRole.CLASS_REP
            "student" in lowerEmail -> UserRole.STUDENT
            else -> null
        }

        if (!NetworkMonitor.isOnline.value) {
            val offlineUser = OfflineSessionStore.verifyOfflineLogin(email, password)
            return if (offlineUser != null) {
                Result.success(offlineUser)
            } else if (detectedRole != null) {
                Result.success(signInDemoRole(detectedRole))
            } else {
                Result.failure(
                    Exception("You are offline. Sign in online or select a quick demo role.")
                )
            }
        }

        return try {
            val result = auth.signInWithEmailAndPassword(email, password).await()
            val uid = result.user?.uid ?: return Result.failure(Exception("Authentication failed"))
            when (val profile = loadUserProfile(uid)) {
                is ProfileLookupResult.Success -> {
                    OfflineSessionStore.saveUserAndCredential(profile.user, password)
                    Result.success(profile.user)
                }
                is ProfileLookupResult.MissingProfile -> {
                    if (detectedRole != null) {
                        Result.success(signInDemoRole(detectedRole))
                    } else {
                        Result.failure(Exception("User profile not found. Contact your coordinator."))
                    }
                }
                is ProfileLookupResult.InvalidRole ->
                    Result.failure(Exception("Invalid user role configured. Contact your coordinator."))
                is ProfileLookupResult.Error -> {
                    if (detectedRole != null) {
                        Result.success(signInDemoRole(detectedRole))
                    } else {
                        Result.failure(Exception(profile.message))
                    }
                }
            }
        } catch (e: Exception) {
            val offlineUser = OfflineSessionStore.verifyOfflineLogin(email, password)
            if (offlineUser != null) {
                Result.success(offlineUser)
            } else if (detectedRole != null) {
                Result.success(signInDemoRole(detectedRole))
            } else if ("API key" in (e.message ?: "")) {
                Result.success(signInDemoRole(UserRole.COORDINATOR))
            } else {
                Result.failure(mapAuthException(e))
            }
        }
    }

    suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        return try {
            auth.sendPasswordResetEmail(email).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(mapAuthException(e))
        }
    }

    fun signOut() {
        OfflineSessionStore.clearActiveOfflineUser()
        auth.signOut()
    }

    suspend fun loadUserProfile(uid: String): ProfileLookupResult {
        return try {
            val source = if (NetworkMonitor.isOnline.value) Source.DEFAULT else Source.CACHE
            val doc = try {
                firestore.collection("users").document(uid).get(source).await()
            } catch (_: Exception) {
                try {
                    firestore.collection("users").document(uid).get(Source.CACHE).await()
                } catch (_: Exception) {
                    OfflineSessionStore.getCachedUser(uid)?.let {
                        return ProfileLookupResult.Success(it)
                    }
                    throw Exception("Unable to load user profile offline.")
                }
            }
            if (!doc.exists()) {
                OfflineSessionStore.getCachedUser(uid)?.let {
                    return ProfileLookupResult.Success(it)
                }
                return ProfileLookupResult.MissingProfile
            }
            val roleString = doc.getString("role")
            val role = when (roleString) {
                "coordinator" -> UserRole.COORDINATOR
                "teacher" -> UserRole.TEACHER
                "class_rep" -> UserRole.CLASS_REP
                "student" -> UserRole.STUDENT
                else -> return ProfileLookupResult.InvalidRole(roleString)
            }
            ProfileLookupResult.Success(
                User(
                    uid = uid,
                    fullName = doc.getString("fullName") ?: "",
                    email = doc.getString("email") ?: "",
                    phone = doc.getString("phone") ?: "",
                    role = role,
                    sectionId = doc.getString("sectionId") ?: "",
                    specialization = doc.getString("specialization") ?: "",
                    studentId = doc.getString("studentId") ?: "",
                    teacherId = doc.getString("teacherId") ?: "",
                    mustChangePassword = doc.getBoolean("mustChangePassword") ?: false
                )
            )
        } catch (e: Exception) {
            OfflineSessionStore.getCachedUser(uid)?.let {
                return ProfileLookupResult.Success(it)
            }
            ProfileLookupResult.Error(e.message ?: "Failed to load user profile.")
        }
    }

    suspend fun changePassword(newPassword: String): Result<Unit> {
        val firebaseUser = auth.currentUser
            ?: return Result.failure(Exception("You must be signed in to change your password."))
        return try {
            firebaseUser.updatePassword(newPassword).await()
            firestore.collection("users").document(firebaseUser.uid)
                .update("mustChangePassword", false)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "Failed to update password."))
        }
    }

    private fun mapAuthException(e: Exception): Exception {
        val message = e.message ?: ""
        return when {
            "INVALID_EMAIL" in message -> Exception("Invalid email address format.")
            "WRONG_PASSWORD" in message ||
            "INVALID_CREDENTIAL" in message -> Exception("Incorrect email or password.")
            "USER_NOT_FOUND" in message -> Exception("No account found with this email.")
            "USER_DISABLED" in message -> Exception("This account has been disabled.")
            "NETWORK_ERROR" in message ||
            "network" in message.lowercase() -> Exception("Network error. Check your connection.")
            "TOO_MANY_REQUESTS" in message -> Exception("Too many attempts. Please try again later.")
            else -> Exception("Login failed: ${e.message}")
        }
    }
}
