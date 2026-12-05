package com.fams.app.di

import com.fams.app.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage

/**
 * Manual service locator — no Hilt/Dagger needed.
 * Connects to local Firebase Emulators only when DEBUG && FAMS_USE_EMULATOR=true;
 * defaults to the centralized Firebase project so teammates share live data.
 */
object FirebaseModule {
    private val emulatorHost: String = BuildConfig.FIREBASE_EMULATOR_HOST
    private val useEmulator: Boolean = BuildConfig.DEBUG && BuildConfig.USE_FIREBASE_EMULATOR
    private const val AUTH_EMULATOR_PORT = 9099
    private const val FIRESTORE_EMULATOR_PORT = 8081
    private const val FUNCTIONS_EMULATOR_PORT = 5001

    val auth: FirebaseAuth by lazy {
        FirebaseAuth.getInstance().apply {
            if (useEmulator) {
                useEmulator(emulatorHost, AUTH_EMULATOR_PORT)
            }
        }
    }

    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance().apply {
            if (useEmulator) {
                useEmulator(emulatorHost, FIRESTORE_EMULATOR_PORT)
            }
            firestoreSettings = firestoreSettings {
                setLocalCacheSettings(
                    persistentCacheSettings {
                        setSizeBytes(100L * 1024 * 1024)
                    }
                )
            }
        }
    }

    val functions: FirebaseFunctions by lazy {
        FirebaseFunctions.getInstance().apply {
            if (useEmulator) {
                useEmulator(emulatorHost, FUNCTIONS_EMULATOR_PORT)
            }
        }
    }

    val storage: FirebaseStorage by lazy {
        FirebaseStorage.getInstance()
    }
}
