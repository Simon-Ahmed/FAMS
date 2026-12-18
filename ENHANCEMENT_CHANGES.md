# FAMS Enhancement Log — Final Presentation Summary

This document tracks all enhancements made to the **Freshman Academic Management System (FAMS)** on top of the baseline codebase, organized by milestone for the final project presentation.

---

## Milestone 1: Security, Authentication & Access Control
**Commits:** `d3e3888`, `22cd49a`, `d2e0dee`  
**Status:** Completed & Verified (Android Emulator + Physical Device over Firebase Local Emulator Suite)

### Problem in Baseline
- User provisioning relied on client-side hacks or lacked a secure server-side flow.
- New accounts did not enforce changing temporary passwords on first login.
- Session state and role routing were not centralized.
- Firestore lacked strict role-based security rules.
- Firebase Emulator host IP was hardcoded, making physical-device testing across machines difficult.

### Enhancements Implemented
1. **Cloud Functions Provisioning (`functions/index.js`)**
   - Added `createUserAccount` callable Cloud Function using Firebase Admin SDK.
   - Enforces coordinator-only authorization, validates role/email, and generates cryptographically random 12-character temporary passwords.
2. **Centralized Session & Forced Password Change**
   - Added `SessionViewModel.kt` to manage authenticated user state and role routing in `FAMSNavGraph.kt`.
   - Added `ChangePasswordScreen.kt` and `mustChangePassword` flag in `User.kt` so newly provisioned users must set their own password before accessing dashboards.
3. **Role-Based Firestore Security Rules (`firestore.rules`)**
   - Enforced strict read/write rules across `users`, `sections`, `subjects`, `rooms`, `timeSlots`, `schedules`, `attendance`, `teacherAttendance`, `materials`, `assignments`, `submissions`, `quizzes`, `quizSessions`, `grades`, `complaints`, `announcements`, `notifications`, `chatThreads`, `notes`, `todos`, and `universityInfo`.
4. **Configurable Emulator & Developer Setup**
   - Made `FIREBASE_EMULATOR_HOST` configurable via `local.properties` (`app/build.gradle.kts`, `FirebaseModule.kt`, `network_security_config.xml`) and documented setup + contributors in `README.md`.

### Key Files Added / Modified
- `functions/index.js`, `functions/package.json`, `firebase.json`, `.firebaserc`
- `firestore.rules`
- `app/src/main/java/com/fams/app/ui/session/SessionViewModel.kt`
- `app/src/main/java/com/fams/app/ui/screens/auth/ChangePasswordScreen.kt`
- `app/src/main/java/com/fams/app/ui/navigation/FAMSNavGraph.kt`, `NavRoutes.kt`
- `app/src/main/java/com/fams/app/data/repository/AuthRepository.kt`, `UserRepository.kt`, `BulkImportRepository.kt`
- `app/src/main/java/com/fams/app/ui/screens/coordinator/BulkImportSheet.kt`, `StudentsTab.kt`, `TeachersTab.kt`, `CoordinatorViewModel.kt`
- `app/src/main/java/com/fams/app/di/FirebaseModule.kt`, `app/build.gradle.kts`, `README.md`

---

## Milestone 2: UI/UX Foundation & Navigation Cleanup
**Commit:** `274e9a4`  
**Status:** Completed & Verified on Physical Android Phone (all 4 roles)

### Problem in Baseline
- Stat cards were duplicated across Student, Teacher, Class Rep, and Coordinator screens with inconsistent styling.
- Navigation bars and quick-action buttons had dead/unwired actions and nested `Scaffold` layouts (causing padding/layout conflicts).
- Notifications lacked a shared bottom-sheet component across dashboards.

