package com.example.jbvnltracker.ui

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.jbvnltracker.JbvnlApp
import com.example.jbvnltracker.data.SecurePrefs
import com.example.jbvnltracker.databinding.ActivitySettingsBinding
import com.example.jbvnltracker.worker.DailySyncScheduler

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private val app by lazy { application as JbvnlApp }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }

        val prefs = app.prefs
        binding.etAccountNumber.setText(prefs.accountNumber)
        binding.etPassword.setText(prefs.password)
        binding.etPortalUrl.setText(prefs.portalLoginUrl)
        binding.switchDailySync.isChecked = prefs.dailySyncEnabled
        binding.etSyncHour.setText(prefs.syncHourOfDay.toString())
        binding.switchAlertOnChange.isChecked = prefs.alertOnReadingChange
        binding.etHighUsageLimit.setText(prefs.highUsageThreshold.toString())
        binding.etTariffRate.setText(prefs.tariffPerUnit.toString())

        binding.btnSaveSettings.setOnClickListener {
            val account = binding.etAccountNumber.text?.toString()?.trim().orEmpty()
            val password = binding.etPassword.text?.toString().orEmpty()
            val url = binding.etPortalUrl.text?.toString()?.trim()
                .takeIf { !it.isNullOrBlank() } ?: SecurePrefs.DEFAULT_LOGIN_URL
            val hour = binding.etSyncHour.text?.toString()?.toIntOrNull()?.coerceIn(0, 23) ?: 9
            val enabled = binding.switchDailySync.isChecked
            val alertOnChange = binding.switchAlertOnChange.isChecked
            val limit = binding.etHighUsageLimit.text?.toString()?.toFloatOrNull()?.coerceAtLeast(0.1f)
                ?: SecurePrefs.DEFAULT_HIGH_USAGE_THRESHOLD
            val tariff = binding.etTariffRate.text?.toString()?.toFloatOrNull()?.coerceAtLeast(0.5f)
                ?: SecurePrefs.DEFAULT_TARIFF_PER_UNIT

            if (account.isBlank() || password.isBlank()) {
                Toast.makeText(this, "Account number and password are required", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            prefs.accountNumber = account
            prefs.password = password
            prefs.portalLoginUrl = url
            prefs.dailySyncEnabled = enabled
            prefs.syncHourOfDay = hour
            prefs.alertOnReadingChange = alertOnChange
            prefs.highUsageThreshold = limit
            prefs.tariffPerUnit = tariff

            if (enabled) {
                DailySyncScheduler.schedule(this, hour)
            } else {
                DailySyncScheduler.cancel(this)
            }

            Toast.makeText(this, "Settings saved securely", Toast.LENGTH_SHORT).show()
            finish()
        }
    }
}
