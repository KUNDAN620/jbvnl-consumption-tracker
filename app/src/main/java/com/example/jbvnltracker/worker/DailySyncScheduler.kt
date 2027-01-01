package com.example.jbvnltracker.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object DailySyncScheduler {

    private const val UNIQUE_WORK_NAME = "jbvnl_daily_consumption_sync"

    /**
     * Schedules a reliable background daily sync that runs automatically once a day
     * whenever the device has internet — even if the user never opens the app.
     */
    fun schedule(context: Context, @Suppress("UNUSED_PARAMETER") hourOfDay: Int = 9) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        // 24h repeat interval with 6h flex window lets Android run cleanly without fighting Doze
        val request = PeriodicWorkRequestBuilder<DailySyncWorker>(
            24, TimeUnit.HOURS,
            6, TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
}
