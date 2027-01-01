package com.example.jbvnltracker.util

import android.content.Context
import android.util.Base64
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saves daily 30-day graph PNG snapshots captured from the ECharts canvas.
 */
object GraphSnapshotManager {

    private const val DIR_NAME = "graph_snapshots"

    fun saveBase64Png(context: Context, dataUrl: String): File? {
        return try {
            val cleaned = dataUrl.substringAfter("base64,", dataUrl).trim()
            if (cleaned.isEmpty()) return null
            val bytes = Base64.decode(cleaned, Base64.DEFAULT)
            if (bytes.isEmpty()) return null

            val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val file = File(dir, "graph_$dateStr.png")
            file.writeBytes(bytes)
            file
        } catch (_: Exception) {
            null
        }
    }

    fun getLatestSnapshot(context: Context): File? {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) return null
        return dir.listFiles { f -> f.extension.equals("png", ignoreCase = true) }
            ?.maxByOrNull { it.lastModified() }
    }
}
