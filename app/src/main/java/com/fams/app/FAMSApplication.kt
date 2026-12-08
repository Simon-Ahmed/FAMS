package com.fams.app

import android.app.Application
import com.fams.app.data.offline.NetworkMonitor
import com.fams.app.data.offline.OfflineSessionStore

class FAMSApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        NetworkMonitor.init(this)
        OfflineSessionStore.init(this)
    }
}
