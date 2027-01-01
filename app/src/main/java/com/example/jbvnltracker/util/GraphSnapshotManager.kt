package com.example.jbvnltracker.util

import android.content.Context
import android.content.Intent
import android.util.Base64
import androidx.core.content.FileProvider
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
        return getAllSnapshots(context).firstOrNull()
    }

    fun getAllSnapshots(context: Context): List<File> {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> f.extension.equals("png", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    fun shareSnapshot(context: Context, file: File) {
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Graph Snapshot"))
    }
}
