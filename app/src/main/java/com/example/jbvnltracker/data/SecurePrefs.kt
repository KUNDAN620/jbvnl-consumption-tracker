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

    // Fields from View Profile (#/profile)
    var consumerName: String
        get() = prefs.getString(KEY_CONSUMER_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CONSUMER_NAME, value.trim()).apply()

    var availableBalance: String
        get() = prefs.getString(KEY_AVAILABLE_BALANCE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_AVAILABLE_BALANCE, value.trim()).apply()

    // Fields from View Estimated Consumption (#/estimatedCon)
    var tillDateConsumption: String
        get() = prefs.getString(KEY_TILL_DATE_CON, "") ?: ""
        set(value) = prefs.edit().putString(KEY_TILL_DATE_CON, value.trim()).apply()

    var dailyAverageConsumption: String
        get() = prefs.getString(KEY_DAILY_AVG_CON, "") ?: ""
        set(value) = prefs.edit().putString(KEY_DAILY_AVG_CON, value.trim()).apply()

    var expectedMonthlyConsumption: String
        get() = prefs.getString(KEY_EXPECTED_MONTHLY_CON, "") ?: ""
        set(value) = prefs.edit().putString(KEY_EXPECTED_MONTHLY_CON, value.trim()).apply()

    var lastReadingTimestamp: Long
        get() = prefs.getLong(KEY_LAST_READING_TIME, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_READING_TIME, value).apply()

    // Fields from Monthly-Billhistory (#/spmMonthlyBillhistory)
    var lastBillMonth: String
        get() = prefs.getString(KEY_LAST_BILL_MONTH, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_BILL_MONTH, value.trim()).apply()

    var lastPresentKwh: String
        get() = prefs.getString(KEY_LAST_PRESENT_KWH, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_PRESENT_KWH, value.trim()).apply()

    var lastPreviousKwh: String
        get() = prefs.getString(KEY_LAST_PREVIOUS_KWH, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_PREVIOUS_KWH, value.trim()).apply()

    var lastBillUnits: String
        get() = prefs.getString(KEY_LAST_BILL_UNITS, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_BILL_UNITS, value.trim()).apply()

    var lastClosingBalance: String
        get() = prefs.getString(KEY_LAST_CLOSING_BALANCE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_CLOSING_BALANCE, value.trim()).apply()

    // Exact fields from View Today's Details (#/todaysDetails)
    var portalMonthForecast: String
        get() = prefs.getString(KEY_PORTAL_MONTH_FORECAST, "") ?: ""
        set(value) = prefs.edit().putString(KEY_PORTAL_MONTH_FORECAST, value.trim()).apply()

    var portalReadingDateTime: String
        get() = prefs.getString(KEY_PORTAL_READING_DATETIME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_PORTAL_READING_DATETIME, value.trim()).apply()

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
        private const val KEY_CONSUMER_NAME = "consumer_name"
        private const val KEY_AVAILABLE_BALANCE = "available_balance"
        private const val KEY_TILL_DATE_CON = "till_date_consumption"
        private const val KEY_DAILY_AVG_CON = "daily_avg_consumption"
        private const val KEY_EXPECTED_MONTHLY_CON = "expected_monthly_consumption"
        private const val KEY_LAST_READING_TIME = "last_reading_timestamp"
        private const val KEY_LAST_BILL_MONTH = "last_bill_month"
        private const val KEY_LAST_PRESENT_KWH = "last_present_kwh"
        private const val KEY_LAST_PREVIOUS_KWH = "last_previous_kwh"
        private const val KEY_LAST_BILL_UNITS = "last_bill_units"
        private const val KEY_LAST_CLOSING_BALANCE = "last_closing_balance"
        private const val KEY_PORTAL_MONTH_FORECAST = "portal_month_forecast"
        private const val KEY_PORTAL_READING_DATETIME = "portal_reading_datetime"

        const val DEFAULT_LOGIN_URL = "https://cportal.jbvnl.co.in/cportal/#/user/login"
        const val DEFAULT_HIGH_USAGE_THRESHOLD = 5.0f
    }
}
