package com.vaani.assistant.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vaani.assistant.data.model.VoicePhase
import com.vaani.assistant.ui.theme.VaaniColors

@Composable
fun VoiceOrb(
    phase: VoicePhase,
    rmsLevel: Float,
    size: Dp = 48.dp,
    onClick: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "orb")
    val pulse by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(880, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )
    val smoothRms by animateFloatAsState(
        targetValue = rmsLevel.coerceIn(0f, 1f),
        animationSpec = tween(110),
        label = "rms"
    )

    val ringColor = when (phase) {
        VoicePhase.LISTENING -> VaaniColors.DustyRed
        VoicePhase.THINKING -> VaaniColors.Ochre
        VoicePhase.SPEAKING -> VaaniColors.Sage
        VoicePhase.IDLE -> VaaniColors.DustyRed
    }

    val coreBrush = when (phase) {
        VoicePhase.LISTENING -> Brush.linearGradient(listOf(VaaniColors.DustyRed, VaaniColors.DustyRed.copy(alpha = 0.85f)))
        VoicePhase.THINKING -> Brush.linearGradient(listOf(VaaniColors.Ochre, VaaniColors.Ochre.copy(alpha = 0.85f)))
        VoicePhase.SPEAKING -> Brush.linearGradient(listOf(VaaniColors.Sage, VaaniColors.Sage.copy(alpha = 0.85f)))
        VoicePhase.IDLE -> Brush.linearGradient(listOf(VaaniColors.Bone, VaaniColors.Bone.copy(alpha = 0.88f)))
    }

    val iconTint = when (phase) {
        VoicePhase.IDLE -> if (VaaniColors.IsLight) Color.White else VaaniColors.Background
        else -> Color.White
    }

    val ringScale = when (phase) {
        VoicePhase.LISTENING -> 1.06f + smoothRms * 0.34f
        VoicePhase.THINKING -> pulse
        VoicePhase.SPEAKING -> 1.05f + (pulse - 1f) * 0.55f
        VoicePhase.IDLE -> 1f
    }

    Box(
        modifier = Modifier
            .size(size)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (phase != VoicePhase.IDLE) {
            Box(
                modifier = Modifier
                    .size(size * 1.16f)
                    .scale(ringScale)
                    .clip(CircleShape)
                    .background(ringColor.copy(alpha = 0.22f))
                    .border(1.2.dp, ringColor.copy(alpha = 0.55f), CircleShape)
            )
        }

        Box(
            modifier = Modifier
                .size(size)
                .shadow(
                    elevation = 6.dp,
                    shape = CircleShape,
                    ambientColor = ringColor.copy(alpha = 0.25f),
                    spotColor = ringColor.copy(alpha = 0.30f)
                )
                .clip(CircleShape)
                .background(coreBrush),
            contentAlignment = Alignment.Center
        ) {
            val icon = when (phase) {
                VoicePhase.LISTENING -> Icons.Rounded.Stop
                VoicePhase.THINKING -> Icons.Rounded.GraphicEq
                VoicePhase.SPEAKING -> Icons.Rounded.Stop
                VoicePhase.IDLE -> Icons.Rounded.Mic
            }
            Icon(
                imageVector = icon,
                contentDescription = "Voice action",
                tint = iconTint,
                modifier = Modifier.size(size * 0.44f)
            )
        }
    }
}

@Composable
fun MiniWaveBars(
    rmsLevel: Float,
    color: Color = VaaniColors.DustyRed,
    modifier: Modifier = Modifier
) {
    val heights = listOf(0.45f, 0.85f, 1.0f, 0.72f, 0.4f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        heights.forEach { factor ->
            val h = (6f + 16f * (rmsLevel.coerceIn(0.15f, 1f)) * factor).dp
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(h)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}
