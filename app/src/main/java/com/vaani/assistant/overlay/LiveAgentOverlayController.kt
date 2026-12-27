package com.vaani.assistant.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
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
import com.vaani.assistant.ui.theme.VaaniColors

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
 * Live Screen Agent visual overlay controller (v5.0).
 * Draws three lightweight GPU-accelerated overlays directly over any app:
 *   1. Active pulsing edge glow frame (shows Bhumika is driving live)
 *   2. Exact tap ripple ring, glowing cursor dot & swipe trail line
 *   3. Compact floating Live Mini-HUD capsule with step text, Stop & inline Confirm
 *
 * All indicator/glow layers are FLAG_NOT_TOUCHABLE so real taps pass straight through.
 */
object LiveAgentOverlayController {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var glowView: ScreenGlowView? = null
    private var indicatorView: ActionIndicatorView? = null
    private var hudContainer: LinearLayout? = null
    private var hudDot: View? = null
    private var hudTitle: TextView? = null
    private var hudSubtitle: TextView? = null
    private var hudActionsRow: LinearLayout? = null
    private var hudConfirmBtn: TextView? = null
    private var hudCancelBtn: TextView? = null
    private var hudStopBtn: TextView? = null
    private var currentHideRunnable: Runnable? = null

    private fun overlayType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    private fun accentColorInt(): Int {
        val hex = VaaniColors.activeTheme.accentHex
        return (0xFF000000L or (hex and 0xFFFFFFL)).toInt()
    }

    private fun dp(context: Context, value: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, context.resources.displayMetrics).toInt()

