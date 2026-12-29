package com.vaani.assistant.overlay

import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.pm.ServiceInfo
import androidx.core.app.ServiceCompat
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import androidx.core.app.NotificationCompat
import com.vaani.assistant.R
import com.vaani.assistant.VaaniApp
import com.vaani.assistant.data.ai.AgentOrchestrator
import com.vaani.assistant.data.model.BubbleStyle
import com.vaani.assistant.data.model.ChatMessage
import com.vaani.assistant.data.model.MessageRole
import com.vaani.assistant.data.model.PendingConfirmation
import com.vaani.assistant.ui.MainActivity
import com.vaani.assistant.voice.GeminiLiveClient
import com.vaani.assistant.voice.VoiceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.sin

private enum class OrbState { IDLE, LISTENING, THINKING, ACTING, SPEAKING }

/**
 * Floating Liquid-Glass Orb Live Screen Agent (v7.5).
 *   • Animated 5-bar waveform, breathing glow aura, spinning arc while thinking/acting
 *   • Spring edge-snap physics, tap squash-and-stretch, idle auto-dim (78% alpha)
 *   • Single tap: live on-top voice agent over ANY app (Dynamic Island pill + ripples)
 *   • Long press: opens full Bhumika Studio app
 */
class FloatingBubbleService : Service() {

