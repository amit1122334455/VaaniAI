package com.vaani.assistant.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.TextView

enum class HudMode {
    LISTENING,
    THINKING,
    ACTING,
    SPEAKING,
    CONFIRM,
    ERROR,
    DONE
}

/**
 * v12.2 Aurora Glass Live Display Popup + Screen Agent Overlay Controller.
 *   1. Always positioned SAFELY BELOW the status bar & camera cutout (fixes Nothing OS clipping!)
 *   2. Shows BOTH what Bhumika HEARD ("You: …") AND what she is DOING/SPEAKING ("Bhumika: …")
 *   3. Delicate 2dp aurora edge glow + exact tap ripple ring & swipe trail line
 */
object LiveAgentOverlayController {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var glowView: ScreenGlowView? = null
    private var indicatorView: ActionIndicatorView? = null
    private var hudContainer: LinearLayout? = null
    private var hudDot: View? = null
    private var hudStateText: TextView? = null
    private var hudHeardText: TextView? = null
    private var hudReplyText: TextView? = null
    private var hudStopBtn: TextView? = null
    private var hudConfirmRow: LinearLayout? = null
    private var hudConfirmBtn: TextView? = null
    private var hudCancelBtn: TextView? = null
    private var currentHideRunnable: Runnable? = null
    @Volatile private var lastHeardLine: String = ""

