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
     * Runs automatically in the background (day or night, without opening the app)
     * whenever internet is connected — twice daily (every 12h with 4h flex window)
     * so a day's reading is never missed even if the phone was offline earlier.
     */
    fun schedule(context: Context, @Suppress("UNUSED_PARAMETER") hourOfDay: Int = 9) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<DailySyncWorker>(
            12, TimeUnit.HOURS,
            4, TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
    }
}
