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
 * Studio-quality anime companion with Live2D-style breathing, head-tilt,
 * autonomous blinking, real-time lip-sync crossfade, and mood particles.
 * Runs silky-smooth at 60–120fps on Android 12+.
 */
@Composable
fun VaaniAvatar3D(
    emotion: AvatarEmotion,
    voicePhase: VoicePhase,
    mouthAmplitude: Float,
    listeningRms: Float,
    frameStyle: AvatarFrame = AvatarFrame.CIRCLE,
    particleStyle: ParticleStyle = ParticleStyle.AUTO,
    pose: AvatarPose = AvatarPose.NATURAL,
    characterId: CharacterId = CharacterId.BHUMIKA,
    size: Dp = 200.dp,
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
    val infinite = rememberInfiniteTransition(label = "vaani_anime")

    // Organic gentle breathing
    val breath by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breath"
    )

    // Continuous sway & particle drift
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    // Lively giggle bounce when laughing
    val laughBounce by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(250, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "laugh"
    )

    // Natural autonomous blinking (briefly crossfades to pixel-aligned sleepy frame)
    var isBlinking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(2700L, 4800L))
            isBlinking = true
            delay(130L)
            isBlinking = false
        }
    }

    // Touch squish feedback
    var squished by remember { mutableStateOf(false) }
    LaunchedEffect(squished) {
        if (squished) {
            delay(170L)
            squished = false
        }
    }

    val effectiveEmotion = when {
        voicePhase == VoicePhase.LISTENING -> AvatarEmotion.LISTENING
        voicePhase == VoicePhase.THINKING -> AvatarEmotion.THINKING
        else -> emotion
    }

    val squishScale by animateFloatAsState(
        targetValue = if (squished) 0.94f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 420f),
        label = "squish"
    )

    val smoothMouth by animateFloatAsState(
        targetValue = if (voicePhase == VoicePhase.SPEAKING) mouthAmplitude.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(50, easing = FastOutSlowInEasing),
        label = "mouth"
    )

    val smoothRms by animateFloatAsState(
        targetValue = listeningRms.coerceIn(0f, 1f),
        animationSpec = tween(90),
        label = "rms"
    )

    val blinkAlpha by animateFloatAsState(
        targetValue = if (isBlinking && effectiveEmotion != AvatarEmotion.SLEEPY && effectiveEmotion != AvatarEmotion.SURPRISED) 0.88f else 0f,
        animationSpec = tween(60),
        label = "blink"
    )

    val headTiltTarget = when {
        effectiveEmotion == AvatarEmotion.SHY -> -3.2f
        effectiveEmotion == AvatarEmotion.CURIOUS -> 3.6f
        effectiveEmotion == AvatarEmotion.LOVE -> 2.4f
        effectiveEmotion == AvatarEmotion.LAUGH -> (laughBounce - 0.5f) * 3.6f
        effectiveEmotion == AvatarEmotion.SLEEPY -> -2.2f
        pose == AvatarPose.SHY -> -4.0f
        pose == AvatarPose.CUTE -> 4.6f
        pose == AvatarPose.WAVE -> sin(phase * 2.5f) * 3.2f
        pose == AvatarPose.CHEER -> (laughBounce - 0.5f) * 2.8f
        voicePhase == VoicePhase.LISTENING -> 2.0f
        else -> sin(phase) * 1.4f
    }
    val headTilt by animateFloatAsState(
        targetValue = headTiltTarget,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 140f),
        label = "tilt"
    )

    val auraColor = when {
        voicePhase == VoicePhase.LISTENING -> VaaniColors.DustyRed
        voicePhase == VoicePhase.THINKING -> VaaniColors.Ochre
        effectiveEmotion == AvatarEmotion.SHY || effectiveEmotion == AvatarEmotion.LOVE -> VaaniColors.DustyRed
        effectiveEmotion == AvatarEmotion.LAUGH || effectiveEmotion == AvatarEmotion.HAPPY -> VaaniColors.Bone
        voicePhase == VoicePhase.SPEAKING -> VaaniColors.Sage
        else -> VaaniColors.DustyRed.copy(alpha = 0.7f)
    }

    val baseRes = emotionToDrawable(effectiveEmotion)
    val lipSyncRes = if (effectiveEmotion == AvatarEmotion.LAUGH || effectiveEmotion == AvatarEmotion.HAPPY) {
        R.drawable.vaani_happy
    } else {
        R.drawable.vaani_speaking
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
        // Soft ambient glow + listening pulse ring behind portrait
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val r = this.size.minDimension / 2f

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(auraColor.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = r * (1.02f + breath * 0.06f)
                ),
                radius = r * (1.02f + breath * 0.06f),
                center = Offset(cx, cy)
            )

            if (voicePhase == VoicePhase.LISTENING) {
                drawCircle(
                    color = VaaniColors.DustyRed.copy(alpha = 0.42f + smoothRms * 0.32f),
                    radius = r * (0.86f + smoothRms * 0.13f),
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.2.dp.toPx())
                )
            }
        }

        // Animated Live2D-style Anime Portrait Frame
        val portraitSize = size * 0.86f
        val laughLift = if (effectiveEmotion == AvatarEmotion.LAUGH || pose == AvatarPose.CHEER) -laughBounce * 5f else 0f
        val breathLift = (breath - 0.5f) * 5f
        val frameShape = when (frameStyle) {
            AvatarFrame.CIRCLE -> CircleShape
            AvatarFrame.ARCH -> RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomStartPercent = 14, bottomEndPercent = 14)
            AvatarFrame.ROUNDED -> RoundedCornerShape(22.dp)
        }

        Box(
            modifier = Modifier
                .size(portraitSize)
                .graphicsLayer {
                    val s = squishScale * (1f + breath * 0.018f + (if (voicePhase == VoicePhase.SPEAKING) smoothMouth * 0.012f else 0f))
                    scaleX = s
                    scaleY = s
                    rotationZ = headTilt
                    translationY = (breathLift + laughLift) * density
                }
                .clip(frameShape)
                .border(
                    width = 1.6.dp,
                    color = auraColor.copy(alpha = 0.52f),
                    shape = frameShape
                )
        ) {
            // Layer 1: Primary Expression (smooth crossfade)
            Crossfade(
                targetState = baseRes,
                animationSpec = tween(240, easing = FastOutSlowInEasing),
                label = "expr_fade"
            ) { resId ->
                Image(
                    painter = painterResource(id = resId),
                    contentDescription = "Bhumika",
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Layer 2: Real-Time Lip-Sync Overlay (pixel-aligned mouth animation)
            if (smoothMouth > 0.06f && voicePhase == VoicePhase.SPEAKING) {
                Image(
                    painter = painterResource(id = lipSyncRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = (smoothMouth * 1.15f).coerceIn(0f, 1f) }
                )
            }

            // Layer 3: Natural Autonomous Blinking Overlay (pixel-aligned sleepy eyes)
            if (blinkAlpha > 0.01f && voicePhase != VoicePhase.SPEAKING) {
                Image(
                    painter = painterResource(id = R.drawable.vaani_sleepy),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = blinkAlpha }
                )
            }

            // Layer 4: Character soft color grade + Matte Vignette so portrait blends into background
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (characterId.tintAlpha > 0f) {
                    drawRect(color = Color(characterId.tintHex).copy(alpha = characterId.tintAlpha))
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.Transparent, Color.Transparent, VaaniColors.Background.copy(alpha = 0.48f)),
                        center = Offset(this.size.width / 2f, this.size.height * 0.44f),
                        radius = this.size.minDimension * 0.54f
                    )
                )
            }
        }

        // Layer 5: Floating Mood Particles (hearts, sparkles, sakura petals, thinking dots)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val r = this.size.minDimension * 0.44f
            drawAnimeMoodParticles(cx, cy, r, effectiveEmotion, particleStyle, phase)
        }
    }
}

