# 🎓 FAMS (Freshman Academic Management System)

**FAMS** is a robust, role-based mobile academic management ecosystem designed to streamline university life for freshmen. Built with **Kotlin**, **Jetpack Compose**, and **Firebase**, it provides a real-time platform for coordination, learning, and communication.

## 🚀 Key Features
*   **Smart Scheduling:** Constraint-based engine that generates conflict-free timetables.
*   **Real-time Interaction:** Instant chat and push notifications via Firestore and FCM.
*   **Academic Lifecycle:** End-to-end management of attendance, assignments, and auto-graded quizzes.
*   **Resource Repository:** Centralized cloud storage for lecture notes and academic materials.
*   **Role-Based Dashboards:** Specialized interfaces for Coordinators, Teachers, Students, and Class Reps.

## 🏗️ Technical Architecture
*   **MVVM Pattern:** Strict separation of UI and business logic for maintainability.
*   **Why NoSQL (Firestore)?** We chose Firestore over traditional SQL to leverage live data synchronization and seamless offline persistence, ensuring students stay updated even with spotty connectivity.
*   **Firebase Storage:** Large binary files (PDFs, media) are stored in object storage to keep the database lightweight and high-performing.

## 🛠️ Tech Stack
*   **Language:** Kotlin
*   **UI Framework:** Jetpack Compose (Material 3)
*   **Backend:** Firebase (Auth, Firestore, Cloud Functions v2, Storage)
*   **Security:** Role-based Firestore Security Rules (`firestore.rules`), server-side account provisioning (`createUserAccount`), and first-login forced password change
*   **Architecture:** MVVM + Activity-scoped `SessionViewModel`

## 🔥 Firebase Setup & Local Development
1. **Centralized Firebase (`fams-development`):** Debug and release builds connect to the shared `fams-development` Firebase project by default. Place the team's `google-services.json` in `app/google-services.json` (gitignored for security) before building in Android Studio.
2. **Optional Firebase Emulators:** To run against local emulators instead of the cloud project, start `firebase emulators:start` from the repository root and add `FAMS_USE_EMULATOR=true` to `local.properties` (and `FAMS_EMULATOR_HOST=<your-pc-lan-ip>` when testing on a physical phone over Wi-Fi).

## 👥 Contributors

### Enhancement Team — Group 12 (Debre Berhan University, Dept. of Software Engineering)
| No | Student Name | Student ID |
| :--- | :--- | :--- |
| 1 | Shambel Kibre | 1601605 |
| 2 | Abenezer Andualem | 1700018 |
| 3 | Naomi Dereje | 1601547 |

### Original Authors (Previous Year)
1. Simon Ahmed
2. Sosina Amare
3. Robel Bahiru
4. Ephrem Fasil
5. Selman Ebrahim
6. Znabu Tafese