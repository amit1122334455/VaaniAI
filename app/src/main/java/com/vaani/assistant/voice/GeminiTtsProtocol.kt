package com.vaani.assistant.voice

import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure JVM protocol & WAV helper for Gemini 3.8 TTS (`/v1beta/interactions`).
 * Keeps Android APIs out so unit tests verify every payload and audio parser directly.
 */
object GeminiTtsProtocol {
    const val INTERACTIONS_URL = "https://generativelanguage.googleapis.com/v1beta/interactions"
    const val PRIMARY_TTS_MODEL = "gemini-3.8-flash-lite-tts"
    const val EXPRESSIVE_TTS_MODEL = "gemini-3.8-flash-tts"
    const val LEGACY_TTS_MODEL = "gemini-2.5-flash-preview-tts"

    /**
     * Builds the official Gemini 3.8 TTS Interactions API request.
     * Stage/emotion instructions are isolated inside `speech_metadata.style`
     * so `text` is treated strictly as the verbatim transcript.
     */
    fun buildInteractionsRequest(
        model: String,
        verbatimText: String,
        stylePrompt: String,
        voiceName: String
    ): JSONObject {
        val textContent = JSONObject()
            .put("type", "text")
            .put("text", verbatimText)
        if (stylePrompt.isNotBlank()) {
            textContent.put(
                "annotations",
                JSONArray().put(
                    JSONObject()
                        .put("type", "speech_metadata")
                        .put("style", stylePrompt.trim())
                )
            )
        }
        return JSONObject()
            .put("model", model)
            .put(
                "input",
                JSONArray().put(
                    JSONObject()
                        .put("type", "user_input")
                        .put("content", JSONArray().put(textContent))
                )
            )
            .put("response_format", JSONObject().put("type", "audio"))
            .put(
                "generation_config",
                JSONObject().put(
                    "speech_config",
                    JSONArray().put(
                        JSONObject().put("voice", voiceName.ifBlank { "Leda" })
                    )
                )
            )
    }

    /**
     * Extracts the last base64 audio block (`(data, mimeType)`) from an Interactions API response.
     * Matches official schema: `steps[].content[]` where `step.type == "model_output"` and `item.type == "audio"`.
     */
    fun extractAudioFromInteractionsResponse(rawJson: String): Pair<String, String>? {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        var lastAudio: Pair<String, String>? = null

        val steps = root.optJSONArray("steps")
        if (steps != null) {
            for (i in 0 until steps.length()) {
                val step = steps.optJSONObject(i) ?: continue
                if (step.optString("type") != "model_output") continue
                val content = step.optJSONArray("content") ?: continue
                for (j in 0 until content.length()) {
                    val item = content.optJSONObject(j) ?: continue
                    if (item.optString("type") == "audio") {
                        val data = item.optString("data")
                        if (data.isNotBlank()) {
                            val mime = item.optString("mime_type", item.optString("mimeType", "audio/wav"))
                            lastAudio = data to mime
                        }
                    }
                }
            }
        }

        // Also handle flattened output_audio shape if returned by an intermediary proxy
        if (lastAudio == null) {
            root.optJSONObject("output_audio")?.let { audio ->
                val data = audio.optString("data")
                if (data.isNotBlank()) {
                    val mime = audio.optString("mime_type", audio.optString("mimeType", "audio/wav"))
                    lastAudio = data to mime
                }
            }
        }

        return lastAudio
    }

    /**
     * Parses a standard RIFF/WAVE 16-bit PCM buffer into `(rawPcmBytes, sampleRate)`.
     * Returns null if input is not a valid uncompressed 16-bit PCM WAV.
     */
    fun extractPcmFromWav(wavBytes: ByteArray): Pair<ByteArray, Int>? {
        if (wavBytes.size < 44) return null
        val isRiff = wavBytes[0] == 'R'.code.toByte() &&
            wavBytes[1] == 'I'.code.toByte() &&
            wavBytes[2] == 'F'.code.toByte() &&
            wavBytes[3] == 'F'.code.toByte()
        val isWave = wavBytes[8] == 'W'.code.toByte() &&
            wavBytes[9] == 'A'.code.toByte() &&
            wavBytes[10] == 'V'.code.toByte() &&
            wavBytes[11] == 'E'.code.toByte()
        if (!isRiff || !isWave) return null

        val buf = ByteBuffer.wrap(wavBytes).order(ByteOrder.LITTLE_ENDIAN)
        var offset = 12
        var sampleRate = 24000
        var bitsPerSample = 16
        var audioFormat = 1

        while (offset + 8 <= wavBytes.size) {
            val id = String(wavBytes, offset, 4, Charsets.US_ASCII)
            val size = buf.getInt(offset + 4)
            if (size < 0) return null
            val bodyStart = offset + 8
            val nextOffset = bodyStart + size + (size and 1)

            when (id) {
                "fmt " -> {
                    if (size < 16 || bodyStart + 16 > wavBytes.size) return null
                    audioFormat = buf.getShort(bodyStart).toInt() and 0xFFFF
                    sampleRate = buf.getInt(bodyStart + 4)
                    bitsPerSample = buf.getShort(bodyStart + 14).toInt() and 0xFFFF
                }
                "data" -> {
                    if (audioFormat != 1 || bitsPerSample != 16 || sampleRate <= 0) return null
                    val end = (bodyStart + size).coerceAtMost(wavBytes.size)
                    if (end <= bodyStart) return null
                    return wavBytes.copyOfRange(bodyStart, end) to sampleRate
                }
            }
            if (nextOffset <= offset) return null
            offset = nextOffset
        }
        return null
    }
}
