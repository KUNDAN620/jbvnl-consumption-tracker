package com.example.jbvnltracker.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.jbvnltracker.JbvnlApp
import com.example.jbvnltracker.automation.AutomationBridge
import com.example.jbvnltracker.automation.ConsumptionParser
import com.example.jbvnltracker.data.AlertAnalyzer
import com.example.jbvnltracker.data.HistoryRetentionHelper
import com.example.jbvnltracker.databinding.ActivityAutomationBrowserBinding
import com.example.jbvnltracker.util.GraphSnapshotManager
import com.example.jbvnltracker.util.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class AutomationBrowserActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAutomationBrowserBinding
    private val app by lazy { application as JbvnlApp }
    private val handler = Handler(Looper.getMainLooper())

    private var scriptText: String = ""
    private var autoSequenceStarted = false
    private var latestSavedCount = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAutomationBrowserBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }

        scriptText = assets.open("portal_automation.js").bufferedReader().use { it.readText() }

        setupWebView()
        setupManualControls()

        binding.webView.loadUrl(app.prefs.portalLoginUrl)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(binding.webView, true)

        binding.webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            userAgentString = userAgentString.replace("; wv", "")
        }

        binding.webView.addJavascriptInterface(
            AutomationBridge(object : AutomationBridge.Listener {
                override fun onStatus(message: String) {
                    runOnUiThread { binding.tvLogStatus.text = message }
                }

                override fun onDataCaptured(source: String, jsonPayload: String) {
                    val account = app.prefs.accountNumber
                    val parsed = ConsumptionParser.parse(account, source, jsonPayload)
                    if (parsed.isEmpty()) return

                    lifecycleScope.launch {
                        val threshold = app.prefs.highUsageThreshold.toDouble()
                        val existing = withContext(Dispatchers.IO) {
                            app.database.consumptionDao().getAllOnce()
                        }
                        val analysis = AlertAnalyzer.analyze(
                            existing = existing,
                            incoming = parsed,
                            highUsageThreshold = threshold
                        )

                        withContext(Dispatchers.IO) {
                            app.database.consumptionDao().upsertAll(parsed)
                            HistoryRetentionHelper.enforceRolling90Days(app.database.consumptionDao())
                        }

                        val alertNotes = buildList {
                            if (app.prefs.alertOnReadingChange && analysis.alteredReadings.isNotEmpty()) {
                                NotificationHelper.showAlteredReadingsAlert(
                                    this@AutomationBrowserActivity,
                                    analysis.alteredReadings
                                )
                                add("${analysis.alteredReadings.size} altered")
                            }
                            if (analysis.highUsageReadings.isNotEmpty()) {
                                NotificationHelper.showHighUsageAlert(
                                    this@AutomationBrowserActivity,
                                    analysis.highUsageReadings,
                                    threshold
                                )
                                add("${analysis.highUsageReadings.size} high (>${threshold}u)")
                            }
                        }

                        latestSavedCount = maxOf(latestSavedCount, parsed.size)
                        app.prefs.lastSyncTimeMillis = System.currentTimeMillis()
                        app.prefs.lastReadingTimestamp = System.currentTimeMillis()
                        app.prefs.lastSyncStatus = "Saved $latestSavedCount day(s) ($source)"
                        app.prefs.lastAlertSummary = if (alertNotes.isEmpty()) {
                            "No alerts"
                        } else {
                            alertNotes.joinToString(" • ")
                        }

                        binding.tvLogStatus.text =
                            "Saved ${parsed.size} reading(s) from $source!" +
                                if (alertNotes.isNotEmpty()) " (${alertNotes.joinToString(", ")})" else ""
                        Toast.makeText(
                            this@AutomationBrowserActivity,
                            "Saved ${parsed.size} consumption reading(s)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }

                override fun onGraphImageCaptured(base64DataUrl: String) {
                    lifecycleScope.launch {
                        val file = withContext(Dispatchers.IO) {
                            GraphSnapshotManager.saveBase64Png(
                                this@AutomationBrowserActivity,
                                base64DataUrl
                            )
                        }
                        if (file != null) {
                            app.prefs.lastGraphPath = file.absolutePath
                            binding.tvLogStatus.text = "30-day graph picture saved!"
                            Toast.makeText(
                                this@AutomationBrowserActivity,
                                "30-day graph picture saved",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }

                override fun onProfileCaptured(jsonPayload: String) {
                    try {
                        val obj = JSONObject(jsonPayload)
                        val name = obj.optString("consumerName", "").trim()
                        val bal = obj.optString("availableBalance", "").trim()
                        if (name.isNotBlank()) app.prefs.consumerName = name
                        if (bal.isNotBlank()) app.prefs.availableBalance = bal
                        runOnUiThread {
                            binding.tvLogStatus.text = "Saved Profile (Name & Balance)!"
                        }
                    } catch (_: Exception) {}
                }

                override fun onEstimateCaptured(jsonPayload: String) {
                    try {
                        val obj = JSONObject(jsonPayload)
                        val till = obj.optString("tillDateConsumption", "").trim()
                        val avg = obj.optString("dailyAverageConsumption", "").trim()
                        val exp = obj.optString("expectedMonthlyConsumption", "").trim()
                        if (till.isNotBlank()) app.prefs.tillDateConsumption = till
                        if (avg.isNotBlank()) app.prefs.dailyAverageConsumption = avg
                        if (exp.isNotBlank()) app.prefs.expectedMonthlyConsumption = exp
                        runOnUiThread {
                            binding.tvLogStatus.text = "Saved Estimated Consumption data!"
                        }
                    } catch (_: Exception) {}
                }

                override fun onMonthlyBillCaptured(jsonPayload: String) {
                    try {
                        val obj = JSONObject(jsonPayload)
                        val newMonth = obj.optString("billMonth", "").trim()
                        val newPresent = obj.optString("presentKwh", "").trim()
                        val newPrev = obj.optString("previousKwh", "").trim()
                        val newUnits = obj.optString("billUnits", "").trim()
                        val newClosing = obj.optString("closingBalance", "").trim()

                        val oldMonth = app.prefs.lastBillMonth
                        if (oldMonth.isNotBlank() && (newMonth.isBlank() || oldMonth.equals(newMonth, ignoreCase = true))) {
                            val changes = mutableListOf<String>()
                            if (app.prefs.lastBillUnits.isNotBlank() && newUnits.isNotBlank() && app.prefs.lastBillUnits != newUnits) {
                                changes.add("Units: ${app.prefs.lastBillUnits} → $newUnits")
                            }
                            if (app.prefs.lastPresentKwh.isNotBlank() && newPresent.isNotBlank() && app.prefs.lastPresentKwh != newPresent) {
                                changes.add("Present KWH: ${app.prefs.lastPresentKwh} → $newPresent")
                            }
                            if (app.prefs.lastPreviousKwh.isNotBlank() && newPrev.isNotBlank() && app.prefs.lastPreviousKwh != newPrev) {
                                changes.add("Previous KWH: ${app.prefs.lastPreviousKwh} → $newPrev")
                            }
                            if (changes.isNotEmpty()) {
                                NotificationHelper.showCustomAlteredAlert(
                                    this@AutomationBrowserActivity,
                                    "Bill Data Altered! ($oldMonth)",
                                    changes.joinToString("\n")
                                )
                            }
                        }

                        newMonth.takeIf { it.isNotBlank() }?.let { app.prefs.lastBillMonth = it }
                        newPresent.takeIf { it.isNotBlank() }?.let { app.prefs.lastPresentKwh = it }
                        newPrev.takeIf { it.isNotBlank() }?.let { app.prefs.lastPreviousKwh = it }
                        newUnits.takeIf { it.isNotBlank() }?.let { app.prefs.lastBillUnits = it }
                        newClosing.takeIf { it.isNotBlank() }?.let { app.prefs.lastClosingBalance = it }
                        runOnUiThread {
                            binding.tvLogStatus.text = "Saved Last Monthly Bill History!"
                        }
                    } catch (_: Exception) {}
                }

                override fun onTodaysDetailsCaptured(jsonPayload: String) {
                    try {
                        val obj = JSONObject(jsonPayload)
                        obj.optString("forecast", "").trim().takeIf { it.isNotBlank() }?.let { app.prefs.portalMonthForecast = it }
                        obj.optString("readingDateTime", "").trim().takeIf { it.isNotBlank() }?.let { app.prefs.portalReadingDateTime = it }
                        runOnUiThread {
                            binding.tvLogStatus.text = "Saved Forecast & Reading Date/Time!"
                        }
                    } catch (_: Exception) {}
                }

                override fun onCaptchaDetected() {
                    runOnUiThread {
                        binding.tvLogStatus.text =
                            "CAPTCHA detected — please complete verification manually."
                    }
                }

                override fun onLoginSuccess() {
                    runOnUiThread {
                        binding.tvLogStatus.text = "Logged in — opening Consumption Pattern..."
                    }
                }
            }),
            "JbvnlBridge"
        )

        binding.webView.webChromeClient = WebChromeClient()
        binding.webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                binding.tvLogStatus.text = "Loaded: ${url ?: ""}"
                view.evaluateJavascript(scriptText, null)

                if (!autoSequenceStarted) {
                    autoSequenceStarted = true
                    // 1. Login
                    handler.postDelayed({ runAutoLogin() }, 2000)
                    // 2. Navigate to Consumption Pattern
                    handler.postDelayed({ runOpenConsumption() }, 8500)
                    // 3. Select 30 Days • KWH • Graph View
                    handler.postDelayed({
                        binding.webView.evaluateJavascript("window.jbvnlSelect30DaysGraph();", null)
                    }, 12500)
                    // 4. Save PNG snapshot of the 30-day graph
                    handler.postDelayed({
                        binding.webView.evaluateJavascript("window.jbvnlCaptureGraphImage();", null)
                    }, 16500)
                    // 5. Also capture table rows for 30 days
                    handler.postDelayed({
                        binding.webView.evaluateJavascript("window.jbvnlSelect30DaysAndTable();", null)
                    }, 19000)
                    handler.postDelayed({ runCaptureGraph() }, 21500)
                    // 6. Capture Profile (Name & Available Balance)
                    handler.postDelayed({
                        binding.webView.evaluateJavascript("window.jbvnlNavigateToProfile();", null)
                    }, 24500)
                    handler.postDelayed({
                        binding.webView.evaluateJavascript("window.jbvnlExtractProfileData();", null)
                    }, 28000)
                    // 7. Capture Estimated Consumption (Till date, Daily avg, Expected monthly)
                    handler.postDelayed({
                        binding.webView.evaluateJavascript("window.jbvnlNavigateToEstimatedCon();", null)
                    }, 31000)
                    handler.postDelayed({
                        binding.webView.evaluateJavascript("window.jbvnlExtractEstimatedData();", null)
                    }, 34500)
                    // 8. Capture Last Monthly Bill History (#/spmMonthlyBillhistory)
                    handler.postDelayed({
                        binding.webView.evaluateJavascript("window.jbvnlNavigateToMonthlyBillHistory();", null)
                    }, 37500)
                    handler.postDelayed({
                        binding.webView.evaluateJavascript("window.jbvnlExtractLastMonthlyBill();", null)
                    }, 41500)
                    // 9. Capture Today's Details (Forecast & Date/Time of Reading)
                    handler.postDelayed({
                        binding.webView.evaluateJavascript("window.jbvnlNavigateToTodaysDetails();", null)
                    }, 44500)
                    handler.postDelayed({
                        binding.webView.evaluateJavascript("window.jbvnlExtractTodaysDetails();", null)
                    }, 48000)
                }
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame) {
                    binding.tvLogStatus.text = "Load error: ${error.description}"
                }
            }
        }
    }

    private fun setupManualControls() {
        binding.btnAutoLogin.setOnClickListener { runAutoLogin() }
        binding.btnOpenConsumption.setOnClickListener {
            runOpenConsumption()
            handler.postDelayed({
                binding.webView.evaluateJavascript("window.jbvnlSelect30DaysGraph();", null)
            }, 2500)
        }
        binding.btnCaptureNow.setOnClickListener {
            binding.webView.evaluateJavascript("window.jbvnlCaptureGraphImage();", null)
            handler.postDelayed({ runCaptureGraph() }, 800)
        }
    }

    private fun runAutoLogin() {
        val accJson = JSONObject.quote(app.prefs.accountNumber)
        val pwdJson = JSONObject.quote(app.prefs.password)
        binding.webView.evaluateJavascript("window.jbvnlRunLogin($accJson, $pwdJson);", null)
    }

    private fun runOpenConsumption() {
        binding.webView.evaluateJavascript("window.jbvnlNavigateToConsumption();", null)
    }

    private fun runCaptureGraph() {
        binding.webView.evaluateJavascript("window.jbvnlExtractGraphData();", null)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        binding.webView.stopLoading()
        binding.webView.destroy()
        super.onDestroy()
    }
}
