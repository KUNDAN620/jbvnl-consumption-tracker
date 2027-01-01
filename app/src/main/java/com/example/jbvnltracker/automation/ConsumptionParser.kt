package com.example.jbvnltracker.automation

import com.example.jbvnltracker.data.ConsumptionRecord
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Normalizes extracted chart arrays or intercepted JSON API payloads into ConsumptionRecord rows.
 */
object ConsumptionParser {

    private val LABEL_KEYS = listOf(
        "lpDate", "lp_date", "label", "date", "readingDate", "billMonth", "month", "monthYear",
        "period", "day", "x", "name", "bill_month", "consumption_date"
    )

    private val VALUE_KEYS = listOf(
        "kWImp", "kwImp", "kWhImp", "kwhImp", "value", "units", "unit", "kwh", "consumption",
        "billedUnits", "totalUnits", "y", "energy", "units_consumed", "netUnits"
    )

    fun parse(accountNumber: String, source: String, rawJson: String): List<ConsumptionRecord> {
        val trimmed = rawJson.trim()
        val results = mutableListOf<ConsumptionRecord>()
        val now = System.currentTimeMillis()
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(now))

        try {
            if (trimmed.startsWith("[")) {
                extractFromArray(JSONArray(trimmed), accountNumber, source, now, results)
            } else if (trimmed.startsWith("{")) {
                val obj = JSONObject(trimmed)
                val inner = obj.opt("data")
                when (inner) {
                    is JSONArray -> extractFromArray(inner, accountNumber, source, now, results)
                    is JSONObject -> extractFromObjectRecursively(inner, accountNumber, source, now, results)
                    else -> extractFromObjectRecursively(obj, accountNumber, source, now, results)
                }
            }
        } catch (_: Exception) {
            return emptyList()
        }

        // Deduplicate by readingDate, keeping the latest value
        return results
            .groupBy { it.readingDate.ifBlank { todayStr } }
            .values
            .map { it.last() }
    }

    private fun extractFromArray(
        arr: JSONArray,
        accountNumber: String,
        source: String,
        now: Long,
        out: MutableList<ConsumptionRecord>
    ) {
        for (i in 0 until arr.length()) {
            val item = arr.opt(i) ?: continue
            if (item is JSONObject) {
                val label = findString(item, LABEL_KEYS)
                val value = findDouble(item, VALUE_KEYS)
                if (!label.isNullOrBlank() && value != null && value >= 0.0) {
                    out.add(
                        ConsumptionRecord(
                            accountNumber = accountNumber,
                            readingDate = label.trim(),
                            unitsKwh = value,
                            rawLabel = item.optString("series", ""),
                            source = source,
                            capturedAtMillis = now
                        )
                    )
                } else {
                    extractFromObjectRecursively(item, accountNumber, source, now, out)
                }
            }
        }
    }

    private fun extractFromObjectRecursively(
        obj: JSONObject,
        accountNumber: String,
        source: String,
        now: Long,
        out: MutableList<ConsumptionRecord>,
        depth: Int = 0
    ) {
        if (depth > 4) return

        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = obj.opt(key)
            when (value) {
                is JSONArray -> extractFromArray(value, accountNumber, source, now, out)
                is JSONObject -> extractFromObjectRecursively(value, accountNumber, source, now, out, depth + 1)
            }
        }
    }

    private fun findString(obj: JSONObject, keys: List<String>): String? {
        val objKeys = obj.keys()
        val keyMap = mutableMapOf<String, String>()
        while (objKeys.hasNext()) {
            val k = objKeys.next()
            keyMap[k.lowercase(Locale.US)] = k
        }
        for (candidate in keys) {
            val actualKey = keyMap[candidate.lowercase(Locale.US)] ?: continue
            val value = obj.optString(actualKey, "").trim()
            if (value.isNotBlank() && value != "null") return value
        }
        return null
    }

    private fun findDouble(obj: JSONObject, keys: List<String>): Double? {
        val objKeys = obj.keys()
        val keyMap = mutableMapOf<String, String>()
        while (objKeys.hasNext()) {
            val k = objKeys.next()
            keyMap[k.lowercase(Locale.US)] = k
        }
        for (candidate in keys) {
            val actualKey = keyMap[candidate.lowercase(Locale.US)] ?: continue
            val raw = obj.opt(actualKey) ?: continue
            val parsed = when (raw) {
                is Number -> raw.toDouble()
                is String -> raw.replace(",", "").trim().toDoubleOrNull()
                else -> null
            }
            if (parsed != null && !parsed.isNaN() && !parsed.isInfinite()) return parsed
        }
        return null
    }
}
