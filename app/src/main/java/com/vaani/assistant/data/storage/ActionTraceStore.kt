package com.vaani.assistant.data.storage

import android.content.Context
import com.vaani.assistant.data.model.ActionTraceEntry
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Pure JVM formatter/serializer for DSH-style traceable action session logs.
 * Sanitizes arguments so tokens, keys, passwords, and OTPs are never stored.
 */
object TraceLogFormatter {
    private val SENSITIVE_KEY_REGEX = Regex(
        "(api[_-]?key|token|secret|password|passwd|otp|pin|auth|authorization|cookie)",
        RegexOption.IGNORE_CASE
    )
    private const val MAX_ARGS_LEN = 120
    private const val MAX_DETAIL_LEN = 160

    fun summarizeArgs(argsJson: String): String {
        val trimmed = argsJson.trim()
        if (trimmed.isEmpty() || trimmed == "{}") return "—"
        return runCatching {
            val obj = JSONObject(trimmed)
            val keys = obj.keys().asSequence().toList()
            if (keys.isEmpty()) return "—"
            val joined = keys.joinToString(", ") { k ->
                val v = if (SENSITIVE_KEY_REGEX.containsMatchIn(k)) {
                    "[redacted]"
                } else {
                    val raw = obj.opt(k)?.toString().orEmpty()
                        .replace('\n', ' ')
                        .replace('\r', ' ')
                        .trim()
                    if (raw.length > 42) raw.take(39) + "…" else raw
                }
                "$k=$v"
            }
            if (joined.length > MAX_ARGS_LEN) joined.take(MAX_ARGS_LEN - 1) + "…" else joined
        }.getOrElse {
            if (trimmed.length > MAX_ARGS_LEN) trimmed.take(MAX_ARGS_LEN - 1) + "…" else trimmed
        }
    }

    fun formatLatency(latencyMs: Long): String {
        val safe = latencyMs.coerceAtLeast(0L)
        return if (safe < 1000L) "$safe ms" else String.format(java.util.Locale.US, "%.1f s", safe / 1000.0)
    }

    fun sanitizeDetail(detail: String): String {
        val clean = detail.replace('\n', ' ').replace('\r', ' ').trim()
        return if (clean.length > MAX_DETAIL_LEN) clean.take(MAX_DETAIL_LEN - 1) + "…" else clean
    }

    fun toJson(entry: ActionTraceEntry): JSONObject = JSONObject().apply {
        put("id", entry.id)
        put("timestamp", entry.timestamp)
        put("providerLabel", entry.providerLabel)
        put("toolName", entry.toolName)
        put("argsSummary", entry.argsSummary)
        put("latencyMs", entry.latencyMs)
        put("success", entry.success)
        put("detail", entry.detail)
    }

    fun fromJson(obj: JSONObject): ActionTraceEntry = ActionTraceEntry(
        id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
        timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
        providerLabel = obj.optString("providerLabel", "Agent"),
        toolName = obj.optString("toolName", "unknown"),
        argsSummary = obj.optString("argsSummary", "—"),
        latencyMs = obj.optLong("latencyMs", 0L).coerceAtLeast(0L),
        success = obj.optBoolean("success", true),
        detail = obj.optString("detail", "")
    )
}

class ActionTraceStore(context: Context) {

    private val prefs = context.getSharedPreferences("vaani_action_traces", Context.MODE_PRIVATE)

    @Synchronized
    fun loadTraces(): List<ActionTraceEntry> {
        val raw = prefs.getString(KEY_TRACES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    add(TraceLogFormatter.fromJson(arr.getJSONObject(i)))
                }
            }.sortedByDescending { it.timestamp }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun record(
        providerLabel: String,
        toolName: String,
        argsJson: String,
        latencyMs: Long,
        success: Boolean,
        detail: String
    ): ActionTraceEntry {
        val entry = ActionTraceEntry(
            providerLabel = providerLabel.trim().ifBlank { "Agent" },
            toolName = toolName.trim().ifBlank { "action" },
            argsSummary = TraceLogFormatter.summarizeArgs(argsJson),
            latencyMs = latencyMs.coerceAtLeast(0L),
            success = success,
            detail = TraceLogFormatter.sanitizeDetail(detail)
        )
        val updated = (listOf(entry) + loadTraces()).take(MAX_ENTRIES)
        save(updated)
        return entry
    }

    @Synchronized
    fun clear() {
        prefs.edit().remove(KEY_TRACES).apply()
    }

    private fun save(entries: List<ActionTraceEntry>) {
        val arr = JSONArray()
        for (entry in entries) {
            arr.put(TraceLogFormatter.toJson(entry))
        }
        prefs.edit().putString(KEY_TRACES, arr.toString()).apply()
    }

    companion object {
        private const val KEY_TRACES = "traces"
        private const val MAX_ENTRIES = 120
    }
}
