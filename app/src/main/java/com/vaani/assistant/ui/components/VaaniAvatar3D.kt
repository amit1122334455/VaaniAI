package com.vaani.assistant.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.Crossfade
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vaani.assistant.R
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.model.AvatarFrame
import com.vaani.assistant.data.model.AvatarPose
import com.vaani.assistant.data.model.CharacterId
import com.vaani.assistant.data.model.ParticleStyle
import com.vaani.assistant.data.model.VoicePhase
import com.vaani.assistant.ui.theme.VaaniColors
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Editorial Living Portrait Engine for Bhumika (v10.0).
 * Seamless pixel-aligned 11-expression suite with smooth crossfades,
 * autonomous blinking, breathing, lean-in listening/speaking motion,
 * playful tilt, pout shake, real-time lip-sync, and delicate mood particles.
 */
@Composable
fun VaaniAvatar3D(
    emotion: AvatarEmotion,
    voicePhase: VoicePhase,
    mouthAmplitude: Float,
    listeningRms: Float,
    frameStyle: AvatarFrame = AvatarFrame.ROUNDED,
    particleStyle: ParticleStyle = ParticleStyle.AUTO,
    pose: AvatarPose = AvatarPose.NATURAL,
    characterId: CharacterId = CharacterId.BHUMIKA,
    size: Dp = 240.dp,
    fullStage: Boolean = false,
    onTap: () -> Unit = {},
    onDoubleTap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (characterId.isCeramicMascot) {
        KiraCeramicAvatar(
            emotion = emotion,
            voicePhase = voicePhase,
            mouthAmplitude = mouthAmplitude,
            listeningRms = listeningRms,
            size = size,
            onTap = onTap,
            onDoubleTap = onDoubleTap,
            modifier = modifier
        )
        return
    }

    val infinite = rememberInfiniteTransition(label = "bhumika_life")

    // Soft organic breathing cycle
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )

    // Continuous subtle head sway & particle drift
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(5600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    // Lively giggle bounce when laughing or playful
    val laughBounce by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(260, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laugh"
    )

    // Natural autonomous blinking (crossfades smoothly to pixel-aligned closed-eyes frame)
    var isBlinking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2900L, 5200L))
            isBlinking = true
            delay(135L)
            isBlinking = false
        }
    }

    // Touch squish feedback
    var squished by remember { mutableStateOf(false) }
    LaunchedEffect(squished) {
        if (squished) {
            delay(175L)
            squished = false
        }
    }

    val effectiveEmotion = when {
        voicePhase == VoicePhase.LISTENING -> AvatarEmotion.LISTENING
        voicePhase == VoicePhase.THINKING -> AvatarEmotion.THINKING
        else -> emotion
    }

    val squishScale by animateFloatAsState(
        targetValue = if (squished) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 420f),
        label = "squish"
    )

    // Subtle lean-in zoom when listening or speaking so she feels alive & attentive
    val engagementZoom by animateFloatAsState(
        targetValue = when (voicePhase) {
            VoicePhase.LISTENING -> 1.035f
            VoicePhase.SPEAKING -> 1.045f
            VoicePhase.THINKING -> 1.015f
            VoicePhase.IDLE -> 1.0f
        },
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 110f),
        label = "lean_in"
    )

    val smoothMouth by animateFloatAsState(
        targetValue = if (voicePhase == VoicePhase.SPEAKING) mouthAmplitude.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(55, easing = FastOutSlowInEasing),
        label = "mouth"
    )

    val smoothRms by animateFloatAsState(
        targetValue = listeningRms.coerceIn(0f, 1f),
        animationSpec = tween(90),
        label = "rms"
    )

    val blinkAlpha by animateFloatAsState(
        targetValue = if (
            isBlinking &&
            effectiveEmotion != AvatarEmotion.SLEEPY &&
            effectiveEmotion != AvatarEmotion.SURPRISED &&
            effectiveEmotion != AvatarEmotion.LAUGH &&
            effectiveEmotion != AvatarEmotion.SAD
        ) 0.94f else 0f,
        animationSpec = tween(65),
        label = "blink"
    )

    val headTiltTarget = when {
        effectiveEmotion == AvatarEmotion.SHY -> -2.8f
        effectiveEmotion == AvatarEmotion.PLAYFUL -> 3.6f + sin(phase * 2.2f) * 1.4f
        effectiveEmotion == AvatarEmotion.ANGRY -> sin(phase * 6.5f) * 1.5f
        effectiveEmotion == AvatarEmotion.CURIOUS -> 3.1f
        effectiveEmotion == AvatarEmotion.LOVE -> 2.1f
        effectiveEmotion == AvatarEmotion.LAUGH -> (laughBounce - 0.5f) * 3.0f
        effectiveEmotion == AvatarEmotion.SLEEPY -> -2.0f
        effectiveEmotion == AvatarEmotion.SAD -> -1.8f
        pose == AvatarPose.SHY -> -3.4f
        pose == AvatarPose.CUTE -> 3.8f
        pose == AvatarPose.WAVE -> sin(phase * 2.4f) * 2.6f
        pose == AvatarPose.CHEER -> (laughBounce - 0.5f) * 2.4f
        voicePhase == VoicePhase.LISTENING -> 1.8f
        else -> sin(phase) * 0.9f
    }
    val headTilt by animateFloatAsState(
        targetValue = headTiltTarget,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 135f),
        label = "tilt"
    )

    val auraColor = when {
        voicePhase == VoicePhase.LISTENING -> VaaniColors.DustyRed
        voicePhase == VoicePhase.THINKING -> VaaniColors.Ochre
        effectiveEmotion == AvatarEmotion.ANGRY -> Color(0xFFD96473)
        effectiveEmotion == AvatarEmotion.PLAYFUL -> Color(0xFFA072E8)
        effectiveEmotion == AvatarEmotion.SHY || effectiveEmotion == AvatarEmotion.LOVE -> Color(0xFFE07A9A)
        effectiveEmotion == AvatarEmotion.LAUGH || effectiveEmotion == AvatarEmotion.HAPPY -> VaaniColors.DustyRed
        effectiveEmotion == AvatarEmotion.SAD -> Color(0xFF7D92C7)
        voicePhase == VoicePhase.SPEAKING -> VaaniColors.Sage
        else -> VaaniColors.DustyRed.copy(alpha = 0.65f)
    }

    val baseRes = emotionToDrawable(effectiveEmotion)
    val lipSyncRes = when (effectiveEmotion) {
        AvatarEmotion.LAUGH, AvatarEmotion.HAPPY, AvatarEmotion.PLAYFUL -> R.drawable.vaani_happy
        else -> R.drawable.vaani_speaking
    }

    val containerModifier = if (fullStage) {
        modifier.fillMaxSize()
    } else {
        modifier.size(size)
    }

    // Warm cream tone matching Bhumika's uploaded portrait backdrop seamlessly
    val portraitBackdrop = Color(0xFFF8F4F1)

    Box(
        modifier = containerModifier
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
        // Soft ambient studio glow (hidden on clean full-stage hero card for editorial minimalism)
        if (!fullStage) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = this.size.width / 2f
                val cy = this.size.height / 2f
                val r = this.size.minDimension / 2f

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(auraColor.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = r * (1.03f + breath * 0.05f)
                    ),
                    radius = r * (1.03f + breath * 0.05f),
                    center = Offset(cx, cy)
                )

                if (voicePhase == VoicePhase.LISTENING) {
                    drawCircle(
                        color = VaaniColors.DustyRed.copy(alpha = 0.45f + smoothRms * 0.30f),
                        radius = r * (0.90f + smoothRms * 0.09f),
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.2.dp.toPx())
                    )
                }
            }
        }

        val frameShape = when {
            fullStage -> RoundedCornerShape(0.dp)
            frameStyle == AvatarFrame.CIRCLE -> CircleShape
            frameStyle == AvatarFrame.ARCH -> RoundedCornerShape(
                topStartPercent = 50,
                topEndPercent = 50,
                bottomStartPercent = 16,
                bottomEndPercent = 16
            )
            else -> RoundedCornerShape(22.dp)
        }

        val laughLift = if (effectiveEmotion == AvatarEmotion.LAUGH || effectiveEmotion == AvatarEmotion.PLAYFUL || pose == AvatarPose.CHEER) {
            -laughBounce * 3.8f
        } else 0f
        val breathLift = (breath - 0.5f) * (if (fullStage) 3.5f else 4.2f)
        val poutShiftX = if (effectiveEmotion == AvatarEmotion.ANGRY) sin(phase * 10f) * 2.2f else 0f

        val portraitBoxModifier = if (fullStage) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .size(size * 0.90f)
                .clip(frameShape)
                .border(
                    width = if (voicePhase == VoicePhase.LISTENING) 2.dp else 1.3.dp,
                    color = auraColor.copy(alpha = if (voicePhase == VoicePhase.LISTENING) 0.72f else 0.40f),
                    shape = frameShape
                )
        }

        Box(
            modifier = portraitBoxModifier
                .background(portraitBackdrop)
                .clip(frameShape)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = squishScale * engagementZoom * (1f + breath * 0.015f + (if (voicePhase == VoicePhase.SPEAKING) smoothMouth * 0.010f else 0f))
                        scaleX = s
                        scaleY = s
                        rotationZ = headTilt
                        translationX = poutShiftX * density
                        translationY = (breathLift + laughLift) * density
                    }
            ) {
                // Layer 1: Primary Expression (smooth editorial crossfade across all 11 bespoke portraits!)
                Crossfade(
                    targetState = baseRes,
                    animationSpec = tween(260, easing = FastOutSlowInEasing),
                    label = "expr_fade"
                ) { resId ->
                    Image(
                        painter = painterResource(id = resId),
                        contentDescription = "Bhumika",
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Layer 2: Real-Time Lip-Sync Overlay (pixel-aligned mouth movement)
                if (smoothMouth > 0.06f && voicePhase == VoicePhase.SPEAKING) {
                    Image(
                        painter = painterResource(id = lipSyncRes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = (smoothMouth * 1.12f).coerceIn(0f, 1f) }
                    )
                }

                // Layer 3: Natural Autonomous Blinking Overlay (pixel-aligned closed eyelids)
                if (blinkAlpha > 0.01f && voicePhase != VoicePhase.SPEAKING) {
                    Image(
                        painter = painterResource(id = R.drawable.vaani_sleepy),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = blinkAlpha }
                    )
                }

                // Layer 4: Subtle character color grade tint
                if (characterId.tintAlpha > 0f) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(color = Color(characterId.tintHex).copy(alpha = characterId.tintAlpha * 0.72f))
                    }
                }
            }

            // Soft theme-matched bottom blend veil on full-stage hero so portrait melts into the card
            if (fullStage) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Transparent,
                                Color.Transparent,
                                VaaniColors.Surface.copy(alpha = if (VaaniColors.IsLight) 0.38f else 0.55f)
                            )
                        )
                    )
                    if (voicePhase == VoicePhase.LISTENING) {
                        drawRect(
                            color = VaaniColors.DustyRed.copy(alpha = 0.06f + smoothRms * 0.08f)
                        )
                    }
                }
            }
        }

        // Layer 5: Delicate Floating Mood Particles (hearts, sparkles, petals, thinking dots)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val r = this.size.minDimension * (if (fullStage) 0.42f else 0.45f)
            drawAnimeMoodParticles(cx, cy, r, effectiveEmotion, particleStyle, phase)
        }
    }
}

