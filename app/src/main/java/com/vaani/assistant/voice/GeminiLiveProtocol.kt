package com.vaani.assistant.voice

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.sqrt

data class LiveFunctionCall(
    val id: String,
    val name: String,
    val args: JSONObject
)

sealed interface LiveServerEvent {
    data object SetupComplete : LiveServerEvent
    data class AudioChunk(val base64Pcm24k: String) : LiveServerEvent
    data class TextChunk(val text: String) : LiveServerEvent
    data class InputTranscript(val text: String) : LiveServerEvent
    data class OutputTranscript(val text: String) : LiveServerEvent
    data class ToolCall(val calls: List<LiveFunctionCall>) : LiveServerEvent
    data object Interrupted : LiveServerEvent
    data object TurnComplete : LiveServerEvent
    data class ServerError(val message: String) : LiveServerEvent
    data object Unknown : LiveServerEvent
}

/**
 * Pure JVM protocol encoder/decoder for Gemini Live API (`BidiGenerateContent` WebSocket).
 * Kept Android-free so unit tests verify every frame format directly.
 */
object GeminiLiveProtocol {
    const val DEFAULT_LIVE_MODEL = "models/gemini-3.8-live"
    const val FALLBACK_LIVE_MODEL = "models/gemini-3.1-flash-live-preview"
    const val LEGACY_LIVE_MODEL = "models/gemini-2.5-flash-native-audio-preview-12-2025"
    const val INPUT_SAMPLE_RATE = 16000
    const val OUTPUT_SAMPLE_RATE = 24000

    fun wsUrl(apiKey: String): String =
        "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=${apiKey.trim()}"

