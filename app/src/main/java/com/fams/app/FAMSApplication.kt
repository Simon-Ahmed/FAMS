package com.fams.app

import android.app.Application
import com.cloudinary.android.MediaManager
import com.fams.app.data.offline.NetworkMonitor
import com.fams.app.data.offline.OfflineSessionStore
import com.google.firebase.FirebaseApp

class FAMSApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
        NetworkMonitor.init(this)
        OfflineSessionStore.init(this)

        val cloudinaryConfig = mapOf(
            "cloud_name" to "awljktk4",
            "secure" to true
        )
        try {
            MediaManager.init(this, cloudinaryConfig)
        } catch (_: IllegalStateException) {
            // Already initialized
        }

    }
}
