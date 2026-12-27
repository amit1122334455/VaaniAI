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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.drawscope.DrawScope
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
 * Hardware-accelerated pseudo-3D stylized ceramic companion avatar.
 * Designed for silky 60–120fps on Android 12+ with zero external assets.
 */
@Composable
fun VaaniAvatar3D(
    emotion: AvatarEmotion,
    voicePhase: VoicePhase,
    mouthAmplitude: Float,
    listeningRms: Float,
    size: Dp = 190.dp,
    onTap: () -> Unit = {},
    onDoubleTap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "vaani_avatar")

    // Gentle organic breathing float
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )

    // Continuous phase for particles, bounce, and gentle sway
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    // Faster giggle bounce when laughing
    val laughBounce by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(260, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laugh"
    )

    // Autonomous natural blinking
    var isBlinking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2600L, 4800L))
            isBlinking = true
            delay(130L)
            isBlinking = false
        }
    }

    // Autonomous gentle eye glance (feels alive like a real human!)
    var targetLookX by remember { mutableFloatStateOf(0f) }
    var targetLookY by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(emotion, voicePhase) {
        while (true) {
            when {
                voicePhase == VoicePhase.THINKING || emotion == AvatarEmotion.THINKING -> {
                    targetLookX = 0.45f
                    targetLookY = -0.35f
                    delay(1800L)
                }
                emotion == AvatarEmotion.SHY -> {
                    targetLookX = if (Random.nextBoolean()) -0.38f else 0.38f
                    targetLookY = 0.28f
                    delay(1600L)
                }
                voicePhase == VoicePhase.LISTENING -> {
                    targetLookX = 0f
                    targetLookY = -0.05f
                    delay(1400L)
                }
                else -> {
                    targetLookX = Random.nextFloat() * 0.44f - 0.22f
                    targetLookY = Random.nextFloat() * 0.26f - 0.13f
                    delay(Random.nextLong(2000L, 3800L))
                }
            }
        }
    }

    // Spring-smoothed touch squish feedback
    var squished by remember { mutableStateOf(false) }
    LaunchedEffect(squished) {
        if (squished) {
            delay(180L)
            squished = false
        }
    }

    val lookX by animateFloatAsState(
        targetValue = targetLookX,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 120f),
        label = "lookX"
    )
    val lookY by animateFloatAsState(
        targetValue = targetLookY,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 120f),
        label = "lookY"
    )
    val squishScale by animateFloatAsState(
        targetValue = if (squished) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 420f),
        label = "squish"
    )
    val smoothMouth by animateFloatAsState(
        targetValue = mouthAmplitude.coerceIn(0f, 1f),
        animationSpec = tween(55, easing = FastOutSlowInEasing),
        label = "mouth"
    )
    val smoothRms by animateFloatAsState(
        targetValue = listeningRms.coerceIn(0f, 1f),
        animationSpec = tween(90),
        label = "rms"
    )
    val blushTarget = when (emotion) {
        AvatarEmotion.SHY -> 0.88f
        AvatarEmotion.LOVE -> 0.76f
        AvatarEmotion.LAUGH -> 0.62f
        AvatarEmotion.HAPPY -> 0.34f
        else -> if (voicePhase == VoicePhase.SPEAKING) 0.32f else 0.18f
    }
    val blushAlpha by animateFloatAsState(
        targetValue = blushTarget,
        animationSpec = tween(380),
        label = "blush"
    )
    val headTiltTarget = when {
        emotion == AvatarEmotion.SHY -> -7.5f
        emotion == AvatarEmotion.CURIOUS -> 8.5f
        emotion == AvatarEmotion.LOVE -> 5f
        emotion == AvatarEmotion.LAUGH -> (laughBounce - 0.5f) * 6f
        emotion == AvatarEmotion.SLEEPY -> -4f
        voicePhase == VoicePhase.LISTENING -> 4f
        else -> sin(phase) * 2.5f
    }
    val headTilt by animateFloatAsState(
        targetValue = headTiltTarget,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 160f),
        label = "tilt"
    )

    val effectiveEmotion = when {
        voicePhase == VoicePhase.LISTENING -> AvatarEmotion.LISTENING
        voicePhase == VoicePhase.THINKING -> AvatarEmotion.THINKING
        else -> emotion
    }

    Box(
        modifier = modifier
            .size(size)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        squished = true
                        onTap()
                    },
                    onDoubleTap = {
                        squished = true
                        onDoubleTap()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val baseCy = h * 0.48f
            val radius = w * 0.31f

            val bobOffset = (breath - 0.5f) * h * 0.042f
            val giggleOffset = if (effectiveEmotion == AvatarEmotion.LAUGH) -laughBounce * h * 0.025f else 0f
            val cy = baseCy + bobOffset + giggleOffset

            val auraColor = when {
                voicePhase == VoicePhase.LISTENING -> VaaniColors.DustyRed
                voicePhase == VoicePhase.THINKING -> VaaniColors.Ochre
                effectiveEmotion == AvatarEmotion.SHY || effectiveEmotion == AvatarEmotion.LOVE -> Color(0xFFE07D82)
                effectiveEmotion == AvatarEmotion.LAUGH || effectiveEmotion == AvatarEmotion.HAPPY -> Color(0xFFE6C8A2)
                voicePhase == VoicePhase.SPEAKING -> VaaniColors.Sage
                else -> VaaniColors.Taupe
            }

            // Soft 3D ambient back-glow
            val glowRadius = radius * (1.65f + (if (voicePhase == VoicePhase.LISTENING) smoothRms * 0.25f else breath * 0.08f))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(auraColor.copy(alpha = 0.26f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = glowRadius
                ),
                radius = glowRadius,
                center = Offset(cx, cy)
            )

            // Expanding subtle listening ring
            if (voicePhase == VoicePhase.LISTENING) {
                val ringR = radius * (1.26f + smoothRms * 0.26f)
                drawCircle(
                    color = VaaniColors.DustyRed.copy(alpha = 0.35f + smoothRms * 0.25f),
                    radius = ringR,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Grounded floating shadow (moves inversely to breathing bob for real 3D depth)
            val shadowScale = 1f - (breath * 0.14f)
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent),
                    center = Offset(cx, h * 0.89f),
                    radius = radius * 0.95f * shadowScale
                ),
                topLeft = Offset(cx - radius * 0.85f * shadowScale, h * 0.85f),
                size = Size(radius * 1.7f * shadowScale, h * 0.08f)
            )

            // Subtle floating ceramic halo ring below head
            drawOval(
                color = auraColor.copy(alpha = 0.38f),
                topLeft = Offset(cx - radius * 0.56f, cy + radius * 1.12f),
                size = Size(radius * 1.12f, radius * 0.20f),
                style = Stroke(width = 2.dp.toPx())
            )

            val drawRadius = radius * squishScale

            // Rotated head assembly (ears + 3D sphere + glossy face visor + parallax expression)
            rotate(degrees = headTilt, pivot = Offset(cx, cy)) {
                // Cute rounded 3D ears (slightly tuck when shy, perk when curious/happy)
                val earPerk = when (effectiveEmotion) {
                    AvatarEmotion.SHY -> -10f
                    AvatarEmotion.SURPRISED, AvatarEmotion.CURIOUS -> 8f
                    AvatarEmotion.LAUGH -> (laughBounce - 0.5f) * 8f
                    else -> sin(phase * 1.5f) * 2f
                }
                drawCuteEar(cx - drawRadius * 0.62f, cy - drawRadius * 0.72f, drawRadius, isLeft = true, tiltDeg = -22f - earPerk, innerColor = auraColor)
                drawCuteEar(cx + drawRadius * 0.62f, cy - drawRadius * 0.72f, drawRadius, isLeft = false, tiltDeg = 22f + earPerk, innerColor = auraColor)

                // Main 3D matte ceramic sphere body (multi-stop radial shading)
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFF6F3ED), // soft warm key light highlight
                            Color(0xFFE5DFD5), // bone midtone
                            Color(0xFFC2B9AC), // soft stone shadow
                            Color(0xFF938B80)  // subtle deep ambient occlusion
                        ),
                        center = Offset(cx - drawRadius * 0.32f, cy - drawRadius * 0.34f),
                        radius = drawRadius * 1.55f
                    ),
                    topLeft = Offset(cx - drawRadius * 1.08f, cy - drawRadius * 0.96f),
                    size = Size(drawRadius * 2.16f, drawRadius * 1.94f)
                )

                // Subtle bottom-right rim light (dusty rose / mood tint for crisp 3D edge)
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.Transparent, auraColor.copy(alpha = 0.24f)),
                        center = Offset(cx - drawRadius * 0.2f, cy - drawRadius * 0.25f),
                        radius = drawRadius * 1.25f
                    ),
                    topLeft = Offset(cx - drawRadius * 1.08f, cy - drawRadius * 0.96f),
                    size = Size(drawRadius * 2.16f, drawRadius * 1.94f)
                )

                // Soft glossy top-left ceramic specular shine
                drawOval(
                    color = Color.White.copy(alpha = 0.42f),
                    topLeft = Offset(cx - drawRadius * 0.56f, cy - drawRadius * 0.76f),
                    size = Size(drawRadius * 0.44f, drawRadius * 0.19f)
                )

                // Cozy dark matte face screen/visor (gives iconic cute unique robot-spirit look!)
                val visorW = drawRadius * 1.66f
                val visorH = drawRadius * 1.12f
                val visorX = cx - visorW / 2f + lookX * drawRadius * 0.08f
                val visorY = cy - visorH * 0.44f + lookY * drawRadius * 0.06f

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFF1A1D24), Color(0xFF0E1015)),
                        startY = visorY,
                        endY = visorY + visorH
                    ),
                    topLeft = Offset(visorX, visorY),
                    size = Size(visorW, visorH),
                    cornerRadius = CornerRadius(visorH * 0.46f, visorH * 0.46f)
                )

                // Thin glass highlight along top of visor
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.09f),
                    topLeft = Offset(visorX + visorW * 0.12f, visorY + visorH * 0.07f),
                    size = Size(visorW * 0.76f, visorH * 0.16f),
                    cornerRadius = CornerRadius(visorH * 0.12f, visorH * 0.12f)
                )

                // Subtle rim border around visor
                drawRoundRect(
                    color = Color(0xFF2B2F39),
                    topLeft = Offset(visorX, visorY),
                    size = Size(visorW, visorH),
                    cornerRadius = CornerRadius(visorH * 0.46f, visorH * 0.46f),
                    style = Stroke(width = 1.4.dp.toPx())
                )

                // Parallax facial features inside the visor
                val faceCx = visorX + visorW / 2f + lookX * drawRadius * 0.13f
                val faceCy = visorY + visorH / 2f + lookY * drawRadius * 0.10f
                val eyeSpacing = drawRadius * 0.38f
                val eyeY = faceCy - visorH * 0.06f

                // Rosy glowing blush cheeks
                val blushColor = Color(0xFFE5787E)
                val blushW = drawRadius * 0.28f
                val blushH = drawRadius * 0.14f
                val blushY = eyeY + drawRadius * 0.20f
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(blushColor.copy(alpha = blushAlpha * 0.72f), Color.Transparent),
                        center = Offset(faceCx - eyeSpacing - drawRadius * 0.14f, blushY),
                        radius = blushW * 0.85f
                    ),
                    topLeft = Offset(faceCx - eyeSpacing - drawRadius * 0.14f - blushW / 2f, blushY - blushH / 2f),
                    size = Size(blushW, blushH)
                )
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(blushColor.copy(alpha = blushAlpha * 0.72f), Color.Transparent),
                        center = Offset(faceCx + eyeSpacing + drawRadius * 0.14f, blushY),
                        radius = blushW * 0.85f
                    ),
                    topLeft = Offset(faceCx + eyeSpacing + drawRadius * 0.14f - blushW / 2f, blushY - blushH / 2f),
                    size = Size(blushW, blushH)
                )

                // Cute diagonal shy blush lines when blushing strongly
                if (effectiveEmotion == AvatarEmotion.SHY || effectiveEmotion == AvatarEmotion.LOVE) {
                    val lineAlpha = (blushAlpha * 0.65f).coerceIn(0f, 0.75f)
                    val lc = Color(0xFFF0969B).copy(alpha = lineAlpha)
                    for (dx in listOf(-4f, 0f, 4f)) {
                        drawLine(lc, Offset(faceCx - eyeSpacing - drawRadius * 0.14f + dx * 1.6f, blushY + 4f), Offset(faceCx - eyeSpacing - drawRadius * 0.14f + dx * 1.6f + 3f, blushY - 4f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(lc, Offset(faceCx + eyeSpacing + drawRadius * 0.14f + dx * 1.6f, blushY + 4f), Offset(faceCx + eyeSpacing + drawRadius * 0.14f + dx * 1.6f + 3f, blushY - 4f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
                    }
                }

                // Eyes
                drawEyes(
                    faceCx = faceCx,
                    eyeY = eyeY,
                    eyeSpacing = eyeSpacing,
                    drawRadius = drawRadius,
                    emotion = effectiveEmotion,
                    isBlinking = isBlinking
                )

                // Animated lip-synced mouth
                val mouthY = faceCy + visorH * 0.20f
                drawMouth(
                    cx = faceCx,
                    cy = mouthY,
                    drawRadius = drawRadius,
                    emotion = effectiveEmotion,
                    voicePhase = voicePhase,
                    mouthOpen = smoothMouth
                )
            }

            // Ambient floating emotion particles (hearts, sparkles, thinking dots)
            drawEmotionParticles(
                cx = cx,
                cy = cy,
                radius = drawRadius,
                emotion = effectiveEmotion,
                phase = phase
            )
        }
    }
}