@DrawableRes
private fun emotionToDrawable(emotion: AvatarEmotion): Int = when (emotion) {
    AvatarEmotion.HAPPY, AvatarEmotion.LAUGH -> R.drawable.vaani_happy
    AvatarEmotion.SHY -> R.drawable.vaani_shy
    AvatarEmotion.LOVE -> R.drawable.vaani_love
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
            drawMiniHeart(Offset(cx + r * 0.86f, cy - r * 0.58f + d1), r * 0.11f, Color(0xFFE5787E).copy(alpha = 0.88f))
            drawMiniHeart(Offset(cx - r * 0.88f, cy - r * 0.34f + d2), r * 0.08f, Color(0xFFE5787E).copy(alpha = 0.65f))
        }
        ParticleStyle.SPARKLES -> {
            drawSparkle(Offset(cx + r * 0.88f, cy - r * 0.56f), r * 0.11f * s, VaaniColors.Bone.copy(alpha = 0.90f))
            drawSparkle(Offset(cx - r * 0.86f, cy - r * 0.38f), r * 0.08f * s, VaaniColors.DustyRed.copy(alpha = 0.82f))
        }
        ParticleStyle.PETALS -> {
            val p1 = Offset(cx + r * 0.84f + sin(phase) * 6f, cy - r * 0.6f + ((phase / (2f * PI.toFloat())) * r * 1.15f))
            val p2 = Offset(cx - r * 0.82f - sin(phase + 1.5f) * 5f, cy - r * 0.45f + (((phase + 3f) % (2f * PI.toFloat())) / (2f * PI.toFloat()) * r * 1.0f))
            drawCircle(Color(0xFFF2A7BF).copy(alpha = 0.85f), r * 0.065f, p1)
            drawCircle(Color(0xFFF7CBD9).copy(alpha = 0.72f), r * 0.048f, p2)
        }
        ParticleStyle.AUTO -> when (emotion) {
            AvatarEmotion.SHY, AvatarEmotion.LOVE -> {
                drawMiniHeart(Offset(cx + r * 0.86f, cy - r * 0.58f + d1), r * 0.11f, Color(0xFFE5787E).copy(alpha = 0.88f))
                drawMiniHeart(Offset(cx - r * 0.88f, cy - r * 0.34f + d2), r * 0.08f, Color(0xFFE5787E).copy(alpha = 0.65f))
            }
            AvatarEmotion.LAUGH, AvatarEmotion.HAPPY -> {
                drawSparkle(Offset(cx + r * 0.88f, cy - r * 0.56f), r * 0.11f * s, VaaniColors.Bone.copy(alpha = 0.90f))
                drawSparkle(Offset(cx - r * 0.86f, cy - r * 0.38f), r * 0.08f * s, VaaniColors.Ochre.copy(alpha = 0.80f))
            }
            AvatarEmotion.THINKING -> {
                for (i in 0..2) {
                    val lift = sin(phase * 2f + i * 0.9f) * 4f
                    drawCircle(
                        color = VaaniColors.Ochre.copy(alpha = 0.45f + i * 0.22f),
                        radius = (3f + i * 1.4f).dp.toPx(),
                        center = Offset(cx + r * (0.62f + i * 0.17f), cy - r * (0.76f + i * 0.08f) + lift)
                    )
                }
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
