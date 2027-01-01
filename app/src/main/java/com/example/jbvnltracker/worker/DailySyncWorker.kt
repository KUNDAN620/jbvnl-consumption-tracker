package com.example.jbvnltracker.worker

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.jbvnltracker.JbvnlApp
import com.example.jbvnltracker.automation.AutomationBridge
import com.example.jbvnltracker.automation.ConsumptionParser
import com.example.jbvnltracker.data.AlertAnalyzer
import com.example.jbvnltracker.data.ConsumptionRecord
import com.example.jbvnltracker.data.HistoryRetentionHelper
import com.example.jbvnltracker.util.GraphSnapshotManager
import com.example.jbvnltracker.util.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Daily background worker that:
 * 1. Logs into the JBVNL portal and navigates to #/consPattern.
 * 2. Selects 30 Days • KWH • Graph View and saves a PNG snapshot of the 30-day graph.
 * 3. Captures all 30 days of readings (API JSON -> Table View / ECharts).
 * 4. Compares against previously saved Room readings and fires alerts for:
 *    - Any altered historical reading
 *    - Daily consumption above threshold (default 5.0 units)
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

        val syncOutcome = withTimeoutOrNull(75_000L) {
            runHeadlessWebViewSync(
                account = prefs.accountNumber,
                password = prefs.password,
                loginUrl = prefs.portalLoginUrl
            )
        } ?: SyncOutcome.Timeout

        return when (syncOutcome) {
            is SyncOutcome.Success -> {
                val threshold = prefs.highUsageThreshold.toDouble()
                val existing = withContext(Dispatchers.IO) {
                    app.database.consumptionDao().getAllOnce()
                }
                val analysis = AlertAnalyzer.analyze(
                    existing = existing,
                    incoming = syncOutcome.records,
                    highUsageThreshold = threshold
                )

                withContext(Dispatchers.IO) {
                    app.database.consumptionDao().upsertAll(syncOutcome.records)
                    HistoryRetentionHelper.enforceRolling90Days(app.database.consumptionDao())
                }

                if (!syncOutcome.graphPath.isNullOrBlank()) {
                    prefs.lastGraphPath = syncOutcome.graphPath
                }

                val alertNotes = buildList {
                    if (prefs.alertOnReadingChange && analysis.alteredReadings.isNotEmpty()) {
                        NotificationHelper.showAlteredReadingsAlert(
                            applicationContext,
                            analysis.alteredReadings
                        )
                        add("${analysis.alteredReadings.size} altered")
                    }
                    if (analysis.highUsageReadings.isNotEmpty()) {
                        NotificationHelper.showHighUsageAlert(
                            applicationContext,
                            analysis.highUsageReadings,
                            threshold
                        )
                        add("${analysis.highUsageReadings.size} high (>${threshold}u)")
                    }
                }

                prefs.lastSyncTimeMillis = System.currentTimeMillis()
                prefs.lastReadingTimestamp = System.currentTimeMillis()
                prefs.lastSyncStatus = "Synced ${syncOutcome.records.size} day(s)" +
                    if (syncOutcome.graphPath != null) " + graph saved" else ""
                prefs.lastAlertSummary = if (alertNotes.isEmpty()) {
                    "No alerts"
                } else {
                    alertNotes.joinToString(" • ")
                }

                NotificationHelper.showSyncNotification(
                    applicationContext,
                    "JBVNL Daily Sync Complete",
                    "Saved ${syncOutcome.records.size} reading(s)" +
                        (if (syncOutcome.graphPath != null) " & 30-day graph PNG." else ".")
                )
                Result.success()
            }

            SyncOutcome.CaptchaRequired -> {
                prefs.lastSyncStatus = "Paused: CAPTCHA requires manual check"
                NotificationHelper.showSyncNotification(
                    applicationContext,
                    "Action Needed: JBVNL Portal",
                    "Tap to open the browser and complete verification.",
                    openBrowser = true
                )
                Result.success()
            }

            SyncOutcome.Timeout -> {
                prefs.lastSyncStatus = "Timed out — tap Run Now to inspect"
                NotificationHelper.showSyncNotification(
                    applicationContext,
                    "JBVNL Daily Sync Timed Out",
                    "Could not capture 30-day graph automatically. Tap to check.",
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
        var graphSavedPath: String? = null
        var bestRecords: List<ConsumptionRecord> = emptyList()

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

                var sequenceScheduled = false

                wv.addJavascriptInterface(
                    AutomationBridge(object : AutomationBridge.Listener {
                        override fun onStatus(message: String) {
                            // Keep silent in background worker
                        }

                        override fun onDataCaptured(source: String, jsonPayload: String) {
                            val rows = ConsumptionParser.parse(account, source, jsonPayload)
                            // Only keep best records; let full sequence also grab Profile & Estimate
                            if (rows.size >= bestRecords.size && rows.isNotEmpty()) {
                                bestRecords = rows.distinctBy { it.readingDate }
                            }
                        }

                        override fun onGraphImageCaptured(base64DataUrl: String) {
                            val file = GraphSnapshotManager.saveBase64Png(
                                applicationContext,
                                base64DataUrl
                            )
                            if (file != null) {
                                graphSavedPath = file.absolutePath
                            }
                        }

                        override fun onProfileCaptured(jsonPayload: String) {
                            try {
                                val obj = JSONObject(jsonPayload)
                                val name = obj.optString("consumerName", "").trim()
                                val bal = obj.optString("availableBalance", "").trim()
                                val prefs = (applicationContext as JbvnlApp).prefs
                                if (name.isNotBlank()) prefs.consumerName = name
                                if (bal.isNotBlank()) prefs.availableBalance = bal
                            } catch (_: Exception) {}
                        }

                        override fun onEstimateCaptured(jsonPayload: String) {
                            try {
                                val obj = JSONObject(jsonPayload)
                                val till = obj.optString("tillDateConsumption", "").trim()
                                val avg = obj.optString("dailyAverageConsumption", "").trim()
                                val exp = obj.optString("expectedMonthlyConsumption", "").trim()
                                val prefs = (applicationContext as JbvnlApp).prefs
                                if (till.isNotBlank()) prefs.tillDateConsumption = till
                                if (avg.isNotBlank()) prefs.dailyAverageConsumption = avg
                                if (exp.isNotBlank()) prefs.expectedMonthlyConsumption = exp
                            } catch (_: Exception) {}
                        }

                        override fun onMonthlyBillCaptured(jsonPayload: String) {
                            try {
                                val obj = JSONObject(jsonPayload)
                                val prefs = (applicationContext as JbvnlApp).prefs
                                val newMonth = obj.optString("billMonth", "").trim()
                                val newPresent = obj.optString("presentKwh", "").trim()
                                val newPrev = obj.optString("previousKwh", "").trim()
                                val newUnits = obj.optString("billUnits", "").trim()
                                val newClosing = obj.optString("closingBalance", "").trim()

                                // Detect sudden alteration in same bill month's KWH / Units data
                                val oldMonth = prefs.lastBillMonth
                                if (oldMonth.isNotBlank() && (newMonth.isBlank() || oldMonth.equals(newMonth, ignoreCase = true))) {
                                    val changes = mutableListOf<String>()
                                    if (prefs.lastBillUnits.isNotBlank() && newUnits.isNotBlank() && prefs.lastBillUnits != newUnits) {
                                        changes.add("Units: ${prefs.lastBillUnits} → $newUnits")
                                    }
                                    if (prefs.lastPresentKwh.isNotBlank() && newPresent.isNotBlank() && prefs.lastPresentKwh != newPresent) {
                                        changes.add("Present KWH: ${prefs.lastPresentKwh} → $newPresent")
                                    }
                                    if (prefs.lastPreviousKwh.isNotBlank() && newPrev.isNotBlank() && prefs.lastPreviousKwh != newPrev) {
                                        changes.add("Previous KWH: ${prefs.lastPreviousKwh} → $newPrev")
                                    }
                                    if (changes.isNotEmpty()) {
                                        NotificationHelper.showCustomAlteredAlert(
                                            applicationContext,
                                            "Bill Data Altered! ($oldMonth)",
                                            changes.joinToString("\n")
                                        )
                                    }
                                }

                                newMonth.takeIf { it.isNotBlank() }?.let { prefs.lastBillMonth = it }
                                newPresent.takeIf { it.isNotBlank() }?.let { prefs.lastPresentKwh = it }
                                newPrev.takeIf { it.isNotBlank() }?.let { prefs.lastPreviousKwh = it }
                                newUnits.takeIf { it.isNotBlank() }?.let { prefs.lastBillUnits = it }
                                newClosing.takeIf { it.isNotBlank() }?.let { prefs.lastClosingBalance = it }
                            } catch (_: Exception) {}
                        }

                        override fun onTodaysDetailsCaptured(jsonPayload: String) {
                            try {
                                val obj = JSONObject(jsonPayload)
                                val prefs = (applicationContext as JbvnlApp).prefs
                                obj.optString("forecast", "").trim().takeIf { it.isNotBlank() }?.let { prefs.portalMonthForecast = it }
                                obj.optString("readingDateTime", "").trim().takeIf { it.isNotBlank() }?.let { prefs.portalReadingDateTime = it }
                            } catch (_: Exception) {}
                        }

                        override fun onCaptchaDetected() {
                            finish(SyncOutcome.CaptchaRequired)
                        }

                        override fun onLoginSuccess() {
                            // Handled by timed sequence
                        }
                    }),
                    "JbvnlBridge"
                )

                wv.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        view.evaluateJavascript(script, null)

                        if (!sequenceScheduled) {
                            sequenceScheduled = true

                            // 1. Auto-login with Account/SC Number + Password -> "Lets Go"
                            mainHandler.postDelayed({
                                val accJson = JSONObject.quote(account)
                                val pwdJson = JSONObject.quote(password)
                                view.evaluateJavascript("window.jbvnlRunLogin($accJson, $pwdJson);", null)
                            }, 2500)

                            // 2. Navigate to #/consPattern
                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlNavigateToConsumption();", null)
                            }, 9000)

                            // 3. Select 30 Days • KWH • Graph View (triggers 30-day API call)
                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlSelect30DaysGraph();", null)
                            }, 13500)

                            // 4. Save PNG snapshot of the 30-day ECharts graph
                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlCaptureGraphImage();", null)
                            }, 18000)

                            // 5. Fallback graph capture + switch to Table View for DOM extraction
                            mainHandler.postDelayed({
                                if (graphSavedPath == null) {
                                    view.evaluateJavascript("window.jbvnlCaptureGraphImage();", null)
                                }
                                view.evaluateJavascript("window.jbvnlSelect30DaysAndTable();", null)
                            }, 22000)

                            // 6. Extract 30-day rows from ECharts/Table if API wasn't caught
                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlExtractGraphData();", null)
                            }, 25000)

                            // 7. Navigate to View Profile (#/profile) -> Name & Available Balance
                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlNavigateToProfile();", null)
                            }, 29000)

                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlExtractProfileData();", null)
                            }, 33000)

                            // 8. Navigate to View Estimated Consumption (#/estimatedCon)
                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlNavigateToEstimatedCon();", null)
                            }, 36000)

                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlExtractEstimatedData();", null)
                            }, 40000)

                            // 9. Navigate to Monthly-Billhistory (#/spmMonthlyBillhistory)
                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlNavigateToMonthlyBillHistory();", null)
                            }, 43000)

                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlExtractLastMonthlyBill();", null)
                            }, 47000)

                            // 10. Navigate to View Today's Details (#/todaysDetails)
                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlNavigateToTodaysDetails();", null)
                            }, 50000)

                            mainHandler.postDelayed({
                                view.evaluateJavascript("window.jbvnlExtractTodaysDetails();", null)
                            }, 54000)

                            // 11. Complete with all captured data
                            mainHandler.postDelayed({
                                if (bestRecords.isNotEmpty()) {
                                    finish(SyncOutcome.Success(bestRecords, graphSavedPath))
                                } else {
                                    finish(SyncOutcome.Timeout)
                                }
                            }, 57000)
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

    private sealed class SyncOutcome {
        data class Success(
            val records: List<ConsumptionRecord>,
            val graphPath: String?
        ) : SyncOutcome()

        data object CaptchaRequired : SyncOutcome()
        data object Timeout : SyncOutcome()
        data class Error(val message: String) : SyncOutcome()
    }
}
