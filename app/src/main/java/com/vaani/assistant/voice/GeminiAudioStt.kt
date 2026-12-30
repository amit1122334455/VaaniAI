package com.vaani.assistant.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

/**
 * Tier-2 Accuracy-First Hindi/Hinglish STT powered by existing Gemini API key (`audio/wav` inlineData).
 * Zero extra API keys, zero 838 MB local model downloads, gated by neural Silero VAD v6.
 */
class GeminiAudioStt {

    private val client = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(2, 2, TimeUnit.MINUTES))
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(16, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cancelled = false

    fun cancel() {
        cancelled = true
    }

    @SuppressLint("MissingPermission")
    suspend fun recordAndTranscribe(
        geminiApiKey: String,
        languageCode: String,
        context: Context? = null,
        onRms: (Float) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        cancelled = false
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        }.getOrElse { return@withContext Result.failure(it) }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            return@withContext Result.failure(IllegalStateException("AudioRecord init failed"))
        }

        val pcmOut = ByteArrayOutputStream(sampleRate * 6)
        val buf = ShortArray(1024)
        var heardSpeech = false
        var silenceMs = 0L
        val vad = SileroVadEngine.open(context)
        val startMs = System.currentTimeMillis()
        var lastChunkMs = startMs

        try {
            recorder.startRecording()
            while (!cancelled) {
                val read = recorder.read(buf, 0, buf.size)
                val now = System.currentTimeMillis()
                val elapsed = now - startMs
                if (elapsed > 9_000L) break
                if (read > 0) {
                    val chunk = ByteArray(read * 2)
                    for (i in 0 until read) {
                        val s = buf[i]
                        chunk[i * 2] = (s.toInt() and 0xFF).toByte()
                        chunk[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
                    }
                    pcmOut.write(chunk)
                    val decision = vad.analyze(buf, read, elapsed)
                    onRms(((decision.rms * 14.0).toFloat()).coerceIn(0f, 1f))
                    val dt = (now - lastChunkMs).coerceAtLeast(1L)
                    lastChunkMs = now
                    if (decision.isSpeech) {
                        heardSpeech = true
                        silenceMs = 0L
                    } else {
                        silenceMs += dt
                        if (heardSpeech && silenceMs >= 520L && elapsed >= 760L) break
                        if (!heardSpeech && elapsed >= 4200L) break
                    }
                }
            }
        } finally {
            runCatching { vad.close() }
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
            onRms(0f)
        }

        if (cancelled) return@withContext Result.failure(IllegalStateException("Cancelled"))
        if (!heardSpeech || pcmOut.size() < 6400) {
            return@withContext Result.failure(IllegalStateException("No speech detected"))
        }

        transcribeWavBytes(geminiApiKey, wrapWav(pcmOut.toByteArray(), sampleRate), languageCode)
    }

    fun transcribeWavBytes(
        geminiApiKey: String,
        wavBytes: ByteArray,
        languageCode: String
    ): Result<String> {
        val models = listOf("gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-flash-lite-latest")
        val mediaType = "application/json; charset=utf-8".toMediaType()
        var lastErr: Exception? = null

        for (model in models) {
            val payload = buildRequestPayload(wavBytes, languageCode)
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .header("x-goog-api-key", geminiApiKey)
                .post(payload.toString().toRequestBody(mediaType))
                .build()
            try {
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        lastErr = IllegalStateException("Gemini STT HTTP ${res.code}")
                        return@use
                    }
                    val json = JSONObject(raw)
                    val text = json.optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text")
                        ?.trim()
                        .orEmpty()
                    if (text.isNotEmpty()) return Result.success(text)
                    lastErr = IllegalStateException("Empty transcript")
                }
            } catch (e: Exception) {
                lastErr = e
            }
        }
        return Result.failure(lastErr ?: IllegalStateException("Gemini audio STT failed"))
    }

    private fun wrapWav(pcmData: ByteArray, sampleRate: Int): ByteArray {
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(pcmData.size + 36)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1)
            putShort(1)
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2)
            putShort(16)
            put("data".toByteArray())
            putInt(pcmData.size)
        }.array()
        return header + pcmData
    }

    companion object {
        fun buildRequestPayload(wavBytes: ByteArray, languageCode: String): JSONObject {
            val langHint = if (languageCode.startsWith("hi", true)) {
                "Hindi, Hinglish, or English"
            } else {
                "English or Hindi"
            }
            val b64 = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
            return JSONObject()
                .put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray()
                                .put(
                                    JSONObject().put(
                                        "text",
                                        "Transcribe this short voice command accurately in $langHint. Output ONLY the exact spoken words, nothing else. Common words: Bhumika, YouTube, Instagram, WhatsApp, Reel, scroll karo, ruko, stop, torch jalao, call uthao, screenshot, home, back."
                                    )
                                )
                                .put(
                                    JSONObject().put(
                                        "inlineData",
                                        JSONObject()
                                            .put("mimeType", "audio/wav")
                                            .put("data", b64)
                                    )
                                )
                        )
                    )
                )
                .put(
                    "generationConfig",
                    JSONObject()
                        .put("temperature", 0.0)
                        .put("maxOutputTokens", 128)
                )
        }
    }
}
