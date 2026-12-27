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
 * Dynamic Island–style Live Screen Agent Overlay Controller (v7.0).
 *   1. Ultra-slim floating pill capsule (never blocks app headers, zero clipped dots!)
 *   2. Delicate 2dp pulsing edge glow while Bhumika drives live
 *   3. Exact tap ripple ring, cursor dot & animated swipe trail line
 */
object LiveAgentOverlayController {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var glowView: ScreenGlowView? = null
    private var indicatorView: ActionIndicatorView? = null
    private var hudContainer: LinearLayout? = null
    private var hudDot: View? = null
    private var hudLabel: TextView? = null
    private var hudStopBtn: TextView? = null
    private var hudConfirmRow: LinearLayout? = null
    private var hudConfirmBtn: TextView? = null
    private var hudCancelBtn: TextView? = null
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

    // ─── Delicate 2dp Edge Glow Border ──────────────────────────────────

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
            ensureIndicatorView(appCtx)?.triggerTap(x, y, label.take(20), doubleTap, accentColorInt())
        }
    }

    fun showSwipeTrail(context: Context, sx: Float, sy: Float, ex: Float, ey: Float, label: String = "") {
        mainHandler.post {
            val appCtx = context.applicationContext
            if (!Settings.canDrawOverlays(appCtx)) return@post
            ensureIndicatorView(appCtx)?.triggerSwipe(sx, sy, ex, ey, label.take(18), accentColorInt())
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

    // ─── Ultra-Slim Dynamic Island Floating Pill ────────────────────────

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

            val container = hudContainer ?: createIslandPill(appCtx).also { hudContainer = it }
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

            // Sleek dark obsidian pill always looks flagship & crisp over ANY light/dark app!
            val bgColor = if (isLight) Color.parseColor("#EB141518") else Color.parseColor("#EB111318")
            container.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(appCtx, 22f).toFloat()
                setColor(bgColor)
                setStroke(dp(appCtx, 0.9f).coerceAtLeast(1), Color.parseColor("#2EFFFFFF"))
            }

            (hudDot?.background as? GradientDrawable)?.setColor(dotColor)

            // Always single crisp compact line inside the Dynamic Island pill
            val compactText = when {
                mode == HudMode.CONFIRM -> title.take(36)
                subtitle.isNotBlank() && mode == HudMode.LISTENING -> subtitle.take(28)
                subtitle.isNotBlank() && (mode == HudMode.ACTING || mode == HudMode.ERROR) -> subtitle.take(28)
                else -> title.take(26)
            }
            hudLabel?.apply {
                text = compactText
                setTextColor(Color.parseColor("#F5F4F0"))
                maxWidth = (appCtx.resources.displayMetrics.widthPixels * 0.56f).toInt()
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

            if (container.parent == null) {
                runCatching {
                    val wm = appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                    val params = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        overlayType(),
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                        y = dp(appCtx, 10f)
                    }
                    container.alpha = 0f
                    container.scaleX = 0.88f
                    container.scaleY = 0.88f
                    wm.addView(container, params)
                    container.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(180L)
                        .setInterpolator(DecelerateInterpolator())
                        .start()
                }
            }

            if (autoHideMs > 0L) {
                val r = Runnable { hideHud(appCtx) }
                currentHideRunnable = r
                mainHandler.postDelayed(r, autoHideMs)
            }
        }
    }

    /** Lightweight single-line step update directly inside the Dynamic Island pill. */
    fun updateStep(context: Context, stepText: String) {
        mainHandler.post {
            val label = hudLabel ?: return@post
            if (hudContainer?.parent == null) return@post
            label.text = stepText.take(26)
            (hudDot?.background as? GradientDrawable)?.setColor(Color.parseColor("#4B8BFF"))
        }
    }

    fun hideHud(context: Context) {
        mainHandler.post {
            currentHideRunnable?.let { mainHandler.removeCallbacks(it) }
            currentHideRunnable = null
            val v = hudContainer ?: return@post
            hudContainer = null
            hudDot = null
            hudLabel = null
            hudStopBtn = null
            hudConfirmRow = null
            hudConfirmBtn = null
            hudCancelBtn = null
            if (v.parent != null) {
                val appCtx = context.applicationContext
                v.animate()
                    .alpha(0f)
                    .scaleX(0.90f)
                    .scaleY(0.90f)
                    .setDuration(140L)
                    .withEndAction {
                        runCatching {
                            (appCtx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v)
                        }
                    }
                    .start()
            }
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

    private fun createIslandPill(ctx: Context): LinearLayout {
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            elevation = dp(ctx, 12f).toFloat()
            setPadding(dp(ctx, 12f), dp(ctx, 6f), dp(ctx, 7f), dp(ctx, 6f))
            gravity = Gravity.CENTER_VERTICAL
        }

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        // Clean centered circular status dot (never clipped!)
        val dot = View(ctx).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentColorInt())
            }
        }
        row.addView(dot, LinearLayout.LayoutParams(dp(ctx, 8f), dp(ctx, 8f)).apply {
            marginEnd = dp(ctx, 8f)
        })
        hudDot = dot

        val label = TextView(ctx).apply {
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(Color.parseColor("#F5F4F0"))
            includeFontPadding = false
        }
        row.addView(label, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        hudLabel = label

        // Tiny crisp circular × stop icon
        val stopBtn = TextView(ctx).apply {
            text = "×"
            textSize = 14f
            gravity = Gravity.CENTER
            includeFontPadding = false
            setTextColor(Color.parseColor("#F5F4F0"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#33FFFFFF"))
            }
        }
        row.addView(stopBtn, LinearLayout.LayoutParams(dp(ctx, 21f), dp(ctx, 21f)).apply {
            marginStart = dp(ctx, 9f)
        })
        hudStopBtn = stopBtn
        root.addView(row)

        // Compact inline Confirm / Cancel pills (only for sensitive actions!)
        val confirmRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            visibility = View.GONE
            gravity = Gravity.CENTER
            setPadding(0, dp(ctx, 6f), dp(ctx, 5f), dp(ctx, 1f))
        }
        val cancelBtn = TextView(ctx).apply {
            text = "Cancel"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#D4D4D8"))
            setPadding(dp(ctx, 12f), dp(ctx, 4f), dp(ctx, 12f), dp(ctx, 4f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(ctx, 12f).toFloat()
                setColor(Color.parseColor("#2AFFFFFF"))
            }
        }
        val confirmBtn = TextView(ctx).apply {
            text = "Send"
            textSize = 11f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(ctx, 14f), dp(ctx, 4f), dp(ctx, 14f), dp(ctx, 4f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(ctx, 12f).toFloat()
                setColor(accentColorInt())
            }
        }
        confirmRow.addView(cancelBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = dp(ctx, 6f)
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
            val r = Color.red(accent)
            val g = Color.green(accent)
            val b = Color.blue(accent)
            val radius = 36f * d

            // Delicate outer aura (no chunky red border!)
            val haloW = 6f * d
            haloPaint.strokeWidth = haloW
            haloPaint.color = Color.argb((pulseAlpha * 38).toInt(), r, g, b)
            rect.set(haloW / 2f, haloW / 2f, width - haloW / 2f, height - haloW / 2f)
            canvas.drawRoundRect(rect, radius, radius, haloPaint)

            // Razor-thin 2dp edge ring
            val innerW = 2f * d
            innerPaint.strokeWidth = innerW
            innerPaint.color = Color.argb((pulseAlpha * 170).toInt(), r, g, b)
            rect.set(innerW / 2f, innerW / 2f, width - innerW / 2f, height - innerW / 2f)
            canvas.drawRoundRect(rect, radius, radius, innerPaint)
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
            textSize = 10.5f * d
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val pillRect = RectF()

        fun triggerTap(x: Float, y: Float, label: String, doubleTap: Boolean, color: Int) {
            val effect = TapEffect(x, y, label, doubleTap, color)
            taps.add(effect)
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = if (doubleTap) 620L else 480L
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
                duration = 460L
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

                paint.style = Paint.Style.STROKE
                paint.strokeWidth = (2.6f - 1.4f * p) * d
                paint.color = Color.argb((fade * 230).toInt(), r, g, b)
                canvas.drawCircle(t.x, t.y, (10f + 36f * p) * d, paint)

                if (t.doubleTap) {
                    val p2 = ((p - 0.22f) / 0.78f).coerceIn(0f, 1f)
                    if (p2 > 0f) {
                        paint.color = Color.argb(((1f - p2) * 200).toInt(), r, g, b)
                        canvas.drawCircle(t.x, t.y, (8f + 30f * p2) * d, paint)
                    }
                }

                paint.style = Paint.Style.FILL
                paint.color = Color.argb((fade * 85).toInt(), r, g, b)
                canvas.drawCircle(t.x, t.y, (12f - 3f * p) * d, paint)
                paint.color = Color.argb((fade * 245).toInt(), 255, 255, 255)
                canvas.drawCircle(t.x, t.y, 4f * d, paint)

                if (t.label.isNotBlank()) {
                    drawLabelPill(canvas, t.x, (t.y - 30f * d).coerceAtLeast(62f * d), t.label, fade, t.color)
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
                paint.strokeWidth = 5f * d
                paint.strokeCap = Paint.Cap.ROUND
                paint.shader = LinearGradient(
                    s.sx, s.sy, cx, cy,
                    Color.argb(0, r, g, b),
                    Color.argb((fade * 220).toInt(), r, g, b),
                    Shader.TileMode.CLAMP
                )
                canvas.drawLine(s.sx, s.sy, cx, cy, paint)
                paint.shader = null

                paint.style = Paint.Style.FILL
                paint.color = Color.argb((fade * 245).toInt(), r, g, b)
                canvas.drawCircle(cx, cy, 8f * d, paint)
                paint.color = Color.argb((fade * 255).toInt(), 255, 255, 255)
                canvas.drawCircle(cx, cy, 3.5f * d, paint)

                if (s.label.isNotBlank()) {
                    drawLabelPill(canvas, cx, (cy - 26f * d).coerceAtLeast(62f * d), s.label, fade, s.color)
                }
            }
        }

        private fun drawLabelPill(canvas: Canvas, cx: Float, cy: Float, label: String, fade: Float, color: Int) {
            val w = textPaint.measureText(label) + 16f * d
            val h = 20f * d
            val clampedX = cx.coerceIn(w / 2f + 12f * d, width - w / 2f - 12f * d)
            pillRect.set(clampedX - w / 2f, cy - h / 2f, clampedX + w / 2f, cy + h / 2f)
            pillPaint.color = Color.argb((fade * 220).toInt(), Color.red(color), Color.green(color), Color.blue(color))
            canvas.drawRoundRect(pillRect, h / 2f, h / 2f, pillPaint)
            textPaint.alpha = (fade * 255).toInt()
            val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(label, clampedX, baseline, textPaint)
        }
    }
}
