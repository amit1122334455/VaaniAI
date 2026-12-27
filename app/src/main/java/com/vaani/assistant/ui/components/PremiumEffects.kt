package com.vaani.assistant.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaani.assistant.ui.theme.VaaniColors

/**
 * Tactile spring press-scale micro-interaction with subtle haptic feedback.
 */
fun Modifier.springClickable(
    scaleDown: Float = 0.955f,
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
 * Apple / Notion Studio elevated card surface: soft ambient shadow on Light,
 * crisp 1dp translucent glass sheen on Dark.
 */
fun Modifier.studioCard(
    cornerRadius: Dp = 20.dp,
    elevation: Dp = 10.dp,
    surfaceColor: Color? = null,
    borderColor: Color? = null
): Modifier = composed {
    val shape = RoundedCornerShape(cornerRadius)
    val bg = surfaceColor ?: VaaniColors.Surface
    val border = borderColor ?: VaaniColors.BorderSubtle
    val shadowAmt = if (VaaniColors.IsLight) elevation else elevation * 0.6f
    this
        .shadow(
            elevation = shadowAmt,
            shape = shape,
            ambientColor = VaaniColors.CardShadow,
            spotColor = VaaniColors.CardShadow,
            clip = false
        )
        .clip(shape)
        .background(bg)
        .border(1.dp, border, shape)
}

/**
 * Soft studio inset pill container (Apple segmented control well).
 */
@Composable
fun StudioSegmentedBar(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 42.dp
) {
    val haptic = LocalHapticFeedback.current
    val count = items.size.coerceAtLeast(1)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(14.dp))
            .background(VaaniColors.SurfaceElevated)
            .border(1.dp, VaaniColors.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / count
        val indicatorOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex.coerceIn(0, count - 1),
            animationSpec = spring(
                dampingRatio = 0.80f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "seg_slide"
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = if (VaaniColors.IsLight) 5.dp else 2.dp,
                    shape = RoundedCornerShape(10.dp),
                    ambientColor = VaaniColors.CardShadow,
                    spotColor = VaaniColors.CardShadow
                )
                .clip(RoundedCornerShape(10.dp))
                .background(VaaniColors.Surface)
                .border(0.75.dp, VaaniColors.BorderSubtle, RoundedCornerShape(10.dp))
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            items.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (selected) VaaniColors.Bone else VaaniColors.Muted,
                    animationSpec = tween(180),
                    label = "seg_text"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!selected) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.sp
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Clean editorial section heading with optional pill badge on the right.
 */
@Composable
fun StudioSectionHeader(
    title: String,
    badge: String? = null,
    badgeTint: Color = VaaniColors.DustyRed,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.05.sp
            ),
            color = VaaniColors.Muted
        )
        if (badge != null) {
            StudioBadge(text = badge, tint = badgeTint)
        }
    }
}

@Composable
fun StudioBadge(
    text: String,
    tint: Color = VaaniColors.DustyRed,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = if (VaaniColors.IsLight) 0.12f else 0.18f))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                letterSpacing = 0.4.sp
            ),
            color = tint
        )
    }
}

@Composable
fun StudioInsetDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(0.8.dp)
            .background(VaaniColors.BorderSubtle)
    )
}

/**
 * Crisp Soundwave Halo Orb brand mark rendered procedurally in Compose,
 * matching the launcher icon across headers and Welcome onboarding.
 */
@Composable
fun StudioBrandMark(
    size: Dp = 32.dp,
    accent: Color = VaaniColors.DustyRed,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = if (VaaniColors.IsLight) 6.dp else 4.dp,
                shape = RoundedCornerShape(size * 0.30f),
                ambientColor = accent.copy(alpha = 0.25f),
                spotColor = accent.copy(alpha = 0.30f)
            )
            .clip(RoundedCornerShape(size * 0.30f))
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF1F2840), Color(0xFF0E1118))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.84f)) {
            val c = Offset(this.size.width / 2f, this.size.height / 2f)
            val r = this.size.minDimension / 2f

            // Outer delicate halo ring
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = r * 0.88f,
                center = c,
                style = Stroke(width = r * 0.06f)
            )
            // Soft coral inner bloom
            drawCircle(
                color = accent.copy(alpha = 0.34f),
                radius = r * 0.56f,
                center = c
            )
            // Symmetrical soundwave brackets
            val waveStroke = Stroke(width = r * 0.13f, cap = StrokeCap.Round)
            val arcTop = c.y - r * 0.42f
            val arcH = r * 0.84f
            drawArc(
                color = accent,
                startAngle = 140f,
                sweepAngle = 80f,
                useCenter = false,
                topLeft = Offset(c.x - r * 0.72f, arcTop),
                size = androidx.compose.ui.geometry.Size(r * 0.56f, arcH),
                style = waveStroke
            )
            drawArc(
                color = accent,
                startAngle = -40f,
                sweepAngle = 80f,
                useCenter = false,
                topLeft = Offset(c.x + r * 0.16f, arcTop),
                size = androidx.compose.ui.geometry.Size(r * 0.56f, arcH),
                style = waveStroke
            )
            // Pearl ring + luminous coral studio core
            drawCircle(color = Color(0xFFF8F7F4), radius = r * 0.44f, center = c)
            drawCircle(color = accent, radius = r * 0.31f, center = c)
            // Crisp 5-bar symmetrical AI acoustic waveform
            val barW = r * 0.068f
            val offsets = floatArrayOf(-0.20f, -0.10f, 0f, 0.10f, 0.20f)
            val heights = floatArrayOf(0.06f, 0.12f, 0.18f, 0.12f, 0.06f)
            for (idx in offsets.indices) {
                drawLine(
                    color = Color.White,
                    start = Offset(c.x + r * offsets[idx], c.y - r * heights[idx]),
                    end = Offset(c.x + r * offsets[idx], c.y + r * heights[idx]),
                    strokeWidth = barW,
                    cap = StrokeCap.Round
                )
            }
            // Delicate liquid-glass top-left specular arc
            drawArc(
                color = Color.White.copy(alpha = 0.85f),
                startAngle = 212f,
                sweepAngle = 52f,
                useCenter = false,
                topLeft = Offset(c.x - r * 0.25f, c.y - r * 0.25f),
                size = androidx.compose.ui.geometry.Size(r * 0.50f, r * 0.50f),
                style = Stroke(width = r * 0.055f, cap = StrokeCap.Round)
            )
        }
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
        colors = listOf(VaaniColors.Bone, VaaniColors.Bone, VaaniColors.DustyRed)
    )
    Text(
        text = text,
        style = style.copy(brush = brush, fontWeight = FontWeight.Bold),
        modifier = modifier
    )
}
