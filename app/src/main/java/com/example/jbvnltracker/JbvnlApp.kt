package com.example.jbvnltracker

import android.app.Application
import com.example.jbvnltracker.data.AppDatabase
import com.example.jbvnltracker.data.SecurePrefs
import com.example.jbvnltracker.worker.DailySyncScheduler

class JbvnlApp : Application() {

    lateinit var prefs: SecurePrefs
        private set

    lateinit var database: AppDatabase
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = SecurePrefs(this)
        database = AppDatabase.getInstance(this)

        if (prefs.dailySyncEnabled && prefs.hasCredentials()) {
            DailySyncScheduler.schedule(this, prefs.syncHourOfDay)
        }
    }
}
