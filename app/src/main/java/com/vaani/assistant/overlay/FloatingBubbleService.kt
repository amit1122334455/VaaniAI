package com.vaani.assistant.overlay

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import androidx.core.app.NotificationCompat
import com.vaani.assistant.R
import com.vaani.assistant.VaaniApp
import com.vaani.assistant.data.ai.AgentOrchestrator
import com.vaani.assistant.data.model.ChatMessage
import com.vaani.assistant.data.model.MessageRole
import com.vaani.assistant.data.model.PendingConfirmation
import com.vaani.assistant.ui.MainActivity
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

/**
 * Floating Live Screen Agent Bubble (v5.0).
 *   • Single tap: listens & executes tasks LIVE on top of ANY app (zero app switch!)
 *     with glowing edge frame, tap ripples, swipe trails, mini-HUD & Sarvam Hindi voice.
 *   • Long press: opens full Bhumika Studio app.
 *   • Drag: snaps cleanly to left/right edge.
 */
class FloatingBubbleService : Service() {

    private var windowManager: WindowManager? = null
    private var bubbleView: View? = null
    private var bubbleBg: GradientDrawable? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeTaskJob: Job? = null
    private var voiceManager: VoiceManager? = null
    private var orchestrator: AgentOrchestrator? = null

    private var liveLoopActive = false
    private var awaitingAutoListen = false
    private var silenceMisses = 0
    private var pendingConfirm: PendingConfirmation? = null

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
        startForegroundNotification()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        val app = application as VaaniApp
        orchestrator = AgentOrchestrator(app.preferences, app.memoryStore, app.toolExecutor)
        voiceManager = VoiceManager(this, app.preferences).also { vm ->
            vm.onFinalResult = { spoken ->
                silenceMisses = 0
                handleLiveUserCommand(spoken)
            }
            vm.onError = { err ->
                val isSilence = err.contains("Sunai nahi", true) || err.contains("detect nahi", true)
                if (liveLoopActive && isSilence && silenceMisses < 1) {
                    silenceMisses++
                    scope.launch {
                        delay(300L)
                        if (liveLoopActive) {
                            vm.startListening(app.preferences.voiceLanguage.code)
                        }
                    }
                } else {
                    stopLiveSession(silent = false, message = err)
                }
            }
        }

