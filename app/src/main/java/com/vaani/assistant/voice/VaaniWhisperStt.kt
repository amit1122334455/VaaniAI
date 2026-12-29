package com.vaani.assistant.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

/**
 * HD Hindi / Hinglish / English Speech-to-Text powered by Groq Whisper (`whisper-large-v3-turbo`).
 * Uses 16kHz mono PCM capture with automatic silence detection (VAD) for zero ERROR_CLIENT drops
 * and dramatically better Devanagari/Hinglish recognition than default Android SpeechRecognizer.
 */
class VaaniWhisperStt {

    private val client = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(2, 2, TimeUnit.MINUTES))
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cancelled = false

    fun cancel() {
        cancelled = true
    }

    @SuppressLint("MissingPermission")
    suspend fun recordAndTranscribe(
        groqApiKey: String,
        languageCode: String,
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
        var noiseFloor = 0.010
        var noiseSamples = 0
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
                    var sumSq = 0.0
                    val byteChunk = ByteArray(read * 2)
                    for (i in 0 until read) {
                        val s = buf[i]
                        sumSq += s.toDouble() * s.toDouble()
                        byteChunk[i * 2] = (s.toInt() and 0xFF).toByte()
                        byteChunk[i * 2 + 1] = ((s.toInt() shr 8) and 0xFF).toByte()
                    }
                    pcmOut.write(byteChunk)

                    val rms = sqrt(sumSq / read) / 32768.0
                    val norm = ((rms * 14.0).toFloat()).coerceIn(0f, 1f)
                    onRms(norm)

                    val dt = (now - lastChunkMs).coerceAtLeast(1L)
                    lastChunkMs = now
                    // Learn ambient background noise during first ~180ms so YouTube/Reels don't hold the mic open
                    if (elapsed < 180L && noiseSamples < 6) {
                        noiseFloor = (noiseFloor * noiseSamples + rms) / (noiseSamples + 1)
                        noiseSamples++
                    }
                    val speechThreshold = maxOf(0.024, noiseFloor * 2.2)
                    if (rms > speechThreshold) {
                        heardSpeech = true
                        silenceMs = 0L
                    } else {
                        silenceMs += dt
                        if (heardSpeech && silenceMs >= 550L && elapsed >= 780L) break
                        if (!heardSpeech && elapsed >= 4200L) break
                    }
                }
            }
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
            onRms(0f)
        }

        if (cancelled) return@withContext Result.failure(IllegalStateException("Cancelled"))
        if (!heardSpeech || pcmOut.size() < 6400) {
            return@withContext Result.failure(IllegalStateException("No speech detected"))
        }

        val wavBytes = wrapWav(pcmOut.toByteArray(), sampleRate)
        val langHint = if (languageCode.startsWith("hi", true)) "hi" else "en"
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model", "whisper-large-v3-turbo")
            .addFormDataPart("response_format", "json")
            .addFormDataPart("language", langHint)
            .addFormDataPart("temperature", "0")
            .addFormDataPart(
                "file",
                "voice.wav",
                wavBytes.toRequestBody("audio/wav".toMediaType())
            )
            .build()

        val req = Request.Builder()
            .url("https://api.groq.com/openai/v1/audio/transcriptions")
            .header("Authorization", "Bearer $groqApiKey")
            .post(body)
            .build()

        runCatching {
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw IllegalStateException("Whisper HTTP ${res.code}: ${raw.take(80)}")
                }
                val text = JSONObject(raw).optString("text").trim()
                if (text.isEmpty()) throw IllegalStateException("Empty transcript")
                text
            }
        }
    }

    private fun wrapWav(pcmData: ByteArray, sampleRate: Int): ByteArray {
        val totalLen = pcmData.size + 36
        val byteRate = sampleRate * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(totalLen)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1) // PCM
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(byteRate)
            putShort(2) // Block align
            putShort(16) // Bits per sample
            put("data".toByteArray())
            putInt(pcmData.size)
        }.array()
        return header + pcmData
    }
}
