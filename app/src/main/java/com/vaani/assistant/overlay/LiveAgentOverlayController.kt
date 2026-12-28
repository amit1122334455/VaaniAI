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

    // ─── Tap Ripple & Swipe Trail Animations ────────────────────────────

    fun showTapRipple(context: Context, x: Float, y: Float, label: String = "", doubleTap: Boolean = false) {
        mainHandler.post {
            val appCtx = context.applicationContext
            if (!Settings.canDrawOverlays(appCtx)) return@post
            ensureIndicatorView(appCtx)?.triggerTap(x, y, label.take(20), doubleTap, Color.parseColor("#22D3EE"))
        }
    }

    fun showSwipeTrail(context: Context, sx: Float, sy: Float, ex: Float, ey: Float, label: String = "") {
        mainHandler.post {
            val appCtx = context.applicationContext
            if (!Settings.canDrawOverlays(appCtx)) return@post
            ensureIndicatorView(appCtx)?.triggerSwipe(sx, sy, ex, ey, label.take(18), Color.parseColor("#22D3EE"))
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
        private var mode = 0 // 0=none, 1=tap, 2=swipe
        private var progress = 1f
        private var tx = 0f
        private var ty = 0f
        private var sx = 0f
        private var sy = 0f
        private var ex = 0f
        private var ey = 0f
        private var isDouble = false
        private var tagText = ""
        private var accent = Color.parseColor("#22D3EE")
        private var anim: ValueAnimator? = null
        private val d = context.resources.displayMetrics.density

        private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val tagBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val tagTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f * d
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        fun triggerTap(x: Float, y: Float, label: String, doubleTap: Boolean, accentColor: Int) {
            mode = 1
            tx = x
            ty = y
            tagText = label
            isDouble = doubleTap
            accent = accentColor
            startAnim(520L)
        }

        fun triggerSwipe(x1: Float, y1: Float, x2: Float, y2: Float, label: String, accentColor: Int) {
            mode = 2
            sx = x1
            sy = y1
            ex = x2
            ey = y2
            tagText = label
            accent = accentColor
            startAnim(500L)
        }

        private fun startAnim(durationMs: Long) {
            anim?.cancel()
            progress = 0f
            anim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = durationMs
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    progress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (mode == 0 || progress >= 1f) return
            val fade = (1f - progress).coerceIn(0f, 1f)
            val r = Color.red(accent)
            val g = Color.green(accent)
            val b = Color.blue(accent)

            if (mode == 1) {
                ringPaint.strokeWidth = 2.6f * d
                ringPaint.color = Color.argb((fade * 235).toInt(), r, g, b)
                canvas.drawCircle(tx, ty, (10f + progress * 30f) * d, ringPaint)
                if (isDouble && progress > 0.2f) {
                    val p2 = ((progress - 0.2f) / 0.8f).coerceIn(0f, 1f)
                    ringPaint.color = Color.argb(((1f - p2) * 210).toInt(), r, g, b)
                    canvas.drawCircle(tx, ty, (8f + p2 * 24f) * d, ringPaint)
                }
                dotPaint.color = Color.argb((fade * 240).toInt(), 255, 255, 255)
                canvas.drawCircle(tx, ty, 4.5f * d, dotPaint)

                if (tagText.isNotBlank()) {
                    val pillW = tagTextPaint.measureText(tagText) + 18f * d
                    val pillY = (ty - 42f * d).coerceAtLeast(80f * d)
                    val rect = RectF(tx - pillW / 2f, pillY - 12f * d, tx + pillW / 2f, pillY + 12f * d)
                    tagBgPaint.color = Color.argb((fade * 235).toInt(), 11, 18, 33)
                    canvas.drawRoundRect(rect, 12f * d, 12f * d, tagBgPaint)
                    tagTextPaint.alpha = (fade * 255).toInt()
                    canvas.drawText(tagText, tx, pillY + 4f * d, tagTextPaint)
                }
            } else if (mode == 2) {
                val curX = sx + (ex - sx) * progress
                val curY = sy + (ey - sy) * progress
                linePaint.strokeWidth = 3f * d
                linePaint.color = Color.argb((fade * 220).toInt(), r, g, b)
                canvas.drawLine(sx, sy, curX, curY, linePaint)
                dotPaint.color = Color.argb((fade * 255).toInt(), 255, 255, 255)
                canvas.drawCircle(curX, curY, 5.5f * d, dotPaint)
            }
        }
    }
}
