package com.example.jbvnltracker.data

import com.example.jbvnltracker.util.DateSortUtil

/**
 * Enforces a rolling 90-day FIFO history:
 * - Never deletes any reading while total count <= 90.
 * - When a 91st+ day arrives, deletes only the oldest reading(s) so exactly 90 latest days remain.
 */
object HistoryRetentionHelper {

    const val MAX_DAYS = 90

    suspend fun enforceRolling90Days(dao: ConsumptionDao) {
        val all = dao.getAllOnce()
        if (all.size <= MAX_DAYS) return

        val sortedNewestFirst = all.sortedWith(
            compareByDescending<ConsumptionRecord> { DateSortUtil.parseToMillis(it.readingDate) }
                .thenByDescending { it.readingDate }
                .thenByDescending { it.capturedAtMillis }
        )
        val toDeleteIds = sortedNewestFirst.drop(MAX_DAYS).map { it.id }
        if (toDeleteIds.isNotEmpty()) {
            dao.deleteByIds(toDeleteIds)
        }
    }
}
