package com.vaani.assistant.ui.components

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
import androidx.compose.ui.unit.dp
import com.vaani.assistant.data.model.BackgroundStyle
import com.vaani.assistant.ui.theme.VaaniColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Silky 60–120fps customizable ambient background layer.
 * Zero heavy bitmaps — pure GPU-accelerated Canvas gradients & subtle motion.
 */
@Composable
fun CuteAmbientBackground(
    style: BackgroundStyle,
    modifier: Modifier = Modifier
) {
    val bg = VaaniColors.Background
    val accent = VaaniColors.DustyRed
    val primary = VaaniColors.Bone

    if (style == BackgroundStyle.CLEAN) {
        Box(modifier = modifier.fillMaxSize().background(bg))
        return
    }

    val infinite = rememberInfiniteTransition(label = "bg_ambient")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "drift"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Canvas(modifier = modifier.fillMaxSize().background(bg)) {
        val w = size.width
        val h = size.height

        when (style) {
            BackgroundStyle.GLOW -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.14f + pulse * 0.05f), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.24f),
                        radius = w * 0.72f
                    ),
                    radius = w * 0.72f,
                    center = Offset(w * 0.5f, h * 0.24f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(primary.copy(alpha = 0.05f), Color.Transparent),
                        center = Offset(w * 0.85f, h * 0.75f),
                        radius = w * 0.55f
                    ),
                    radius = w * 0.55f,
                    center = Offset(w * 0.85f, h * 0.75f)
                )
            }
            BackgroundStyle.VELVET -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.18f),
                            bg,
                            primary.copy(alpha = 0.05f),
                            bg
                        )
                    )
                )
            }
            BackgroundStyle.SAKURA -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFE882A3).copy(alpha = 0.13f), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.20f),
                        radius = w * 0.78f
                    ),
                    radius = w * 0.78f,
                    center = Offset(w * 0.5f, h * 0.20f)
                )
                val petals = listOf(
                    0.12f to 0.05f, 0.28f to 0.32f, 0.45f to 0.62f,
                    0.67f to 0.18f, 0.82f to 0.54f, 0.91f to 0.78f,
                    0.18f to 0.82f, 0.58f to 0.88f
                )
                petals.forEachIndexed { idx, (px, pyOffset) ->
                    val y = ((pyOffset + drift * (0.7f + (idx % 3) * 0.15f)) % 1.05f) * h
                    val x = w * px + sin((drift * 2f * PI + idx).toFloat()) * 22f
                    val r = (4f + (idx % 3) * 1.8f).dp.toPx()
                    drawCircle(
                        color = Color(0xFFF2A7BF).copy(alpha = 0.22f + (idx % 2) * 0.10f),
                        radius = r,
                        center = Offset(x, y)
                    )
                }
            }
            BackgroundStyle.STARRY -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.11f), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.22f),
                        radius = w * 0.70f
                    ),
                    radius = w * 0.70f,
                    center = Offset(w * 0.5f, h * 0.22f)
                )
                val stars = listOf(
                    0.09f to 0.08f, 0.22f to 0.15f, 0.38f to 0.06f, 0.56f to 0.12f,
                    0.74f to 0.09f, 0.88f to 0.18f, 0.14f to 0.31f, 0.84f to 0.36f,
                    0.27f to 0.44f, 0.71f to 0.48f, 0.08f to 0.62f, 0.92f to 0.65f,
                    0.35f to 0.74f, 0.63f to 0.79f, 0.19f to 0.86f, 0.81f to 0.88f
                )
                stars.forEachIndexed { idx, (sx, sy) ->
                    val twinkle = (sin((drift * 6f * PI + idx * 1.3f).toFloat()) + 1f) * 0.5f
                    drawCircle(
                        color = primary.copy(alpha = 0.12f + twinkle * 0.34f),
                        radius = (1.3f + (idx % 3) * 0.65f).dp.toPx(),
                        center = Offset(w * sx, h * sy)
                    )
                }
            }
            BackgroundStyle.CLEAN -> Unit
        }
    }
}
