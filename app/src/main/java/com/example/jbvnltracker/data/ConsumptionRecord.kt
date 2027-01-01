package com.example.jbvnltracker.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Stores one consumption reading per day/label (e.g., "2027-01-01" or "Jan 2027").
 */
@Entity(
    tableName = "consumption_records",
    indices = [Index(value = ["accountNumber", "readingDate"], unique = true)]
)
data class ConsumptionRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val accountNumber: String,
    val readingDate: String,
    val unitsKwh: Double,
    val rawLabel: String = "",
    val source: String = "AUTO", // AUTO | API | CHART | TABLE | MANUAL
    val capturedAtMillis: Long = System.currentTimeMillis()
)
