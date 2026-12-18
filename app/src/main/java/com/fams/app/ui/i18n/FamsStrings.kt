package com.fams.app.ui.i18n

import android.content.Context
import androidx.compose.runtime.compositionLocalOf

enum class AppLanguage(val code: String, val label: String) {
    ENGLISH("en", "English"),
    AMHARIC("am", "አማርኛ");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            values().firstOrNull { it.code == code } ?: ENGLISH
    }
}

enum class FontScaleOption(val factor: Float) {
    NORMAL(1.0f),
    LARGE(1.15f),
    EXTRA_LARGE(1.30f);

    companion object {
        fun fromName(name: String?): FontScaleOption =
            values().firstOrNull { it.name == name } ?: NORMAL
    }
}

data class FamsStrings(
    val appFullName: String,
    val signIn: String,
    val signOut: String,
    val email: String,
    val password: String,
    val home: String,
    val classes: String,
    val schedule: String,
    val chat: String,
    val profile: String,
    val settings: String,
    val users: String,
    val sections: String,
    val attendance: String,
    val courses: String,
    val notifications: String,
    val darkMode: String,
    val accessibilityAndLanguage: String,
    val language: String,
    val textSize: String,
    val sizeNormal: String,
    val sizeLarge: String,
    val sizeExtraLarge: String,
    val todaysClasses: String,
    val pending: String,
    val gpaLabel: String,
    val subjectPerformance: String,
    val exportPdf: String,
    val qrCheckIn: String,
    val assessmentStatus: String,
    val atRiskStudents: String,
    val student: String,
    val teacher: String,
    val classRep: String,
    val coordinator: String,
    val offlineBanner: String
)

val EnglishStrings = FamsStrings(
    appFullName = "Freshman Academic Management System",
    signIn = "Sign In",
    signOut = "Sign Out",
    email = "Email",
    password = "Password",
    home = "Home",
    classes = "Classes",
    schedule = "Schedule",
    chat = "Chat",
    profile = "Profile",
    settings = "Settings",
    users = "Users",
    sections = "Sections",
    attendance = "Attendance",
    courses = "Courses",
    notifications = "Notifications",
    darkMode = "Dark Mode",
    accessibilityAndLanguage = "Accessibility & Language",
    language = "Language",
    textSize = "Text Size",
    sizeNormal = "Normal",
    sizeLarge = "Large",
    sizeExtraLarge = "Extra Large",
    todaysClasses = "Today's Classes",
    pending = "Pending",
    gpaLabel = "GPA (4.0)",
    subjectPerformance = "Subject Performance",
    exportPdf = "Export PDF",
    qrCheckIn = "QR Check-In",
    assessmentStatus = "Assessment & Deadline Status",
    atRiskStudents = "At-Risk Students",
    student = "Student",
    teacher = "Teacher",
    classRep = "Class Rep",
    coordinator = "Coordinator",
    offlineBanner = "Offline mode — showing cached data. Changes sync when online."
)

val AmharicStrings = FamsStrings(
    appFullName = "የፍሬሽማን ትምህርት አስተዳደር ስርዓት",
    signIn = "ግባ",
    signOut = "ውጣ",
    email = "ኢሜይል",
    password = "የይለፍ ቃል",
    home = "መነሻ",
    classes = "ክፍሎች",
    schedule = "መርሃ ግብር",
    chat = "መልእክት",
    profile = "መገለጫ",
    settings = "ቅንብሮች",
    users = "ተጠቃሚዎች",
    sections = "ክፍል ክፍፍል",
    attendance = "መገኘት",
    courses = "ትምህርቶች",
    notifications = "ማሳወቂያዎች",
    darkMode = "ጨለማ ገጽታ",
    accessibilityAndLanguage = "ተደራሽነት እና ቋንቋ",
    language = "ቋንቋ",
    textSize = "የጽሑፍ መጠን",
    sizeNormal = "መደበኛ",
    sizeLarge = "ትልቅ",
    sizeExtraLarge = "በጣም ትልቅ",
    todaysClasses = "የዛሬ ክፍሎች",
    pending = "በመጠባበቅ ላይ",
    gpaLabel = "GPA (4.0)",
    subjectPerformance = "የትምህርት አፈጻጸም",
    exportPdf = "PDF አውርድ",
    qrCheckIn = "QR መገኘት",
    assessmentStatus = "የፈተና እና የጊዜ ገደብ ሁኔታ",
    atRiskStudents = "በአደጋ ላይ ያሉ ተማሪዎች",
    student = "ተማሪ",
    teacher = "መምህር",
    classRep = "የክፍል ተወካይ",
    coordinator = "አስተባባሪ",
    offlineBanner = "ከመስመር ውጭ — የተቀመጠ መረጃ እየታየ ነው። ኢንተርኔት ሲኖር ይመሳሰላል።"
)

fun stringsFor(language: AppLanguage): FamsStrings = when (language) {
    AppLanguage.ENGLISH -> EnglishStrings
    AppLanguage.AMHARIC -> AmharicStrings
}

data class AppSettingsController(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val fontScale: FontScaleOption = FontScaleOption.NORMAL,
    val onLanguageChange: (AppLanguage) -> Unit = {},
    val onFontScaleChange: (FontScaleOption) -> Unit = {}
)

val LocalAppStrings = compositionLocalOf { EnglishStrings }
val LocalAppSettings = compositionLocalOf { AppSettingsController() }

object AppPreferencesManager {
    private const val PREFS_NAME = "fams_accessibility_prefs"
    private const val KEY_LANG = "app_language"
    private const val KEY_FONT_SCALE = "app_font_scale"

    fun loadLanguage(context: Context): AppLanguage {
        val code = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANG, AppLanguage.ENGLISH.code)
        return AppLanguage.fromCode(code)
    }

    fun saveLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_LANG, language.code).apply()
    }

    fun loadFontScale(context: Context): FontScaleOption {
        val name = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FONT_SCALE, FontScaleOption.NORMAL.name)
        return FontScaleOption.fromName(name)
    }

    fun saveFontScale(context: Context, option: FontScaleOption) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_FONT_SCALE, option.name).apply()
    }
}
