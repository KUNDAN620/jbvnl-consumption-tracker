package com.example.jbvnltracker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Persistent in-app notification log stored date/time-wise.
 */
@Entity(tableName = "notification_logs")
data class NotificationLog(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val type: String, // SYNC | ALTERED | HIGH_USAGE | WARNING
    val title: String,
    val message: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val isRead: Boolean = false
)
