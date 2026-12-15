package com.disastermesh.app.diagnostics

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class StructuredLogEntry(
    val timestampMs: Long,
    val isoTime: String,
    val tag: String,
    val message: String,
)

class MeshEventLogger(private val context: Context) {

    private val json = Json { encodeDefaults = true }
    private val dateFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    private val logDir = File(context.filesDir, "logs").apply { mkdirs() }
    val logFile = File(logDir, "mesh_log.jsonl")

    private val _recentLogs = MutableStateFlow<List<String>>(emptyList())
    val recentLogs: StateFlow<List<String>> = _recentLogs.asStateFlow()

    @Synchronized
    fun log(tag: String, message: String) {
        val now = System.currentTimeMillis()
        val formattedTime = dateFormat.format(Date(now))
        val entry = StructuredLogEntry(now, formattedTime, tag, message)
        val line = "[$formattedTime] [$tag] $message"
        try {
            logFile.appendText(json.encodeToString(entry) + "\n")
        } catch (_: Exception) {
        }
        val updated = (_recentLogs.value + line).takeLast(120)
        _recentLogs.value = updated
    }

    fun exportLogIntent(): Intent? {
        if (!logFile.exists()) return null
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            logFile,
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Kotamangalam Disaster Mesh Logs")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    @Synchronized
    fun clearLogs() {
        if (logFile.exists()) logFile.delete()
        _recentLogs.value = emptyList()
    }
}
