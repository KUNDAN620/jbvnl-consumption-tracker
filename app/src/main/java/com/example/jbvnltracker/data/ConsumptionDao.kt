package com.example.jbvnltracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ConsumptionDao {

    @Query("SELECT * FROM consumption_records ORDER BY capturedAtMillis DESC, readingDate DESC")
    fun observeAll(): Flow<List<ConsumptionRecord>>

    @Query("SELECT * FROM consumption_records ORDER BY readingDate DESC, capturedAtMillis DESC")
    suspend fun getAllOnce(): List<ConsumptionRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(records: List<ConsumptionRecord>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: ConsumptionRecord)

    @Query("SELECT COUNT(*) FROM consumption_records")
    suspend fun count(): Int

    @Query("DELETE FROM consumption_records WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM consumption_records")
    suspend fun clearAll()
}
