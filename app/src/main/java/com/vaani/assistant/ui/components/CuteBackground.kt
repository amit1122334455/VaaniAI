package com.vaani.assistant.ui.components

import androidx.compose.animation.animateColorAsState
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
 * Silky-smooth 120fps studio ambient background.
 * Static GPU-cached gradients for CLEAN / GLOW / VELVET (zero idle frame drops!),
 * gentle animated drift only when user picks STARRY or SAKURA.
 */
@Composable
fun CuteAmbientBackground(
    style: BackgroundStyle,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(VaaniColors.Background, tween(300), label = "bg_fade")
    val accent by animateColorAsState(VaaniColors.DustyRed, tween(300), label = "accent_fade")
    val primary = VaaniColors.Bone
    val isLight = VaaniColors.IsLight

    when (style) {
        BackgroundStyle.CLEAN -> {
            Box(modifier = modifier.fillMaxSize().background(bg))
        }
        BackgroundStyle.GLOW -> {
            Canvas(modifier = modifier.fillMaxSize().background(bg)) {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = if (isLight) 0.06f else 0.09f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.20f, h * 0.08f),
                        radius = w * 0.72f
                    ),
                    radius = w * 0.72f,
                    center = Offset(w * 0.20f, h * 0.08f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = if (isLight) 0.04f else 0.045f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.85f, h * 0.30f),
                        radius = w * 0.68f
                    ),
                    radius = w * 0.68f,
                    center = Offset(w * 0.85f, h * 0.30f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = if (isLight) 0.03f else 0.05f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.55f, h * 0.88f),
                        radius = w * 0.64f
                    ),
                    radius = w * 0.64f,
                    center = Offset(w * 0.55f, h * 0.88f)
                )
            }
        }
        BackgroundStyle.VELVET -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                accent.copy(alpha = if (isLight) 0.12f else 0.18f),
                                bg,
                                primary.copy(alpha = if (isLight) 0.025f else 0.045f),
                                bg
                            )
                        )
                    )
            )
        }
        BackgroundStyle.STARRY, BackgroundStyle.SAKURA -> {
            val infinite = rememberInfiniteTransition(label = "bg_ambient")
            val drift by infinite.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(18000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "drift"
            )
            Canvas(modifier = modifier.fillMaxSize().background(bg)) {
                val w = size.width
                val h = size.height
                if (style == BackgroundStyle.STARRY) {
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
                    for (i in 0 until 16) {
                        val fx = ((i * 73 + 19) % 97) / 97f
                        val fy = ((i * 41 + 11) % 89) / 89f
                        val twinkle = 0.35f + 0.65f * ((sin((drift * 2 * PI + i).toDouble()).toFloat() + 1f) * 0.5f)
                        drawCircle(
                            color = starColor.copy(alpha = twinkle * (if (isLight) 0.20f else 0.32f)),
                            radius = (if (i % 4 == 0) 2.1f else 1.3f) * density,
                            center = Offset(fx * w, fy * h * 0.86f)
                        )
                    }
                } else {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(accent.copy(alpha = if (isLight) 0.09f else 0.12f), bg, bg)
                        )
                    )
                    for (i in 0 until 8) {
                        val progress = (drift + i * 0.125f) % 1f
                        val xBase = ((i * 89 + 23) % 100) / 100f * w
                        val sway = sin((progress * 2 * PI + i).toDouble()).toFloat() * 16f * density
                        val yPos = progress * h * 0.96f
                        val alpha = (1f - progress * 0.55f) * (if (isLight) 0.24f else 0.30f)
                        drawCircle(
                            color = accent.copy(alpha = alpha),
                            radius = (2.5f + (i % 3) * 0.8f) * density,
                            center = Offset(xBase + sway, yPos)
                        )
                    }
                }
            }
        }
    }
}
