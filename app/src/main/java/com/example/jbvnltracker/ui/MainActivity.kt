package com.example.jbvnltracker.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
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
import com.example.jbvnltracker.databinding.ActivityMainBinding
import com.example.jbvnltracker.util.CsvExporter
import com.example.jbvnltracker.util.GraphSnapshotManager
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: ConsumptionAdapter
    private val app by lazy { application as JbvnlApp }

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Optional permission for daily sync notifications */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        adapter = ConsumptionAdapter()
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

        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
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
        maybeAskNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        refreshSummary()
    }

    private fun refreshSummary() {
        val prefs = app.prefs
        val account = prefs.accountNumber
        binding.tvAccountSummary.text = if (account.isNotBlank()) {
            "Account: ${maskAccount(account)}"
        } else {
            "Account: Not configured"
        }

        val lastTime = if (prefs.lastSyncTimeMillis > 0L) {
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date(prefs.lastSyncTimeMillis))
        } else {
            "—"
        }
        binding.tvSyncStatus.text = "Status: ${prefs.lastSyncStatus}\nLast sync: $lastTime"

        val alertText = prefs.lastAlertSummary.ifBlank { "No alerts" }
        val changeFlag = if (prefs.alertOnReadingChange) "on" else "off"
        binding.tvAlertSummary.text =
            "Alerts: $alertText • Limit: ${String.format(Locale.US, "%.1f", prefs.highUsageThreshold)}u/day • Change alert: $changeFlag"

        // Display latest saved 30-day graph PNG snapshot
        val graphFile = prefs.lastGraphPath
            .takeIf { it.isNotBlank() }
            ?.let { File(it) }
            ?.takeIf { it.exists() }
            ?: GraphSnapshotManager.getLatestSnapshot(this)

        if (graphFile != null && graphFile.exists()) {
            val bitmap = BitmapFactory.decodeFile(graphFile.absolutePath)
            if (bitmap != null) {
                binding.cardGraphSnapshot.visibility = View.VISIBLE
                binding.ivGraphSnapshot.setImageBitmap(bitmap)
                val graphDate = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
                    .format(Date(graphFile.lastModified()))
                binding.tvGraphTitle.text = "Latest 30-Day Graph Snapshot ($graphDate)"
            }
        } else {
            binding.cardGraphSnapshot.visibility = View.GONE
        }
    }

    private fun observeRecords() {
        lifecycleScope.launch {
            app.database.consumptionDao().observeAll().collectLatest { list ->
                adapter.submitList(list)
                binding.tvRecordCount.text = "Saved readings: ${list.size}"
                binding.tvEmptyState.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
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