### Enhancements Implemented
1. **Shared UI Components**
   - Created `FamsStatCard` (`app/src/main/java/com/fams/app/ui/components/StatCard.kt`) and replaced duplicated stat cards across `StudentScreens.kt`, `TeacherHomeScreen.kt`, `ClassRepScreens.kt`, and `CoordinatorHomeTab.kt`.
   - Created `NotificationsSheet` (`app/src/main/java/com/fams/app/ui/components/NotificationsSheet.kt`) for unified in-app notification viewing across Student, Teacher, and Class Rep dashboards.
2. **Role Navigation & Layout Fixes**
   - **Coordinator (`CoordinatorDashboard.kt`):** Organized into 5 clean bottom navigation tabs (*Home*, *Users*, *Sections*, *Attendance*, *Schedule*).
   - **Schedule (`ScheduleScreen.kt`):** Removed nested `Scaffold` to fix layout/inset issues.
   - **Teacher (`TeacherDashboard.kt`, `TeacherHomeScreen.kt`):** Wired `triggerQuickAction(0..3)` so all 4 Home quick-action buttons navigate directly to their target tabs/flows.
   - **Class Rep (`ClassRepDashboard.kt`):** Exposed `ClassRepCoursesScreen` in navigation.
   - **Student (`StudentDashboard.kt`):** Cleaned up top bar, notifications sheet trigger, and tab navigation.

### Key Files Added / Modified
- `app/src/main/java/com/fams/app/ui/components/StatCard.kt` (new)
- `app/src/main/java/com/fams/app/ui/components/NotificationsSheet.kt` (new)
- `app/src/main/java/com/fams/app/ui/screens/student/StudentDashboard.kt`, `StudentScreens.kt`
- `app/src/main/java/com/fams/app/ui/screens/teacher/TeacherDashboard.kt`, `TeacherHomeScreen.kt`
- `app/src/main/java/com/fams/app/ui/screens/classrep/ClassRepDashboard.kt`, `ClassRepScreens.kt`
- `app/src/main/java/com/fams/app/ui/screens/coordinator/CoordinatorDashboard.kt`, `CoordinatorHomeTab.kt`

---

## Milestone 8: Offline Access, Offline Login & Synchronization (Proposal 6.7)
**Status:** Implemented on `development` (pending commit/push)

### Problem in Baseline
- Signing in while offline always failed, and Firestore persistent disk cache size and offline connectivity status were not surfaced to users.

### Enhancements Implemented
1. **Firestore Persistent Disk Cache (`FirebaseModule.kt`)**
   - Configured a 100 MB `persistentCacheSettings` local disk cache so schedules, grades, attendance, assignments, announcements, and notes/to-dos stay accessible offline and queued writes sync automatically when reconnected.
2. **Offline Login & Session Continuity (`OfflineSessionStore.kt`, `AuthRepository.kt`)**
   - Caches the user profile and a salted SHA-256 credential hash on successful online login so previously signed-in users can log in offline and resume their dashboard.
3. **Connectivity Monitor, Offline Cache Reads & Security Guards (`NetworkMonitor.kt`, `AcademicRepository.kt`, `UserRepository.kt`, `OfflineStatusBanner.kt`, `MainActivity.kt`)**
   - Added live `ConnectivityManager` monitoring (`ACCESS_NETWORK_STATE`) and a localized English/Amharic offline banner at the top of the app.
   - Added cache-aware reads (`Source.CACHE` when offline) in `AcademicRepository`, `NotesRepository`, and `TodoRepository` so schedules, grades, attendance, assignments, announcements, notes, and to-dos load instantaneously offline.
   - Added explicit online-only guards for QR attendance check-in, live quiz taking/submission, sending chat messages, and coordinator user management.

