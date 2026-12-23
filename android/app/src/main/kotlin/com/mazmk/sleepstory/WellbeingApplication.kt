package com.mazmk.sleepstory

import android.app.Application
import com.mazmk.sleepstory.data.SyncWorker

class WellbeingApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        SyncWorker.schedule(this)
    }
}
