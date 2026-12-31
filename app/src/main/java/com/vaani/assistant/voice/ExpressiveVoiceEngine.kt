package com.vaani.assistant.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import com.vaani.assistant.data.model.AiProvider
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.model.VoiceEngine
import com.vaani.assistant.data.storage.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

/**
 * Expressive multi-engine TTS:
 *  1) Gemini 2.5 Native TTS (uses same Gemini API key; real giggles/smiles/shy tone + live PCM lip-sync!)
 *  2) ElevenLabs Flash v2.5 (optional ultra-real expressive voice)
 *  3) Emotion-tuned Android TextToSpeech (instant offline fallback)
 */
class ExpressiveVoiceEngine(
    private val context: Context,
    private val preferences: AppPreferences
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .connectionPool(okhttp3.ConnectionPool(5, 3, TimeUnit.MINUTES))
        .build()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private var androidTts: TextToSpeech? = null
    private var androidTtsReady = false
    private var speakJob: Job? = null
    private var activeTrack: AudioTrack? = null
    private var activePlayer: MediaPlayer? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _speechAmplitude = MutableStateFlow(0f)
    val speechAmplitude: StateFlow<Float> = _speechAmplitude.asStateFlow()

    private val _voiceStatus = MutableStateFlow<String?>(null)
    val voiceStatus: StateFlow<String?> = _voiceStatus.asStateFlow()

    init {
        androidTts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                androidTtsReady = true
                androidTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        _speechAmplitude.value = 0f
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        _speechAmplitude.value = 0f
                    }
                })
            }
        }
    }

    fun speak(text: String, emotion: AvatarEmotion, languageCode: String) {
        stop()
        val clean = cleanForSpeech(text)
        if (clean.isEmpty()) return

        speakJob = scope.launch {
            val engine = preferences.voiceEngine
            val sarvamKey = preferences.sarvamApiKey
            val geminiKey = preferences.getApiKey(AiProvider.GEMINI)
            val elevenKey = preferences.elevenLabsApiKey
            val customUrl = preferences.customTtsUrl
            val errors = mutableListOf<String>()

            // Priority 0: Optional user-hosted custom TTS server (F5-TTS / Chatterbox / XTTS on Colab/HF)
            val played = (customUrl.startsWith("http", true) && tryCustomTtsServer(clean, customUrl, languageCode, errors)) || when (engine) {
                VoiceEngine.SARVAM -> {
                    when {
                        sarvamKey.isNotBlank() && trySarvamAi(clean, emotion, sarvamKey, languageCode, errors) -> true
                        elevenKey.isNotBlank() && tryElevenLabs(clean, emotion, elevenKey, errors) -> true
                        geminiKey.isNotBlank() && tryGeminiTts(clean, emotion, geminiKey, errors) -> true
                        else -> false
                    }
                }
                VoiceEngine.ELEVENLABS -> {
                    when {
                        elevenKey.isNotBlank() && tryElevenLabs(clean, emotion, elevenKey, errors) -> true
                        sarvamKey.isNotBlank() && trySarvamAi(clean, emotion, sarvamKey, languageCode, errors) -> true
                        geminiKey.isNotBlank() && tryGeminiTts(clean, emotion, geminiKey, errors) -> true
                        else -> false
                    }
                }
                VoiceEngine.GEMINI_TTS -> {
                    when {
                        geminiKey.isNotBlank() && tryGeminiTts(clean, emotion, geminiKey, errors) -> true
                        sarvamKey.isNotBlank() && trySarvamAi(clean, emotion, sarvamKey, languageCode, errors) -> true
                        elevenKey.isNotBlank() && tryElevenLabs(clean, emotion, elevenKey, errors) -> true
                        else -> false
                    }
                }
                VoiceEngine.ANDROID_TTS -> {
                    _voiceStatus.value = "Playing: Offline Android TTS"
                    false
                }
            }

            if (!played && isActive) {
                if (errors.isNotEmpty()) {
                    _voiceStatus.value = "Fallback: ${errors.first()}"
                } else {
                    val hint = when {
                        engine == VoiceEngine.SARVAM && sarvamKey.isBlank() -> "Add Sarvam AI key (real Indian Hindi voice!)"
                        engine == VoiceEngine.ELEVENLABS && elevenKey.isBlank() -> "Add ElevenLabs API key for cute voice"
                        engine == VoiceEngine.GEMINI_TTS && geminiKey.isBlank() -> "Add Gemini API key for cute voice"
                        else -> "Using Offline Android TTS fallback"
                    }
                    _voiceStatus.value = "Fallback: $hint"
                }
                speakWithAndroidTts(clean, emotion, languageCode)
            }
        }
    }

    fun stop() {
        speakJob?.cancel()
        speakJob = null
        runCatching {
            activeTrack?.pause()
            activeTrack?.flush()
            activeTrack?.release()
            activeTrack = null
        }
        runCatching {
            activePlayer?.stop()
            activePlayer?.release()
            activePlayer = null
        }
        runCatching { androidTts?.stop() }
        _isSpeaking.value = false
        _speechAmplitude.value = 0f
    }

    fun release() {
        stop()
        runCatching {
            androidTts?.shutdown()
            androidTts = null
        }
        scope.cancel()
    }

    // ─── Optional Custom TTS Server (F5-TTS / Chatterbox / XTTS Colab/HF) ──

    private suspend fun tryCustomTtsServer(
        text: String,
        url: String,
        languageCode: String,
        errors: MutableList<String>
    ): Boolean {
        val style = preferences.voiceStylePreset
        val tempFile = runCatching {
            val body = JSONObject()
                .put("text", text)
                .put("language", if (languageCode.startsWith("en")) "en" else "hi")
                .put("style", style.name.lowercase())
                .put("speed", preferences.voiceSpeed)
                .put("pitch", preferences.voicePitch)
            val req = Request.Builder()
                .url(url)
                .post(body.toString().toRequestBody(jsonMedia))
                .build()
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    errors.add("Custom TTS HTTP ${res.code}")
                    return@use null
                }
                val bytes = res.body?.bytes()
                if (bytes == null || bytes.size < 256) {
                    errors.add("Custom TTS returned empty audio")
                    return@use null
                }
                val ext = if (res.header("Content-Type")?.contains("wav", true) == true) "wav" else "mp3"
                File(context.cacheDir, "vaani_custom_${System.currentTimeMillis()}.$ext").apply {
                    writeBytes(bytes)
                }
            }
        }.getOrElse {
            errors.add("Custom TTS error: ${it.message?.take(45) ?: "network"}")
            null
        } ?: return false
        _voiceStatus.value = "Playing: Custom Voice Server"
        playMp3File(tempFile)
        return true
    }

    // ─── Sarvam AI (India's Native Sweet Hindi Girl TTS — bulbul:v3) ───

    private suspend fun trySarvamAi(
        text: String,
        emotion: AvatarEmotion,
        apiKey: String,
        languageCode: String,
        errors: MutableList<String>
    ): Boolean {
        val speaker = preferences.sarvamVoice.apiName
        val basePace = when (emotion) {
            AvatarEmotion.SHY -> 0.94
            AvatarEmotion.SLEEPY -> 0.89
            AvatarEmotion.LOVE -> 0.96
            AvatarEmotion.LAUGH -> 1.03
            AvatarEmotion.SAD -> 0.93
            else -> 0.99
        }
        val pace = (basePace * preferences.voiceSpeed * preferences.voiceStylePreset.paceMult).coerceIn(0.75, 1.35)
        val lang = if (languageCode.startsWith("en")) "en-IN" else "hi-IN"
        var lastError = "Sarvam AI failed"

        val tempFile = runCatching {
            val body = JSONObject()
                .put("text", text)
                .put("language_code", lang)
                .put("model", "bulbul:v3")
                .put("speaker", speaker)
                .put("pace", pace)

            val req = Request.Builder()
                .url("https://api.sarvam.ai/text-to-speech")
                .header("api-subscription-key", apiKey)
                .header("Content-Type", "application/json")
                .post(body.toString().toRequestBody(jsonMedia))
                .build()

            http.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val msg = runCatching {
                        val obj = JSONObject(raw)
                        obj.optJSONObject("error")?.optString("message")
                            ?: obj.optString("message", raw)
                    }.getOrDefault(raw).take(70)
                    lastError = "Sarvam HTTP ${res.code}: $msg"
                    return@use null
                }
                val audios = JSONObject(raw).optJSONArray("audios")
                if (audios == null || audios.length() == 0) {
                    lastError = "Sarvam returned no audio"
                    return@use null
                }
                val wavBytes = Base64.decode(audios.getString(0), Base64.DEFAULT)
                val file = File(context.cacheDir, "vaani_sarvam_${System.currentTimeMillis()}.wav")
                file.writeBytes(wavBytes)
                file
            }
        }.getOrElse {
            lastError = "Sarvam error: ${it.message?.take(55) ?: "network"}"
            null
        }

        if (tempFile == null) {
            errors.add(lastError)
            return false
        }

        _voiceStatus.value = "Playing: Sarvam Hindi (${speaker.replaceFirstChar { it.uppercase() }})"
        playMp3File(tempFile)
        return true
    }

    // ─── Gemini 3.8 Native Expressive TTS (Interactions API + WAV PCM Lip-Sync) ───

    private suspend fun tryGeminiTts(
        text: String,
        emotion: AvatarEmotion,
        apiKey: String,
        errors: MutableList<String>
    ): Boolean {
        val stylePrompt = buildEmotionStylePrompt(emotion)
        val voiceName = preferences.geminiVoice.apiName
        var lastError = "Gemini TTS failed"

        // Primary: Gemini 3.8 TTS via /v1beta/interactions (Free Tier, verbatim transcript separated from style metadata)
        val interactionModels = listOf(
            GeminiTtsProtocol.PRIMARY_TTS_MODEL,     // gemini-3.8-flash-lite-tts (lowest latency conversational)
            GeminiTtsProtocol.EXPRESSIVE_TTS_MODEL   // gemini-3.8-flash-tts (studio-grade expressive fallback)
        )
        for (modelId in interactionModels) {
            val payload = GeminiTtsProtocol.buildInteractionsRequest(
                model = modelId,
                verbatimText = text,
                stylePrompt = stylePrompt,
                voiceName = voiceName
            )
            val audioPair = runCatching {
                val req = Request.Builder()
                    .url(GeminiTtsProtocol.INTERACTIONS_URL)
                    .header("x-goog-api-key", apiKey)
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()

                http.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        val apiMsg = runCatching { JSONObject(raw).optJSONObject("error")?.optString("message") }.getOrNull()
                        lastError = "Gemini TTS HTTP ${res.code}${if (!apiMsg.isNullOrBlank()) ": ${apiMsg.take(60)}" else ""}"
                        return@use null
                    }
                    val extracted = GeminiTtsProtocol.extractAudioFromInteractionsResponse(raw)
                    if (extracted == null) {
                        lastError = "Gemini 3.8 TTS returned no audio"
                        return@use null
                    }
                    val rawBytes = Base64.decode(extracted.first, Base64.DEFAULT)
                    if (rawBytes.size < 64) {
                        lastError = "Gemini 3.8 TTS audio empty"
                        return@use null
                    }
                    rawBytes to extracted.second
                }
            }.getOrElse {
                lastError = "Gemini TTS error: ${it.message?.take(55) ?: "network"}"
                null
            }

            if (audioPair != null) {
                val (bytes, mimeType) = audioPair
                val pcmPair = GeminiTtsProtocol.extractPcmFromWav(bytes)
                _voiceStatus.value = "Playing: Gemini 3.8 Voice ($voiceName)"
                if (pcmPair != null) {
                    playPcmWithLipSync(pcmPair.first, pcmPair.second)
                } else {
                    val ext = if (mimeType.contains("mp3", true) || mimeType.contains("mpeg", true)) "mp3" else "wav"
                    val file = File(context.cacheDir, "vaani_gem38_${System.currentTimeMillis()}.$ext")
                    file.writeBytes(bytes)
                    playMp3File(file)
                }
                return true
            }
        }

        // Legacy fallback: generateContent endpoint for older keys/regions
        val legacyBody = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", "$stylePrompt\nSay this naturally: $text"))
                    )
                )
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseModalities", JSONArray().put("AUDIO"))
                    .put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", voiceName)
                            )
                        )
                    )
            )

        val pcmPair = runCatching {
            val url = "${AiProvider.GEMINI.baseUrl}/models/${GeminiTtsProtocol.LEGACY_TTS_MODEL}:generateContent"
            val req = Request.Builder()
                .url(url)
                .header("x-goog-api-key", apiKey)
                .post(legacyBody.toString().toRequestBody(jsonMedia))
                .build()

            http.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val apiMsg = runCatching { JSONObject(raw).optJSONObject("error")?.optString("message") }.getOrNull()
                    lastError = "Gemini HTTP ${res.code}${if (!apiMsg.isNullOrBlank()) ": ${apiMsg.take(60)}" else ""}"
                    return@use null
                }
                val json = JSONObject(raw)
                val candidates = json.optJSONArray("candidates") ?: return@use null
                if (candidates.length() == 0) return@use null
                val parts = candidates.getJSONObject(0)
                    .optJSONObject("content")
                    ?.optJSONArray("parts") ?: return@use null

                var audioDataBase64: String? = null
                var mimeType = "audio/L16;rate=24000"
                for (i in 0 until parts.length()) {
                    val inline = parts.getJSONObject(i).optJSONObject("inlineData")
                    if (inline != null) {
                        audioDataBase64 = inline.optString("data")
                        mimeType = inline.optString("mimeType", mimeType)
                        break
                    }
                }
                if (audioDataBase64.isNullOrBlank()) return@use null

                val pcmBytes = Base64.decode(audioDataBase64, Base64.DEFAULT)
                val sampleRate = Regex("rate=(\\d+)").find(mimeType)?.groupValues?.get(1)?.toIntOrNull() ?: 24000
                pcmBytes to sampleRate
            }
        }.getOrElse {
            lastError = "Gemini error: ${it.message?.take(55) ?: "network"}"
            null
        }

        if (pcmPair != null) {
            _voiceStatus.value = "Playing: Gemini Voice ($voiceName)"
            playPcmWithLipSync(pcmPair.first, pcmPair.second)
            return true
        }

        errors.add(lastError)
        return false
    }

    private suspend fun playPcmWithLipSync(pcmBytes: ByteArray, sampleRate: Int) {
        if (pcmBytes.size < 4) return
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        activeTrack = track
        _isSpeaking.value = true
        track.play()

        try {
            val chunkSize = 1600 // ~33ms at 24kHz 16-bit mono
            var offset = 0
            val shortBuf = ByteBuffer.allocate(chunkSize).order(ByteOrder.LITTLE_ENDIAN)
            while (offset < pcmBytes.size && activeTrack === track) {
                val len = (pcmBytes.size - offset).coerceAtMost(chunkSize)
                // Compute true live RMS amplitude for lip-sync mouth movement
                val sampleCount = len / 2
                if (sampleCount > 0) {
                    shortBuf.clear()
                    shortBuf.put(pcmBytes, offset, sampleCount * 2)
                    shortBuf.flip()
                    var sumSq = 0.0
                    for (i in 0 until sampleCount) {
                        val s = shortBuf.short.toDouble() / 32768.0
                        sumSq += s * s
                    }
                    val rms = sqrt(sumSq / sampleCount).toFloat()
                    _speechAmplitude.value = (rms * 4.2f).coerceIn(0f, 1f)
                }
                track.write(pcmBytes, offset, len)
                offset += len
            }
            // Let tail buffer drain smoothly
            delay(180)
        } finally {
            runCatching {
                track.stop()
                track.release()
            }
            if (activeTrack === track) {
                activeTrack = null
                _isSpeaking.value = false
                _speechAmplitude.value = 0f
            }
        }
    }

    // ─── ElevenLabs Flash v2.5 (Optional Expressive Voice) ──────────────

    private suspend fun tryElevenLabs(
        text: String,
        emotion: AvatarEmotion,
        apiKey: String,
        errors: MutableList<String>
    ): Boolean {
        var lastError = "ElevenLabs failed"
        // Soft, warm, gentle & responsive human delivery tuned by user's Voice Panel speed!
        val (stability, style, baseSpeed) = when (emotion) {
            AvatarEmotion.SHY -> Triple(0.68, 0.14, 0.94)
            AvatarEmotion.LOVE -> Triple(0.66, 0.16, 0.96)
            AvatarEmotion.SLEEPY -> Triple(0.74, 0.10, 0.92)
            AvatarEmotion.SAD -> Triple(0.66, 0.14, 0.95)
            AvatarEmotion.LAUGH -> Triple(0.56, 0.22, 1.00)
            AvatarEmotion.PLAYFUL -> Triple(0.58, 0.21, 1.00)
            AvatarEmotion.ANGRY -> Triple(0.60, 0.19, 0.98)
            AvatarEmotion.HAPPY -> Triple(0.62, 0.16, 0.99)
            AvatarEmotion.SURPRISED -> Triple(0.55, 0.20, 1.00)
            else -> Triple(0.65, 0.14, 0.97)
        }
        val speed = (baseSpeed * preferences.voiceSpeed).coerceIn(0.78, 1.20)

        // Candidate voice IDs: user's chosen preset FIRST, then free unlocked premade cute voices (Jessica/Sarah)
        // in case a community Voice Library ID (like Mini) hits ElevenLabs free-tier HTTP 402!
        val voiceCandidates = mutableListOf(
            preferences.elevenLabsVoiceId,
            "cgSgspJ2msm6clMCkdW9", // Jessica (free unlocked playful)
            "EXAVITQu4vr4xnSDxMaL"  // Sarah (free unlocked soft)
        ).distinct().toMutableList()
        // Prefer ultra-low-latency eleven_flash_v2_5 FIRST (~5x faster replies, native language_code="hi"!)
        val modelCandidates = listOf("eleven_flash_v2_5", "eleven_multilingual_v2", "eleven_turbo_v2_5")

        var attemptedAccountLookup = false
        var voiceIdx = 0
        while (voiceIdx < voiceCandidates.size) {
            val voiceId = voiceCandidates[voiceIdx]
            voiceIdx++
            if (voiceId.isBlank()) continue

            for (modelId in modelCandidates) {
                val resPair = runCatching {
                    val voiceSettings = JSONObject()
                        .put("stability", stability)
                        .put("similarity_boost", 0.80)
                        .put("speed", speed)
                        .put("use_speaker_boost", true)
                    if (modelId == "eleven_multilingual_v2") {
                        voiceSettings.put("style", style)
                    }

                    val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
                    val body = JSONObject()
                        .put("text", text)
                        .put("model_id", modelId)
                        .put("voice_settings", voiceSettings)
                    if (hasDevanagari && modelId != "eleven_multilingual_v2") {
                        body.put("language_code", "hi")
                    }

                    val url = "https://api.elevenlabs.io/v1/text-to-speech/$voiceId"
                    val req = Request.Builder()
                        .url(url)
                        .header("xi-api-key", apiKey)
                        .header("Accept", "audio/mpeg")
                        .post(body.toString().toRequestBody(jsonMedia))
                        .build()

                    http.newCall(req).execute().use { res ->
                        if (res.isSuccessful) {
                            val bytes = res.body?.bytes()
                            if (bytes != null && bytes.size >= 512) {
                                val file = File(context.cacheDir, "vaani_tts_${System.currentTimeMillis()}.mp3")
                                file.writeBytes(bytes)
                                return@use Triple(file, 200, "")
                            }
                            return@use Triple(null, 500, "Empty audio returned")
                        }
                        val raw = res.body?.string().orEmpty()
                        val detailMsg = runCatching {
                            val obj = JSONObject(raw)
                            val detail = obj.opt("detail")
                            when (detail) {
                                is JSONObject -> detail.optString("message", detail.toString())
                                is String -> detail
                                else -> raw
                            }
                        }.getOrDefault(raw).take(75)
                        Triple(null, res.code, detailMsg)
                    }
                }.getOrElse {
                    Triple(null, -1, it.message?.take(60) ?: "network")
                }

                val file = resPair.first
                if (file != null) {
                    val usedFallbackVoice = voiceId != preferences.elevenLabsVoiceId
                    _voiceStatus.value = if (usedFallbackVoice) {
                        "Playing: ElevenLabs account voice (custom ID locked)"
                    } else {
                        "Playing: ElevenLabs ($modelId)"
                    }
                    playMp3File(file)
                    return true
                }

                val code = resPair.second
                val msg = resPair.third
                lastError = "ElevenLabs $code: $msg"

                // If auth completely invalid (401) or out of credits (402 quota), stop burning requests
                if (code == 401 || (code == 402 && msg.contains("quota", true))) {
                    errors.add(lastError)
                    return false
                }
                // If voice itself is forbidden/missing (402 free_users / 403 / 404), break to try another voice ID!
                if (code == 402 || code == 403 || code == 404) {
                    break
                }
            }

            // Dynamically fetch allowed voices from user's own ElevenLabs account once!
            if (!attemptedAccountLookup) {
                attemptedAccountLookup = true
                val discovered = fetchAllowedElevenLabsVoice(apiKey)
                if (discovered != null && !voiceCandidates.contains(discovered)) {
                    voiceCandidates.add(discovered)
                }
            }
        }

        errors.add(lastError)
        return false
    }

    private fun fetchAllowedElevenLabsVoice(apiKey: String): String? = runCatching {
        val req = Request.Builder()
            .url("https://api.elevenlabs.io/v1/voices")
            .header("xi-api-key", apiKey)
            .get()
            .build()
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return@use null
            val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("voices") ?: return@use null
            var fallbackId: String? = null
            for (i in 0 until arr.length()) {
                val v = arr.getJSONObject(i)
                val id = v.optString("voice_id")
                if (id.isBlank()) continue
                if (fallbackId == null) fallbackId = id
                val gender = v.optJSONObject("labels")?.optString("gender")?.lowercase().orEmpty()
                if (gender == "female") return@use id
            }
            fallbackId
        }
    }.getOrNull()

    private suspend fun playMp3File(file: File) {
        val player = MediaPlayer()
        activePlayer = player
        var finished = false
        try {
            player.setDataSource(file.absolutePath)
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            player.setOnCompletionListener { finished = true }
            player.setOnErrorListener { _, _, _ ->
                finished = true
                true
            }
            player.prepare()
            _isSpeaking.value = true
            player.start()

            // Smooth lip-sync envelope while MP3 plays
            var tick = 0
            while (!finished && activePlayer === player) {
                val wave = ((kotlin.math.sin(tick * 0.75) + 1.0) * 0.35 + (kotlin.math.sin(tick * 1.9) + 1.0) * 0.15)
                _speechAmplitude.value = wave.toFloat().coerceIn(0.15f, 0.92f)
                tick++
                delay(55)
            }
        } finally {
            runCatching { player.release() }
            runCatching { file.delete() }
            if (activePlayer === player) {
                activePlayer = null
                _isSpeaking.value = false
                _speechAmplitude.value = 0f
            }
        }
    }

    // ─── Offline Emotion-Tuned Android TTS Fallback ─────────────────────

    private suspend fun speakWithAndroidTts(text: String, emotion: AvatarEmotion, languageCode: String) {
        if (!androidTtsReady) return
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        val targetLang = if (hasDevanagari) "hi-IN" else if (languageCode == "en-US") "en-US" else "en-IN"
        val res = androidTts?.setLanguage(Locale.forLanguageTag(targetLang))
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            androidTts?.setLanguage(Locale("en", "IN"))
        }

        val (basePitch, baseRate) = when (emotion) {
            AvatarEmotion.LAUGH -> 1.18f to 1.09f
            AvatarEmotion.PLAYFUL -> 1.17f to 1.05f
            AvatarEmotion.ANGRY -> 1.06f to 1.03f
            AvatarEmotion.SHY -> 1.15f to 0.93f
            AvatarEmotion.LOVE -> 1.13f to 0.96f
            AvatarEmotion.HAPPY -> 1.12f to 1.04f
            AvatarEmotion.SURPRISED -> 1.20f to 1.06f
            AvatarEmotion.SLEEPY -> 1.00f to 0.88f
            AvatarEmotion.SAD -> 1.02f to 0.92f
            else -> 1.10f to 1.01f
        }
        val pitch = (basePitch * (preferences.voicePitch / 1.08f) * preferences.voiceStylePreset.pitchMult / 1.05f).coerceIn(0.80f, 1.45f)
        val rate = (baseRate * preferences.voiceSpeed).coerceIn(0.75f, 1.38f)
        androidTts?.setPitch(pitch)
        androidTts?.setSpeechRate(rate)
        androidTts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())

        // Drive gentle mouth animation while Android TTS is active
        var tick = 0
        delay(80)
        while (_isSpeaking.value && tick < 400) {
            val wave = ((kotlin.math.sin(tick * 0.9) + 1.0) * 0.32 + 0.18).toFloat()
            _speechAmplitude.value = wave.coerceIn(0f, 0.85f)
            tick++
            delay(55)
        }
        _speechAmplitude.value = 0f
    }

    private fun buildEmotionStylePrompt(emotion: AvatarEmotion): String {
        val stylePreset = preferences.voiceStylePreset
        val personality = stylePreset.promptHint
        val paceNote = when {
            preferences.voiceSpeed >= 1.12f -> "Speak at a slightly brisk lively pace."
            preferences.voiceSpeed <= 0.90f -> "Speak softly and unhurriedly."
            else -> "Speak at a natural conversational pace."
        }
        val feeling = when (emotion) {
            AvatarEmotion.LAUGH -> "laughing softly with a cute natural giggle and bright cheerful smile"
            AvatarEmotion.PLAYFUL -> "speaking playfully and teasingly with a cheeky smile"
            AvatarEmotion.ANGRY -> "speaking in a cute mock-annoyed pouting tone while teasing softly"
            AvatarEmotion.SHY -> "speaking shyly, softly, slightly blushing with a gentle adorable smile"
            AvatarEmotion.LOVE -> "speaking warmly, affectionately, with a tender smile"
            AvatarEmotion.HAPPY -> "smiling brightly, sounding happy and upbeat"
            AvatarEmotion.SURPRISED -> "sounding pleasantly surprised and playfully curious"
            AvatarEmotion.SLEEPY -> "speaking softly and cozily with a sleepy yawn vibe"
            AvatarEmotion.SAD -> "speaking gently, softly and empathetically"
            AvatarEmotion.CURIOUS -> "sounding genuinely curious and friendly"
            else -> "sounding natural, warm and friendly"
        }
        return "Read aloud $personality, $feeling. $paceNote If there is Hindi or Hinglish, pronounce it naturally like a real young Indian speaker."
    }

    private fun cleanForSpeech(text: String): String = text
        .replace(Regex("[*_`#>]"), "")
        .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), "") // strip raw emoji surrogates
        // Soften exclamation marks so TTS speaks warmly and gently instead of shouting
        .replace(Regex("!+"), ".")
        .replace(Regex("\\s+"), " ")
        .trim()
        // Shorter trim keeps voice snappy & natural (fast generation, saves free credits too!)
        .take(320)
}