private fun DrawScope.drawCuteEar(
    pivotX: Float,
    pivotY: Float,
    radius: Float,
    isLeft: Boolean,
    tiltDeg: Float,
    innerColor: Color
) {
    val earW = radius * 0.44f
    val earH = radius * 0.56f
    rotate(degrees = tiltDeg, pivot = Offset(pivotX, pivotY + earH * 0.28f)) {
        drawOval(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFF3EFE8), Color(0xFFBFB6A9)),
                startY = pivotY - earH * 0.65f,
                endY = pivotY + earH * 0.35f
            ),
            topLeft = Offset(pivotX - earW / 2f, pivotY - earH * 0.65f),
            size = Size(earW, earH)
        )
        val innerW = earW * 0.50f
        val innerH = earH * 0.58f
        drawOval(
            color = innerColor.copy(alpha = 0.52f),
            topLeft = Offset(
                pivotX - innerW / 2f + if (isLeft) 1.5f else -1.5f,
                pivotY - innerH * 0.68f
            ),
            size = Size(innerW, innerH)
        )
    }
}

private fun DrawScope.drawEyes(
    faceCx: Float,
    eyeY: Float,
    eyeSpacing: Float,
    drawRadius: Float,
    emotion: AvatarEmotion,
    isBlinking: Boolean
) {
    val eyeColor = Color(0xFFF1ECE3)
    val eyeR = drawRadius * 0.145f

    for (side in listOf(-1f, 1f)) {
        val ex = faceCx + side * eyeSpacing

        when {
            isBlinking || emotion == AvatarEmotion.SLEEPY -> {
                // Soft closed resting curve
                val path = Path().apply {
                    moveTo(ex - eyeR * 1.1f, eyeY)
                    quadraticTo(ex, eyeY + eyeR * 0.55f, ex + eyeR * 1.1f, eyeY)
                }
                drawPath(path, eyeColor, style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round))
            }
            emotion == AvatarEmotion.HAPPY || emotion == AvatarEmotion.LAUGH -> {
                // Joyful curved smiling eyes (^^)
                val arcH = if (emotion == AvatarEmotion.LAUGH) eyeR * 1.25f else eyeR * 0.95f
                val path = Path().apply {
                    moveTo(ex - eyeR * 1.08f, eyeY + eyeR * 0.25f)
                    quadraticTo(ex, eyeY - arcH, ex + eyeR * 1.08f, eyeY + eyeR * 0.25f)
                }
                drawPath(path, eyeColor, style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round))
            }
            emotion == AvatarEmotion.LOVE -> {
                // Warm heart-shaped cute eyes
                drawMiniHeart(Offset(ex, eyeY), eyeR * 1.15f, Color(0xFFE98086))
            }
            emotion == AvatarEmotion.SHY -> {
                // Soft glistening shy eyes slightly squinted
                drawOval(
                    color = eyeColor,
                    topLeft = Offset(ex - eyeR * 0.92f, eyeY - eyeR * 0.62f),
                    size = Size(eyeR * 1.84f, eyeR * 1.24f)
                )
                drawCircle(Color(0xFF12141A), eyeR * 0.42f, Offset(ex + eyeR * 0.14f, eyeY + eyeR * 0.12f))
                drawCircle(Color.White, eyeR * 0.24f, Offset(ex - eyeR * 0.18f, eyeY - eyeR * 0.20f))
            }
            emotion == AvatarEmotion.SURPRISED -> {
                // Wide sparkling eyes
                drawCircle(eyeColor, eyeR * 1.18f, Offset(ex, eyeY))
                drawCircle(Color(0xFF12141A), eyeR * 0.56f, Offset(ex, eyeY))
                drawCircle(Color.White, eyeR * 0.26f, Offset(ex - eyeR * 0.24f, eyeY - eyeR * 0.28f))
            }
            else -> {
                // Classic adorable glossy rounded eyes with sparkling catchlight
                drawOval(
                    color = eyeColor,
                    topLeft = Offset(ex - eyeR, eyeY - eyeR * 1.08f),
                    size = Size(eyeR * 2f, eyeR * 2.16f)
                )
                drawCircle(Color(0xFF151821), eyeR * 0.50f, Offset(ex, eyeY + eyeR * 0.08f))
                drawCircle(Color.White, eyeR * 0.26f, Offset(ex - eyeR * 0.25f, eyeY - eyeR * 0.34f))
                drawCircle(Color.White.copy(alpha = 0.7f), eyeR * 0.12f, Offset(ex + eyeR * 0.24f, eyeY + eyeR * 0.32f))
            }
        }
    }
}