        // Mirror live speech transcript straight into the floating mini-HUD
        scope.launch {
            voiceManager?.partialText?.collect { partial ->
                if (voiceManager?.isListening?.value == true && partial.isNotBlank()) {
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

        // Continuous hands-free loop: reopen mic smoothly after Bhumika finishes talking
        scope.launch {
            voiceManager?.isSpeaking?.collect { speaking ->
                if (!speaking && awaitingAutoListen) {
                    awaitingAutoListen = false
                    if (liveLoopActive && app.preferences.continuousVoiceMode && pendingConfirm == null) {
                        delay(380L)
                        if (liveLoopActive && activeTaskJob?.isActive != true) {
                            startLiveListening()
                        }
                    } else if (pendingConfirm == null) {
                        LiveAgentOverlayController.setGlowActive(this@FloatingBubbleService, false)
                        LiveAgentOverlayController.hideHud(this@FloatingBubbleService)
                        updateBubbleAccent(false)
                    }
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
        return START_STICKY
    }

    private fun startLiveListening() {
        val app = application as VaaniApp
        activeTaskJob?.cancel()
        pendingConfirm = null
        liveLoopActive = true
        silenceMisses = 0
        awaitingAutoListen = false
        updateBubbleAccent(true)
        LiveAgentOverlayController.setGlowActive(this, true)
        LiveAgentOverlayController.showHud(
            context = this,
            mode = HudMode.LISTENING,
            title = "Listening…",
            onStop = { stopLiveSession(silent = true) }
        )
        voiceManager?.startListening(app.preferences.voiceLanguage.code)
    }

    private fun handleLiveUserCommand(spoken: String) {
        val app = application as VaaniApp
        val clean = spoken.trim()
        if (clean.isEmpty()) {
            stopLiveSession(silent = true)
            return
        }

        val low = clean.lowercase()
        if (low in setOf("stop", "ruko", "band karo", "bas karo", "bye")) {
            stopLiveSession(silent = true)
            return
        }

        val history = app.chatStore.loadMessages()
        val userMsg = ChatMessage(role = MessageRole.USER, text = clean)
        val updatedHistory = history + userMsg
        app.chatStore.saveMessages(updatedHistory)

        activeTaskJob?.cancel()
        activeTaskJob = scope.launch {
            LiveAgentOverlayController.setGlowActive(this@FloatingBubbleService, true)
            LiveAgentOverlayController.showHud(
                context = this@FloatingBubbleService,
                mode = HudMode.THINKING,
                title = "Thinking…",
                subtitle = "\"$clean\"",
                onStop = { stopLiveSession(silent = true) }
            )

            val response = orchestrator?.processMessage(
                userText = clean,
                history = history,
                quietMode = true,
                onStepUpdate = { step ->
                    LiveAgentOverlayController.showHud(
                        context = this@FloatingBubbleService,
                        mode = HudMode.ACTING,
                        title = step,
                        subtitle = step,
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
            app.chatStore.saveMessages(updatedHistory + botMsg)

            if (response.pendingConfirmation != null) {
                val pending = response.pendingConfirmation
                pendingConfirm = pending
                LiveAgentOverlayController.showHud(
                    context = this@FloatingBubbleService,
                    mode = HudMode.CONFIRM,
                    title = pending.title,
                    subtitle = pending.description,
                    onConfirm = { confirmPendingLive(pending) },
                    onCancel = { cancelPendingLive() }
                )
                if (app.preferences.autoSpeak) {
                    voiceManager?.speak(pending.title, app.preferences.voiceLanguage.code, response.emotion)
                }
                return@launch
            }

            val isQuickActionDone = response.actions.isNotEmpty() && !response.isError && response.reply.length <= 42
            if (isQuickActionDone) {
                LiveAgentOverlayController.showHud(
                    context = this@FloatingBubbleService,
                    mode = HudMode.DONE,
                    title = "Done ✓",
                    autoHideMs = 1100L
                )
                LiveAgentOverlayController.setGlowActive(this@FloatingBubbleService, false)
                updateBubbleAccent(false)
                // Reopen listening smoothly in continuous mode without verbose speech recaps!
                if (liveLoopActive && app.preferences.continuousVoiceMode && pendingConfirm == null) {
                    delay(450L)
                    if (liveLoopActive && activeTaskJob?.isActive != true) {
                        startLiveListening()
                    }
                }
                return@launch
            }

            LiveAgentOverlayController.showHud(
                context = this@FloatingBubbleService,
                mode = if (response.isError) HudMode.ERROR else HudMode.SPEAKING,
                title = if (response.isError) "Error" else response.reply.take(28),
                autoHideMs = if (!app.preferences.autoSpeak) 2600L else 0L,
                onStop = { stopLiveSession(silent = true) }
            )

            if (app.preferences.autoSpeak && response.reply.isNotBlank()) {
                awaitingAutoListen = true
                voiceManager?.speak(response.reply, app.preferences.voiceLanguage.code, response.emotion)
            } else {
                LiveAgentOverlayController.setGlowActive(this@FloatingBubbleService, false)
                updateBubbleAccent(false)
            }
        }
    }

    private fun confirmPendingLive(pending: PendingConfirmation) {
        val app = application as VaaniApp
        pendingConfirm = null
        activeTaskJob = scope.launch {
            LiveAgentOverlayController.showHud(
                context = this@FloatingBubbleService,
                mode = HudMode.ACTING,
                title = "Executing…",
                subtitle = pending.title,
                onStop = { stopLiveSession(silent = true) }
            )
            val args = runCatching { JSONObject(pending.argumentsJson) }.getOrDefault(JSONObject())
            val res = app.toolExecutor.executeSuspend(pending.toolName, args)
            LiveAgentOverlayController.showHud(
                context = this@FloatingBubbleService,
                mode = if (res.ok) HudMode.DONE else HudMode.ERROR,
                title = if (res.ok) "Done ✓" else "Failed",
                subtitle = res.message,
                autoHideMs = 2800L
            )
            if (app.preferences.autoSpeak) {
                voiceManager?.speak(res.message, app.preferences.voiceLanguage.code)
            }
            delay(1800L)
            LiveAgentOverlayController.setGlowActive(this@FloatingBubbleService, false)
            updateBubbleAccent(false)
        }
    }

    private fun cancelPendingLive() {
        pendingConfirm = null
        LiveAgentOverlayController.showHud(
            context = this,
            mode = HudMode.DONE,
            title = "Cancelled",
            subtitle = "Action rok diya.",
            autoHideMs = 1500L
        )
        LiveAgentOverlayController.setGlowActive(this, false)
        updateBubbleAccent(false)
    }

    private fun stopLiveSession(silent: Boolean, message: String? = null) {
        liveLoopActive = false
        awaitingAutoListen = false
        pendingConfirm = null
        activeTaskJob?.cancel()
        activeTaskJob = null
        voiceManager?.stopListening()
        voiceManager?.stopSpeaking()
        LiveAgentOverlayController.setGlowActive(this, false)
        updateBubbleAccent(false)
        if (!silent && !message.isNullOrBlank()) {
            LiveAgentOverlayController.showHud(
                context = this,
                mode = HudMode.ERROR,
                title = "Voice paused",
                subtitle = message,
                autoHideMs = 2600L
            )
        } else {
            LiveAgentOverlayController.hideHud(this)
        }
    }

    private fun updateBubbleAccent(active: Boolean) {
        bubbleBg?.setStroke(
            (if (active) 2.5f else 1.5f * resources.displayMetrics.density).toInt().coerceAtLeast(2),
            Color.parseColor(if (active) "#1F9D5C" else "#E05A47")
        )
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
            .setContentTitle("Bhumika Live Agent active")
            .setContentText("Tap floating orb over any app to speak & control live")
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val sizePx = (54 * resources.displayMetrics.density).toInt()
        val padPx = (13 * resources.displayMetrics.density).toInt()

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#EB12151C"))
            setStroke((1.5f * resources.displayMetrics.density).toInt().coerceAtLeast(2), Color.parseColor("#E05A47"))
        }
        bubbleBg = bg

        val view = ImageView(this).apply {
            background = bg
            setImageResource(R.drawable.ic_vaani_tile)
            setPadding(padPx, padPx, padPx, padPx)
            elevation = 14f
            contentDescription = "Bhumika Live Agent"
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
            x = resources.displayMetrics.widthPixels - sizePx - 20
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
                    if (abs(dx) > 12 || abs(dy) > 12) moved = true
                    params.x = startX + dx
                    params.y = startY + dy
                    windowManager?.updateViewLayout(view, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val elapsed = System.currentTimeMillis() - downTime
                    if (!moved) {
                        if (elapsed >= 550L) {
                            // Long press opens full Bhumika Studio app
                            startActivity(
                                Intent(this, MainActivity::class.java)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            )
                        } else {
                            // Single tap toggles Live Screen Agent RIGHT ON TOP of current app!
                            if (liveLoopActive || activeTaskJob?.isActive == true) {
                                stopLiveSession(silent = true)
                            } else {
                                startLiveListening()
                            }
                        }
                    } else {
                        val screenW = resources.displayMetrics.widthPixels
                        params.x = if (params.x + sizePx / 2 < screenW / 2) 16 else screenW - sizePx - 16
                        windowManager?.updateViewLayout(view, params)
                    }
                    true
                }
                else -> false
            }
        }

        bubbleView = view
        runCatching { windowManager?.addView(view, params) }
    }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { unregisterReceiver(screenOffReceiver) }
        stopLiveSession(silent = true)
        LiveAgentOverlayController.hideAll(this)
        voiceManager?.release()
        scope.cancel()
        bubbleView?.let { v ->
            runCatching { windowManager?.removeView(v) }
        }
        bubbleView = null
        (application as? VaaniApp)?.preferences?.bubbleEnabled = false
    }

    companion object {
        const val ACTION_STOP = "com.vaani.assistant.STOP_BUBBLE"
        const val ACTION_TRIGGER_LIVE = "com.vaani.assistant.TRIGGER_LIVE"
        private const val NOTIFICATION_ID = 4201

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
            context.stopService(Intent(context, FloatingBubbleService::class.java))
        }
    }
}
