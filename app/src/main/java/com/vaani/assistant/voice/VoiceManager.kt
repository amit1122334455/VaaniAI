package com.vaani.assistant.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.vaani.assistant.data.model.AiProvider
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.storage.AppPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coordinates Groq Whisper HD Hindi/Hinglish STT (optional, zero ERROR_CLIENT drops),
 * Android SpeechRecognizer fallback (live partial words), and ExpressiveVoiceEngine (cute TTS).
 */
class VoiceManager(
    private val context: Context,
    private val preferences: AppPreferences
) {
    private var recognizer: SpeechRecognizer? = null
    private var currentLanguageCode = "hi-IN"
    private val expressiveEngine = ExpressiveVoiceEngine(context, preferences)
    private val whisperStt = VaaniWhisperStt()
    private val geminiAudioStt = GeminiAudioStt()
    private val sttScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var whisperJob: Job? = null
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var savedMusicVol: Int? = null
    private var duckedForListening = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    val isSpeaking: StateFlow<Boolean> = expressiveEngine.isSpeaking
    val speechAmplitude: StateFlow<Float> = expressiveEngine.speechAmplitude
    val voiceStatus: StateFlow<String?> = expressiveEngine.voiceStatus

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    var onFinalResult: ((String) -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    private fun duckMediaForMic() {
        if (duckedForListening) return
        runCatching {
            // ONLY touch audio focus & stream volume when music is actually playing!
            // Using AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK avoids killing SpeechRecognizer on Nothing OS / Android 12+.
            if (!audioManager.isMusicActive) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                audioManager.requestAudioFocus(req)
                focusRequest = req
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            }
            val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val target = (max * 0.18f).toInt().coerceAtLeast(1)
            if (current > target) {
                savedMusicVol = current
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            }
            duckedForListening = true
        }
    }

    private fun restoreMediaAfterMic(skipVolumeRestore: Boolean = false) {
        if (!duckedForListening) return
        runCatching {
            if (!skipVolumeRestore) {
                savedMusicVol?.let { orig ->
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, orig, 0)
                }
            }
            savedMusicVol = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                focusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        }
        duckedForListening = false
    }

    private fun resetRecognizer() {
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    fun startListening(languageCode: String) {
        currentLanguageCode = languageCode
        stopSpeaking()
        whisperJob?.cancel()
        whisperStt.cancel()
        geminiAudioStt.cancel()

        val groqKey = preferences.getApiKey(AiProvider.GROQ)
        val geminiKey = preferences.getApiKey(AiProvider.GEMINI)
        // 3-Tier Accuracy-First Hindi STT Cascade:
        //   Tier 1: Groq Whisper v3 Turbo + Silero VAD v6 + Hindi vocab prompt
        //   Tier 2: Gemini Audio STT (inline WAV) + Silero VAD v6 (when Groq key absent or offline-safe fallback!)
        //   Tier 3: Android SpeechRecognizer (with EXTRA_PREFER_OFFLINE when no internet!)
        if (preferences.whisperSttEnabled && groqKey.isNotBlank() && isNetworkAvailable()) {
            duckMediaForMic()
            _partialText.value = "Silero + Whisper…"
            _rmsLevel.value = 0f
            _isListening.value = true
            whisperJob = sttScope.launch {
                val res = whisperStt.recordAndTranscribe(groqKey, languageCode, context) { rms ->
                    _rmsLevel.value = rms
                }
                _isListening.value = false
                _rmsLevel.value = 0f
                _partialText.value = ""
                val text = res.getOrNull()?.trim().orEmpty()
                if (text.isNotEmpty()) {
                    val isVol = text.lowercase().let {
                        it.contains("volume") || it.contains("awaaz") || it.contains("mute") ||
                            it.contains("band") || it.contains("pause") || it.contains("stop")
                    }
                    restoreMediaAfterMic(skipVolumeRestore = isVol)
                    onFinalResult?.invoke(text)
                } else {
                    val err = res.exceptionOrNull()?.message.orEmpty()
                    restoreMediaAfterMic()
                    if (err == "Cancelled") return@launch
                    if (err.contains("HTTP", true) || err.contains("AudioRecord", true)) {
                        if (geminiKey.isNotBlank() && isNetworkAvailable()) {
                            runGeminiAudioStt(geminiKey, languageCode)
                        } else {
                            startAndroidSpeechRecognizer(languageCode)
                        }
                    } else {
                        onError?.invoke(if (err.contains("No speech", true)) "Sunai nahi diya — phir se bolo." else err)
                    }
                }
            }
            return
        }

        if (geminiKey.isNotBlank() && isNetworkAvailable()) {
            runGeminiAudioStt(geminiKey, languageCode)
            return
        }

        startAndroidSpeechRecognizer(languageCode)
    }

    private fun runGeminiAudioStt(geminiKey: String, languageCode: String) {
        duckMediaForMic()
        _partialText.value = "Silero + Gemini Mic…"
        _rmsLevel.value = 0f
        _isListening.value = true
        whisperJob = sttScope.launch {
            val res = geminiAudioStt.recordAndTranscribe(geminiKey, languageCode, context) { rms ->
                _rmsLevel.value = rms
            }
            _isListening.value = false
            _rmsLevel.value = 0f
            _partialText.value = ""
            val text = res.getOrNull()?.trim().orEmpty()
            if (text.isNotEmpty()) {
                val isVol = text.lowercase().let {
                    it.contains("volume") || it.contains("awaaz") || it.contains("mute") ||
                        it.contains("band") || it.contains("pause") || it.contains("stop")
                }
                restoreMediaAfterMic(skipVolumeRestore = isVol)
                onFinalResult?.invoke(text)
            } else {
                val err = res.exceptionOrNull()?.message.orEmpty()
                restoreMediaAfterMic()
                if (err == "Cancelled") return@launch
                if (err.contains("HTTP", true) || err.contains("AudioRecord", true) || err.contains("failed", true)) {
                    startAndroidSpeechRecognizer(languageCode)
                } else {
                    onError?.invoke(if (err.contains("No speech", true)) "Sunai nahi diya — phir se bolo." else err)
                }
            }
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun startAndroidSpeechRecognizer(languageCode: String) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError?.invoke("Speech recognition is not available on this device.")
            return
        }
        duckMediaForMic()
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(listener)
            }
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageCode)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageCode)
            if (!isNetworkAvailable()) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
        }
        _partialText.value = ""
        _rmsLevel.value = 0f
        _isListening.value = true
        runCatching { recognizer?.startListening(intent) }.onFailure {
            resetRecognizer()
            _isListening.value = false
            restoreMediaAfterMic()
            onError?.invoke("Could not start mic: ${it.message}")
        }
    }

    fun stopListening() {
        whisperJob?.cancel()
        whisperStt.cancel()
        geminiAudioStt.cancel()
        runCatching { recognizer?.stopListening() }
        restoreMediaAfterMic()
        _isListening.value = false
        _rmsLevel.value = 0f
    }

    fun speak(
        text: String,
        languageCode: String,
        emotion: AvatarEmotion = AvatarEmotion.HAPPY
    ) {
        currentLanguageCode = languageCode
        expressiveEngine.speak(text, emotion, languageCode)
    }

    fun stopSpeaking() {
        expressiveEngine.stop()
    }

    fun release() {
        whisperJob?.cancel()
        whisperStt.cancel()
        sttScope.cancel()
        runCatching {
            recognizer?.destroy()
            recognizer = null
        }
        expressiveEngine.release()
        _isListening.value = false
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _isListening.value = true
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            _rmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            _isListening.value = false
            _rmsLevel.value = 0f
        }

        override fun onError(error: Int) {
            _isListening.value = false
            _rmsLevel.value = 0f
            _partialText.value = ""
            restoreMediaAfterMic()
            // Recreate recognizer cleanly after busy/audio/client errors so next listen succeeds!
            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_AUDIO ||
                error == SpeechRecognizer.ERROR_CLIENT
            ) {
                resetRecognizer()
            }
            val msg = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH -> "Sunai nahi diya — phir se bolo."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Awaaz detect nahi hui."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mic busy tha — retry."
                SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error."
                SpeechRecognizer.ERROR_CLIENT -> "Mic reset — retry."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice network error."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission chahiye."
                else -> "Sunai nahi diya — phir se bolo."
            }
            // ALWAYS notify caller (including ERROR_CLIENT!) so FloatingBubbleService never silently dies after open_app!
            onError?.invoke(msg)
        }

        override fun onResults(results: Bundle?) {
            _isListening.value = false
            _rmsLevel.value = 0f
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = matches?.firstOrNull()?.trim().orEmpty()
            _partialText.value = ""
            val isVolumeCmd = text.lowercase().let {
                it.contains("volume") || it.contains("awaaz") || it.contains("awaz") ||
                    it.contains("mute") || it.contains("silent") || it.contains("आवाज़") ||
                    it.contains("band") || it.contains("pause") || it.contains("stop") || it.contains("roko")
            }
            restoreMediaAfterMic(skipVolumeRestore = isVolumeCmd)
            if (text.isNotEmpty()) onFinalResult?.invoke(text)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull()?.trim().orEmpty()
            if (partial.isNotEmpty()) _partialText.value = partial
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
