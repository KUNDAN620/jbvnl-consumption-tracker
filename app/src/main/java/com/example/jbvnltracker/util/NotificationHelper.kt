package com.example.jbvnltracker.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.jbvnltracker.data.AlertAnalyzer
import com.example.jbvnltracker.data.AppDatabase
import com.example.jbvnltracker.data.ConsumptionRecord
import com.example.jbvnltracker.data.NotificationLog
import com.example.jbvnltracker.ui.AutomationBrowserActivity
import com.example.jbvnltracker.ui.NotificationsActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

object NotificationHelper {

    private const val CHANNEL_SYNC = "jbvnl_daily_sync"
    private const val CHANNEL_ALERTS = "jbvnl_consumption_alerts"
    private const val GROUP_KEY = "com.example.jbvnltracker.NOTIFICATIONS"
    private val nextId = AtomicInteger((System.currentTimeMillis() and 0xFFFFFFL).toInt())

    fun showSyncNotification(
        context: Context,
        title: String,
        body: String,
        openBrowser: Boolean = false
    ) {
        val type = if (openBrowser) "WARNING" else "SYNC"
        saveLog(context, type, title, body)
        ensureChannels(context)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val intent = if (openBrowser) {
            Intent(context, AutomationBrowserActivity::class.java)
        } else {
            Intent(context, NotificationsActivity::class.java)
        }
        val notifId = nextId.incrementAndGet()
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_SYNC)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setGroup(GROUP_KEY)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        manager.notify(notifId, notification)
    }

    fun showAlteredReadingsAlert(
        context: Context,
        altered: List<AlertAnalyzer.AlteredReading>
    ) {
        if (altered.isEmpty()) return
        val title = "Old Reading Altered! (${altered.size} date${if (altered.size > 1) "s" else ""})"
        val summaryLines = altered.take(6).joinToString("\n") { a ->
            "${a.readingDate}: ${fmt(a.oldUnits)} → ${fmt(a.newUnits)} kWh"
        }
        val extra = if (altered.size > 6) "\n+${altered.size - 6} more date(s)" else ""
        val body = summaryLines + extra

        saveLog(context, "ALTERED", title, body)
        ensureChannels(context)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notifId = nextId.incrementAndGet()
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, NotificationsActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(altered.first().let { "${it.readingDate}: ${fmt(it.oldUnits)} → ${fmt(it.newUnits)} kWh" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(GROUP_KEY)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        manager.notify(notifId, notification)
    }

    fun showCustomAlteredAlert(
        context: Context,
        title: String,
        body: String
    ) {
        saveLog(context, "ALTERED", title, body)
        ensureChannels(context)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notifId = nextId.incrementAndGet()
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, NotificationsActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(body.lineSequence().firstOrNull().orEmpty())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(GROUP_KEY)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        manager.notify(notifId, notification)
    }

    fun showHighUsageAlert(
        context: Context,
        highUsage: List<ConsumptionRecord>,
        threshold: Double
    ) {
        if (highUsage.isEmpty()) return
        val title = "High Usage Alert (> ${fmt(threshold)} units)"
        val body = highUsage.take(6).joinToString("\n") { r ->
            "${r.readingDate}: ${fmt(r.unitsKwh)} kWh (limit: ${fmt(threshold)})"
        }

        saveLog(context, "HIGH_USAGE", title, body)
        ensureChannels(context)

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notifId = nextId.incrementAndGet()
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, NotificationsActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(highUsage.first().let { "${it.readingDate}: ${fmt(it.unitsKwh)} units used" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(GROUP_KEY)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        manager.notify(notifId, notification)
    }

    private fun saveLog(context: Context, type: String, title: String, message: String) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AppDatabase.getInstance(appContext).notificationDao().insert(
                    NotificationLog(
                        type = type,
                        title = title,
                        message = message,
                        createdAtMillis = System.currentTimeMillis(),
                        isRead = false
                    )
                )
            } catch (_: Exception) {
                // Keep notification delivery resilient even if DB write fails
            }
        }
    }

    private fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val syncChannel = NotificationChannel(
            CHANNEL_SYNC,
            "JBVNL Daily Sync",
            NotificationManager.IMPORTANCE_DEFAULT
        )
        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "JBVNL Usage & Alteration Alerts",
            NotificationManager.IMPORTANCE_HIGH
        )
        manager.createNotificationChannel(syncChannel)
        manager.createNotificationChannel(alertChannel)
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.2f", v)
}
