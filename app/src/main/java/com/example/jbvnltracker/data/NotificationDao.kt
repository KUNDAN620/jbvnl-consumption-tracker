package com.example.jbvnltracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {

    @Query("SELECT * FROM notification_logs ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<NotificationLog>>

    @Query("SELECT COUNT(*) FROM notification_logs WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Insert
    suspend fun insert(log: NotificationLog)

    @Query("UPDATE notification_logs SET isRead = 1 WHERE isRead = 0")
    suspend fun markAllRead()

    @Query("DELETE FROM notification_logs WHERE type != 'ALTERED'")
    suspend fun clearAllDeletable()
}
