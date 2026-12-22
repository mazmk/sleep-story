package com.offlinewellbeing.app

import android.app.Application
import com.offlinewellbeing.data.SyncWorker

class WellbeingApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        SyncWorker.schedule(this)
    }
}
