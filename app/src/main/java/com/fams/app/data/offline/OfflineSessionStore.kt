package com.fams.app.data.offline

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import com.fams.app.domain.model.User
import com.fams.app.domain.model.UserRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Caches the authenticated user's profile and salted password hash locally
 * so previously signed-in users can log in and view cached data while offline.
 */
object OfflineSessionStore {
    private const val PREFS_NAME = "fams_offline_session"
    private const val KEY_UID = "uid"
    private const val KEY_FULL_NAME = "fullName"
    private const val KEY_EMAIL = "email"
    private const val KEY_PHONE = "phone"
    private const val KEY_ROLE = "role"
    private const val KEY_SECTION_ID = "sectionId"
    private const val KEY_SPECIALIZATION = "specialization"
    private const val KEY_STUDENT_ID = "studentId"
    private const val KEY_TEACHER_ID = "teacherId"
    private const val KEY_MUST_CHANGE_PW = "mustChangePassword"
    private const val KEY_SALT = "salt"
    private const val KEY_PW_HASH = "pwHash"

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _activeOfflineUser = MutableStateFlow<User?>(null)
    val activeOfflineUserFlow: StateFlow<User?> = _activeOfflineUser.asStateFlow()

    val activeOfflineUser: User?
        get() = _activeOfflineUser.value

    fun init(context: Context) {
        if (prefs == null) {
            prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    fun saveUserAndCredential(user: User, password: String) {
        _activeOfflineUser.value = user
        val p = prefs ?: return
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hash = hashPassword(user.email.trim().lowercase(), password, saltB64)

        p.edit()
            .putString(KEY_UID, user.uid)
            .putString(KEY_FULL_NAME, user.fullName)
            .putString(KEY_EMAIL, user.email.trim().lowercase())
            .putString(KEY_PHONE, user.phone)
            .putString(KEY_ROLE, user.role.value)
            .putString(KEY_SECTION_ID, user.sectionId)
            .putString(KEY_SPECIALIZATION, user.specialization)
            .putString(KEY_STUDENT_ID, user.studentId)
            .putString(KEY_TEACHER_ID, user.teacherId)
            .putBoolean(KEY_MUST_CHANGE_PW, user.mustChangePassword)
            .putString(KEY_SALT, saltB64)
            .putString(KEY_PW_HASH, hash)
            .apply()
    }

    fun saveProfileOnly(user: User) {
        val p = prefs ?: return
        p.edit()
            .putString(KEY_UID, user.uid)
            .putString(KEY_FULL_NAME, user.fullName)
            .putString(KEY_EMAIL, user.email.trim().lowercase())
            .putString(KEY_PHONE, user.phone)
            .putString(KEY_ROLE, user.role.value)
            .putString(KEY_SECTION_ID, user.sectionId)
            .putString(KEY_SPECIALIZATION, user.specialization)
            .putString(KEY_STUDENT_ID, user.studentId)
            .putString(KEY_TEACHER_ID, user.teacherId)
            .putBoolean(KEY_MUST_CHANGE_PW, user.mustChangePassword)
            .apply()
    }

    fun verifyOfflineLogin(email: String, password: String): User? {
        val p = prefs ?: return null
        val savedEmail = p.getString(KEY_EMAIL, null) ?: return null
        val salt = p.getString(KEY_SALT, null) ?: return null
        val savedHash = p.getString(KEY_PW_HASH, null) ?: return null

        val normalizedEmail = email.trim().lowercase()
        if (normalizedEmail != savedEmail) return null

        val candidateHash = hashPassword(normalizedEmail, password, salt)
        if (!MessageDigest.isEqual(candidateHash.toByteArray(), savedHash.toByteArray())) {
            return null
        }

        val user = loadCachedUser() ?: return null
        _activeOfflineUser.value = user
        return user
    }

    fun getCachedUser(uid: String? = null): User? {
        val user = loadCachedUser() ?: return null
        return if (uid == null || user.uid == uid) user else null
    }

    fun clearActiveOfflineUser() {
        _activeOfflineUser.value = null
    }

    private fun loadCachedUser(): User? {
        val p = prefs ?: return null
        val uid = p.getString(KEY_UID, null) ?: return null
        val roleStr = p.getString(KEY_ROLE, null) ?: return null
        return User(
            uid = uid,
            fullName = p.getString(KEY_FULL_NAME, "") ?: "",
            email = p.getString(KEY_EMAIL, "") ?: "",
            phone = p.getString(KEY_PHONE, "") ?: "",
            role = UserRole.fromString(roleStr),
            sectionId = p.getString(KEY_SECTION_ID, "") ?: "",
            specialization = p.getString(KEY_SPECIALIZATION, "") ?: "",
            studentId = p.getString(KEY_STUDENT_ID, "") ?: "",
            teacherId = p.getString(KEY_TEACHER_ID, "") ?: "",
            mustChangePassword = p.getBoolean(KEY_MUST_CHANGE_PW, false)
        )
    }

    private fun hashPassword(email: String, password: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$salt:$email:$password".toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}
