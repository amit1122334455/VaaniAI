package com.vaani.assistant.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Base64
import com.vaani.assistant.data.model.AiProvider
import com.vaani.assistant.data.model.PendingConfirmation
import com.vaani.assistant.data.model.VoiceLanguage
import com.vaani.assistant.data.storage.ActionTraceStore
import com.vaani.assistant.data.storage.AppPreferences
import com.vaani.assistant.data.storage.MemoryStore
import com.vaani.assistant.tools.PhoneToolExecutor
import com.vaani.assistant.tools.PrivacyScrubber
import com.vaani.assistant.tools.ToolRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Full-duplex Gemini Live API (`BidiGenerateContent`) real-time voice call client.
 *   • Streams 16 kHz mono PCM mic input with hardware AcousticEchoCanceler
 *   • Streams 24 kHz mono PCM native voice output with instant barge-in flush
 *   • Executes existing Android phone tools (`ToolRegistry` / `PhoneToolExecutor`) mid-call
 *   • Gracefully notifies caller to fall back to v13.8 STT+LLM+TTS if unavailable
 */
class GeminiLiveClient(
    private val preferences: AppPreferences,
    private val memoryStore: MemoryStore,
    private val toolExecutor: PhoneToolExecutor,
    private val traceStore: ActionTraceStore?,
    private val context: Context? = null
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // WebSocket stays open continuously
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var webSocket: WebSocket? = null
    private var micJob: Job? = null
    private var playbackJob: Job? = null
    private val playbackQueue = Channel<ByteArray>(capacity = Channel.UNLIMITED)
    private var audioRecord: AudioRecord? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null
    private var audioTrack: AudioTrack? = null

    private val audioManager: AudioManager? =
        context?.applicationContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var previousAudioMode: Int? = null
    private val pendingPlaybackChunks = AtomicInteger(0)
    @Volatile
    private var turnCompletePending = false
    @Volatile
    private var active = false
    @Volatile
    private var setupReady = false
    @Volatile
    private var triedPreviewFallback = false
    @Volatile
    private var triedLegacyFallback = false
    @Volatile
    private var triedNoThinking = false
    @Volatile
    private var triedNoFastVad = false
    @Volatile
    private var currentModel = GeminiLiveProtocol.DEFAULT_LIVE_MODEL
    @Volatile
    private var useLegacyMediaChunks = false

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _userTranscript = MutableStateFlow("")
    val userTranscript: StateFlow<String> = _userTranscript.asStateFlow()

    private val _assistantTranscript = MutableStateFlow("")
    val assistantTranscript: StateFlow<String> = _assistantTranscript.asStateFlow()

    var onToolStep: ((String) -> Unit)? = null
    var onSensitiveConfirmation: ((PendingConfirmation) -> Unit)? = null
    var onFallbackRequired: ((String) -> Unit)? = null
    var onCallEnded: ((String?) -> Unit)? = null
    var onTurnSummary: ((userSaid: String, botSaid: String) -> Unit)? = null

    private val turnUserBuf = StringBuilder()
    private val turnBotBuf = StringBuilder()

    fun isActive(): Boolean = active

    fun start(): Boolean {
        val apiKey = preferences.getApiKey(AiProvider.GEMINI)
        if (apiKey.isBlank()) {
            onFallbackRequired?.invoke("No Gemini API key")
            return false
        }
        stop(notifyEnd = false)
        active = true
        setupReady = false
        triedPreviewFallback = false
        triedLegacyFallback = false
        triedNoThinking = false
        triedNoFastVad = false
        useLegacyMediaChunks = false
        turnCompletePending = false
        pendingPlaybackChunks.set(0)
        currentModel = GeminiLiveProtocol.DEFAULT_LIVE_MODEL
        // Gemini 3.8 Live rejects thinkingConfig / thinkingLevel — omit by default per official docs.
        openSocket(apiKey, currentModel, disableThinking = false, enableFastVad = true)
        return true
    }

    private fun enterCommAudioMode() {
        val am = audioManager ?: return
        if (previousAudioMode != null) return
        runCatching {
            previousAudioMode = am.mode
            am.mode = AudioManager.MODE_IN_COMMUNICATION
        }
    }

    private fun restoreCommAudioMode() {
        val am = audioManager ?: return
        val prev = previousAudioMode ?: return
        previousAudioMode = null
        runCatching { am.mode = prev }
    }

    private fun openSocket(apiKey: String, model: String, disableThinking: Boolean, enableFastVad: Boolean) {
        val req = Request.Builder()
            .url(GeminiLiveProtocol.wsUrl(apiKey))
            .build()
        webSocket = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (!active) {
                    webSocket.close(1000, "Stopped")
                    return
                }
                val setup = GeminiLiveProtocol.buildSetupMessage(
                    model = model,
                    voiceName = preferences.geminiVoice.apiName,
                    systemPrompt = buildLiveSystemPrompt(),
                    toolsArray = ToolRegistry.toGeminiToolsArray(),
                    enableTranscriptions = true,
                    disableThinking = disableThinking,
                    enableFastVad = enableFastVad
                )
                webSocket.send(setup.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleIncoming(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                handleIncoming(bytes.utf8())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                handleDisconnect("Closed ($code): $reason")
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val hint = response?.let { "HTTP ${it.code}" } ?: (t.message ?: "network error")
                handleDisconnect(hint)
            }
        })
    }

    private fun handleDisconnect(reason: String) {
        if (!active) return
        val apiKey = preferences.getApiKey(AiProvider.GEMINI)
        val isLegacyModel = currentModel == GeminiLiveProtocol.LEGACY_LIVE_MODEL
        if (!setupReady) {
            traceStore?.record(
                providerLabel = "Gemini Live",
                toolName = "connect_error",
                argsJson = JSONObject().put("model", currentModel).toString(),
                latencyMs = 0L,
                success = false,
                detail = reason.take(160)
            )
        }
        // If realtimeInputConfig rejected before setup completed, retry same model without it
        if (!setupReady && !triedNoFastVad && apiKey.isNotBlank() &&
            (reason.contains("realtime", true) || reason.contains("activity", true) || reason.contains("1007"))
        ) {
            triedNoFastVad = true
            openSocket(apiKey, currentModel, disableThinking = isLegacyModel && !triedNoThinking, enableFastVad = false)
            return
        }
        // If thinkingConfig rejected on legacy model before setup completed, retry without it
        if (!setupReady && isLegacyModel && !triedNoThinking && apiKey.isNotBlank() &&
            (reason.contains("thinking", true) || reason.contains("1007") || reason.contains("invalid", true))
        ) {
            triedNoThinking = true
            openSocket(apiKey, currentModel, disableThinking = false, enableFastVad = !triedNoFastVad)
            return
        }
        // Fallback 1: gemini-3.1-flash-live-preview (same realtimeInput.audio protocol)
        if (!setupReady && !triedPreviewFallback && apiKey.isNotBlank()) {
            triedPreviewFallback = true
            triedNoFastVad = false
            useLegacyMediaChunks = false
            currentModel = GeminiLiveProtocol.FALLBACK_LIVE_MODEL
            openSocket(apiKey, currentModel, disableThinking = false, enableFastVad = true)
            return
        }
        // Fallback 2: legacy gemini-2.5-flash-native-audio-preview-12-2025 (legacy mediaChunks format)
        if (!setupReady && !triedLegacyFallback && apiKey.isNotBlank()) {
            triedLegacyFallback = true
            triedNoFastVad = false
            triedNoThinking = false
            useLegacyMediaChunks = true
            currentModel = GeminiLiveProtocol.LEGACY_LIVE_MODEL
            openSocket(apiKey, currentModel, disableThinking = true, enableFastVad = true)
            return
        }
        val wasSetup = setupReady
        val friendly = GeminiLiveProtocol.friendlyDisconnectReason(reason)
        stop(notifyEnd = false)
        if (!wasSetup) {
            onFallbackRequired?.invoke(friendly)
        } else {
            onCallEnded?.invoke(friendly)
        }
    }

    private fun handleIncoming(rawJson: String) {
        if (!active) return
        val events = GeminiLiveProtocol.parseServerMessage(rawJson)
        for (ev in events) {
            when (ev) {
                LiveServerEvent.SetupComplete -> {
                    setupReady = true
                    _isConnected.value = true
                    enterCommAudioMode()
                    initAudioTrack()
                    startPlaybackLoop()
                    startMicStream()
                }
                is LiveServerEvent.AudioChunk -> {
                    enqueuePcm24kChunk(ev.base64Pcm24k)
                }
                is LiveServerEvent.InputTranscript -> {
                    turnUserBuf.append(ev.text)
                    val heard = turnUserBuf.toString().trim()
                    _userTranscript.value = heard
                    // Smart SpokenOver barge-in: noise/hum never cancels active work; only explicit STOP_ALL stops it!
                    when (SpokenOverClassifier.classify(heard)) {
                        SpokenOverIntent.STOP_ALL -> {
                            flushPlaybackImmediate()
                            com.vaani.assistant.accessibility.VaaniAccessibilityService.instance?.stopAutoScroll()
                            traceStore?.record(
                                "Gemini Live",
                                "barge_in_stop",
                                JSONObject().put("heard", heard.take(60)).toString(),
                                0L,
                                true,
                                "User said stop"
                            )
                        }
                        SpokenOverIntent.PAUSE_SPEECH -> {
                            holdPlayback(true)
                        }
                        else -> Unit
                    }
                }
                is LiveServerEvent.OutputTranscript -> {
                    turnBotBuf.append(ev.text)
                    _assistantTranscript.value = turnBotBuf.toString().trim()
                }
                is LiveServerEvent.TextChunk -> {
                    turnBotBuf.append(ev.text)
                    _assistantTranscript.value = turnBotBuf.toString().trim()
                }
                LiveServerEvent.Interrupted -> {
                    // Pause audio softly instead of blindly killing active work on fan/music noise!
                    flushPlaybackImmediate()
                }
                LiveServerEvent.TurnComplete -> {
                    val u = turnUserBuf.toString().trim()
                    val b = turnBotBuf.toString().trim()
                    turnUserBuf.setLength(0)
                    turnBotBuf.setLength(0)
                    if (u.isNotEmpty() || b.isNotEmpty()) {
                        onTurnSummary?.invoke(u, b)
                    }
                    turnCompletePending = true
                    if (pendingPlaybackChunks.get() <= 0) {
                        turnCompletePending = false
                        _isSpeaking.value = false
                        _audioLevel.value = 0f
                    }
                }
                is LiveServerEvent.ToolCall -> {
                    executeToolCalls(ev.calls)
                }
                is LiveServerEvent.ServerError -> {
                    traceStore?.record(
                        providerLabel = "Gemini Live",
                        toolName = "api_error",
                        argsJson = JSONObject().put("model", currentModel).toString(),
                        latencyMs = 0L,
                        success = false,
                        detail = ev.message.take(160)
                    )
                    handleDisconnect(ev.message)
                }
                LiveServerEvent.Unknown -> Unit
            }
        }
    }

    private fun executeToolCalls(calls: List<LiveFunctionCall>) {
        scope.launch {
            for (call in calls) {
                if (!active) break
                val spec = ToolRegistry.find(call.name)
                if (spec?.requiresConfirmation == true && preferences.confirmSensitiveActions) {
                    val pending = PendingConfirmation(
                        title = "${spec.name.replace('_', ' ')}",
                        description = call.args.optString("message")
                            .ifBlank { call.args.optString("phone_number") }
                            .ifBlank { call.name },
                        toolName = call.name,
                        argumentsJson = call.args.toString()
                    )
                    onSensitiveConfirmation?.invoke(pending)
                    val resp = JSONObject()
                        .put("ok", false)
                        .put("needs_confirmation", true)
                        .put("message", "Ask the user briefly in Hindi to tap Confirm on screen before completing this sensitive action.")
                    webSocket?.send(
                        GeminiLiveProtocol.buildToolResponseMessage(call.id, call.name, resp).toString()
                    )
                    continue
                }
                onToolStep?.invoke(describeLiveStep(call.name, call.args))
                val t0 = System.nanoTime()
                val result = try {
                    toolExecutor.executeSuspend(call.name, call.args)
                } catch (e: Exception) {
                    val err = JSONObject().put("ok", false).put("error", e.message ?: "tool failed")
                    webSocket?.send(
                        GeminiLiveProtocol.buildToolResponseMessage(call.id, call.name, err).toString()
                    )
                    continue
                }
                val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(0L)
                traceStore?.record(
                    providerLabel = "Gemini Live",
                    toolName = call.name,
                    argsJson = call.args.toString().take(160),
                    latencyMs = elapsedMs,
                    success = result.ok,
                    detail = result.message.take(160)
                )
                val compactPayload = GeminiLiveProtocol.compactToolOutputForLive(call.name, result.payload)
                val safePayload = if (preferences.privacyShieldEnabled) {
                    runCatching { JSONObject(PrivacyScrubber.scrub(compactPayload.toString())) }
                        .getOrDefault(compactPayload)
                } else {
                    compactPayload
                }
                webSocket?.send(
                    GeminiLiveProtocol.buildToolResponseMessage(call.id, call.name, safePayload).toString()
                )
                result.visionImageBase64?.let { b64 ->
                    val imgMsg = GeminiLiveProtocol.buildImageTurnMessage(
                        b64,
                        "Here is the live screenshot from look_at_screen. Coordinates are percent (0-100) from top-left."
                    )
                    webSocket?.send(imgMsg.toString())
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startMicStream() {
        micJob?.cancel()
        micJob = scope.launch {
            val sr = GeminiLiveProtocol.INPUT_SAMPLE_RATE
            val minBuf = AudioRecord.getMinBufferSize(
                sr,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(3200)

            val rec = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    sr,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            }.getOrNull()
            if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { rec?.release() }
                onFallbackRequired?.invoke("Mic init failed")
                stop(notifyEnd = false)
                return@launch
            }
            audioRecord = rec
            runCatching {
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true }
                }
                if (NoiseSuppressor.isAvailable()) {
                    ns = NoiseSuppressor.create(rec.audioSessionId)?.apply { enabled = true }
                }
            }

            val shortBuf = ShortArray(800) // ~50ms low-latency chunks at 16kHz
            val byteBuf = ByteArray(shortBuf.size * 2)
            try {
                rec.startRecording()
                while (isActive && active) {
                    val read = rec.read(shortBuf, 0, shortBuf.size)
                    if (read > 0) {
                        // Stream real hardware-AEC/NS PCM directly so Gemini 3.8 Live's server-side VAD
                        // & built-in proactive audio never miss soft Hindi speech (zero client-side muting drops).
                        if (!_isSpeaking.value) {
                            _audioLevel.value = GeminiLiveProtocol.pcmRmsNormalized(shortBuf, read)
                        }
                        ByteBuffer.wrap(byteBuf, 0, read * 2)
                            .order(ByteOrder.LITTLE_ENDIAN)
                            .asShortBuffer()
                            .put(shortBuf, 0, read)
                        val b64 = Base64.encodeToString(byteBuf, 0, read * 2, Base64.NO_WRAP)
                        val sent = webSocket?.send(
                            GeminiLiveProtocol.buildAudioChunkMessage(b64, legacyMediaChunks = useLegacyMediaChunks).toString()
                        ) ?: false
                        if (!sent) {
                            handleDisconnect("Audio stream closed")
                            break
                        }
                    }
                }
            } catch (_: Exception) {
                // Socket or mic closed
            } finally {
                releaseMic()
            }
        }
    }

    private fun initAudioTrack() {
        releaseTrack()
        val sr = GeminiLiveProtocol.OUTPUT_SAMPLE_RATE
        val minBuf = AudioTrack.getMinBufferSize(
            sr,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4800)
        audioTrack = runCatching {
            val builder = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sr)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }
            builder.build().apply { play() }
        }.getOrNull()
    }

    private fun startPlaybackLoop() {
        playbackJob?.cancel()
        drainPlaybackQueue()
        playbackJob = scope.launch {
            for (pcm in playbackQueue) {
                if (!active) break
                val track = audioTrack ?: run {
                    initAudioTrack()
                    audioTrack
                }
                if (track == null) {
                    pendingPlaybackChunks.decrementAndGet().coerceAtLeast(0)
                    continue
                }
                _isSpeaking.value = true
                _audioLevel.value = GeminiLiveProtocol.pcm16LeBytesRmsNormalized(pcm)
                runCatching {
                    if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
                    track.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
                }
                if (pendingPlaybackChunks.decrementAndGet() <= 0) {
                    pendingPlaybackChunks.set(0)
                    if (turnCompletePending) {
                        turnCompletePending = false
                        _isSpeaking.value = false
                        _audioLevel.value = 0f
                    }
                }
            }
        }
    }

    private fun enqueuePcm24kChunk(base64Pcm: String) {
        val pcm = runCatching { Base64.decode(base64Pcm, Base64.DEFAULT) }.getOrNull() ?: return
        if (pcm.isEmpty()) return
        turnCompletePending = false
        pendingPlaybackChunks.incrementAndGet()
        // Non-blocking enqueue so OkHttp's WebSocket thread never stalls on audio output!
        if (!playbackQueue.trySend(pcm).isSuccess) {
            pendingPlaybackChunks.decrementAndGet()
        }
    }

    private fun drainPlaybackQueue() {
        while (playbackQueue.tryReceive().isSuccess) {
            // discard buffered audio immediately
        }
        pendingPlaybackChunks.set(0)
        turnCompletePending = false
    }

    private fun holdPlayback(paused: Boolean) {
        runCatching {
            if (paused) {
                audioTrack?.pause()
                _isSpeaking.value = false
                _audioLevel.value = 0f
            } else {
                audioTrack?.play()
            }
        }
    }

    private fun flushPlaybackImmediate() {
        drainPlaybackQueue()
        _isSpeaking.value = false
        _audioLevel.value = 0f
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.play()
        }
    }

    private fun releaseMic() {
        runCatching { aec?.release() }; aec = null
        runCatching { ns?.release() }; ns = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
    }

    private fun releaseTrack() {
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
    }

    fun sendTextContext(text: String) {
        if (!active || !setupReady || text.isBlank()) return
        webSocket?.send(GeminiLiveProtocol.buildTextInputMessage(text).toString())
    }

    fun stop(notifyEnd: Boolean = true) {
        val wasActive = active
        active = false
        setupReady = false
        _isConnected.value = false
        _isSpeaking.value = false
        _audioLevel.value = 0f
        _userTranscript.value = ""
        _assistantTranscript.value = ""
        turnUserBuf.setLength(0)
        turnBotBuf.setLength(0)
        micJob?.cancel()
        micJob = null
        playbackJob?.cancel()
        playbackJob = null
        drainPlaybackQueue()
        releaseMic()
        releaseTrack()
        restoreCommAudioMode()
        runCatching { webSocket?.close(1000, "User stopped") }
        webSocket = null
        if (wasActive && notifyEnd) {
            onCallEnded?.invoke(null)
        }
    }

    fun release() {
        stop(notifyEnd = false)
        scope.cancel()
    }

    private fun buildLiveSystemPrompt(): String {
        val assistantName = preferences.assistantName
        val userName = preferences.userName
        val lang = when (preferences.voiceLanguage) {
            VoiceLanguage.HINDI -> "Always speak naturally in warm, everyday Hindi (with natural English words for app names like YouTube, WhatsApp, Settings)."
            VoiceLanguage.HINGLISH -> "Speak naturally in concise, friendly Hinglish matching the user's tone."
            VoiceLanguage.ENGLISH_IN -> "Speak in clear, friendly Indian English unless the user speaks Hindi."
            VoiceLanguage.ENGLISH_US -> "Speak in clear, natural conversational English."
        }
        val facts = memoryStore.loadFacts().take(10)
        val memory = if (facts.isNotEmpty()) {
            "\nUser memories:\n" + facts.joinToString("\n") { "- ${it.fact}" }
        } else ""
        return """
You are $assistantName, a warm, super responsive, real-time voice phone assistant${if (userName.isNotBlank()) " for $userName" else ""}.
Behave like a caring, sharp real human on a live phone call:
- Keep spoken replies concise, natural, and immediate (1-2 short sentences unless asked for detail).
- $lang
- Execute every requested phone task A-to-Z using your tools (open apps, read screen, tap, scroll, type, set alarm/timer, flashlight, volume, brightness, notifications, notes, reminders, look_at_screen). Chain multiple tool calls if needed until the task is complete!
- Never interact with banking/UPI/wallet apps or passwords.
- If a tool returns needs_confirmation=true, politely ask the user to tap Confirm on screen.
- When user says stop/ruko/band karo/bye, acknowledge briefly and stop scrolling if active.$memory
        """.trimIndent()
    }

    private fun describeLiveStep(name: String, args: JSONObject): String = when (name) {
        "open_app" -> "Opening ${args.optString("app_name")}…"
        "read_screen" -> "Reading screen…"
        "look_at_screen" -> "Looking at screen…"
        "tap_element" -> "Tapping ${args.optString("target_text").take(18)}…"
        "phone_act" -> {
            val steps = args.optJSONArray("steps")
            val first = steps?.optJSONObject(0)
            val action = first?.optString("action").orEmpty()
            val target = first?.optString("target_text")?.ifBlank { first.optString("text") }.orEmpty().take(16)
            when {
                action.isNotBlank() && target.isNotBlank() -> "$action • $target"
                action.isNotBlank() -> "$action (${steps?.length() ?: 1} steps)…"
                else -> "Controlling screen…"
            }
        }
        "scroll_screen" -> "Scrolling ${args.optString("direction", "down")}…"
        "type_text" -> "Typing…"
        "tap_at" -> "Tapping ${args.optString("label").ifBlank { "screen" }}…"
        "set_flashlight" -> "Flashlight…"
        "set_volume" -> "Volume…"
        "global_action" -> args.optString("action")
        else -> name.replace('_', ' ')
    }
}