### Key Files Added / Modified
- `app/src/main/java/com/fams/app/data/offline/NetworkMonitor.kt` (new)
- `app/src/main/java/com/fams/app/data/offline/OfflineSessionStore.kt` (new)
- `app/src/main/java/com/fams/app/ui/components/OfflineStatusBanner.kt` (new)
- `app/src/main/java/com/fams/app/FAMSApplication.kt`, `MainActivity.kt`, `AndroidManifest.xml`
- `app/src/main/java/com/fams/app/di/FirebaseModule.kt`, `ui/i18n/FamsStrings.kt`
- `app/src/main/java/com/fams/app/data/repository/AuthRepository.kt`, `AcademicRepository.kt`, `NotesRepository.kt`, `TodoRepository.kt`, `UserRepository.kt`
- `app/src/main/java/com/fams/app/ui/screens/student/StudentViewModel.kt`

---

## Milestone 9: DBU Branded Theme & Coordinator Home Redesign (Proposal 6.2)
**Status:** Implemented on `development`

### Enhancements Implemented
1. **Debre Birhan University Color Palette (`Color.kt`, `Theme.kt`)**
   - Updated Material 3 Light and Dark color schemes to DBU Blue/Cyan (`#0088C2`), Gold (`#D4A017`), and high-contrast Dark Slate (`#0B1520` / `#122130`) surfaces.
2. **Unified `FamsStatCard` & Coordinator Home Layout (`StatCard.kt`, `CoordinatorDashboard.kt`, `CoordinatorHomeTab.kt`)**
   - Added subtle outlined card borders across `FamsStatCard` and `CoordinatorHomeTab`.
   - Added DBU-branded TopAppBar (`ደብረ ብርሃን ዩኒቨርሲቲ • DEBRE BIRHAN UNIVERSITY`), TopAppBar Accessibility/Language sheet trigger, actionable **At-Risk Students (<75%) • Tap to Warn** banner, compact Schedule & Complaints rows, circular Attendance Rate gauge, and Section Capacity overview.

### Key Files Modified
- `app/src/main/java/com/fams/app/ui/theme/Color.kt`, `Theme.kt`
- `app/src/main/java/com/fams/app/ui/components/StatCard.kt`
- `app/src/main/java/com/fams/app/ui/screens/coordinator/CoordinatorDashboard.kt`, `CoordinatorHomeTab.kt`

---

## Milestone 3: Academic Monitoring, Student Success & Live Firebase Integration
**Status:** Completed & Verified on Physical Device (`fams-development`)

### Problem in Baseline
- Student Home displayed `gpa / 10` (0–10 scale) instead of a standard 4.0 GPA and had no academic standing or per-subject progress summary.
- Coordinator Attendance tab showed only a global average and raw records, with no way to spot at-risk students (`< 75%` attendance) or send warnings.
- `notifications` was only read by `NotificationsSheet` and `StudentNotificationsScreen`—no repository actions created notification records.

### Enhancements Implemented
1. **Shared Academic Analytics Engine (`AcademicAnalytics.kt`)**
   - Added `AcademicAnalytics` (`scoreToLetter`, `letterToPoints`, 4.0 `calculateGpa`, `determineStanding`, `calculateAttendanceRate`, `summarizeBySubject`, `evaluateStudentRisk`, and `summarizeStudentAttendanceRisk` with a `75%` attendance threshold and `2.0` GPA warning threshold).
