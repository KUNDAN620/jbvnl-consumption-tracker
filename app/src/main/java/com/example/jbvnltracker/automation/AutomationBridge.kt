package com.example.jbvnltracker.automation

import android.webkit.JavascriptInterface

/**
 * Receives events and extracted consumption payloads from portal_automation.js.
 */
class AutomationBridge(
    private val listener: Listener
) {

    interface Listener {
        fun onStatus(message: String)
        fun onDataCaptured(source: String, jsonPayload: String)
        fun onGraphImageCaptured(base64DataUrl: String)
        fun onCaptchaDetected()
        fun onLoginSuccess()
    }

    @JavascriptInterface
    fun onStatus(message: String) {
        listener.onStatus(message)
    }

    @JavascriptInterface
    fun onDataCaptured(source: String, jsonPayload: String) {
        listener.onDataCaptured(source, jsonPayload)
    }

    @JavascriptInterface
    fun onGraphImageCaptured(base64DataUrl: String) {
        listener.onGraphImageCaptured(base64DataUrl)
    }

    @JavascriptInterface
    fun onCaptchaDetected() {
        listener.onCaptchaDetected()
    }

    @JavascriptInterface
    fun onLoginSuccess() {
        listener.onLoginSuccess()
    }
}
