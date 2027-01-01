package com.example.jbvnltracker.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.jbvnltracker.JbvnlApp
import com.example.jbvnltracker.R
import com.example.jbvnltracker.databinding.ActivityMainBinding
import com.example.jbvnltracker.util.CsvExporter
import com.example.jbvnltracker.util.DateSortUtil
import com.example.jbvnltracker.util.GraphSnapshotManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: MonthGroupAdapter
    private val app by lazy { application as JbvnlApp }
    private var currentGraphPath: String? = null

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Optional permission for daily sync notifications */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        adapter = MonthGroupAdapter { app.prefs.highUsageThreshold.toDouble() }
        binding.rvConsumption.layoutManager = LinearLayoutManager(this)
        binding.rvConsumption.adapter = adapter

        binding.btnRunNow.setOnClickListener {
            if (!app.prefs.hasCredentials()) {
                Toast.makeText(this, "Please add account number & password first", Toast.LENGTH_SHORT).show()
                startActivity(Intent(this, SettingsActivity::class.java))
            } else {
                startActivity(Intent(this, AutomationBrowserActivity::class.java))
            }
        }

        binding.btnNotifications.setOnClickListener {
            startActivity(Intent(this, NotificationsActivity::class.java))
        }

        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.cardGraphSnapshot.setOnClickListener {
            val intent = Intent(this, GraphViewerActivity::class.java)
            if (!currentGraphPath.isNullOrBlank()) {
                intent.putExtra(GraphViewerActivity.EXTRA_GRAPH_PATH, currentGraphPath)
            }
            startActivity(intent)
        }

        binding.btnExportCsv.setOnClickListener {
            lifecycleScope.launch {
                val rows = withContext(Dispatchers.IO) {
                    app.database.consumptionDao().getAllOnce()
                }
                if (rows.isEmpty()) {
                    Toast.makeText(this@MainActivity, "No records to export yet", Toast.LENGTH_SHORT).show()
                } else {
                    CsvExporter.shareCsv(this@MainActivity, rows)
                }
            }
        }

        observeRecords()
        observeUnreadNotifications()
        maybeAskNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        refreshSummary()
    }

    private fun refreshSummary() {
        val prefs = app.prefs
        val account = prefs.accountNumber
        binding.tvConsumerName.text = prefs.consumerName.ifBlank { "Consumer Name: —" }
        binding.tvAccountSummary.text = if (account.isNotBlank()) {
            "Account: ${maskAccount(account)}"
        } else {
            "Account: Not configured"
        }
        if (prefs.availableBalance.isNotBlank()) {
            val rawBal = prefs.availableBalance
            val numericBal = rawBal
                .replace("₹", "")
                .replace("Rs.", "", ignoreCase = true)
                .replace("Rs", "", ignoreCase = true)
                .replace(",", "")
                .trim()
                .toDoubleOrNull()
            binding.tvAvailableBalance.text = "Available Balance: ₹$rawBal"
            if (numericBal != null && numericBal < 0.0) {
                // Negative balance -> RED rounded pill (dark theme)
                binding.tvAvailableBalance.setTextColor(Color.parseColor("#F85149"))
                binding.tvAvailableBalance.setBackgroundResource(R.drawable.bg_pill_red)
            } else {
                // Positive / zero balance -> GREEN rounded pill (dark theme)
                binding.tvAvailableBalance.setTextColor(Color.parseColor("#3FB950"))
                binding.tvAvailableBalance.setBackgroundResource(R.drawable.bg_pill_green)
            }
        } else {
            binding.tvAvailableBalance.text = "Available Balance: —"
            binding.tvAvailableBalance.setTextColor(Color.parseColor("#8B949E"))
            binding.tvAvailableBalance.setBackgroundResource(R.drawable.bg_pill_gray)
        }

        // Exact values from View Estimated Consumption (#/estimatedCon)
        binding.tvStatTillDate.text = prefs.tillDateConsumption.ifBlank { "—" }
        binding.tvStatAvg.text = prefs.dailyAverageConsumption.ifBlank { "—" }
        binding.tvStatExpectedMonthly.text = prefs.expectedMonthlyConsumption.ifBlank { "—" }

        // Last Monthly Bill Summary (#/spmMonthlyBillhistory)
        binding.tvLastBillTitle.text = formatBillSummaryTitle(prefs.lastBillMonth)
        binding.tvLastBillMonth.text = if (prefs.lastBillMonth.isNotBlank()) "Bill: ${prefs.lastBillMonth}" else "Month: —"
        binding.tvBillPresentKwh.text = prefs.lastPresentKwh.ifBlank { "—" }
        binding.tvBillPrevKwh.text = prefs.lastPreviousKwh.ifBlank { "—" }
        binding.tvBillUnits.text = prefs.lastBillUnits.ifBlank { "—" }
        val unitsNum = parseNumeric(prefs.lastBillUnits)
        if (unitsNum != null) {
            if (unitsNum > 200.0) {
                binding.boxBillUnits.setBackgroundResource(R.drawable.bg_pill_red)
                binding.tvBillUnitsLabel.setTextColor(Color.parseColor("#F85149"))
                binding.tvBillUnits.setTextColor(Color.parseColor("#F85149"))
            } else {
                binding.boxBillUnits.setBackgroundResource(R.drawable.bg_pill_green)
                binding.tvBillUnitsLabel.setTextColor(Color.parseColor("#3FB950"))
                binding.tvBillUnits.setTextColor(Color.parseColor("#3FB950"))
            }
        } else {
            binding.boxBillUnits.setBackgroundResource(R.drawable.bg_subbox_neutral)
            binding.tvBillUnitsLabel.setTextColor(Color.parseColor("#8B949E"))
            binding.tvBillUnits.setTextColor(Color.parseColor("#58A6FF"))
        }

        if (prefs.lastClosingBalance.isNotBlank()) {
            val cbRaw = prefs.lastClosingBalance
            val cbNum = parseNumeric(cbRaw)
            binding.tvBillClosingBalance.text = "Closing Balance: ₹$cbRaw"
            if (cbNum != null && cbNum < 0.0) {
                binding.tvBillClosingBalance.setTextColor(Color.parseColor("#F85149"))
                binding.tvBillClosingBalance.setBackgroundResource(R.drawable.bg_pill_red)
            } else {
                binding.tvBillClosingBalance.setTextColor(Color.parseColor("#3FB950"))
                binding.tvBillClosingBalance.setBackgroundResource(R.drawable.bg_pill_green)
            }
        } else {
            binding.tvBillClosingBalance.text = "Closing Balance: —"
            binding.tvBillClosingBalance.setTextColor(Color.parseColor("#8B949E"))
            binding.tvBillClosingBalance.setBackgroundResource(R.drawable.bg_pill_gray)
        }

        binding.tvAutoBadge.text = if (prefs.dailySyncEnabled) "AUTO DAILY" else "MANUAL"

        val lastTime = if (prefs.lastSyncTimeMillis > 0L) {
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date(prefs.lastSyncTimeMillis))
        } else {
            "—"
        }
        binding.tvSyncStatus.text = "Status: ${prefs.lastSyncStatus}\nLast sync: $lastTime"

        // Simple Forecast & Date/Time of Reading directly from View Today's Details (#/todaysDetails)
        binding.tvForecastValue.text = prefs.portalMonthForecast.ifBlank { "—" }
        val portalReadingDt = prefs.portalReadingDateTime
        val readingTimeText = if (portalReadingDt.isNotBlank()) {
            portalReadingDt
        } else {
            val fallbackMs = prefs.lastReadingTimestamp.takeIf { it > 0L } ?: prefs.lastSyncTimeMillis
            if (fallbackMs > 0L) {
                SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.US).format(Date(fallbackMs))
            } else {
                "—"
            }
        }
        binding.tvReadingDateTime.text = "Date & Time of Reading: $readingTimeText"

        val alertText = prefs.lastAlertSummary.ifBlank { "No alerts" }
        val changeFlag = if (prefs.alertOnReadingChange) "on" else "off"
        binding.tvAlertSummary.text =
            "Alerts: $alertText • Limit: ${String.format(Locale.US, "%.1f", prefs.highUsageThreshold)}u/day • Change: $changeFlag"

        // Display latest saved 30-day graph PNG snapshot
        val graphFile = prefs.lastGraphPath
            .takeIf { it.isNotBlank() }
            ?.let { File(it) }
            ?.takeIf { it.exists() }
            ?: GraphSnapshotManager.getLatestSnapshot(this)

        if (graphFile != null && graphFile.exists()) {
            currentGraphPath = graphFile.absolutePath
            val bitmap = BitmapFactory.decodeFile(graphFile.absolutePath)
            if (bitmap != null) {
                binding.cardGraphSnapshot.visibility = View.VISIBLE
                binding.ivGraphSnapshot.setImageBitmap(bitmap)
                val graphDate = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
                    .format(Date(graphFile.lastModified()))
                binding.tvGraphTitle.text = "Latest 30-Day Graph ($graphDate)"
            }
        } else {
            currentGraphPath = null
            binding.cardGraphSnapshot.visibility = View.GONE
        }
    }

    private fun observeRecords() {
        lifecycleScope.launch {
            app.database.consumptionDao().observeAll().collectLatest { list ->
                // Sort chronologically (newest real date first) and keep rolling 90 days
                val sortedByDate = list.sortedWith(
                    compareByDescending<com.example.jbvnltracker.data.ConsumptionRecord> {
                        DateSortUtil.parseToMillis(it.readingDate)
                    }.thenByDescending { it.readingDate }
                )

                val monthKeyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
                val monthLabelFmt = SimpleDateFormat("MMMM yyyy", Locale.US)

                val grouped = sortedByDate.groupBy { rec ->
                    val ms = DateSortUtil.parseToMillis(rec.readingDate)
                    if (ms > 0L) {
                        monthKeyFmt.format(Date(ms))
                    } else {
                        "unknown"
                    }
                }.entries.sortedByDescending { it.key }.map { (key, recs) ->
                    val label = if (key != "unknown") {
                        val ms = DateSortUtil.parseToMillis(recs.first().readingDate)
                        if (ms > 0L) monthLabelFmt.format(Date(ms)) else key
                    } else {
                        "Other Readings"
                    }
                    MonthGroup(
                        monthKey = key,
                        monthLabel = label,
                        totalUnits = recs.sumOf { it.unitsKwh },
                        records = recs
                    )
                }

                adapter.submitGroups(grouped)
                binding.tvRecordCount.text = "${list.size} / 90 days"
                binding.tvEmptyState.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE

                if (list.isNotEmpty()) {
                    val peak = list.maxByOrNull { it.unitsKwh }
                    binding.tvStatPeak.text = if (peak != null) {
                        String.format(Locale.US, "%.1f kWh (%s)", peak.unitsKwh, peak.readingDate)
                    } else {
                        "—"
                    }
                    if (app.prefs.dailyAverageConsumption.isBlank()) {
                        val avg = list.sumOf { it.unitsKwh } / list.size
                        binding.tvStatAvg.text = String.format(Locale.US, "%.2f kWh", avg)
                    }
                } else {
                    binding.tvStatPeak.text = "—"
                }
            }
        }
    }

    private fun formatBillSummaryTitle(rawMonth: String): String {
        val ms = DateSortUtil.parseToMillis(rawMonth)
        if (ms > 0L) {
            val monthName = SimpleDateFormat("MMMM", Locale.US).format(Date(ms))
            return "$monthName Month Bill Summary"
        }
        val lower = rawMonth.lowercase(Locale.US)
        val months = listOf(
            "jan" to "January", "feb" to "February", "mar" to "March",
            "apr" to "April", "may" to "May", "jun" to "June",
            "jul" to "July", "aug" to "August", "sep" to "September",
            "oct" to "October", "nov" to "November", "dec" to "December"
        )
        val matched = months.firstOrNull { lower.contains(it.first) }
        return if (matched != null) "${matched.second} Month Bill Summary" else "December Month Bill Summary"
    }

    private fun parseNumeric(raw: String): Double? {
        if (raw.isBlank()) return null
        val match = Regex("-?\\d+(?:\\.\\d+)?").find(raw.replace(",", "")) ?: return null
        return match.value.toDoubleOrNull()
    }

    private fun observeUnreadNotifications() {
        lifecycleScope.launch {
            app.database.notificationDao().observeUnreadCount().collectLatest { unread ->
                binding.btnNotifications.text = if (unread > 0) "Alerts ($unread)" else "Alerts"
            }
        }
    }

    private fun maskAccount(account: String): String {
        return if (account.length > 4) {
            "•".repeat(account.length - 4) + account.takeLast(4)
        } else {
            account
        }
    }

    private fun maybeAskNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
