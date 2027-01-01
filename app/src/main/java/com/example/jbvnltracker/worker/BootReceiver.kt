package com.example.jbvnltracker.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.jbvnltracker.data.SecurePrefs

/**
 * Re-schedules automatic daily sync after device reboot or app update,
 * so the user never has to open the app manually.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val prefs = SecurePrefs(context)
            if (prefs.dailySyncEnabled && prefs.hasCredentials()) {
                DailySyncScheduler.schedule(context, prefs.syncHourOfDay)
            }
        }
    }
}
