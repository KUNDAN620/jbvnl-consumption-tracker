package com.example.jbvnltracker.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Stores JBVNL credentials and automation settings securely using Android Keystore.
 * Credentials are never hardcoded in source code.
 */
class SecurePrefs(context: Context) {

    private val prefs: SharedPreferences = createEncryptedPrefs(context)

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            context,
            FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    var accountNumber: String
        get() = prefs.getString(KEY_ACCOUNT_NUMBER, "") ?: ""
        set(value) = prefs.edit().putString(KEY_ACCOUNT_NUMBER, value.trim()).apply()

    var password: String
        get() = prefs.getString(KEY_PASSWORD, "") ?: ""
        set(value) = prefs.edit().putString(KEY_PASSWORD, value).apply()

    var portalLoginUrl: String
        get() = prefs.getString(KEY_PORTAL_URL, DEFAULT_LOGIN_URL) ?: DEFAULT_LOGIN_URL
        set(value) = prefs.edit().putString(KEY_PORTAL_URL, value.trim()).apply()

    var dailySyncEnabled: Boolean
        get() = prefs.getBoolean(KEY_DAILY_SYNC, true)
        set(value) = prefs.edit().putBoolean(KEY_DAILY_SYNC, value).apply()

    var syncHourOfDay: Int
        get() = prefs.getInt(KEY_SYNC_HOUR, 9) // Default 9:00 AM
        set(value) = prefs.edit().putInt(KEY_SYNC_HOUR, value.coerceIn(0, 23)).apply()

    var lastSyncTimeMillis: Long
        get() = prefs.getLong(KEY_LAST_SYNC_TIME, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_SYNC_TIME, value).apply()

    var lastSyncStatus: String
        get() = prefs.getString(KEY_LAST_SYNC_STATUS, "Never synced") ?: "Never synced"
        set(value) = prefs.edit().putString(KEY_LAST_SYNC_STATUS, value).apply()

    var highUsageThreshold: Float
        get() = prefs.getFloat(KEY_HIGH_USAGE_THRESHOLD, DEFAULT_HIGH_USAGE_THRESHOLD)
        set(value) = prefs.edit().putFloat(KEY_HIGH_USAGE_THRESHOLD, value.coerceAtLeast(0.1f)).apply()

    var alertOnReadingChange: Boolean
        get() = prefs.getBoolean(KEY_ALERT_ON_CHANGE, true)
        set(value) = prefs.edit().putBoolean(KEY_ALERT_ON_CHANGE, value).apply()

    var lastGraphPath: String
        get() = prefs.getString(KEY_LAST_GRAPH_PATH, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_GRAPH_PATH, value).apply()

    var lastAlertSummary: String
        get() = prefs.getString(KEY_LAST_ALERT_SUMMARY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_ALERT_SUMMARY, value).apply()

    var tariffPerUnit: Float
        get() = prefs.getFloat(KEY_TARIFF_PER_UNIT, DEFAULT_TARIFF_PER_UNIT)
        set(value) = prefs.edit().putFloat(KEY_TARIFF_PER_UNIT, value.coerceAtLeast(0.5f)).apply()

    fun hasCredentials(): Boolean = accountNumber.isNotBlank() && password.isNotBlank()

    companion object {
        private const val FILE_NAME = "jbvnl_secure_prefs"
        private const val KEY_ACCOUNT_NUMBER = "account_number"
        private const val KEY_PASSWORD = "password"
        private const val KEY_PORTAL_URL = "portal_url"
        private const val KEY_DAILY_SYNC = "daily_sync_enabled"
        private const val KEY_SYNC_HOUR = "sync_hour"
        private const val KEY_LAST_SYNC_TIME = "last_sync_time"
        private const val KEY_LAST_SYNC_STATUS = "last_sync_status"
        private const val KEY_HIGH_USAGE_THRESHOLD = "high_usage_threshold"
        private const val KEY_ALERT_ON_CHANGE = "alert_on_reading_change"
        private const val KEY_LAST_GRAPH_PATH = "last_graph_path"
        private const val KEY_LAST_ALERT_SUMMARY = "last_alert_summary"
        private const val KEY_TARIFF_PER_UNIT = "tariff_per_unit"

        const val DEFAULT_LOGIN_URL = "https://cportal.jbvnl.co.in/cportal/#/user/login"
        const val DEFAULT_HIGH_USAGE_THRESHOLD = 5.0f
        const val DEFAULT_TARIFF_PER_UNIT = 6.25f
    }
}
