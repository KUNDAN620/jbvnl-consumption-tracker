package com.example.jbvnltracker.data

import kotlin.math.abs

/**
 * Compares newly captured 30-day readings against previously saved Room records.
 * Detects:
 * 1. Altered historical readings (same date, different kWh value).
 * 2. High daily consumption above the user threshold (default: 5.0 units/kWh).
 */
object AlertAnalyzer {

    data class AlteredReading(
        val readingDate: String,
        val oldUnits: Double,
        val newUnits: Double
    )

    data class AnalysisResult(
        val alteredReadings: List<AlteredReading>,
        val highUsageReadings: List<ConsumptionRecord>
    )

    fun analyze(
        existing: List<ConsumptionRecord>,
        incoming: List<ConsumptionRecord>,
        highUsageThreshold: Double,
        tolerance: Double = 0.01
    ): AnalysisResult {
        val existingByDate = existing.associateBy { it.readingDate.trim() }

        val altered = mutableListOf<AlteredReading>()
        incoming.forEach { newRec ->
            val key = newRec.readingDate.trim()
            val prev = existingByDate[key]
            if (prev != null && abs(newRec.unitsKwh - prev.unitsKwh) > tolerance) {
                altered.add(
                    AlteredReading(
                        readingDate = key,
                        oldUnits = prev.unitsKwh,
                        newUnits = newRec.unitsKwh
                    )
                )
            }
        }

        // Only alert on high usage for the latest reading or newly added/changed high days
        val latestIncoming = incoming.maxByOrNull { it.readingDate }
        val highUsage = incoming.filter { rec ->
            val isNew = !existingByDate.containsKey(rec.readingDate.trim())
            val isLatest = latestIncoming != null && rec.readingDate == latestIncoming.readingDate
            rec.unitsKwh > highUsageThreshold && (isNew || isLatest)
        }

        return AnalysisResult(
            alteredReadings = altered,
            highUsageReadings = highUsage
        )
    }
}