    private fun overlayType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    private fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics).toInt()

    private fun statusBarOffsetPx(context: Context): Int {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        val barPx = if (id > 0) context.resources.getDimensionPixelSize(id) else dp(context, 38f)
        return barPx + dp(context, 10f)
    }

    // ─── Delicate 2dp Aurora Edge Glow Border ───────────────────────────

    fun setGlowActive(context: Context, active: Boolean) {
        mainHandler.post {
            val appCtx = context.applicationContext
            if (!active) {
                glowView?.let { v ->
                    v.stopPulse()
                    runCatching {
                        (appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v)
                    }
                }
                glowView = null
                return@post
            }
            if (!Settings.canDrawOverlays(appCtx) || glowView != null) return@post
            runCatching {
                val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                val view = ScreenGlowView(appCtx, Color.parseColor("#22D3EE"))
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    overlayType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                )
                wm.addView(view, params)
                glowView = view
                view.startPulse()
            }
        }
    }

    // ─── ARTEMIS-Style Gliding Visual Agent Cursor, Ripple & Swipe Trail ─

    fun showTapRipple(context: Context, x: Float, y: Float, label: String = "", doubleTap: Boolean = false) {
        mainHandler.post {
            val appCtx = context.applicationContext
            if (!Settings.canDrawOverlays(appCtx)) return@post
            ensureIndicatorView(appCtx)?.triggerTap(x, y, label.take(22), doubleTap, Color.parseColor("#22D3EE"))
        }
    }

    fun showCursorTyping(context: Context, x: Float, y: Float, label: String = "") {
        mainHandler.post {
            val appCtx = context.applicationContext
            if (!Settings.canDrawOverlays(appCtx)) return@post
            ensureIndicatorView(appCtx)?.triggerTyping(x, y, label.take(24), Color.parseColor("#A78BFA"))
        }
    }

    fun showSwipeTrail(context: Context, sx: Float, sy: Float, ex: Float, ey: Float, label: String = "") {
        mainHandler.post {
            val appCtx = context.applicationContext
            if (!Settings.canDrawOverlays(appCtx)) return@post
            ensureIndicatorView(appCtx)?.triggerSwipe(sx, sy, ex, ey, label.take(20), Color.parseColor("#22D3EE"))
        }
    }

    fun hideCursor(context: Context) {
        mainHandler.post {
            indicatorView?.clearCursor()
        }
    }

    private fun ensureIndicatorView(appCtx: Context): ActionIndicatorView? {
        indicatorView?.let { return it }
        return runCatching {
            val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val view = ActionIndicatorView(appCtx)
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
            wm.addView(view, params)
            indicatorView = view
            view
        }.getOrNull()
    }

    // ─── Aurora Glass Live Transcript & Action Display Popup ────────────

    fun showHud(
        context: Context,
        mode: HudMode,
        title: String,
        subtitle: String = "",
        heard: String? = null,
        autoHideMs: Long = 0L,
        onStop: (() -> Unit)? = null,
        onConfirm: (() -> Unit)? = null,
        onCancel: (() -> Unit)? = null
    ) {
        mainHandler.post {
            val appCtx = context.applicationContext
            if (!Settings.canDrawOverlays(appCtx)) return@post
            currentHideRunnable?.let { mainHandler.removeCallbacks(it) }
            currentHideRunnable = null

            if (heard != null) {
                lastHeardLine = heard.trim()
            } else if (mode == HudMode.LISTENING && subtitle.isNotBlank()) {
                lastHeardLine = subtitle.trim()
            }

            val container = hudContainer ?: createDisplayCard(appCtx).also { hudContainer = it }
            container.animate().cancel()

            val dotColor = when (mode) {
                HudMode.LISTENING -> Color.parseColor("#22D3EE")
                HudMode.THINKING -> Color.parseColor("#FBBF24")
                HudMode.ACTING -> Color.parseColor("#8B5CF6")
                HudMode.SPEAKING -> Color.parseColor("#34D399")
                HudMode.CONFIRM -> Color.parseColor("#22D3EE")
                HudMode.ERROR -> Color.parseColor("#F87171")
                HudMode.DONE -> Color.parseColor("#34D399")
            }
            val stateLabel = when (mode) {
                HudMode.LISTENING -> "LISTENING"
                HudMode.THINKING -> "THINKING"
                HudMode.ACTING -> "ACTING"
                HudMode.SPEAKING -> "BHUMIKA"
                HudMode.CONFIRM -> "CONFIRM"
                HudMode.ERROR -> "ALERT"
                HudMode.DONE -> "DONE"
            }

            // Frosted obsidian-midnight Aurora Glass card
            container.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(appCtx, 18f).toFloat()
                setColor(Color.parseColor("#EE0B1221"))
                setStroke(dp(appCtx, 1f).coerceAtLeast(1), Color.argb(120, Color.red(dotColor), Color.green(dotColor), Color.blue(dotColor)))
            }
            (hudDot?.background as? GradientDrawable)?.setColor(dotColor)
            hudStateText?.apply {
                text = stateLabel
                setTextColor(dotColor)
            }

            val displayHeard = when {
                mode == HudMode.LISTENING && subtitle.isNotBlank() -> subtitle
                lastHeardLine.isNotBlank() -> lastHeardLine
                else -> ""
            }
            hudHeardText?.apply {
                if (displayHeard.isNotBlank() && mode != HudMode.CONFIRM) {
                    visibility = View.VISIBLE
                    text = "You: ${displayHeard.take(90)}"
                } else {
                    visibility = View.GONE
                }
            }

            val displayBody = when {
                mode == HudMode.LISTENING && subtitle.isBlank() -> "Sun rahi hoon… boliye"
                mode == HudMode.LISTENING && subtitle.isNotBlank() -> ""
                subtitle.isNotBlank() -> subtitle
                else -> title
            }
            hudReplyText?.apply {
                if (displayBody.isNotBlank()) {
                    visibility = View.VISIBLE
                    text = displayBody.take(140)
                    setTextColor(if (mode == HudMode.ERROR) Color.parseColor("#FCA5A5") else Color.parseColor("#F0F6FF"))
                } else {
                    visibility = View.GONE
                }
            }

            if (mode == HudMode.CONFIRM && onConfirm != null) {
                hudStopBtn?.visibility = View.GONE
                hudConfirmRow?.visibility = View.VISIBLE
                hudConfirmBtn?.setOnClickListener { onConfirm.invoke() }
                hudCancelBtn?.setOnClickListener { onCancel?.invoke() }
            } else {
                hudConfirmRow?.visibility = View.GONE
                hudStopBtn?.visibility = if (onStop != null && mode != HudMode.DONE && mode != HudMode.ERROR) View.VISIBLE else View.GONE
                hudStopBtn?.setOnClickListener { onStop?.invoke() }
            }

            val targetWidth = (appCtx.resources.displayMetrics.widthPixels * 0.88f).toInt()
            if (container.parent == null) {
                runCatching {
                    val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                    val params = WindowManager.LayoutParams(
                        targetWidth,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        overlayType(),
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                        y = statusBarOffsetPx(appCtx)
                    }
                    container.alpha = 0f
                    container.translationY = -dp(appCtx, 10f).toFloat()
                    wm.addView(container, params)
                    container.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setDuration(180L)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
            } else {
                container.alpha = 1f
                container.translationY = 0f
            }

            if (autoHideMs > 0L) {
                val r = Runnable { hideHud(appCtx) }
                currentHideRunnable = r
                mainHandler.postDelayed(r, autoHideMs)
            }
        }
    }

    /** Lightweight live step update directly inside the Aurora Display Popup. */
    fun updateStep(context: Context, stepText: String) {
        mainHandler.post {
            val v = hudContainer ?: return@post
            if (v.parent == null) return@post
            hudStateText?.apply {
                text = "ACTING"
                setTextColor(Color.parseColor("#8B5CF6"))
            }
            (hudDot?.background as? GradientDrawable)?.setColor(Color.parseColor("#8B5CF6"))
            hudReplyText?.apply {
                visibility = View.VISIBLE
                text = stepText.take(90)
                setTextColor(Color.parseColor("#F0F6FF"))
            }
        }
    }

    fun hideHud(context: Context) {
        mainHandler.post {
            currentHideRunnable?.let { mainHandler.removeCallbacks(it) }
            currentHideRunnable = null
            lastHeardLine = ""
            val v = hudContainer ?: return@post
            if (v.parent == null) return@post
            val appCtx = context.applicationContext
            v.animate().cancel()
            v.animate()
                .alpha(0f)
                .translationY(-dp(appCtx, 8f).toFloat())
                .setDuration(140L)
                .withEndAction {
                    if (hudContainer === v && v.parent != null) {
                        runCatching {
                            (appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v)
                        }
                    }
                }
                .start()
        }
    }

    fun hideAll(context: Context) {
        setGlowActive(context, false)
        hideHud(context)
        mainHandler.post {
            indicatorView?.let { v ->
                runCatching {
                    (context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v)
                }
            }
            indicatorView = null
        }
    }

    private fun createDisplayCard(ctx: Context): LinearLayout {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            elevation = dp(ctx, 16f).toFloat()
            setPadding(dp(ctx, 14f), dp(ctx, 10f), dp(ctx, 12f), dp(ctx, 10f))
        }

        // Top header row: dot + state badge + spacer + × stop button
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val dot = View(ctx).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#22D3EE"))
            }
        }
        header.addView(dot, LinearLayout.LayoutParams(dp(ctx, 8f), dp(ctx, 8f)).apply {
            marginEnd = dp(ctx, 7f)
        })
        hudDot = dot

        val stateTv = TextView(ctx).apply {
            text = "LISTENING"
            textSize = 10.5f
            letterSpacing = 0.08f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#22D3EE"))
            includeFontPadding = false
        }
        header.addView(stateTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        hudStateText = stateTv

        val stopBtn = TextView(ctx).apply {
            text = "×"
            textSize = 15f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(Color.parseColor("#F0F6FF"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#2EFFFFFF"))
            }
        }
        header.addView(stopBtn, LinearLayout.LayoutParams(dp(ctx, 22f), dp(ctx, 22f)))
        hudStopBtn = stopBtn
        root.addView(header)

        // Line 1: What Bhumika HEARD ("You: …")
        val heardTv = TextView(ctx).apply {
            textSize = 12f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#93C5FD"))
            setPadding(0, dp(ctx, 5f), 0, 0)
            visibility = View.GONE
        }
        root.addView(heardTv)
        hudHeardText = heardTv

        // Line 2: What Bhumika is DOING / REPLYING
        val replyTv = TextView(ctx).apply {
            textSize = 13f
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.parseColor("#F0F6FF"))
            setPadding(0, dp(ctx, 3f), 0, 0)
        }
        root.addView(replyTv)
        hudReplyText = replyTv

        // Inline Confirm / Cancel buttons
        val confirmRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            gravity = Gravity.END
            setPadding(0, dp(ctx, 8f), 0, 0)
        }
        val cancelBtn = TextView(ctx).apply {
            text = "Cancel"
            textSize = 11.5f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(dp(ctx, 14f), dp(ctx, 6f), dp(ctx, 14f), dp(ctx, 6f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(ctx, 12f).toFloat()
                setColor(Color.parseColor("#2AFFFFFF"))
            }
        }
        val confirmBtn = TextView(ctx).apply {
            text = "Confirm"
            textSize = 11.5f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#060913"))
            setPadding(dp(ctx, 16f), dp(ctx, 6f), dp(ctx, 16f), dp(ctx, 6f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(ctx, 12f).toFloat()
                setColor(Color.parseColor("#22D3EE"))
            }
        }
        confirmRow.addView(cancelBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(ctx, 8f)
        })
        confirmRow.addView(confirmBtn)
        hudCancelBtn = cancelBtn
        hudConfirmBtn = confirmBtn
        hudConfirmRow = confirmRow
        root.addView(confirmRow)

        return root
    }

    // ─── Custom GPU Canvas Views ────────────────────────────────────────

    private class ScreenGlowView(context: Context, private val accent: Int) : View(context) {
        private var pulseAlpha = 0.50f
        private var animator: ValueAnimator? = null
        private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val rect = RectF()
        private val d = context.resources.displayMetrics.density

        fun startPulse() {
            animator?.cancel()
            animator = ValueAnimator.ofFloat(0.22f, 0.72f).apply {
                duration = 1200L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    pulseAlpha = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        fun stopPulse() {
            animator?.cancel()
            animator = null
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val corner = 30f * d
            val r = Color.red(accent)
            val g = Color.green(accent)
            val b = Color.blue(accent)

            haloPaint.strokeWidth = 5f * d
            haloPaint.color = Color.argb((pulseAlpha * 42).toInt(), r, g, b)
            rect.set(2.5f * d, 2.5f * d, width - 2.5f * d, height - 2.5f * d)
            canvas.drawRoundRect(rect, corner, corner, haloPaint)

            innerPaint.strokeWidth = 1.6f * d
            innerPaint.color = Color.argb((pulseAlpha * 165).toInt(), r, g, b)
            rect.set(0.8f * d, 0.8f * d, width - 0.8f * d, height - 0.8f * d)
            canvas.drawRoundRect(rect, corner, corner, innerPaint)
        }
    }

    private class ActionIndicatorView(context: Context) : View(context) {
        private var mode = 0 // 0=none, 1=tap, 2=swipe, 3=typing
        private var actionProgress = 1f
        private var glideProgress = 1f
        private var cursorAlpha = 0f
        private var hasCursorPos = false
        private var cursorFromX = 0f
        private var cursorFromY = 0f
        private var cursorX = 0f
        private var cursorY = 0f
        private var tx = 0f
        private var ty = 0f
        private var sx = 0f
        private var sy = 0f
        private var ex = 0f
        private var ey = 0f
        private var isDouble = false
        private var tagText = ""
        private var accent = Color.parseColor("#22D3EE")
        private var glideAnim: ValueAnimator? = null
        private var actionAnim: ValueAnimator? = null
        private var fadeAnim: ValueAnimator? = null
        private val hideRunnable = Runnable { fadeOutCursor() }
        private val trailPoints = ArrayDeque<Pair<Float, Float>>()
        private val d = context.resources.displayMetrics.density
        private val pointerPath = android.graphics.Path()

        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val cursorFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val cursorStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 2f * d
        }
        private val cursorHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val tagBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val tagStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * d
        }
        private val tagTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f * d
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }

        private fun seedCursorStart(targetX: Float, targetY: Float) {
            if (!hasCursorPos) {
                val w = if (width > 0) width.toFloat() else resources.displayMetrics.widthPixels.toFloat()
                val h = if (height > 0) height.toFloat() else resources.displayMetrics.heightPixels.toFloat()
                cursorX = w * 0.84f
                cursorY = h * 0.56f
                hasCursorPos = true
            }
            cursorFromX = cursorX
            cursorFromY = cursorY
            trailPoints.clear()
        }

        private fun scheduleFadeOut() {
            removeCallbacks(hideRunnable)
            fadeAnim?.cancel()
            cursorAlpha = 1f
            postDelayed(hideRunnable, 1850L)
        }

        private fun fadeOutCursor() {
            fadeAnim?.cancel()
            val startAlpha = cursorAlpha
            fadeAnim = ValueAnimator.ofFloat(startAlpha, 0f).apply {
                duration = 280L
                addUpdateListener {
                    cursorAlpha = it.animatedValue as Float
                    if (cursorAlpha <= 0.01f) {
                        mode = 0
                        trailPoints.clear()
                    }
                    invalidate()
                }
                start()
            }
        }

        fun clearCursor() {
            removeCallbacks(hideRunnable)
            glideAnim?.cancel()
            actionAnim?.cancel()
            fadeAnim?.cancel()
            mode = 0
            cursorAlpha = 0f
            hasCursorPos = false
            trailPoints.clear()
            invalidate()
        }

        fun triggerTap(x: Float, y: Float, label: String, doubleTap: Boolean, accentColor: Int) {
            seedCursorStart(x, y)
            mode = 1
            tx = x
            ty = y
            tagText = label
            isDouble = doubleTap
            accent = accentColor
            scheduleFadeOut()
            startGlideThenAction(x, y, glideMs = 150L, actionMs = 600L)
        }

        fun triggerTyping(x: Float, y: Float, label: String, accentColor: Int) {
            seedCursorStart(x, y)
            mode = 3
            tx = x
            ty = y
            tagText = label.ifBlank { "Typing…" }
            isDouble = false
            accent = accentColor
            scheduleFadeOut()
            startGlideThenAction(x, y, glideMs = 150L, actionMs = 950L)
        }

        fun triggerSwipe(x1: Float, y1: Float, x2: Float, y2: Float, label: String, accentColor: Int) {
            seedCursorStart(x1, y1)
            mode = 2
            sx = x1
            sy = y1
            ex = x2
            ey = y2
            tagText = label
            accent = accentColor
            scheduleFadeOut()
            glideAnim?.cancel()
            actionAnim?.cancel()
            actionProgress = 0f
            glideProgress = 0f
            glideAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 120L
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    val p = it.animatedValue as Float
                    glideProgress = p
                    cursorX = cursorFromX + (sx - cursorFromX) * p
                    cursorY = cursorFromY + (sy - cursorFromY) * p
                    pushTrail(cursorX, cursorY)
                    invalidate()
                }
                start()
            }
            actionAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                startDelay = 100L
                duration = 480L
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    val p = it.animatedValue as Float
                    actionProgress = p
                    cursorX = sx + (ex - sx) * p
                    cursorY = sy + (ey - sy) * p
                    pushTrail(cursorX, cursorY)
                    invalidate()
                }
                start()
            }
        }

        private fun startGlideThenAction(destX: Float, destY: Float, glideMs: Long, actionMs: Long) {
            glideAnim?.cancel()
            actionAnim?.cancel()
            glideProgress = 0f
            actionProgress = 0f
            glideAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = glideMs
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    val p = it.animatedValue as Float
                    glideProgress = p
                    cursorX = cursorFromX + (destX - cursorFromX) * p
                    cursorY = cursorFromY + (destY - cursorFromY) * p
                    pushTrail(cursorX, cursorY)
                    invalidate()
                }
                start()
            }
            actionAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                startDelay = (glideMs * 0.72f).toLong()
                duration = actionMs
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    actionProgress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        private fun pushTrail(x: Float, y: Float) {
            trailPoints.addLast(x to y)
            while (trailPoints.size > 10) trailPoints.removeFirst()
        }

        private fun drawPointerArrow(canvas: Canvas, x: Float, y: Float, scale: Float, alpha: Float, accentColor: Int) {
            val r = Color.red(accentColor)
            val g = Color.green(accentColor)
            val b = Color.blue(accentColor)

            // Soft glowing tip halo
            cursorHaloPaint.color = Color.argb((alpha * 85).toInt(), r, g, b)
            canvas.drawCircle(x, y, 13f * d * scale, cursorHaloPaint)

            canvas.save()
            canvas.translate(x, y)
            canvas.scale(scale, scale)

            // Sleek ARTEMIS-style arrow pointer anchored at tip (0,0)
            pointerPath.reset()
            pointerPath.moveTo(0f, 0f)
            pointerPath.lineTo(0f, 22f * d)
            pointerPath.lineTo(5.6f * d, 16.8f * d)
            pointerPath.lineTo(10.2f * d, 24.5f * d)
            pointerPath.lineTo(13.6f * d, 22.8f * d)
            pointerPath.lineTo(9.0f * d, 15.2f * d)
            pointerPath.lineTo(16.0f * d, 14.8f * d)
            pointerPath.close()

            cursorFillPaint.color = Color.argb((alpha * 255).toInt(), 255, 255, 255)
            cursorStrokePaint.color = Color.argb((alpha * 245).toInt(), r, g, b)
            canvas.drawPath(pointerPath, cursorFillPaint)
            canvas.drawPath(pointerPath, cursorStrokePaint)
            canvas.restore()
        }

        private fun drawActionBadge(canvas: Canvas, anchorX: Float, anchorY: Float, text: String, alpha: Float, accentColor: Int, showCaret: Boolean) {
            if (text.isBlank()) return
            val caretPad = if (showCaret) 8f * d else 0f
            val pillW = tagTextPaint.measureText(text) + 20f * d + caretPad
            val pillH = 24f * d
            val screenW = if (width > 0) width.toFloat() else resources.displayMetrics.widthPixels.toFloat()
            val left = (anchorX + 14f * d).let {
                if (it + pillW > screenW - 12f * d) (anchorX - pillW - 10f * d).coerceAtLeast(12f * d) else it
            }
            val top = (anchorY - 34f * d).coerceAtLeast(72f * d)
            val rect = RectF(left, top, left + pillW, top + pillH)
            val r = Color.red(accentColor)
            val g = Color.green(accentColor)
            val b = Color.blue(accentColor)

            tagBgPaint.color = Color.argb((alpha * 238).toInt(), 11, 18, 33)
            tagStrokePaint.color = Color.argb((alpha * 200).toInt(), r, g, b)
            canvas.drawRoundRect(rect, 12f * d, 12f * d, tagBgPaint)
            canvas.drawRoundRect(rect, 12f * d, 12f * d, tagStrokePaint)

            tagTextPaint.alpha = (alpha * 255).toInt()
            canvas.drawText(text, left + 10f * d, top + 16f * d, tagTextPaint)

            if (showCaret) {
                val blinkOn = ((actionProgress * 6f).toInt() % 2) == 0
                if (blinkOn) {
                    val cx = left + pillW - 10f * d
                    dotPaint.color = Color.argb((alpha * 255).toInt(), r, g, b)
                    canvas.drawRect(cx, top + 6f * d, cx + 2.2f * d, top + pillH - 6f * d, dotPaint)
                }
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (cursorAlpha <= 0.01f && mode == 0) return
            val r = Color.red(accent)
            val g = Color.green(accent)
            val b = Color.blue(accent)

            // Draw subtle fading motion trail while gliding
            if (trailPoints.size > 1 && cursorAlpha > 0.1f) {
                var idx = 0
                val n = trailPoints.size
                for ((px, py) in trailPoints) {
                    val frac = (idx + 1).toFloat() / n
                    dotPaint.color = Color.argb((frac * cursorAlpha * 115).toInt(), r, g, b)
                    canvas.drawCircle(px, py, (1.5f + frac * 2.5f) * d, dotPaint)
                    idx++
                }
            }

            if (mode == 1 && actionProgress < 1f) {
                val fade = (1f - actionProgress).coerceIn(0f, 1f)
                ringPaint.strokeWidth = 2.8f * d
                ringPaint.color = Color.argb((fade * 240).toInt(), r, g, b)
                canvas.drawCircle(tx, ty, (8f + actionProgress * 32f) * d, ringPaint)
                if (isDouble && actionProgress > 0.18f) {
                    val p2 = ((actionProgress - 0.18f) / 0.82f).coerceIn(0f, 1f)
                    ringPaint.color = Color.argb(((1f - p2) * 215).toInt(), r, g, b)
                    canvas.drawCircle(tx, ty, (6f + p2 * 25f) * d, ringPaint)
                }
            } else if (mode == 2 && actionProgress < 1f) {
                val fade = (1f - actionProgress).coerceIn(0f, 1f)
                val curX = sx + (ex - sx) * actionProgress
                val curY = sy + (ey - sy) * actionProgress
                linePaint.strokeWidth = 3.2f * d
                linePaint.color = Color.argb((fade * 225).toInt(), r, g, b)
                canvas.drawLine(sx, sy, curX, curY, linePaint)
            } else if (mode == 3 && actionProgress < 1f) {
                val pulse = 0.5f + 0.5f * kotlin.math.sin(actionProgress * Math.PI * 3.0).toFloat()
                ringPaint.strokeWidth = 2.4f * d
                ringPaint.color = Color.argb(((0.55f + 0.4f * pulse) * 230).toInt(), r, g, b)
                canvas.drawCircle(tx, ty, (11f + pulse * 10f) * d, ringPaint)
            }

            if (hasCursorPos && cursorAlpha > 0.01f) {
                val pressScale = if ((mode == 1 || mode == 3) && actionProgress in 0.01f..0.28f) 0.86f else 1.0f
                drawPointerArrow(canvas, cursorX, cursorY, pressScale, cursorAlpha, accent)
                drawActionBadge(canvas, cursorX, cursorY, tagText, cursorAlpha, accent, showCaret = mode == 3)
            }
        }
    }
}