private fun DrawScope.drawMouth(
    cx: Float,
    cy: Float,
    drawRadius: Float,
    emotion: AvatarEmotion,
    voicePhase: VoicePhase,
    mouthOpen: Float
) {
    val mouthColor = Color(0xFFEAE3D8)
    val mouthW = drawRadius * 0.26f
    val speakingOpen = if (voicePhase == VoicePhase.SPEAKING) mouthOpen else 0f

    when {
        emotion == AvatarEmotion.LAUGH -> {
            // Wide cheerful bouncing laugh mouth
            val openH = (drawRadius * 0.20f) + speakingOpen * drawRadius * 0.10f
            val path = Path().apply {
                moveTo(cx - mouthW * 0.85f, cy - openH * 0.2f)
                lineTo(cx + mouthW * 0.85f, cy - openH * 0.2f)
                quadraticTo(cx, cy + openH * 1.25f, cx - mouthW * 0.85f, cy - openH * 0.2f)
                close()
            }
            drawPath(path, Color(0xFFD65C56).copy(alpha = 0.9f))
            drawPath(path, mouthColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        }
        speakingOpen > 0.12f -> {
            // Real-time lip-synced soft rounded mouth
            val h = (drawRadius * 0.05f + speakingOpen * drawRadius * 0.21f)
            val w = mouthW * (0.55f + speakingOpen * 0.35f)
            drawOval(
                color = Color(0xFFD65C56).copy(alpha = 0.85f),
                topLeft = Offset(cx - w / 2f, cy - h / 2f),
                size = Size(w, h)
            )
            drawOval(
                color = mouthColor,
                topLeft = Offset(cx - w / 2f, cy - h / 2f),
                size = Size(w, h),
                style = Stroke(width = 1.6.dp.toPx())
            )
        }
        emotion == AvatarEmotion.SURPRISED -> {
            drawCircle(
                color = mouthColor,
                radius = drawRadius * 0.08f,
                center = Offset(cx, cy),
                style = Stroke(width = 2.2.dp.toPx())
            )
        }
        emotion == AvatarEmotion.SHY -> {
            // Tiny adorable wavy 'w' smile
            val p = Path().apply {
                moveTo(cx - mouthW * 0.55f, cy)
                quadraticTo(cx - mouthW * 0.27f, cy + drawRadius * 0.07f, cx, cy)
                quadraticTo(cx + mouthW * 0.27f, cy + drawRadius * 0.07f, cx + mouthW * 0.55f, cy)
            }
            drawPath(p, mouthColor, style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round))
        }
        emotion == AvatarEmotion.SAD -> {
            val p = Path().apply {
                moveTo(cx - mouthW * 0.5f, cy + drawRadius * 0.05f)
                quadraticTo(cx, cy - drawRadius * 0.06f, cx + mouthW * 0.5f, cy + drawRadius * 0.05f)
            }
            drawPath(p, mouthColor, style = Stroke(width = 2.1.dp.toPx(), cap = StrokeCap.Round))
        }
        emotion == AvatarEmotion.THINKING -> {
            drawLine(
                color = mouthColor,
                start = Offset(cx - mouthW * 0.35f, cy),
                end = Offset(cx + mouthW * 0.35f, cy - 2f),
                strokeWidth = 2.1.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        else -> {
            // Soft warm smile
            val depth = if (emotion == AvatarEmotion.HAPPY || emotion == AvatarEmotion.LOVE) 0.12f else 0.08f
            val p = Path().apply {
                moveTo(cx - mouthW * 0.58f, cy - 1f)
                quadraticTo(cx, cy + drawRadius * depth, cx + mouthW * 0.58f, cy - 1f)
            }
            drawPath(p, mouthColor, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

private fun DrawScope.drawEmotionParticles(
    cx: Float,
    cy: Float,
    radius: Float,
    emotion: AvatarEmotion,
    phase: Float
) {
    when (emotion) {
        AvatarEmotion.SHY, AvatarEmotion.LOVE -> {
            val drift1 = sin(phase) * 8f
            val drift2 = sin(phase + 2f) * 8f
            drawMiniHeart(Offset(cx + radius * 1.18f, cy - radius * 0.65f + drift1), radius * 0.13f, Color(0xFFE5787E).copy(alpha = 0.8f))
            drawMiniHeart(Offset(cx - radius * 1.22f, cy - radius * 0.35f + drift2), radius * 0.09f, Color(0xFFE5787E).copy(alpha = 0.6f))
        }
        AvatarEmotion.LAUGH, AvatarEmotion.HAPPY -> {
            val s = 0.8f + (sin(phase * 2f) * 0.2f)
            drawSparkle(Offset(cx + radius * 1.22f, cy - radius * 0.62f), radius * 0.14f * s, VaaniColors.Bone.copy(alpha = 0.85f))
            drawSparkle(Offset(cx - radius * 1.20f, cy - radius * 0.45f), radius * 0.10f * s, VaaniColors.Ochre.copy(alpha = 0.78f))
        }
        AvatarEmotion.THINKING -> {
            for (i in 0..2) {
                val lift = sin(phase * 2f + i * 0.9f) * 5f
                drawCircle(
                    color = VaaniColors.Ochre.copy(alpha = 0.45f + i * 0.2f),
                    radius = (3.5f + i * 1.5f).dp.toPx(),
                    center = Offset(cx + radius * (0.85f + i * 0.22f), cy - radius * (0.85f + i * 0.12f) + lift)
                )
            }
        }
        else -> Unit
    }
}

private fun DrawScope.drawMiniHeart(center: Offset, size: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y + size * 0.6f)
        cubicTo(
            center.x - size * 1.2f, center.y - size * 0.1f,
            center.x - size * 0.65f, center.y - size * 1.05f,
            center.x, center.y - size * 0.32f
        )
        cubicTo(
            center.x + size * 0.65f, center.y - size * 1.05f,
            center.x + size * 1.2f, center.y - size * 0.1f,
            center.x, center.y + size * 0.6f
        )
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawSparkle(center: Offset, r: Float, color: Color) {
    val inner = r * 0.26f
    val path = Path().apply {
        moveTo(center.x, center.y - r)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + r, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + r)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - r, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
    drawPath(path, color)
}
