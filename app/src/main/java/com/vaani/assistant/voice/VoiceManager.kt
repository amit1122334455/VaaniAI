package com.vaani.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.storage.AppPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates Android SpeechRecognizer (listening) and ExpressiveVoiceEngine (cute emotional TTS).
 */
class VoiceManager(
    private val context: Context,
    preferences: AppPreferences
) {
    private var recognizer: SpeechRecognizer? = null
    private var currentLanguageCode = "hi-IN"
    private val expressiveEngine = ExpressiveVoiceEngine(context, preferences)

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

    fun startListening(languageCode: String) {
        currentLanguageCode = languageCode
        stopSpeaking()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError?.invoke("Speech recognition is not available on this device.")
            return
        }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(listener)
            }
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageCode)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageCode)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
        }
        _partialText.value = ""
        _rmsLevel.value = 0f
        _isListening.value = true
        runCatching { recognizer?.startListening(intent) }.onFailure {
            _isListening.value = false
            onError?.invoke("Could not start mic: ${it.message}")
        }
    }

    fun stopListening() {
        runCatching { recognizer?.stopListening() }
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
            val msg = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH -> "Sunai nahi diya — phir se bolo."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Awaaz detect nahi hui."
                SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice network error."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission chahiye."
                else -> "Voice error ($error)."
            }
            if (error != SpeechRecognizer.ERROR_CLIENT) {
                onError?.invoke(msg)
            }
        }

        override fun onResults(results: Bundle?) {
            _isListening.value = false
            _rmsLevel.value = 0f
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = matches?.firstOrNull()?.trim().orEmpty()
            _partialText.value = ""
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