@DrawableRes
private fun emotionToDrawable(emotion: AvatarEmotion): Int = when (emotion) {
    AvatarEmotion.HAPPY -> R.drawable.vaani_happy
    AvatarEmotion.LAUGH -> R.drawable.vaani_laugh
    AvatarEmotion.PLAYFUL -> R.drawable.vaani_laugh
    AvatarEmotion.SHY -> R.drawable.vaani_shy
    AvatarEmotion.LOVE -> R.drawable.vaani_love
    AvatarEmotion.ANGRY -> R.drawable.vaani_angry
    AvatarEmotion.THINKING, AvatarEmotion.CURIOUS -> R.drawable.vaani_thinking
    AvatarEmotion.SURPRISED -> R.drawable.vaani_surprised
    AvatarEmotion.SLEEPY -> R.drawable.vaani_sleepy
    AvatarEmotion.SAD -> R.drawable.vaani_sad
    AvatarEmotion.SPEAKING -> R.drawable.vaani_speaking
    AvatarEmotion.IDLE, AvatarEmotion.LISTENING -> R.drawable.vaani_base
}

private fun DrawScope.drawAnimeMoodParticles(
    cx: Float,
    cy: Float,
    r: Float,
    emotion: AvatarEmotion,
    style: ParticleStyle,
    phase: Float
) {
    if (style == ParticleStyle.OFF) return
    val d1 = sin(phase) * 7f
    val d2 = sin(phase + 2.2f) * 7f
    val s = 0.85f + sin(phase * 2f) * 0.18f

    when (style) {
        ParticleStyle.HEARTS -> {
            drawMiniHeart(Offset(cx + r * 0.82f, cy - r * 0.56f + d1), r * 0.10f, Color(0xFFE5789A).copy(alpha = 0.86f))
            drawMiniHeart(Offset(cx - r * 0.84f, cy - r * 0.34f + d2), r * 0.075f, Color(0xFF9F7AEA).copy(alpha = 0.65f))
        }
        ParticleStyle.SPARKLES -> {
            drawSparkle(Offset(cx + r * 0.84f, cy - r * 0.56f), r * 0.10f * s, VaaniColors.DustyRed.copy(alpha = 0.88f))
            drawSparkle(Offset(cx - r * 0.82f, cy - r * 0.36f), r * 0.075f * s, Color(0xFFF5B7D2).copy(alpha = 0.85f))
        }
        ParticleStyle.PETALS -> {
            val p1 = Offset(cx + r * 0.80f + sin(phase) * 6f, cy - r * 0.58f + ((phase / (2f * PI.toFloat())) * r * 1.15f))
            val p2 = Offset(cx - r * 0.78f - sin(phase + 1.5f) * 5f, cy - r * 0.44f + (((phase + 3f) % (2f * PI.toFloat())) / (2f * PI.toFloat()) * r * 1.0f))
            drawCircle(Color(0xFFCBB2F5).copy(alpha = 0.82f), r * 0.06f, p1)
            drawCircle(Color(0xFFF2C6D9).copy(alpha = 0.72f), r * 0.045f, p2)
        }
        ParticleStyle.AUTO -> when (emotion) {
            AvatarEmotion.SHY, AvatarEmotion.LOVE -> {
                drawMiniHeart(Offset(cx + r * 0.82f, cy - r * 0.54f + d1), r * 0.10f, Color(0xFFE5789A).copy(alpha = 0.86f))
                drawMiniHeart(Offset(cx - r * 0.84f, cy - r * 0.34f + d2), r * 0.07f, Color(0xFFE5789A).copy(alpha = 0.60f))
            }
            AvatarEmotion.LAUGH, AvatarEmotion.HAPPY, AvatarEmotion.PLAYFUL -> {
                drawSparkle(Offset(cx + r * 0.84f, cy - r * 0.56f), r * 0.10f * s, VaaniColors.DustyRed.copy(alpha = 0.85f))
                drawSparkle(Offset(cx - r * 0.82f, cy - r * 0.38f), r * 0.07f * s, VaaniColors.Ochre.copy(alpha = 0.75f))
            }
            AvatarEmotion.THINKING -> {
                for (i in 0..2) {
                    val lift = sin(phase * 2f + i * 0.9f) * 4f
                    drawCircle(
                        color = VaaniColors.Ochre.copy(alpha = 0.42f + i * 0.22f),
                        radius = (3f + i * 1.3f).dp.toPx(),
                        center = Offset(cx + r * (0.62f + i * 0.15f), cy - r * (0.72f + i * 0.08f) + lift)
                    )
                }
            }
            AvatarEmotion.ANGRY -> {
                drawSparkle(Offset(cx + r * 0.78f, cy - r * 0.62f), r * 0.085f * s, Color(0xFFD96473).copy(alpha = 0.82f))
            }
            else -> Unit
        }
        ParticleStyle.OFF -> Unit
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
