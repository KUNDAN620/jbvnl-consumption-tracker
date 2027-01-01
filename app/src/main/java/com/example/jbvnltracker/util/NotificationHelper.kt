package com.example.jbvnltracker.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.jbvnltracker.data.AlertAnalyzer
import com.example.jbvnltracker.data.ConsumptionRecord
import com.example.jbvnltracker.ui.AutomationBrowserActivity
import com.example.jbvnltracker.ui.MainActivity
import java.util.Locale

object NotificationHelper {

    private const val CHANNEL_SYNC = "jbvnl_daily_sync"
    private const val CHANNEL_ALERTS = "jbvnl_consumption_alerts"

    private const val ID_SYNC = 2001
    private const val ID_ALTERED = 2002
    private const val ID_HIGH_USAGE = 2003

    fun showSyncNotification(
        context: Context,
        title: String,
        body: String,
        openBrowser: Boolean = false
    ) {
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val intent = if (openBrowser) {
            Intent(context, AutomationBrowserActivity::class.java)
        } else {
            Intent(context, MainActivity::class.java)
        }
        val pi = PendingIntent.getActivity(
            context,
            ID_SYNC,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_SYNC)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        manager.notify(ID_SYNC, notification)
    }

    fun showAlteredReadingsAlert(
        context: Context,
        altered: List<AlertAnalyzer.AlteredReading>
    ) {
        if (altered.isEmpty()) return
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val summaryLines = altered.take(5).joinToString("\n") { a ->
            "${a.readingDate}: ${fmt(a.oldUnits)} → ${fmt(a.newUnits)} kWh"
        }
        val extra = if (altered.size > 5) "\n+${altered.size - 5} more date(s)" else ""
        val body = summaryLines + extra

        val pi = PendingIntent.getActivity(
            context,
            ID_ALTERED,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Old Reading Altered! (${altered.size} date${if (altered.size > 1) "s" else ""})")
            .setContentText(altered.first().let { "${it.readingDate}: ${fmt(it.oldUnits)} → ${fmt(it.newUnits)} kWh" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        manager.notify(ID_ALTERED, notification)
    }

    fun showHighUsageAlert(
        context: Context,
        highUsage: List<ConsumptionRecord>,
        threshold: Double
    ) {
        if (highUsage.isEmpty()) return
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val body = highUsage.take(5).joinToString("\n") { r ->
            "${r.readingDate}: ${fmt(r.unitsKwh)} kWh (limit: ${fmt(threshold)})"
        }

        val pi = PendingIntent.getActivity(
            context,
            ID_HIGH_USAGE,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("High Electricity Usage (> ${fmt(threshold)} units)")
            .setContentText(highUsage.first().let { "${it.readingDate}: ${fmt(it.unitsKwh)} units used" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        manager.notify(ID_HIGH_USAGE, notification)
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
