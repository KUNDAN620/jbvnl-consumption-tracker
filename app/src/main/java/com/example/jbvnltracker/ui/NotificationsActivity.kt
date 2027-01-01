package com.example.jbvnltracker.ui

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.jbvnltracker.JbvnlApp
import com.example.jbvnltracker.databinding.ActivityNotificationsBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NotificationsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityNotificationsBinding
    private lateinit var adapter: NotificationAdapter
    private val app by lazy { application as JbvnlApp }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityNotificationsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }

        adapter = NotificationAdapter()
        binding.rvNotifications.layoutManager = LinearLayoutManager(this)
        binding.rvNotifications.adapter = adapter

        binding.btnClearAll.setOnClickListener {
            lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    app.database.notificationDao().clearAllDeletable()
                }
                android.widget.Toast.makeText(
                    this@NotificationsActivity,
                    "Cleared normal alerts (ALTERED logs are permanently locked)",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }

        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                app.database.notificationDao().markAllRead()
            }
        }

        lifecycleScope.launch {
            app.database.notificationDao().observeAll().collectLatest { list ->
                adapter.submitList(list)
                binding.tvNotifCount.text = "Saved notifications: ${list.size}"
                binding.tvEmptyNotifs.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
            }
        }
    }
}
