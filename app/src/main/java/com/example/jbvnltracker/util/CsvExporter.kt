package com.example.jbvnltracker.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.jbvnltracker.data.ConsumptionRecord
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExporter {

    fun shareCsv(context: Context, records: List<ConsumptionRecord>) {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val fileName = "jbvnl_consumption_${
            SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        }.csv"
        val file = File(exportDir, fileName)

        val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("AccountNumber,ReadingDate,UnitsKwh,Series,Source,CapturedAt")
        records.forEach { r ->
            sb.appendLine(
                "${escape(r.accountNumber)},${escape(r.readingDate)},${r.unitsKwh},${escape(r.rawLabel)},${escape(r.source)},${escape(dateFmt.format(Date(r.capturedAtMillis)))}"
            )
        }
        file.writeText(sb.toString())

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export Consumption CSV"))
    }

    private fun escape(value: String): String {
        val safe = value.replace("\"", "\"\"")
        return if (safe.contains(",") || safe.contains("\"") || safe.contains("\n")) "\"$safe\"" else safe
    }
}