    fun buildSetupMessage(
        model: String,
        voiceName: String,
        systemPrompt: String,
        toolsArray: JSONArray,
        enableTranscriptions: Boolean = true,
        disableThinking: Boolean = false,
        enableFastVad: Boolean = true
    ): JSONObject {
        val genConfig = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put(
                "speechConfig",
                JSONObject().put(
                    "voiceConfig",
                    JSONObject().put(
                        "prebuiltVoiceConfig",
                        JSONObject().put("voiceName", voiceName.ifBlank { "Leda" })
                    )
                )
            )
        if (disableThinking) {
            genConfig.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
        }
        val setup = JSONObject()
            .put("model", if (model.startsWith("models/")) model else "models/$model")
            .put("generationConfig", genConfig)
            .put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemPrompt))
                )
            )
            .put("tools", toolsArray)
        if (enableFastVad) {
            setup.put(
                "realtimeInputConfig",
                JSONObject().put(
                    "automaticActivityDetection",
                    JSONObject()
                        .put("startOfSpeechSensitivity", "START_SENSITIVITY_HIGH")
                        .put("endOfSpeechSensitivity", "END_SENSITIVITY_HIGH")
                        .put("prefixPaddingMs", 120)
                        .put("silenceDurationMs", 420)
                )
            )
        }
        if (enableTranscriptions) {
            setup.put("inputAudioTranscription", JSONObject())
            setup.put("outputAudioTranscription", JSONObject())
        }
        return JSONObject().put("setup", setup)
    }

    fun compactToolOutputForLive(name: String, payload: JSONObject): JSONObject {
        if (name != "read_screen") return payload
        val elements = payload.optJSONArray("elements") ?: return payload
        val trimmed = JSONArray()
        val limit = elements.length().coerceAtMost(42)
        for (i in 0 until limit) {
            val el = elements.optJSONObject(i) ?: continue
            val copy = JSONObject()
            copy.put("id", el.optInt("id"))
            copy.put("cx_pct", el.optInt("cx_pct"))
            copy.put("cy_pct", el.optInt("cy_pct"))
            el.optString("text").takeIf { it.isNotBlank() }?.let { copy.put("text", it.take(48)) }
            el.optString("desc").takeIf { it.isNotBlank() }?.let { copy.put("desc", it.take(48)) }
            el.optString("hint").takeIf { it.isNotBlank() }?.let { copy.put("hint", it.take(32)) }
            if (el.optBoolean("editable")) copy.put("editable", true)
            if (el.optBoolean("clickable")) copy.put("clickable", true)
            trimmed.put(copy)
        }
        return JSONObject()
            .put("ok", payload.optBoolean("ok", true))
            .put("package", payload.optString("package"))
            .put("element_count", trimmed.length())
            .put("elements", trimmed)
            .put("message", payload.optString("message").take(80))
    }

    fun buildAudioChunkMessage(base64Pcm16k: String, legacyMediaChunks: Boolean = false): JSONObject =
        if (legacyMediaChunks) {
            JSONObject().put(
                "realtimeInput",
                JSONObject().put(
                    "mediaChunks",
                    JSONArray().put(
                        JSONObject()
                            .put("mimeType", "audio/pcm;rate=$INPUT_SAMPLE_RATE")
                            .put("data", base64Pcm16k)
                    )
                )
            )
        } else {
            JSONObject().put(
                "realtimeInput",
                JSONObject().put(
                    "audio",
                    JSONObject()
                        .put("mimeType", "audio/pcm;rate=$INPUT_SAMPLE_RATE")
                        .put("data", base64Pcm16k)
                )
            )
        }

    fun buildTextInputMessage(text: String): JSONObject =
        JSONObject().put(
            "realtimeInput",
            JSONObject().put("text", text)
        )

    fun friendlyDisconnectReason(raw: String): String {
        val lower = raw.lowercase()
        return when {
            lower.contains("401") || lower.contains("api key") || lower.contains("api_key") || lower.contains("unauthenticated") ->
                "Invalid Gemini key — check Studio"
            lower.contains("403") || lower.contains("permission") ->
                "Gemini key permission blocked (403)"
            lower.contains("429") || lower.contains("quota") || lower.contains("resource_exhausted") ->
                "Free quota busy (429) — wait a sec"
            lower.contains("404") || lower.contains("not found") ->
                "Live model unavailable — retrying"
            lower.contains("1007") || lower.contains("invalid") ->
                "Live setup rejected — check trace"
            lower.contains("unable to resolve") || lower.contains("timeout") || lower.contains("failed to connect") || lower.contains("network") ->
                "Weak internet — check connection"
            else -> raw.trim().take(48).ifBlank { "Live disconnected" }
        }
    }

    fun buildToolResponseMessage(
        callId: String,
        name: String,
        outputPayload: JSONObject
    ): JSONObject = JSONObject().put(
        "toolResponse",
        JSONObject().put(
            "functionResponses",
            JSONArray().put(
                JSONObject()
                    .put("id", callId)
                    .put("name", name)
                    .put("response", JSONObject().put("output", outputPayload))
            )
        )
    )

    fun buildImageTurnMessage(base64Jpeg: String, caption: String): JSONObject =
        JSONObject().put(
            "clientContent",
            JSONObject()
                .put(
                    "turns",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put(
                                "parts",
                                JSONArray()
                                    .put(
                                        JSONObject().put(
                                            "inlineData",
                                            JSONObject()
                                                .put("mimeType", "image/jpeg")
                                                .put("data", base64Jpeg)
                                        )
                                    )
                                    .put(JSONObject().put("text", caption))
                            )
                    )
                )
                .put("turnComplete", true)
        )

    fun parseServerMessage(rawJson: String): List<LiveServerEvent> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return listOf(LiveServerEvent.Unknown)
        val events = mutableListOf<LiveServerEvent>()

        root.optJSONObject("error")?.let { err ->
            val msg = err.optString("message", err.toString())
            events.add(LiveServerEvent.ServerError(msg))
            return events
        }

        if (root.has("setupComplete")) {
            events.add(LiveServerEvent.SetupComplete)
        }

        root.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { arr ->
            val calls = mutableListOf<LiveFunctionCall>()
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                val id = c.optString("id", "call_$i")
                val name = c.optString("name").trim()
                if (name.isEmpty()) continue
                val args = c.optJSONObject("args") ?: JSONObject()
                calls.add(LiveFunctionCall(id = id, name = name, args = args))
            }
            if (calls.isNotEmpty()) {
                events.add(LiveServerEvent.ToolCall(calls))
            }
        }

        root.optJSONObject("serverContent")?.let { sc ->
            if (sc.optBoolean("interrupted", false)) {
                events.add(LiveServerEvent.Interrupted)
            }
            sc.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
                events.add(LiveServerEvent.InputTranscript(it))
            }
            sc.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let {
                events.add(LiveServerEvent.OutputTranscript(it))
            }
            sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val text = part.optString("text")
                    if (text.isNotBlank() && !part.optBoolean("thought", false)) {
                        events.add(LiveServerEvent.TextChunk(text))
                    }
                    part.optJSONObject("inlineData")?.let { inline ->
                        val mime = inline.optString("mimeType")
                        val data = inline.optString("data")
                        if (data.isNotBlank() && mime.startsWith("audio/pcm", ignoreCase = true)) {
                            events.add(LiveServerEvent.AudioChunk(data))
                        }
                    }
                }
            }
            if (sc.optBoolean("turnComplete", false)) {
                events.add(LiveServerEvent.TurnComplete)
            }
        }

        return if (events.isEmpty()) listOf(LiveServerEvent.Unknown) else events
    }

    fun pcmRmsNormalized(buf: ShortArray, count: Int): Float {
        if (count <= 0) return 0f
        var sumSq = 0.0
        for (i in 0 until count) {
            val s = buf[i].toDouble()
            sumSq += s * s
        }
        val rms = sqrt(sumSq / count) / 32768.0
        return (rms * 14.0).toFloat().coerceIn(0f, 1f)
    }

    fun pcm16LeBytesRmsNormalized(bytes: ByteArray): Float {
        val samples = bytes.size / 2
        if (samples <= 0) return 0f
        var sumSq = 0.0
        var i = 0
        while (i + 1 < bytes.size) {
            val lo = bytes[i].toInt() and 0xFF
            val hi = bytes[i + 1].toInt() shl 8
            val sample = (lo or hi).toShort().toDouble()
            sumSq += sample * sample
            i += 2
        }
        val rms = sqrt(sumSq / samples) / 32768.0
        return (rms * 6.5).toFloat().coerceIn(0f, 1f)
    }
}