2. **Student Academic Progress & Risk Alert UI (`StudentScreens.kt`)**
   - Updated `StudentHomeScreen` to display real **4.0 GPA**, **Academic Standing** (*Dean's List*, *Good Standing*, *Academic Warning*), low-attendance/GPA risk alerts, and a **Subject Performance** breakdown (attendance % + latest grade).
3. **Coordinator At-Risk Student Monitoring (`CoordinatorViewModel.kt`, `CoordinatorHomeTab.kt`, `CoordinatorAttendanceTab.kt`)**
   - Added campus-wide `atRiskStudents` count on `CoordinatorHomeTab`.
   - Added **At-Risk Students (< 75%)** list on `CoordinatorAttendanceTab` with a one-tap **Warn** action that sends an in-app attendance warning notification.
4. **Automated In-App Notification Triggers (`AcademicRepository.kt`)**
   - Added `createNotification`, `notifySectionStudents`, and `notifyAnnouncementAudience` so saving grades, creating assignments, posting announcements, sending chat messages, and issuing attendance warnings automatically deliver `AppNotification` records.
5. **Centralized Firebase Support, Spark Fallback & Chat Fix**
   - Updated `app/build.gradle.kts` and `FirebaseModule.kt` to default debug builds to the centralized `fams-development` Firebase project (with optional `FAMS_USE_EMULATOR=true` in `local.properties` for local emulator testing).
   - Added a Spark-plan fallback in `UserRepository.kt` (secondary `FirebaseApp` Auth provisioning when Cloud Functions return `NOT_FOUND`) and updated `firestore.rules` so Coordinator user registration and Bulk Import work without requiring the Blaze plan.
   - Fixed new chat thread creation in `AcademicRepository.sendMessage` (`SetOptions.merge()` instead of pre-write `get()`), updated `chatThreads` read rules in `firestore.rules`, and refreshed `chatThreads` in `StudentViewModel`, `TeacherViewModel`, and `ClassRepViewModel`.

### Key Files Added / Modified
- `app/src/main/java/com/fams/app/domain/analytics/AcademicAnalytics.kt` (new)
- `app/src/main/java/com/fams/app/ui/screens/student/StudentScreens.kt`, `StudentViewModel.kt`
- `app/src/main/java/com/fams/app/ui/screens/coordinator/CoordinatorViewModel.kt`, `CoordinatorHomeTab.kt`, `CoordinatorAttendanceTab.kt`
- `app/src/main/java/com/fams/app/ui/screens/teacher/TeacherViewModel.kt`, `app/src/main/java/com/fams/app/ui/screens/classrep/ClassRepViewModel.kt`
- `app/src/main/java/com/fams/app/data/repository/AcademicRepository.kt`, `UserRepository.kt`
- `app/build.gradle.kts`, `app/src/main/java/com/fams/app/di/FirebaseModule.kt`, `firestore.rules`, `functions/.eslintrc.js`
- `ENHANCEMENT_CHANGES.md` (new)

---

## Milestone 4: PDF & Excel Academic Reports
**Status:** Implemented on `development` (pending commit/push)

### Problem in Baseline
- `iTextG` and `Apache POI` were declared in `app/build.gradle.kts`, but only Excel import existed (`BulkImportRepository`); students and coordinators could not export transcripts or attendance reports.

### Enhancements Implemented
1. **Shared Report Exporter (`ReportExporter.kt`)**
   - Added `exportStudentTranscriptPdf` (iTextG) generating formatted PDF transcripts with 4.0 GPA, Academic Standing, overall attendance, and per-subject grades/attendance.
   - Added `exportAttendancePdf` (iTextG) and `exportAttendanceExcel` (Apache POI `.xlsx` with `Summary` and `Records` sheets) including per-student `< 75%` at-risk flags.
2. **Student Transcript PDF Export (`StudentScreens.kt`)**
   - Added an **Export PDF** action in `StudentHomeScreen` using Android Storage Access Framework (`CreateDocument("application/pdf")`) with zero extra storage permissions.
3. **Coordinator Attendance PDF & Excel Export (`CoordinatorAttendanceTab.kt`)**
   - Added **PDF** and **Excel** export buttons in the Attendance Monitoring filter card to export filtered attendance summaries and at-risk reports.

### Key Files Added / Modified
- `app/src/main/java/com/fams/app/data/export/ReportExporter.kt` (new)
- `app/src/main/java/com/fams/app/ui/screens/student/StudentScreens.kt`
- `app/src/main/java/com/fams/app/ui/screens/coordinator/CoordinatorAttendanceTab.kt`

---

## Milestone 5: Enhanced Attendance Management (Proposal 6.3)
**Status:** Completed & Enhanced on `development`

### Problem in Baseline
- `AcademicRepository.submitAttendance` and `submitTeacherAttendance` generated random Firestore document IDs, allowing duplicate attendance records for the same class and date.
- Attendance had no QR-based session check-in, live check-in roster, or roll-call pre-loading.

### Enhancements Implemented
1. **Duplicate Attendance Prevention (`AcademicRepository.kt`, `firestore.rules`)**
   - Enforced deterministic document IDs (`<studentId>_<sectionId>_<subjectId>_<date>` and `<teacherId>_<sectionId>_<subjectId>_<date>`) and pre-submission checks for both student and Class Rep teacher attendance.
   - Enforced `!exists(...)` on student/class-rep `attendance` writes in `firestore.rules`.
2. **Pre-Loaded Today's Roll Call & Edit Mode (`TeacherViewModel.kt`, `TeacherClassTabs.kt`)**
   - Opening a class loads existing today's records (`getAttendanceForClassDate`), preserves QR check-ins, tags QR-checked students, and switches to **Update Attendance** mode (`allowUpdate = true`).
3. **Live QR Session Roster, Auto-Absent & Camera Scan (`QrCodeGenerator.kt`, `TeacherClassTabs.kt`, `StudentScreens.kt`)**
   - Added `AttendanceSession` (`attendanceSessions` collection) with scannable QR code + 6-character code + 15-minute expiry.
   - Added real-time `observeSessionCheckIns` listener on the Teacher's QR dialog (`Checked in: X / Y`) and **Close & Mark Absent** (`finalizeQrSessionWithAbsents`).
   - Added **Scan QR Code with Camera** (`play-services-code-scanner`) in Student `QR Check-In` dialog with 6-character code fallback.

### Key Files Added / Modified
- `app/src/main/java/com/fams/app/ui/components/QrCodeGenerator.kt` (new)
- `app/src/main/java/com/fams/app/domain/model/Academic.kt`
- `app/src/main/java/com/fams/app/data/repository/AcademicRepository.kt`, `firestore.rules`
- `app/src/main/java/com/fams/app/ui/screens/teacher/TeacherViewModel.kt`, `TeacherClassTabs.kt`
- `app/src/main/java/com/fams/app/ui/screens/student/StudentViewModel.kt`, `StudentScreens.kt`
- `gradle/libs.versions.toml`, `app/build.gradle.kts`

---

## Milestone 6: Quiz/Assignment Early-Warning & Deadline Reminders (Proposal 6.1 + 6.5)
**Status:** Implemented on `development` (pending commit/push)

### Problem in Baseline
- Early-warning checks only considered attendance and final grades, ignoring quiz results, assignment scores, and missed assignments.
- Unsubmitted assignments due soon did not generate automated deadline reminder notifications or an assessment progress summary.

### Enhancements Implemented
1. **Assessment Risk & Progress Engine (`AcademicAnalytics.kt`)**
   - Added `AssessmentSummary` and `evaluateAssessmentProgress` to compute quiz average %, graded assignment average %, missed assignment count, completed quizzes, and assignments due within 72 hours.
   - Extended `StudentRiskAlert` / `evaluateStudentRisk` to flag missed assignments and quiz/assignment averages below `50%`.
2. **Automated Deadline Reminders (`StudentViewModel.kt`)**
   - Automatically creates deduplicated `deadline_reminder` `AppNotification` records for unsubmitted assignments due within 72 hours.
3. **Assessment & Deadline Card (`StudentScreens.kt`)**
   - Added the **Assessment & Deadline Status** card and expanded the **Academic Standing** risk reasons on `StudentHomeScreen`.

### Key Files Modified
- `app/src/main/java/com/fams/app/domain/analytics/AcademicAnalytics.kt`
- `app/src/main/java/com/fams/app/ui/screens/student/StudentViewModel.kt`, `StudentScreens.kt`

---

## Milestone 7: Accessibility & Amharic Localization (Proposal 6.8)
**Status:** Implemented on `development` (pending commit/push)

### Problem in Baseline
- The app only supported English and had no user-configurable text-size scaling for readability/accessibility.

### Enhancements Implemented
1. **Multilingual String System (`FamsStrings.kt`)**
   - Added `AppLanguage` (**English** / **አማርኛ**) and `AmharicStrings` / `EnglishStrings` via `LocalAppStrings`, persisted with `AppPreferencesManager`.
2. **Global Font-Size Scaling (`MainActivity.kt`, `FamsStrings.kt`)**
   - Added `FontScaleOption` (**Normal 1.0x**, **Large 1.15x**, **Extra Large 1.30x**) wired through `LocalDensity` in `MainActivity` so text scales consistently across all screens.
3. **Accessibility & Language Controls (`AccessibilitySettingsCard.kt`)**
   - Added `AccessibilitySettingsCard` on `LoginScreen`, `StudentProfileScreen`, `TeacherProfileScreen`, `ClassRepProfileScreen`, and `CoordinatorHomeTab`, plus localized navigation tabs across all 4 role dashboards.

### Key Files Added / Modified
- `app/src/main/java/com/fams/app/ui/i18n/FamsStrings.kt` (new)
- `app/src/main/java/com/fams/app/ui/components/AccessibilitySettingsCard.kt` (new)
- `app/src/main/java/com/fams/app/MainActivity.kt`
- `app/src/main/java/com/fams/app/ui/screens/auth/LoginScreen.kt`
- `app/src/main/java/com/fams/app/ui/screens/student/StudentDashboard.kt`, `StudentScreens.kt`
- `app/src/main/java/com/fams/app/ui/screens/teacher/TeacherDashboard.kt`, `TeacherProfileScreen.kt`
- `app/src/main/java/com/fams/app/ui/screens/classrep/ClassRepDashboard.kt`, `ClassRepScreens.kt`
- `app/src/main/java/com/fams/app/ui/screens/coordinator/CoordinatorDashboard.kt`, `CoordinatorHomeTab.kt`

---

## Milestone 8: Offline Access, Offline Login & Synchronization (Proposal 6.7)
**Status:** Implemented on `development` (pending commit/push)

### Problem in Baseline
- Signing in while offline always failed, and Firestore persistent disk cache size and offline connectivity status were not surfaced to users.

### Enhancements Implemented
1. **Firestore Persistent Disk Cache (`FirebaseModule.kt`)**
   - Configured a 100 MB `persistentCacheSettings` local disk cache so schedules, grades, attendance, assignments, announcements, and notes/to-dos stay accessible offline and queued writes sync automatically when reconnected.
2. **Offline Login & Session Continuity (`OfflineSessionStore.kt`, `AuthRepository.kt`)**
   - Caches the user profile and a salted SHA-256 credential hash on successful online login so previously signed-in users can log in offline and resume their dashboard.
3. **Connectivity Monitor, Offline Cache Reads & Security Guards (`NetworkMonitor.kt`, `AcademicRepository.kt`, `UserRepository.kt`, `OfflineStatusBanner.kt`, `MainActivity.kt`)**
   - Added live `ConnectivityManager` monitoring (`ACCESS_NETWORK_STATE`) and a localized English/Amharic offline banner at the top of the app.
   - Added cache-aware reads (`Source.CACHE` when offline) in `AcademicRepository`, `NotesRepository`, and `TodoRepository` so schedules, grades, attendance, assignments, announcements, notes, and to-dos load instantaneously offline.
   - Added explicit online-only guards for QR attendance check-in, live quiz taking/submission, sending chat messages, and coordinator user management.

### Key Files Added / Modified
- `app/src/main/java/com/fams/app/data/offline/NetworkMonitor.kt` (new)
- `app/src/main/java/com/fams/app/data/offline/OfflineSessionStore.kt` (new)
- `app/src/main/java/com/fams/app/ui/components/OfflineStatusBanner.kt` (new)
- `app/src/main/java/com/fams/app/FAMSApplication.kt`, `MainActivity.kt`, `AndroidManifest.xml`
- `app/src/main/java/com/fams/app/di/FirebaseModule.kt`, `ui/i18n/FamsStrings.kt`
- `app/src/main/java/com/fams/app/data/repository/AuthRepository.kt`, `AcademicRepository.kt`, `NotesRepository.kt`, `TodoRepository.kt`, `UserRepository.kt`
- `app/src/main/java/com/fams/app/ui/screens/student/StudentViewModel.kt`

---

## Milestone 9: DBU Branded Theme & Coordinator Home Redesign (Proposal 6.2)
**Status:** Implemented on `development`

### Enhancements Implemented
1. **Debre Birhan University Color Palette (`Color.kt`, `Theme.kt`)**
   - Updated Material 3 Light and Dark color schemes to DBU Blue/Cyan (`#0088C2`), Gold (`#D4A017`), and high-contrast Dark Slate (`#0B1520` / `#122130`) surfaces.
2. **Unified `FamsStatCard` & Coordinator Home Layout (`StatCard.kt`, `CoordinatorDashboard.kt`, `CoordinatorHomeTab.kt`)**
   - Added subtle outlined card borders across `FamsStatCard` and `CoordinatorHomeTab`.
   - Added DBU-branded TopAppBar (`ደብረ ብርሃን ዩኒቨርሲቲ • DEBRE BIRHAN UNIVERSITY`), TopAppBar Accessibility/Language sheet trigger, actionable **At-Risk Students (<75%) • Tap to Warn** banner, compact Schedule & Complaints rows, circular Attendance Rate gauge, and Section Capacity overview.

### Key Files Modified
- `app/src/main/java/com/fams/app/ui/theme/Color.kt`, `Theme.kt`
- `app/src/main/java/com/fams/app/ui/components/StatCard.kt`
- `app/src/main/java/com/fams/app/ui/screens/coordinator/CoordinatorDashboard.kt`, `CoordinatorHomeTab.kt`

---

## Milestone 10: Attachments Integration, Branding, Class Rep Cleanup & QR Check-In
**Status:** Implemented on `development`

### Enhancements Implemented
1. **File Upload, Download & Attachments (PR #4 — Shambel)**
   - Added device file picker (`FileHelper`) and attachment upload/download flows for course materials and assignment submissions across Teacher, Student, and Class Rep screens.
2. **DBU FAMS App Icon & Branding**
   - Updated the Android launcher icon (`ic_launcher`) and splash/login branding with the Debre Birhan University FAMS shield emblem.
3. **Class Rep Role Simplification**
   - Removed teacher-attendance marking from `ClassRepDashboard`, `ClassRepScreens`, `ClassRepViewModel`, `CoordinatorAttendanceTab`, and `firestore.rules` so Class Reps focus on announcements, schedules, courses, and peer/teacher chat.
4. **Shared `QrCheckInDialog` & Class Rep QR Attendance Check-In**
   - Extracted `QrCheckInDialog` into `app/src/main/java/com/fams/app/ui/components/QrCheckInDialog.kt` (reused by both `StudentScreens` and `ClassRepCourses`) and added `checkInWithQrCode(code)` to `ClassRepViewModel` so Class Reps can check into their own classes via QR scan or 6-character code.

### Key Files Added / Modified
- `app/src/main/java/com/fams/app/ui/components/QrCheckInDialog.kt` (new)
- `app/src/main/java/com/fams/app/ui/screens/student/StudentScreens.kt`
- `app/src/main/java/com/fams/app/ui/screens/classrep/ClassRepViewModel.kt`, `ClassRepCourses.kt`, `ClassRepDashboard.kt`, `ClassRepScreens.kt`
- `app/src/main/java/com/fams/app/ui/screens/coordinator/CoordinatorAttendanceTab.kt`
- `firestore.rules`
