package com.example.jbvnltracker.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.jbvnltracker.JbvnlApp
import com.example.jbvnltracker.automation.AutomationBridge
import com.example.jbvnltracker.automation.ConsumptionParser
import com.example.jbvnltracker.data.ConsumptionRecord
import com.example.jbvnltracker.ui.AutomationBrowserActivity
import com.example.jbvnltracker.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Daily background worker that opens the JBVNL portal in a temporary WebView,
 * runs portal_automation.js, stores captured consumption records in Room,
 * and shows a notification summarizing the result.
 */
class DailySyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as JbvnlApp
        val prefs = app.prefs

        if (!prefs.hasCredentials()) {
            prefs.lastSyncStatus = "Skipped: credentials not configured"
            return Result.success()
        }

        val syncOutcome = withTimeoutOrNull(45_000L) {
            runHeadlessWebViewSync(
                account = prefs.accountNumber,
                password = prefs.password,
                loginUrl = prefs.portalLoginUrl
            )
        } ?: SyncOutcome.Timeout

        return when (syncOutcome) {
            is SyncOutcome.Success -> {
                withContext(Dispatchers.IO) {
                    app.database.consumptionDao().upsertAll(syncOutcome.records)
                }
                prefs.lastSyncTimeMillis = System.currentTimeMillis()
                prefs.lastSyncStatus = "Synced ${syncOutcome.records.size} point(s)"
                showNotification(
                    "JBVNL Daily Sync Complete",
                    "Saved ${syncOutcome.records.size} consumption reading(s)."
                )
                Result.success()
            }

            SyncOutcome.CaptchaRequired -> {
                prefs.lastSyncStatus = "Paused: CAPTCHA requires manual check"
                showNotification(
                    "Action Needed: JBVNL Portal",
                    "Tap to open the browser and complete verification.",
                    openBrowser = true
                )
                Result.success()
            }

            SyncOutcome.Timeout -> {
                prefs.lastSyncStatus = "Timed out — tap Run Now to inspect"
                showNotification(
                    "JBVNL Daily Sync Timed Out",
                    "Could not capture graph automatically. Tap to check.",
                    openBrowser = true
                )
                Result.retry()
            }

            is SyncOutcome.Error -> {
                prefs.lastSyncStatus = "Error: ${syncOutcome.message}"
                Result.retry()
            }
        }
    }

    private suspend fun runHeadlessWebViewSync(
        account: String,
        password: String,
        loginUrl: String
    ): SyncOutcome = suspendCancellableCoroutine { cont ->
        val mainHandler = Handler(Looper.getMainLooper())
        var webView: WebView? = null
        var finished = false

        fun finish(outcome: SyncOutcome) {
            if (finished) return
            finished = true
            mainHandler.post {
                webView?.stopLoading()
                webView?.destroy()
                webView = null
            }
            if (cont.isActive) {
                cont.resume(outcome)
            }
        }

        mainHandler.post {
            try {
                val script = applicationContext.assets
                    .open("portal_automation.js")
                    .bufferedReader()
                    .use { it.readText() }

                val wv = WebView(applicationContext)
                webView = wv

                CookieManager.getInstance().setAcceptCookie(true)
                wv.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    cacheMode = WebSettings.LOAD_DEFAULT
                    userAgentString = userAgentString.replace("; wv", "")
                }

                val captured = mutableListOf<ConsumptionRecord>()
                var loginAttempted = false
                var navAttempted = false

                wv.addJavascriptInterface(
                    AutomationBridge(object : AutomationBridge.Listener {
                        override fun onStatus(message: String) {
                            // Keep silent in background worker
                        }

                        override fun onDataCaptured(source: String, jsonPayload: String) {
                            val rows = ConsumptionParser.parse(account, source, jsonPayload)
                            if (rows.isNotEmpty()) {
                                captured.addAll(rows)
                                finish(SyncOutcome.Success(captured.distinctBy { it.readingDate }))
                            }
                        }

                        override fun onCaptchaDetected() {
                            finish(SyncOutcome.CaptchaRequired)
                        }

                        override fun onLoginSuccess() {
                            // Handled by scheduled extraction
                        }
                    }),
                    "JbvnlBridge"
                )

                wv.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        view.evaluateJavascript(script, null)

                        if (!loginAttempted) {
                            mainHandler.postDelayed({
                                val accJson = JSONObject.quote(account)
                                val pwdJson = JSONObject.quote(password)
                                view.evaluateJavascript("window.jbvnlRunLogin($accJson, $pwdJson);", null)
                                loginAttempted = true
                            }, 2500)
                        }

                        if (!navAttempted) {
                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlNavigateToConsumption();", null)
                                navAttempted = true
                            }, 9000)

                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlSelect30DaysAndTable();", null)
                            }, 13000)

                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlExtractGraphData();", null)
                            }, 16000)

                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlExtractGraphData();", null)
                            }, 23000)
                        }
                    }

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError
                    ) {
                        if (request.isForMainFrame) {
                            finish(SyncOutcome.Error(error.description.toString()))
                        }
                    }
                }

                wv.loadUrl(loginUrl)
            } catch (e: Exception) {
                finish(SyncOutcome.Error(e.message ?: "WebView init failed"))
            }
        }

        cont.invokeOnCancellation {
            mainHandler.post {
                webView?.stopLoading()
                webView?.destroy()
                webView = null
            }
        }
    }

    private fun showNotification(title: String, body: String, openBrowser: Boolean = false) {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "jbvnl_daily_sync"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "JBVNL Daily Sync",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            manager.createNotificationChannel(channel)
        }

        val targetIntent = if (openBrowser) {
            Intent(applicationContext, AutomationBrowserActivity::class.java)
        } else {
            Intent(applicationContext, MainActivity::class.java)
        }

        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            1001,
            targetIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(2001, notification)
    }

    private sealed class SyncOutcome {
        data class Success(val records: List<ConsumptionRecord>) : SyncOutcome()
        data object CaptchaRequired : SyncOutcome()
        data object Timeout : SyncOutcome()
        data class Error(val message: String) : SyncOutcome()
    }
}