    private var windowManager: WindowManager? = null
    private var bubbleView: LiquidOrbView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var snapAnimator: ValueAnimator? = null
    private val uiHandler = Handler(Looper.getMainLooper())
    private val idleDimRunnable = Runnable {
        bubbleView?.animate()?.alpha(0.76f)?.setDuration(360L)?.start()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeTaskJob: Job? = null
    private var voiceManager: VoiceManager? = null
    private var geminiLiveClient: GeminiLiveClient? = null
    private var orchestrator: AgentOrchestrator? = null

    private var liveLoopActive = false
    private var wakeStandby = false
    private var awaitingAutoListen = false
    private var silenceMisses = 0
    private var quietTaskCounter = 0
    private var pendingConfirm: PendingConfirmation? = null

    private val idleAutoOffRunnable = Runnable {
        if (liveLoopActive && activeTaskJob?.isActive != true) {
            stopLiveSession(silent = true)
        }
    }

    private fun resetIdleAutoOff() {
        uiHandler.removeCallbacks(idleAutoOffRunnable)
        val mins = (application as VaaniApp).preferences.bubbleIdleAutoOffMin
        if (mins > 0 && liveLoopActive && !wakeStandby) {
            uiHandler.postDelayed(idleAutoOffRunnable, mins * 60_000L)
        }
    }

    private fun extractWakeCommand(raw: String): Pair<Boolean, String> {
        val low = raw.lowercase().trim()
        val triggers = listOf("hey bhumika", "ok bhumika", "sun bhumika", "bhumika", "bhumki", "भूमिका", "हे भूमिका", "सुन भूमिका")
        for (t in triggers) {
            val idx = low.indexOf(t)
            if (idx >= 0) {
                val remainder = raw.substring((idx + t.length).coerceAtMost(raw.length))
                    .trim(' ', ',', '.', '!', '?', ':', '-')
                return true to remainder
            }
        }
        return false to ""
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                stopLiveSession(silent = true)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        activeInstance = this
        startForegroundNotification()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        val app = application as VaaniApp
        orchestrator = AgentOrchestrator(
            app.preferences,
            app.memoryStore,
            app.toolExecutor,
            app.actionTraceStore,
            app.morningBriefProvider
        )
        voiceManager = VoiceManager(this, app.preferences).also { vm ->
            vm.onFinalResult = { spoken ->
                silenceMisses = 0
                handleLiveUserCommand(spoken)
            }
            vm.onError = { err ->
                val isHardError = err.contains("permission", true) || err.contains("not available", true)
                if (liveLoopActive && !isHardError) {
                    // Exponential-gentle cooldown so SpeechRecognizer never thrashes into ERROR_RECOGNIZER_BUSY!
                    silenceMisses = (silenceMisses + 1).coerceAtMost(5)
                    val waitMs = when {
                        err.contains("busy", true) -> 900L
                        err.contains("audio", true) -> 850L
                        else -> (380L + silenceMisses * 140L).coerceAtMost(1150L)
                    }
                    scope.launch {
                        delay(waitMs)
                        if (liveLoopActive && activeTaskJob?.isActive != true && !vm.isSpeaking.value) {
                            if (!wakeStandby) {
                                setOrbState(OrbState.LISTENING)
                                LiveAgentOverlayController.showHud(
                                    context = this@FloatingBubbleService,
                                    mode = HudMode.LISTENING,
                                    title = "Listening…",
                                    onStop = { stopLiveSession(silent = true) }
                                )
                            } else {
                                setOrbState(OrbState.IDLE)
                            }
                            vm.startListening(app.preferences.voiceLanguage.code)
                        }
                    }
                } else {
                    stopLiveSession(silent = false, message = err)
                }
            }
        }

        // Mirror live partial transcript into the slim Dynamic Island pill (skip while quietly waiting for wake word!)
        scope.launch {
            voiceManager?.partialText?.collect { partial ->
                if (!wakeStandby && voiceManager?.isListening?.value == true && partial.isNotBlank()) {
                    LiveAgentOverlayController.showHud(
                        context = this@FloatingBubbleService,
                        mode = HudMode.LISTENING,
                        title = "Listening…",
                        subtitle = partial,
                        onStop = { stopLiveSession(silent = true) }
                    )
                }
            }
        }

        // React smoothly to live voice RMS amplitude while listening AND speech amplitude while speaking!
        scope.launch {
            voiceManager?.rmsLevel?.collect { rms ->
                if (voiceManager?.isSpeaking?.value != true) {
                    bubbleView?.setAudioLevel(rms)
                }
            }
        }
        scope.launch {
            voiceManager?.speechAmplitude?.collect { amp ->
                if (voiceManager?.isSpeaking?.value == true) {
                    bubbleView?.setAudioLevel(amp)
                }
            }
        }

        // Continuous hands-free loop: reopen mic smoothly after Bhumika finishes talking
        scope.launch {
            voiceManager?.isSpeaking?.collect { speaking ->
                if (speaking) {
                    setOrbState(OrbState.SPEAKING)
                } else if (awaitingAutoListen) {
                    bubbleView?.setAudioLevel(0f)
                    awaitingAutoListen = false
                    if (liveLoopActive && app.preferences.continuousVoiceMode && pendingConfirm == null) {
                        delay(120L)
                        if (liveLoopActive && activeTaskJob?.isActive != true) {
                            startLiveListening()
                        }
                    } else if (pendingConfirm == null) {
                        LiveAgentOverlayController.setGlowActive(this@FloatingBubbleService, false)
                        LiveAgentOverlayController.hideHud(this@FloatingBubbleService)
                        setOrbState(OrbState.IDLE)
                    }
                }
            }
        }

        geminiLiveClient = GeminiLiveClient(
            app.preferences,
            app.memoryStore,
            app.toolExecutor,
            app.actionTraceStore,
            this@FloatingBubbleService
        ).also { gl ->
            gl.onToolStep = { step ->
                uiHandler.post {
                    if (!gl.isActive()) return@post
                    setOrbState(OrbState.ACTING)
                    LiveAgentOverlayController.showHud(
                        context = this@FloatingBubbleService,
                        mode = HudMode.ACTING,
                        title = step,
                        subtitle = step,
                        onStop = { stopLiveSession(silent = true) }
                    )
                }
            }
            gl.onSensitiveConfirmation = { pending ->
                uiHandler.post {
                    pendingConfirm = pending
                    setOrbState(OrbState.THINKING)
                    LiveAgentOverlayController.showHud(
                        context = this@FloatingBubbleService,
                        mode = HudMode.CONFIRM,
                        title = pending.title,
                        onConfirm = { confirmPendingLive(pending) },
                        onCancel = { cancelPendingLive() }
                    )
                }
            }
            gl.onTurnSummary = { userSaid, botSaid ->
                scope.launch(Dispatchers.IO) {
                    val hist = app.chatStore.loadMessages()
                    val added = mutableListOf<ChatMessage>()
                    if (userSaid.isNotBlank()) added.add(ChatMessage(role = MessageRole.USER, text = userSaid))
                    if (botSaid.isNotBlank()) added.add(ChatMessage(role = MessageRole.ASSISTANT, text = botSaid))
                    if (added.isNotEmpty()) app.chatStore.saveMessages(hist + added)
                }
            }
            gl.onFallbackRequired = { reason ->
                uiHandler.post {
                    if (!liveLoopActive) return@post
                    LiveAgentOverlayController.showHud(
                        context = this@FloatingBubbleService,
                        mode = HudMode.LISTENING,
                        title = "Classic Voice Mode",
                        subtitle = reason.take(40),
                        onStop = { stopLiveSession(silent = true) }
                    )
                    startClassicListening()
                }
            }
            gl.onCallEnded = { reason ->
                uiHandler.post {
                    if (liveLoopActive) {
                        stopLiveSession(silent = reason == null, message = reason)
                    }
                }
            }
        }

        // Mirror live transcripts & audio levels from Gemini Live Call Mode into Orb + Dynamic Island pill
        scope.launch {
            geminiLiveClient?.isConnected?.collect { connected ->
                if (connected && geminiLiveClient?.isActive() == true) {
                    setOrbState(OrbState.LISTENING)
                    LiveAgentOverlayController.setGlowActive(this@FloatingBubbleService, true)
                    LiveAgentOverlayController.showHud(
                        context = this@FloatingBubbleService,
                        mode = HudMode.LISTENING,
                        title = "Live Call • Sun rahi hoon",
                        onStop = { stopLiveSession(silent = true) }
                    )
                }
            }
        }
        scope.launch {
            geminiLiveClient?.isSpeaking?.collect { speaking ->
                if (geminiLiveClient?.isActive() == true) {
                    setOrbState(if (speaking) OrbState.SPEAKING else OrbState.LISTENING)
                }
            }
        }
        scope.launch {
            geminiLiveClient?.audioLevel?.collect { lvl ->
                if (geminiLiveClient?.isActive() == true) {
                    bubbleView?.setAudioLevel(lvl)
                }
            }
        }
        scope.launch {
            geminiLiveClient?.userTranscript?.collect { partial ->
                if (geminiLiveClient?.isActive() == true && partial.isNotBlank() && geminiLiveClient?.isSpeaking?.value != true) {
                    LiveAgentOverlayController.showHud(
                        context = this@FloatingBubbleService,
                        mode = HudMode.LISTENING,
                        title = "Live Call",
                        subtitle = partial.take(64),
                        onStop = { stopLiveSession(silent = true) }
                    )
                }
            }
        }
        scope.launch {
            geminiLiveClient?.assistantTranscript?.collect { partial ->
                if (geminiLiveClient?.isActive() == true && partial.isNotBlank()) {
                    LiveAgentOverlayController.showHud(
                        context = this@FloatingBubbleService,
                        mode = HudMode.SPEAKING,
                        title = partial.take(64),
                        subtitle = partial.take(96),
                        onStop = { stopLiveSession(silent = true) }
                    )
                }
            }
        }

        // Self-healing Mic Watchdog: if live mode is ON and mic somehow stalled after switching apps, auto-revive!
        scope.launch {
            var deadTicks = 0
            while (true) {
                delay(1200L)
                if (geminiLiveClient?.isActive() == true) {
                    deadTicks = 0
                    continue
                }
                val vm = voiceManager ?: continue
                val shouldBeListening = liveLoopActive && !wakeStandby &&
                    pendingConfirm == null &&
                    activeTaskJob?.isActive != true &&
                    !vm.isSpeaking.value &&
                    !vm.isListening.value
                if (shouldBeListening) {
                    deadTicks++
                    if (deadTicks >= 2) {
                        deadTicks = 0
                        startLiveListening()
                    }
                } else {
                    deadTicks = 0
                }
            }
        }

        runCatching {
            registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        }
        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_TRIGGER_LIVE) {
            startLiveListening()
        }
        if (intent?.action == ACTION_REFRESH_STYLE) {
            val app = application as VaaniApp
            bubbleView?.setBubbleStyle(app.preferences.bubbleStyle)
            if (app.preferences.wakeWordMode && !liveLoopActive) {
                startWakeStandby()
            }
        }
        return START_STICKY
    }

