package com.vaani.assistant.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.model.VoicePhase
import com.vaani.assistant.ui.theme.VaaniColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * 4th selectable character ("Kira"): cute matte-ceramic 3D mascot companion.
 */
@Composable
fun KiraCeramicAvatar(
    emotion: AvatarEmotion,
    voicePhase: VoicePhase,
    mouthAmplitude: Float,
    listeningRms: Float,
    size: Dp = 200.dp,
    onTap: () -> Unit = {},
    onDoubleTap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "kira")
    val breath by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breath"
    )
    val phase by infinite.animateFloat(
        initialValue = 0f, targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )
    var blinking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2600L, 4500L))
            blinking = true
            delay(130L)
            blinking = false
        }
    }
    var squished by remember { mutableStateOf(false) }
    LaunchedEffect(squished) { if (squished) { delay(170L); squished = false } }
    val scale by animateFloatAsState(
        if (squished) 0.92f else 1f,
        spring(Spring.DampingRatioMediumBouncy, 420f),
        label = "scale"
    )
    val smoothMouth by animateFloatAsState(mouthAmplitude.coerceIn(0f, 1f), tween(55), label = "mouth")
    val smoothRms by animateFloatAsState(listeningRms.coerceIn(0f, 1f), tween(90), label = "rms")

    Box(
        modifier = modifier.size(size).pointerInput(Unit) {
            detectTapGestures(
                onTap = { squished = true; onTap() },
                onDoubleTap = { squished = true; onDoubleTap() }
            )
        },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h * 0.48f + (breath - 0.5f) * h * 0.045f
            val r = w * 0.30f * scale
            val aura = if (voicePhase == VoicePhase.LISTENING) VaaniColors.DustyRed else VaaniColors.Bone

            drawCircle(
                brush = Brush.radialGradient(
                    listOf(VaaniColors.DustyRed.copy(alpha = 0.24f), Color.Transparent),
                    Offset(cx, cy), r * 1.65f
                ),
                radius = r * 1.65f, center = Offset(cx, cy)
            )
            if (voicePhase == VoicePhase.LISTENING) {
                drawCircle(
                    color = VaaniColors.DustyRed.copy(alpha = 0.4f + smoothRms * 0.28f),
                    radius = r * (1.28f + smoothRms * 0.24f),
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
            // Shadow
            drawOval(
                color = Color.Black.copy(alpha = 0.38f),
                topLeft = Offset(cx - r * 0.68f, h * 0.85f),
                size = Size(r * 1.36f, h * 0.065f)
            )
            // Halo ring
            drawOval(
                color = aura.copy(alpha = 0.35f),
                topLeft = Offset(cx - r * 0.54f, cy + r * 1.12f),
                size = Size(r * 1.08f, r * 0.18f),
                style = Stroke(width = 2.dp.toPx())
            )
            rotate(sin(phase) * 3f, Offset(cx, cy)) {
                // Ears
                for (side in listOf(-1f, 1f)) {
                    rotate(side * 22f, Offset(cx + side * r * 0.62f, cy - r * 0.58f)) {
                        drawOval(
                            brush = Brush.verticalGradient(listOf(Color(0xFFF3EFE8), Color(0xFFBEB6AA))),
                            topLeft = Offset(cx + side * r * 0.62f - r * 0.20f, cy - r * 1.05f),
                            size = Size(r * 0.40f, r * 0.52f)
                        )
                    }
                }
                // 3D sphere head
                drawOval(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFFF7F4EE), Color(0xFFE4DED4), Color(0xFFBEB5A8), Color(0xFF8F877D)),
                        center = Offset(cx - r * 0.30f, cy - r * 0.32f),
                        radius = r * 1.55f
                    ),
                    topLeft = Offset(cx - r * 1.06f, cy - r * 0.94f),
                    size = Size(r * 2.12f, r * 1.90f)
                )
                // Dark visor
                val vw = r * 1.62f
                val vh = r * 1.08f
                val vx = cx - vw / 2f
                val vy = cy - vh * 0.44f
                drawRoundRect(
                    brush = Brush.verticalGradient(listOf(Color(0xFF1A1D24), Color(0xFF0E1015))),
                    topLeft = Offset(vx, vy), size = Size(vw, vh),
                    cornerRadius = CornerRadius(vh * 0.46f, vh * 0.46f)
                )
                // Rosy blush
                val blushAlpha = if (emotion == AvatarEmotion.SHY || emotion == AvatarEmotion.LOVE) 0.85f else 0.35f
                for (side in listOf(-1f, 1f)) {
                    drawOval(
                        color = Color(0xFFE5787E).copy(alpha = blushAlpha * 0.55f),
                        topLeft = Offset(cx + side * r * 0.50f - r * 0.14f, cy + r * 0.14f),
                        size = Size(r * 0.28f, r * 0.13f)
                    )
                }
                // Eyes
                val eyeR = r * 0.14f
                val eyeY = cy - vh * 0.04f
                for (side in listOf(-1f, 1f)) {
                    val ex = cx + side * r * 0.37f
                    if (blinking || emotion == AvatarEmotion.SLEEPY) {
                        val p = Path().apply {
                            moveTo(ex - eyeR, eyeY)
                            quadraticTo(ex, eyeY + eyeR * 0.55f, ex + eyeR, eyeY)
                        }
                        drawPath(p, Color(0xFFF1ECE3), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                    } else if (emotion == AvatarEmotion.HAPPY || emotion == AvatarEmotion.LAUGH) {
                        val p = Path().apply {
                            moveTo(ex - eyeR, eyeY + eyeR * 0.22f)
                            quadraticTo(ex, eyeY - eyeR, ex + eyeR, eyeY + eyeR * 0.22f)
                        }
                        drawPath(p, Color(0xFFF1ECE3), style = Stroke(3.4.dp.toPx(), cap = StrokeCap.Round))
                    } else {
                        drawOval(Color(0xFFF1ECE3), Offset(ex - eyeR, eyeY - eyeR * 1.05f), Size(eyeR * 2f, eyeR * 2.1f))
                        drawCircle(Color(0xFF141720), eyeR * 0.48f, Offset(ex, eyeY + eyeR * 0.06f))
                        drawCircle(Color.White, eyeR * 0.24f, Offset(ex - eyeR * 0.24f, eyeY - eyeR * 0.32f))
                    }
                }
                // Mouth
                val my = cy + vh * 0.22f
                val mw = r * 0.24f
                if (voicePhase == VoicePhase.SPEAKING && smoothMouth > 0.12f) {
                    drawOval(
                        color = VaaniColors.DustyRed.copy(alpha = 0.88f),
                        topLeft = Offset(cx - mw * 0.55f, my - r * 0.06f * smoothMouth),
                        size = Size(mw * 1.1f, (r * 0.05f + r * 0.20f * smoothMouth))
                    )
                } else {
                    val p = Path().apply {
                        moveTo(cx - mw * 0.55f, my)
                        quadraticTo(cx, my + r * 0.10f, cx + mw * 0.55f, my)
                    }
                    drawPath(p, Color(0xFFEAE3D8), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        }
    }
}
