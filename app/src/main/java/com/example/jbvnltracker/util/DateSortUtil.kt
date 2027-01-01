package com.example.jbvnltracker.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Parses portal date strings (e.g. "01-01-2027", "2026-12-31", "28-Dec-2026")
 * into real epoch millis so sorting "Last 7 Days" is chronological, never alphabetical.
 */
object DateSortUtil {

    private val FORMAT_PATTERNS = listOf(
        "yyyy-MM-dd'T'HH:mm:ss",
        "yyyy-MM-dd HH:mm:ss",
        "dd-MM-yyyy HH:mm:ss",
        "dd/MM/yyyy HH:mm:ss",
        "yyyy-MM-dd",
        "dd-MM-yyyy",
        "dd/MM/yyyy",
        "d-M-yyyy",
        "d/M/yyyy",
        "dd-MMM-yyyy",
        "dd MMM yyyy",
        "d-MMM-yyyy",
        "d MMM yyyy",
        "MMM dd, yyyy",
        "dd-MMM-yy",
        "dd/MM/yy"
    )

    fun parseToMillis(raw: String): Long {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return 0L
        for (pattern in FORMAT_PATTERNS) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = true
                }
                val parsed = fmt.parse(cleaned)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {}
        }
        return 0L
    }

    fun formatDayLabel(raw: String): String {
        val millis = parseToMillis(raw)
        if (millis <= 0L) return raw
        return SimpleDateFormat("EEE, dd MMM yyyy", Locale.US).format(Date(millis))
    }
}