    private fun wakeBubble() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            uiHandler.post { wakeBubble() }
            return
        }
        uiHandler.removeCallbacks(idleDimRunnable)
        bubbleView?.animate()?.alpha(1f)?.setDuration(140L)?.start()
    }

    private fun scheduleIdleDim() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            uiHandler.post { scheduleIdleDim() }
            return
        }
        uiHandler.removeCallbacks(idleDimRunnable)
        if (!liveLoopActive && activeTaskJob?.isActive != true) {
            uiHandler.postDelayed(idleDimRunnable, 3800L)
        }
    }

    private fun setOrbState(state: OrbState) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            uiHandler.post { setOrbState(state) }
            return
        }
        bubbleView?.setState(state)
        if (state == OrbState.IDLE) scheduleIdleDim() else wakeBubble()
    }

    private fun startWakeStandby() {
        val app = application as VaaniApp
        if (!app.preferences.wakeWordMode) return
        activeTaskJob?.cancel()
        pendingConfirm = null
        liveLoopActive = true
        wakeStandby = true
        awaitingAutoListen = false
        setOrbState(OrbState.IDLE)
        LiveAgentOverlayController.setGlowActive(this, false)
        LiveAgentOverlayController.hideHud(this)
        voiceManager?.startListening(app.preferences.voiceLanguage.code)
    }

    private fun startLiveListening() {
        val app = application as VaaniApp
        activeTaskJob?.cancel()
        pendingConfirm = null
        liveLoopActive = true
        wakeStandby = false
        silenceMisses = 0
        awaitingAutoListen = false
        resetIdleAutoOff()

        val hasGeminiKey = app.preferences.getApiKey(com.vaani.assistant.data.model.AiProvider.GEMINI).isNotBlank()
        if (app.preferences.liveCallMode && hasGeminiKey && geminiLiveClient != null) {
            voiceManager?.stopListening()
            voiceManager?.stopSpeaking()
            setOrbState(OrbState.THINKING)
            LiveAgentOverlayController.setGlowActive(this, true)
            LiveAgentOverlayController.showHud(
                context = this,
                mode = HudMode.THINKING,
                title = "Connecting Live Call…",
                onStop = { stopLiveSession(silent = true) }
            )
            if (geminiLiveClient?.start() == true) return
        }
        startClassicListening()
    }

    private fun startClassicListening() {
        val app = application as VaaniApp
        setOrbState(OrbState.LISTENING)
        LiveAgentOverlayController.setGlowActive(this, true)
        LiveAgentOverlayController.showHud(
            context = this,
            mode = HudMode.LISTENING,
            title = "Sun rahi hoon… boliye",
            heard = "",
            onStop = { stopLiveSession(silent = true) }
        )
        voiceManager?.startListening(app.preferences.voiceLanguage.code)
    }

    private fun handleLiveUserCommand(spoken: String) {
        val app = application as VaaniApp
        var clean = spoken.trim()
        if (clean.isEmpty()) {
            if (wakeStandby) startWakeStandby() else stopLiveSession(silent = true)
            return
        }

        // If waiting in "Bhumika" wake-word standby, ignore random background talk!
        if (wakeStandby) {
            val (woke, cmd) = extractWakeCommand(clean)
            if (!woke) {
                scope.launch {
                    delay(240L)
                    if (liveLoopActive && wakeStandby) {
                        voiceManager?.startListening(app.preferences.voiceLanguage.code)
                    }
                }
                return
            }
            wakeStandby = false
            if (cmd.isBlank()) {
                val nick = app.preferences.pickNickname()
                setOrbState(OrbState.SPEAKING)
                LiveAgentOverlayController.setGlowActive(this, true)
                LiveAgentOverlayController.showHud(
                    context = this,
                    mode = HudMode.SPEAKING,
                    title = "Ji $nick…",
                    onStop = { stopLiveSession(silent = true) }
                )
                awaitingAutoListen = true
                voiceManager?.speak("Ji $nick, boliye.", app.preferences.voiceLanguage.code)
                return
            }
            clean = cmd
        }

        val low = clean.lowercase().replace(Regex("[.,!?।]+$"), "").trim()
        if (low in setOf("stop", "ruk", "ruko", "ruk jao", "band karo", "bas", "bas karo", "bye", "so jao", "scroll stop", "scroll roko", "रुक", "रुको", "रुक जाओ", "स्टॉप", "बस")) {
            val stoppedScroll = com.vaani.assistant.accessibility.VaaniAccessibilityService.instance?.stopAutoScroll() == true
            if (stoppedScroll) {
                LiveAgentOverlayController.showHud(
                    context = this,
                    mode = HudMode.DONE,
                    title = "Scroll stopped ✓",
                    autoHideMs = 1100L
                )
            }
            if (app.preferences.wakeWordMode) startWakeStandby() else stopLiveSession(silent = true)
            return
        }

        activeTaskJob?.cancel()
        activeTaskJob = scope.launch {
            val history = kotlinx.coroutines.withContext(Dispatchers.IO) { app.chatStore.loadMessages() }
            val userMsg = ChatMessage(role = MessageRole.USER, text = clean)
            val updatedHistory = history + userMsg
            launch(Dispatchers.IO) { app.chatStore.saveMessages(updatedHistory) }

            setOrbState(OrbState.THINKING)
            LiveAgentOverlayController.setGlowActive(this@FloatingBubbleService, true)
            LiveAgentOverlayController.showHud(
                context = this@FloatingBubbleService,
                mode = HudMode.THINKING,
                title = "Thinking…",
                heard = clean,
                onStop = { stopLiveSession(silent = true) }
            )

            val response = orchestrator?.processMessage(
                userText = clean,
                history = history,
                quietMode = true,
                onStepUpdate = { step ->
                    setOrbState(OrbState.ACTING)
                    LiveAgentOverlayController.showHud(
                        context = this@FloatingBubbleService,
                        mode = HudMode.ACTING,
                        title = step,
                        subtitle = step,
                        heard = clean,
                        onStop = { stopLiveSession(silent = true) }
                    )
                }
            ) ?: return@launch

            val botMsg = ChatMessage(
                role = MessageRole.ASSISTANT,
                text = response.reply,
                actions = response.actions,
                isOffline = response.isOffline,
                isError = response.isError
            )
            // Always log result off main thread (including real error text!) so user can inspect in app;
            // AgentOrchestrator already excludes isError messages from LLM history!
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                app.chatStore.saveMessages(updatedHistory + botMsg)
            }

            if (response.pendingConfirmation != null) {
                val pending = response.pendingConfirmation
                pendingConfirm = pending
                setOrbState(OrbState.THINKING)
                LiveAgentOverlayController.showHud(
                    context = this@FloatingBubbleService,
                    mode = HudMode.CONFIRM,
                    title = pending.title,
                    onConfirm = { confirmPendingLive(pending) },
                    onCancel = { cancelPendingLive() }
                )
                return@launch
            }

            // If API error: show concise HUD pill only (NEVER ramble "AI error check settings" out loud!)
            if (response.isError) {
                LiveAgentOverlayController.showHud(
                    context = this@FloatingBubbleService,
                    mode = HudMode.ERROR,
                    title = response.shortErrorLabel ?: "Error",
                    autoHideMs = 1900L
                )
                if (liveLoopActive && pendingConfirm == null) {
                    delay(850L)
                    if (liveLoopActive && activeTaskJob?.isActive != true) {
                        startLiveListening()
                    }
                } else {
                    LiveAgentOverlayController.setGlowActive(this@FloatingBubbleService, false)
                    setOrbState(OrbState.IDLE)
                }
                return@launch
            }

            // Clearly alert user when Accessibility Screen Control is turned off instead of claiming "Done ✓"!
            if (response.actions.any { it.toolName == "accessibility_off" }) {
                LiveAgentOverlayController.showHud(
                    context = this@FloatingBubbleService,
                    mode = HudMode.ERROR,
                    title = "Screen Control OFF",
                    subtitle = "Enable in Studio → Access",
                    autoHideMs = 2600L
                )
                if (app.preferences.autoSpeak) {
                    awaitingAutoListen = true
                    setOrbState(OrbState.SPEAKING)
                    voiceManager?.speak("Screen Control off hai. Studio mein Access se on kar do.", app.preferences.voiceLanguage.code, response.emotion)
                } else {
                    LiveAgentOverlayController.setGlowActive(this@FloatingBubbleService, false)
                    setOrbState(OrbState.IDLE)
                }
                return@launch
            }

            // Pure action completed: quick natural confirmation on call-feel mode (stay silent only on repeated scrolls!)
            val isInfoAction = response.actions.any {
                it.toolName == "get_device_status" || it.toolName == "read_notifications" || it.toolName == "calculate"
            }
            if (response.actions.isNotEmpty() && !isInfoAction) {
                quietTaskCounter++
                val isScrollAction = response.actions.all {
                    it.toolName == "scroll_screen" || it.toolName == "instagram_next_reel"
                }
                val whisperNow = !isScrollAction && app.preferences.autoSpeak
                val doneSummary = response.actions.lastOrNull()?.label ?: "Done"
                LiveAgentOverlayController.showHud(
                    context = this@FloatingBubbleService,
                    mode = HudMode.DONE,
                    title = "Done ✓",
                    subtitle = doneSummary,
                    heard = clean,
                    autoHideMs = if (liveLoopActive) 950L else 1600L
                )
                val openedApp = response.actions.any { it.toolName == "open_app" || it.toolName == "open_website" }
                if (whisperNow) {
                    awaitingAutoListen = true
                    setOrbState(OrbState.SPEAKING)
                    val shortWord = listOf("Ho gaya.", "Done.", "Kar diya.").random()
                    voiceManager?.speak(shortWord, app.preferences.voiceLanguage.code, response.emotion)
                } else if (liveLoopActive && pendingConfirm == null) {
                    delay(if (openedApp) 260L else 150L)
                    if (liveLoopActive && activeTaskJob?.isActive != true) {
                        startLiveListening()
                    }
                } else {
                    LiveAgentOverlayController.setGlowActive(this@FloatingBubbleService, false)
                    setOrbState(OrbState.IDLE)
                }
                return@launch
            }

            LiveAgentOverlayController.showHud(
                context = this@FloatingBubbleService,
                mode = HudMode.SPEAKING,
                title = response.reply,
                subtitle = response.reply,
                heard = clean,
                autoHideMs = if (!app.preferences.autoSpeak) 3200L else 0L,
                onStop = { stopLiveSession(silent = true) }
            )

            if (app.preferences.autoSpeak && response.reply.isNotBlank()) {
                awaitingAutoListen = true
                setOrbState(OrbState.SPEAKING)
                voiceManager?.speak(response.reply, app.preferences.voiceLanguage.code, response.emotion)
            } else {
                LiveAgentOverlayController.setGlowActive(this@FloatingBubbleService, false)
                setOrbState(OrbState.IDLE)
            }
        }
    }

    private fun confirmPendingLive(pending: PendingConfirmation) {
        val app = application as VaaniApp
        pendingConfirm = null
        activeTaskJob = scope.launch {
            setOrbState(OrbState.ACTING)
            LiveAgentOverlayController.showHud(
                context = this@FloatingBubbleService,
                mode = HudMode.ACTING,
                title = "Executing…",
                onStop = { stopLiveSession(silent = true) }
            )
            val args = runCatching { JSONObject(pending.argumentsJson) }.getOrDefault(JSONObject())
            val res = app.toolExecutor.executeSuspend(pending.toolName, args)
            LiveAgentOverlayController.showHud(
                context = this@FloatingBubbleService,
                mode = if (res.ok) HudMode.DONE else HudMode.ERROR,
                title = if (res.ok) "Done ✓" else "Failed",
                subtitle = if (res.ok) "" else res.message,
                autoHideMs = 1800L
            )
            if (geminiLiveClient?.isActive() == true) {
                geminiLiveClient?.sendTextContext(
                    "User tapped Confirm. Tool '${pending.toolName}' result: ok=${res.ok}, message=${res.message}. Tell the user briefly."
                )
                setOrbState(OrbState.LISTENING)
            } else {
                LiveAgentOverlayController.setGlowActive(this@FloatingBubbleService, false)
                setOrbState(OrbState.IDLE)
            }
        }
    }

    private fun cancelPendingLive() {
        pendingConfirm = null
        LiveAgentOverlayController.showHud(
            context = this,
            mode = HudMode.DONE,
            title = "Cancelled",
            autoHideMs = 1200L
        )
        if (geminiLiveClient?.isActive() == true) {
            geminiLiveClient?.sendTextContext("User cancelled that action. Acknowledge briefly.")
            setOrbState(OrbState.LISTENING)
        } else {
            LiveAgentOverlayController.setGlowActive(this, false)
            setOrbState(OrbState.IDLE)
        }
    }

    private fun stopLiveSession(silent: Boolean, message: String? = null) {
        uiHandler.removeCallbacks(idleAutoOffRunnable)
        liveLoopActive = false
        awaitingAutoListen = false
        pendingConfirm = null
        activeTaskJob?.cancel()
        activeTaskJob = null
        com.vaani.assistant.accessibility.VaaniAccessibilityService.instance?.stopAutoScroll()
        geminiLiveClient?.stop(notifyEnd = false)
        voiceManager?.stopListening()
        voiceManager?.stopSpeaking()
        bubbleView?.setAudioLevel(0f)
        LiveAgentOverlayController.setGlowActive(this, false)
        setOrbState(OrbState.IDLE)
        if (!silent && !message.isNullOrBlank()) {
            LiveAgentOverlayController.showHud(
                context = this,
                mode = HudMode.ERROR,
                title = message.take(28),
                autoHideMs = 2200L
            )
        } else {
            LiveAgentOverlayController.hideHud(this)
        }
    }

    private fun startForegroundNotification() {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingBubbleService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, VaaniApp.CHANNEL_BUBBLE)
            .setSmallIcon(R.drawable.ic_vaani_tile)
            .setContentTitle("Bhumika Live Orb active")
            .setContentText("Tap orb for live hands-free control • Long-press for Studio")
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .setOngoing(true)
            .build()
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val fgsSpecial = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else 0
        val fgsWithMic = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && hasMic) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else fgsSpecial

        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsWithMic)
        }.onFailure {
            runCatching {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsSpecial)
            }.onFailure {
                runCatching { startForeground(NOTIFICATION_ID, notification) }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val d = resources.displayMetrics.density
        val sizePx = (62 * d).toInt()
        val app = application as VaaniApp
        val view = LiquidOrbView(this).apply {
            setBubbleStyle(app.preferences.bubbleStyle)
        }

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - sizePx - (6 * d).toInt()
            y = resources.displayMetrics.heightPixels / 3
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        var downTime = 0L

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    snapAnimator?.cancel()
                    wakeBubble()
                    view.animate().scaleX(0.90f).scaleY(0.90f).setDuration(90L).start()
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    downTime = System.currentTimeMillis()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = startX + dx
                    params.y = startY + dy
                    runCatching { windowManager?.updateViewLayout(view, params) }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.animate().scaleX(1f).scaleY(1f)
                        .setInterpolator(OvershootInterpolator(1.2f))
                        .setDuration(180L).start()
                    val elapsed = System.currentTimeMillis() - downTime
                    if (!moved && event.action == MotionEvent.ACTION_UP) {
                        if (elapsed >= 520L) {
                            startActivity(
                                Intent(this, MainActivity::class.java)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            )
                        } else {
                            if (liveLoopActive || activeTaskJob?.isActive == true) {
                                stopLiveSession(silent = true)
                            } else {
                                startLiveListening()
                            }
                        }
                    } else {
                        // Smooth spring snap to closest edge!
                        val screenW = resources.displayMetrics.widthPixels
                        val margin = (6 * d).toInt()
                        val targetX = if (params.x + sizePx / 2 < screenW / 2) margin else screenW - sizePx - margin
                        val fromX = params.x
                        snapAnimator = ValueAnimator.ofInt(fromX, targetX).apply {
                            duration = 280L
                            interpolator = DecelerateInterpolator(2.0f)
                            addUpdateListener { anim ->
                                params.x = anim.animatedValue as Int
                                runCatching { windowManager?.updateViewLayout(view, params) }
                            }
                            start()
                        }
                    }
                    scheduleIdleDim()
                    true
                }
                else -> false
            }
        }

        bubbleView = view
        bubbleParams = params
        runCatching { windowManager?.addView(view, params) }
        view.startLoop()
        scheduleIdleDim()
        if (app.preferences.wakeWordMode) {
            scope.launch {
                delay(450L)
                startWakeStandby()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        uiHandler.removeCallbacks(idleDimRunnable)
        snapAnimator?.cancel()
        runCatching { unregisterReceiver(screenOffReceiver) }
        stopLiveSession(silent = true)
        LiveAgentOverlayController.hideAll(this)
        geminiLiveClient?.release()
        geminiLiveClient = null
        voiceManager?.release()
        scope.cancel()
        bubbleView?.let { v ->
            v.stopLoop()
            runCatching { windowManager?.removeView(v) }
        }
        bubbleView = null
        if (activeInstance === this) activeInstance = null
        (application as? VaaniApp)?.preferences?.bubbleEnabled = false
    }

    private fun setTouchPassthrough(enabled: Boolean) {
        val view = bubbleView ?: return
        val params = bubbleParams ?: return
        uiHandler.post {
            runCatching {
                if (enabled) {
                    params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    view.alpha = 0.22f
                } else {
                    params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
                    view.alpha = 0.96f
                }
                windowManager?.updateViewLayout(view, params)
            }
        }
    }

    // ─── Custom GPU-Animated Liquid Glass Soundwave Orb View ────────────

    private class LiquidOrbView(context: Context) : View(context) {
        private val d = context.resources.displayMetrics.density
        private var phase = 0f
        private var audioLevel = 0.12f
        private var state: OrbState = OrbState.IDLE
        private var style: BubbleStyle = BubbleStyle.LIQUID_ORB
        private var animator: ValueAnimator? = null
        private var avatarShader: BitmapShader? = null
        private var avatarBmp: Bitmap? = null
        private val avatarMatrix = Matrix()
        private val avatarPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val shellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val specPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = Color.argb(215, 255, 255, 255)
        }
        private val arcRect = RectF()

        fun startLoop() {
            animator?.cancel()
            animator = ValueAnimator.ofFloat(0f, (Math.PI * 2.0).toFloat()).apply {
                duration = 2800L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    phase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun stopLoop() {
            animator?.cancel()
            animator = null
        }

        fun setState(newState: OrbState) {
            state = newState
            invalidate()
        }

        fun setAudioLevel(rms: Float) {
            audioLevel = 0.14f + rms.coerceIn(0f, 1f) * 0.86f
        }

        fun setBubbleStyle(newStyle: BubbleStyle) {
            style = newStyle
            if (newStyle == BubbleStyle.MINI_AVATAR && avatarBmp == null) {
                runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    val decoded = BitmapFactory.decodeResource(resources, R.drawable.vaani_base, opts)
                    avatarBmp = decoded
                    avatarShader = BitmapShader(decoded, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                    avatarPaint.shader = avatarShader
                }
            }
            invalidate()
        }

        private fun accentForState(): Int = when (state) {
            OrbState.IDLE -> Color.parseColor("#E35644")
            OrbState.LISTENING -> Color.parseColor("#F05D4B")
            OrbState.THINKING -> Color.parseColor("#EBA134")
            OrbState.ACTING -> Color.parseColor("#4B8BFF")
            OrbState.SPEAKING -> Color.parseColor("#25B56A")
        }

        override fun onDraw(canvas: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val baseR = (width.coerceAtMost(height) / 2f) * 0.72f
            val breath = sin(phase.toDouble()).toFloat() * 0.05f
            val r = baseR * (1f + if (state == OrbState.IDLE) breath * 0.6f else breath * 1.15f)
            val accent = accentForState()
            val ar = Color.red(accent)
            val ag = Color.green(accent)
            val ab = Color.blue(accent)

            when (style) {
                BubbleStyle.AURORA_RING -> {
                    val auraR = r * 1.32f
                    auraPaint.shader = RadialGradient(
                        cx, cy, auraR,
                        intArrayOf(Color.argb(if (state == OrbState.IDLE) 48 else 115, ar, ag, ab), Color.argb(0, ar, ag, ab)),
                        floatArrayOf(0.55f, 1f), Shader.TileMode.CLAMP
                    )
                    canvas.drawCircle(cx, cy, auraR, auraPaint)
                    // Translucent hollow glass ring
                    corePaint.shader = null
                    corePaint.color = Color.argb(65, 16, 18, 24)
                    canvas.drawCircle(cx, cy, r * 0.86f, corePaint)
                    ringPaint.strokeWidth = 3.2f * d
                    arcRect.set(cx - r * 0.86f, cy - r * 0.86f, cx + r * 0.86f, cy + r * 0.86f)
                    ringPaint.shader = SweepGradient(
                        cx, cy,
                        intArrayOf(accent, Color.parseColor("#FFFFFF"), accent),
                        floatArrayOf(0f, 0.5f, 1f)
                    )
                    canvas.save()
                    canvas.rotate((phase * 180f / Math.PI.toFloat()) * if (state == OrbState.IDLE) 0.5f else 2.0f, cx, cy)
                    canvas.drawOval(arcRect, ringPaint)
                    canvas.restore()
                    ringPaint.shader = null
                    // Center micro spark
                    corePaint.color = Color.argb(230, ar, ag, ab)
                    canvas.drawCircle(cx, cy, r * 0.16f, corePaint)
                    return
                }
                BubbleStyle.STEALTH_DOT -> {
                    val dotR = r * (if (state == OrbState.IDLE) 0.44f else 0.56f)
                    auraPaint.shader = RadialGradient(
                        cx, cy, dotR * 1.9f,
                        intArrayOf(Color.argb(if (state == OrbState.IDLE) 70 else 145, ar, ag, ab), Color.argb(0, ar, ag, ab)),
                        null, Shader.TileMode.CLAMP
                    )
                    canvas.drawCircle(cx, cy, dotR * 1.9f, auraPaint)
                    shellPaint.shader = RadialGradient(
                        cx - dotR * 0.25f, cy - dotR * 0.25f, dotR * 1.3f,
                        intArrayOf(Color.parseColor("#2A2F3D"), Color.parseColor("#0D1017")),
                        null, Shader.TileMode.CLAMP
                    )
                    canvas.drawCircle(cx, cy, dotR, shellPaint)
                    corePaint.shader = null
                    corePaint.color = accent
                    canvas.drawCircle(cx, cy, dotR * 0.46f, corePaint)
                    return
                }
                BubbleStyle.PRISM_PILL -> {
                    val pillW = r * 0.72f
                    val pillH = r * 1.66f
                    val pr = pillW / 2f
                    arcRect.set(cx - pillW / 2f, cy - pillH / 2f, cx + pillW / 2f, cy + pillH / 2f)
                    shellPaint.shader = null
                    shellPaint.color = Color.argb(232, 14, 17, 24)
                    canvas.drawRoundRect(arcRect, pr, pr, shellPaint)
                    ringPaint.shader = null
                    ringPaint.strokeWidth = 1.6f * d
                    ringPaint.color = Color.argb(if (state == OrbState.IDLE) 140 else 235, ar, ag, ab)
                    canvas.drawRoundRect(arcRect, pr, pr, ringPaint)
                    barPaint.strokeWidth = 2.0f * d
                    val energyP = if (state == OrbState.LISTENING) audioLevel else if (state == OrbState.IDLE) 0.35f else 0.75f
                    for (i in 0 until 3) {
                        val by = cy + (i - 1) * (pillH * 0.22f)
                        val hw = (pillW * 0.24f) * energyP * (0.7f + 0.45f * abs(sin(phase * 2.2 + i)).toFloat())
                        canvas.drawLine(cx - hw, by, cx + hw, by, barPaint)
                    }
                    return
                }
                BubbleStyle.MINI_AVATAR -> {
                    val auraR = r * 1.32f
                    auraPaint.shader = RadialGradient(
                        cx, cy, auraR,
                        intArrayOf(Color.argb(if (state == OrbState.IDLE) 68 else 140, ar, ag, ab), Color.argb(0, ar, ag, ab)),
                        floatArrayOf(0.45f, 1f), Shader.TileMode.CLAMP
                    )
                    canvas.drawCircle(cx, cy, auraR, auraPaint)
                    val bmp = avatarBmp
                    if (bmp != null && avatarShader != null) {
                        val scale = (r * 1.88f) / bmp.width.coerceAtMost(bmp.height).toFloat()
                        avatarMatrix.reset()
                        avatarMatrix.postScale(scale, scale)
                        avatarMatrix.postTranslate(cx - (bmp.width * scale) / 2f, cy - (bmp.height * scale) / 2f)
                        avatarShader?.setLocalMatrix(avatarMatrix)
                        canvas.drawCircle(cx, cy, r * 0.90f, avatarPaint)
                    } else {
                        shellPaint.shader = null
                        shellPaint.color = Color.parseColor("#1D212B")
                        canvas.drawCircle(cx, cy, r * 0.90f, shellPaint)
                    }
                    ringPaint.shader = null
                    ringPaint.strokeWidth = 2.2f * d
                    ringPaint.color = Color.argb(if (state == OrbState.IDLE) 190 else 255, ar, ag, ab)
                    canvas.drawCircle(cx, cy, r * 0.92f, ringPaint)
                    return
                }
                BubbleStyle.LIQUID_ORB -> Unit
            }

            // 1. Soft breathing ambient outer aura halo
            val auraR = r * 1.38f
            auraPaint.shader = RadialGradient(
                cx, cy, auraR,
                intArrayOf(
                    Color.argb(if (state == OrbState.IDLE) 72 else 135, ar, ag, ab),
                    Color.argb(0, ar, ag, ab)
                ),
                floatArrayOf(0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, auraR, auraPaint)

            // 2. Dark obsidian outer glass shell
            shellPaint.shader = RadialGradient(
                cx - r * 0.25f, cy - r * 0.28f, r * 1.25f,
                intArrayOf(Color.parseColor("#252B3B"), Color.parseColor("#0D1017")),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, r, shellPaint)

            // 3. Spinning luminous halo arc when active (or refined static bezel when idle)
            ringPaint.strokeWidth = 2.0f * d
            arcRect.set(cx - r, cy - r, cx + r, cy + r)
            if (state == OrbState.THINKING || state == OrbState.ACTING) {
                ringPaint.shader = SweepGradient(
                    cx, cy,
                    intArrayOf(Color.argb(25, ar, ag, ab), accent, Color.argb(25, ar, ag, ab)),
                    floatArrayOf(0f, 0.5f, 1f)
                )
                canvas.save()
                canvas.rotate((phase * 180f / Math.PI.toFloat()) * 1.8f, cx, cy)
                canvas.drawOval(arcRect, ringPaint)
                canvas.restore()
                ringPaint.shader = null
            } else {
                ringPaint.shader = null
                ringPaint.color = Color.argb(if (state == OrbState.IDLE) 140 else 235, ar, ag, ab)
                canvas.drawCircle(cx, cy, r - 0.8f * d, ringPaint)
            }

            // 4. Inner warm coral / state iris sphere
            val coreR = r * 0.64f
            corePaint.shader = RadialGradient(
                cx - coreR * 0.28f, cy - coreR * 0.30f, coreR * 1.25f,
                intArrayOf(
                    Color.rgb((ar + 42).coerceAtMost(255), (ag + 42).coerceAtMost(255), (ab + 42).coerceAtMost(255)),
                    accent
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(cx, cy, coreR, corePaint)

            // 5. Animated 5-bar symmetrical AI acoustic waveform
            barPaint.strokeWidth = 1.9f * d
            val barSpacing = coreR * 0.32f
            val baseHeights = floatArrayOf(0.28f, 0.52f, 0.72f, 0.52f, 0.28f)
            val energy = when (state) {
                OrbState.LISTENING -> audioLevel
                OrbState.SPEAKING -> 0.55f + 0.45f * abs(sin(phase * 3.0)).toFloat()
                OrbState.THINKING, OrbState.ACTING -> 0.42f + 0.28f * abs(sin(phase * 2.2)).toFloat()
                OrbState.IDLE -> 0.30f
            }
            for (i in 0 until 5) {
                val offsetIdx = i - 2
                val bx = cx + offsetIdx * barSpacing
                val wave = if (state == OrbState.IDLE) 1f else (0.65f + 0.50f * abs(sin(phase * 2.4 + i * 0.9f)).toFloat())
                val halfH = coreR * baseHeights[i] * energy * wave * 0.92f
                canvas.drawLine(bx, cy - halfH, bx, cy + halfH, barPaint)
            }

            // 6. Crisp liquid-glass specular crescent highlight
            specPaint.strokeWidth = 1.4f * d
            arcRect.set(cx - coreR * 0.80f, cy - coreR * 0.80f, cx + coreR * 0.80f, cy + coreR * 0.80f)
            canvas.drawArc(arcRect, 212f, 52f, false, specPaint)
        }
    }

    companion object {
        const val ACTION_STOP = "com.vaani.assistant.STOP_BUBBLE"
        const val ACTION_TRIGGER_LIVE = "com.vaani.assistant.TRIGGER_LIVE"
        const val ACTION_REFRESH_STYLE = "com.vaani.assistant.REFRESH_STYLE"
        private const val NOTIFICATION_ID = 4201

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        private var activeInstance: FloatingBubbleService? = null

        @Volatile
        private var passthroughDepth: Int = 0

        /**
         * Temporarily marks the floating bubble untouchable while Accessibility or Shizuku
         * injects taps, drags, or scroll gestures so the orb never intercepts them.
         */
        suspend fun <T> withTouchPassthrough(block: suspend () -> T): T {
            val svc = activeInstance ?: return block()
            val shouldEnable = synchronized(this) {
                passthroughDepth++
                passthroughDepth == 1
            }
            if (shouldEnable) {
                svc.setTouchPassthrough(true)
                delay(28L)
            }
            return try {
                block()
            } finally {
                val shouldDisable = synchronized(this) {
                    passthroughDepth = (passthroughDepth - 1).coerceAtLeast(0)
                    passthroughDepth == 0
                }
                if (shouldDisable) {
                    svc.setTouchPassthrough(false)
                }
            }
        }

        fun refreshStyle(context: Context) {
            if (!isRunning) {
                if (Settings.canDrawOverlays(context)) start(context)
                return
            }
            val intent = Intent(context, FloatingBubbleService::class.java).apply {
                action = ACTION_REFRESH_STYLE
            }
            runCatching { context.startService(intent) }
        }

        fun start(context: Context, triggerImmediately: Boolean = false) {
            val intent = Intent(context, FloatingBubbleService::class.java).apply {
                if (triggerImmediately) action = ACTION_TRIGGER_LIVE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            com.vaani.assistant.accessibility.VaaniAccessibilityService.instance?.stopAutoScroll()
            context.stopService(Intent(context, FloatingBubbleService::class.java))
        }
    }
}
