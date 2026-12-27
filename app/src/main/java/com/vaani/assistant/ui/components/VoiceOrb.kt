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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vaani.assistant.data.model.VoicePhase
import com.vaani.assistant.ui.theme.VaaniColors

@Composable
fun VoiceOrb(
    phase: VoicePhase,
    rmsLevel: Float,
    size: Dp = 64.dp,
    onClick: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "orb")
    val pulse by infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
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
        VoicePhase.IDLE -> VaaniColors.Border
    }

    val coreBg = when (phase) {
        VoicePhase.LISTENING -> VaaniColors.DustyRed
        VoicePhase.THINKING -> VaaniColors.SurfaceElevated
        VoicePhase.SPEAKING -> VaaniColors.Sage
        VoicePhase.IDLE -> VaaniColors.Bone
    }

    val iconTint = when (phase) {
        VoicePhase.LISTENING -> VaaniColors.Bone
        VoicePhase.THINKING -> VaaniColors.Ochre
        VoicePhase.SPEAKING -> VaaniColors.Background
        VoicePhase.IDLE -> VaaniColors.Background
    }

    val ringScale = when (phase) {
        VoicePhase.LISTENING -> 1.06f + smoothRms * 0.34f
        VoicePhase.THINKING -> pulse
        VoicePhase.SPEAKING -> 1.05f + (pulse - 1f) * 0.6f
        VoicePhase.IDLE -> 1f
    }

    Box(
        modifier = Modifier
            .size(size * 1.42f)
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
                    .size(size * 1.08f)
                    .scale(ringScale)
                    .clip(CircleShape)
                    .background(ringColor.copy(alpha = 0.16f))
                    .border(1.dp, ringColor.copy(alpha = 0.55f), CircleShape)
            )
        }

        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(coreBg)
                .border(
                    width = 1.dp,
                    color = if (phase == VoicePhase.IDLE) VaaniColors.Border else Color.Transparent,
                    shape = CircleShape
                ),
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
                modifier = Modifier.size(size * 0.42f)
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
