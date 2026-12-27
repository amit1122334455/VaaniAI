package com.vaani.assistant.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Text
import com.vaani.assistant.ui.theme.VaaniColors

/**
 * Tactile spring press-scale micro-interaction with subtle haptic feedback.
 * Gives every button, chip, and card a silky flagship feel at 120fps.
 */
fun Modifier.springClickable(
    scaleDown: Float = 0.94f,
    enableHaptic: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) scaleDown else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "spring_press"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null
        ) {
            if (enableHaptic) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
}

/**
 * Subtle editorial gradient title text synced to the active Light/Dark theme.
 */
@Composable
fun PremiumAccentText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier
) {
    val brush = Brush.linearGradient(
        colors = listOf(VaaniColors.Bone, VaaniColors.DustyRed)
    )
    Text(
        text = text,
        style = style.copy(brush = brush, fontWeight = FontWeight.SemiBold),
        modifier = modifier
    )
}