    // ─── Active Screen Glow Border ──────────────────────────────────────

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
                val view = ScreenGlowView(appCtx, accentColorInt())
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
            ensureIndicatorView(appCtx)?.triggerTap(x, y, label.take(26), doubleTap, accentColorInt())
        }
    }

    fun showSwipeTrail(context: Context, sx: Float, sy: Float, ex: Float, ey: Float, label: String = "") {
        mainHandler.post {
            val appCtx = context.applicationContext
            if (!Settings.canDrawOverlays(appCtx)) return@post
            ensureIndicatorView(appCtx)?.triggerSwipe(sx, sy, ex, ey, label.take(24), accentColorInt())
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

    // ─── Floating Live Mini-HUD Capsule ─────────────────────────────────

    fun showHud(
        context: Context,
        mode: HudMode,
        title: String,
        subtitle: String = "",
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

            val container = hudContainer ?: createHud(appCtx).also { hudContainer = it }
            val isLight = VaaniColors.activeTheme.isLight
            val dotColor = when (mode) {
                HudMode.LISTENING -> accentColorInt()
                HudMode.THINKING -> Color.parseColor("#E59A28")
                HudMode.ACTING -> Color.parseColor("#2F6FED")
                HudMode.SPEAKING -> Color.parseColor("#1F9D5C")
                HudMode.CONFIRM -> accentColorInt()
                HudMode.ERROR -> Color.parseColor("#D94A4A")
                HudMode.DONE -> Color.parseColor("#1F9D5C")
            }

            // Refresh card surface to match current Light/Dark Studio theme
            val cardBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(appCtx, 22f).toFloat()
                setColor(if (isLight) Color.parseColor("#F5FFFFFF") else Color.parseColor("#EE14171E"))
                setStroke(
                    dp(appCtx, 1f).coerceAtLeast(1),
                    if (isLight) Color.parseColor("#1A161513") else Color.parseColor("#28FFFFFF")
                )
            }
            container.background = cardBg

            (hudDot?.background as? GradientDrawable)?.setColor(dotColor)
            hudTitle?.apply {
                text = title
                setTextColor(if (isLight) Color.parseColor("#161513") else Color.parseColor("#F3F2EE"))
            }
            hudSubtitle?.apply {
                text = subtitle
                visibility = if (subtitle.isBlank()) View.GONE else View.VISIBLE
                setTextColor(if (isLight) Color.parseColor("#66625B") else Color.parseColor("#9EA2AE"))
            }

            if (mode == HudMode.CONFIRM && onConfirm != null) {
                hudStopBtn?.visibility = View.GONE
                hudActionsRow?.visibility = View.VISIBLE
                hudConfirmBtn?.setOnClickListener { onConfirm.invoke() }
                hudCancelBtn?.setOnClickListener { onCancel?.invoke() }
            } else {
                hudActionsRow?.visibility = View.GONE
                hudStopBtn?.visibility = if (onStop != null && mode != HudMode.DONE && mode != HudMode.ERROR) View.VISIBLE else View.GONE
                hudStopBtn?.setOnClickListener { onStop?.invoke() }
            }

            if (container.parent == null) {
                runCatching {
                    val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                    val params = WindowManager.LayoutParams(
                        appCtx.resources.displayMetrics.widthPixels - dp(appCtx, 28f),
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        overlayType(),
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                        y = dp(appCtx, 42f)
                    }
                    wm.addView(container, params)
                }
            }

            if (autoHideMs > 0L) {
                val r = Runnable { hideHud(appCtx) }
                currentHideRunnable = r
                mainHandler.postDelayed(r, autoHideMs)
            }
        }
    }

    /** Lightweight text-only step update (safe to call from AccessibilityService). */
    fun updateStep(context: Context, stepText: String) {
        mainHandler.post {
            val subtitle = hudSubtitle ?: return@post
            if (hudContainer?.parent == null) return@post
            subtitle.text = stepText
            subtitle.visibility = View.VISIBLE
            (hudDot?.background as? GradientDrawable)?.setColor(Color.parseColor("#2F6FED"))
            hudTitle?.text = "Acting live…"
        }
    }

    fun hideHud(context: Context) {
        mainHandler.post {
            currentHideRunnable?.let { mainHandler.removeCallbacks(it) }
            currentHideRunnable = null
            hudContainer?.let { v ->
                if (v.parent != null) {
                    runCatching {
                        (context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v)
                    }
                }
            }
            hudContainer = null
            hudDot = null
            hudTitle = null
            hudSubtitle = null
            hudActionsRow = null
            hudConfirmBtn = null
            hudCancelBtn = null
            hudStopBtn = null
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

    private fun createHud(ctx: Context): LinearLayout {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            elevation = dp(ctx, 14f).toFloat()
            setPadding(dp(ctx, 14f), dp(ctx, 11f), dp(ctx, 12f), dp(ctx, 11f))
        }

        val topRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val dot = View(ctx).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColorInt())
            }
        }
        topRow.addView(dot, LinearLayout.LayoutParams(dp(ctx, 10f), dp(ctx, 10f)).apply {
            marginEnd = dp(ctx, 10f)
        })
        hudDot = dot

        val textCol = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
        }
        val titleView = TextView(ctx).apply {
            textSize = 13.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val subView = TextView(ctx).apply {
            textSize = 12f
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        textCol.addView(titleView)
        textCol.addView(subView)
        topRow.addView(textCol, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        hudTitle = titleView
        hudSubtitle = subView

        val stopBtn = TextView(ctx).apply {
            text = "Stop"
            textSize = 11.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(ctx, 12f), dp(ctx, 6f), dp(ctx, 12f), dp(ctx, 6f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(ctx, 14f).toFloat()
                setColor(Color.parseColor("#E05A47"))
            }
        }
        topRow.addView(stopBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginStart = dp(ctx, 8f)
        })
        hudStopBtn = stopBtn
        root.addView(topRow)

        // Inline Confirm / Cancel row (never leaves WhatsApp/Instagram!)
        val actionsRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            setPadding(0, dp(ctx, 10f), 0, 2)
        }
        val cancelBtn = TextView(ctx).apply {
            text = "Cancel"
            textSize = 12f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.parseColor("#66625B"))
            setPadding(0, dp(ctx, 8f), 0, dp(ctx, 8f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(ctx, 12f).toFloat()
                setColor(Color.parseColor("#20888888"))
            }
        }
        val confirmBtn = TextView(ctx).apply {
            text = "Confirm"
            textSize = 12f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(0, dp(ctx, 8f), 0, dp(ctx, 8f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(ctx, 12f).toFloat()
                setColor(accentColorInt())
            }
        }
        actionsRow.addView(cancelBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = dp(ctx, 6f)
        })
        actionsRow.addView(confirmBtn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = dp(ctx, 6f)
        })
        hudCancelBtn = cancelBtn
        hudConfirmBtn = confirmBtn
        hudActionsRow = actionsRow
        root.addView(actionsRow)

        return root
    }

    // ─── Custom GPU Canvas Views ────────────────────────────────────────

    private class ScreenGlowView(context: Context, private val accent: Int) : View(context) {
        private var pulseAlpha = 0.55f
        private var animator: ValueAnimator? = null
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        private val rect = RectF()
        private val d = context.resources.displayMetrics.density

        fun startPulse() {
            animator?.cancel()
            animator = ValueAnimator.ofFloat(0.28f, 0.85f).apply {
                duration = 1150L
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
            val strokeInner = 3.5f * d
            val strokeOuter = 11f * d
            val radius = 34f * d
            val r = Color.red(accent)
            val g = Color.green(accent)
            val b = Color.blue(accent)

            outerPaint.strokeWidth = strokeOuter
            outerPaint.color = Color.argb((pulseAlpha * 52).toInt(), r, g, b)
            rect.set(strokeOuter / 2f, strokeOuter / 2f, width - strokeOuter / 2f, height - strokeOuter / 2f)
            canvas.drawRoundRect(rect, radius, radius, outerPaint)

            paint.strokeWidth = strokeInner
            paint.color = Color.argb((pulseAlpha * 185).toInt(), r, g, b)
            rect.set(strokeInner / 2f, strokeInner / 2f, width - strokeInner / 2f, height - strokeInner / 2f)
            canvas.drawRoundRect(rect, radius, radius, paint)
        }
    }

    private class ActionIndicatorView(context: Context) : View(context) {
        private val d = context.resources.displayMetrics.density

        private class TapEffect(
            val x: Float, val y: Float, val label: String,
            val doubleTap: Boolean, val color: Int, var progress: Float = 0f
        )

        private class SwipeEffect(
            val sx: Float, val sy: Float, val ex: Float, val ey: Float,
            val label: String, val color: Int, var progress: Float = 0f
        )

        private val taps = mutableListOf<TapEffect>()
        private val swipes = mutableListOf<SwipeEffect>()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11.5f * d
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val pillRect = RectF()

        fun triggerTap(x: Float, y: Float, label: String, doubleTap: Boolean, color: Int) {
            val effect = TapEffect(x, y, label, doubleTap, color)
            taps.add(effect)
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = if (doubleTap) 720L else 580L
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    effect.progress = it.animatedValue as Float
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        taps.remove(effect)
                        invalidate()
                    }
                })
                start()
            }
        }

        fun triggerSwipe(sx: Float, sy: Float, ex: Float, ey: Float, label: String, color: Int) {
            val effect = SwipeEffect(sx, sy, ex, ey, label, color)
            swipes.add(effect)
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 560L
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    effect.progress = it.animatedValue as Float
                    invalidate()
                }
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        swipes.remove(effect)
                        invalidate()
                    }
                })
                start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            for (t in taps) {
                val p = t.progress
                val fade = (1f - p).coerceIn(0f, 1f)
                val r = Color.red(t.color)
                val g = Color.green(t.color)
                val b = Color.blue(t.color)

                // Expanding outer ring
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = (3f - 1.5f * p) * d
                paint.color = Color.argb((fade * 235).toInt(), r, g, b)
                canvas.drawCircle(t.x, t.y, (12f + 42f * p) * d, paint)

                if (t.doubleTap) {
                    val p2 = ((p - 0.22f) / 0.78f).coerceIn(0f, 1f)
                    if (p2 > 0f) {
                        paint.color = Color.argb(((1f - p2) * 210).toInt(), r, g, b)
                        canvas.drawCircle(t.x, t.y, (10f + 36f * p2) * d, paint)
                    }
                }

                // Soft glowing center cursor fill
                paint.style = Paint.Style.FILL
                paint.color = Color.argb((fade * 95).toInt(), r, g, b)
                canvas.drawCircle(t.x, t.y, (14f - 4f * p) * d, paint)
                paint.color = Color.argb((fade * 245).toInt(), 255, 255, 255)
                canvas.drawCircle(t.x, t.y, 4.5f * d, paint)

                if (t.label.isNotBlank()) {
                    drawLabelPill(canvas, t.x, (t.y - 34f * d).coerceAtLeast(60f * d), t.label, fade, t.color)
                }
            }

            for (s in swipes) {
                val p = s.progress
                val fade = (1f - p * 0.85f).coerceIn(0f, 1f)
                val cx = s.sx + (s.ex - s.sx) * p
                val cy = s.sy + (s.ey - s.sy) * p
                val r = Color.red(s.color)
                val g = Color.green(s.color)
                val b = Color.blue(s.color)

                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 6f * d
                paint.strokeCap = Paint.Cap.ROUND
                paint.shader = LinearGradient(
                    s.sx, s.sy, cx, cy,
                    Color.argb(0, r, g, b),
                    Color.argb((fade * 225).toInt(), r, g, b),
                    Shader.TileMode.CLAMP
                )
                canvas.drawLine(s.sx, s.sy, cx, cy, paint)
                paint.shader = null

                paint.style = Paint.Style.FILL
                paint.color = Color.argb((fade * 245).toInt(), r, g, b)
                canvas.drawCircle(cx, cy, 9.5f * d, paint)
                paint.color = Color.argb((fade * 255).toInt(), 255, 255, 255)
                canvas.drawCircle(cx, cy, 4f * d, paint)

                if (s.label.isNotBlank()) {
                    drawLabelPill(canvas, cx, (cy - 28f * d).coerceAtLeast(60f * d), s.label, fade, s.color)
                }
            }
        }

        private fun drawLabelPill(canvas: Canvas, cx: Float, cy: Float, label: String, fade: Float, color: Int) {
            val w = textPaint.measureText(label) + 20f * d
            val h = 22f * d
            val clampedX = cx.coerceIn(w / 2f + 12f * d, width - w / 2f - 12f * d)
            pillRect.set(clampedX - w / 2f, cy - h / 2f, clampedX + w / 2f, cy + h / 2f)
            pillPaint.color = Color.argb((fade * 225).toInt(), Color.red(color), Color.green(color), Color.blue(color))
            canvas.drawRoundRect(pillRect, h / 2f, h / 2f, pillPaint)
            textPaint.alpha = (fade * 255).toInt()
            val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(label, clampedX, baseline, textPaint)
        }
    }
}
