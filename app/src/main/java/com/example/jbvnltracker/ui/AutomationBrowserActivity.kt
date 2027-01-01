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
import com.example.jbvnltracker.databinding.ActivityAutomationBrowserBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class AutomationBrowserActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAutomationBrowserBinding
    private val app by lazy { application as JbvnlApp }
    private val handler = Handler(Looper.getMainLooper())

    private var scriptText: String = ""
    private var autoLoginAttempted = false
    private var autoNavAttempted = false
    private var totalCaptured = 0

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
                        withContext(Dispatchers.IO) {
                            app.database.consumptionDao().upsertAll(parsed)
                        }
                        totalCaptured += parsed.size
                        app.prefs.lastSyncTimeMillis = System.currentTimeMillis()
                        app.prefs.lastSyncStatus = "Captured $totalCaptured point(s) ($source)"
                        binding.tvLogStatus.text = "Saved ${parsed.size} reading(s) from $source!"
                        Toast.makeText(
                            this@AutomationBrowserActivity,
                            "Saved ${parsed.size} consumption reading(s)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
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

                if (!autoLoginAttempted) {
                    autoLoginAttempted = true
                    handler.postDelayed({ runAutoLogin() }, 2000)
                    handler.postDelayed({
                        if (!autoNavAttempted) {
                            autoNavAttempted = true
                            runOpenConsumption()
                        }
                    }, 8500)
                    handler.postDelayed({
                        binding.webView.evaluateJavascript("window.jbvnlSelect30DaysAndTable();", null)
                    }, 12500)
                    handler.postDelayed({ runCaptureGraph() }, 15500)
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
        binding.btnOpenConsumption.setOnClickListener { runOpenConsumption() }
        binding.btnCaptureNow.setOnClickListener { runCaptureGraph() }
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
