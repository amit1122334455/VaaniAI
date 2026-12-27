package com.vaani.assistant.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.vaani.assistant.data.model.BackgroundStyle
import com.vaani.assistant.ui.theme.VaaniColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Silky 60–120fps studio ambient background with animated theme transitions.
 * Airy pastel mesh glows on Light Porcelain; atmospheric depth on Dark Studios.
 */
@Composable
fun CuteAmbientBackground(
    style: BackgroundStyle,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(VaaniColors.Background, tween(340), label = "bg_fade")
    val accent by animateColorAsState(VaaniColors.DustyRed, tween(340), label = "accent_fade")
    val primary = VaaniColors.Bone
    val isLight = VaaniColors.IsLight

    if (style == BackgroundStyle.CLEAN) {
        Box(modifier = modifier.fillMaxSize().background(bg))
        return
    }

    val infinite = rememberInfiniteTransition(label = "bg_ambient")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "drift"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Canvas(modifier = modifier.fillMaxSize().background(bg)) {
        val w = size.width
        val h = size.height

        when (style) {
            BackgroundStyle.GLOW -> {
                val topAlpha = if (isLight) 0.11f + pulse * 0.03f else 0.16f + pulse * 0.05f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = topAlpha), Color.Transparent),
                        center = Offset(w * 0.50f, h * 0.14f),
                        radius = w * 0.85f
                    ),
                    radius = w * 0.85f,
                    center = Offset(w * 0.50f, h * 0.14f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            (if (isLight) Color(0xFF4A7FE0) else primary).copy(alpha = if (isLight) 0.055f else 0.05f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.90f, h * 0.78f),
                        radius = w * 0.65f
                    ),
                    radius = w * 0.65f,
                    center = Offset(w * 0.90f, h * 0.78f)
                )
            }
            BackgroundStyle.VELVET -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = if (isLight) 0.12f else 0.18f),
                            bg,
                            primary.copy(alpha = if (isLight) 0.03f else 0.05f),
                            bg
                        )
                    )
                )
            }
            BackgroundStyle.STARRY -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = if (isLight) 0.08f else 0.11f), Color.Transparent),
                        center = Offset(w * 0.25f, h * 0.18f),
                        radius = w * 0.65f
                    ),
                    radius = w * 0.65f,
                    center = Offset(w * 0.25f, h * 0.18f)
                )
                val starColor = if (isLight) accent else primary
                for (i in 0 until 20) {
                    val fx = ((i * 73 + 19) % 97) / 97f
                    val fy = ((i * 41 + 11) % 89) / 89f
                    val twinkle = (0.35f + 0.65f * ((sin((drift * 2 * PI + i).toDouble()).toFloat() + 1f) * 0.5f))
                    val radius = if (i % 4 == 0) 2.2f else 1.4f
                    drawCircle(
                        color = starColor.copy(alpha = twinkle * (if (isLight) 0.22f else 0.34f)),
                        radius = radius * density,
                        center = Offset(fx * w, fy * h * 0.86f)
                    )
                }
            }
            BackgroundStyle.SAKURA -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = if (isLight) 0.10f else 0.12f),
                            bg,
                            bg
                        )
                    )
                )
                for (i in 0 until 10) {
                    val progress = (drift + i * 0.11f) % 1f
                    val xBase = ((i * 89 + 23) % 100) / 100f * w
                    val sway = sin((progress * 2 * PI + i).toDouble()).toFloat() * 18f * density
                    val yPos = progress * h * 0.96f
                    val alpha = (1f - progress * 0.55f) * (if (isLight) 0.26f else 0.32f)
                    drawCircle(
                        color = accent.copy(alpha = alpha),
                        radius = (2.6f + (i % 3) * 0.9f) * density,
                        center = Offset(xBase + sway, yPos)
                    )
                }
            }
            BackgroundStyle.CLEAN -> Unit
        }
    }
}
