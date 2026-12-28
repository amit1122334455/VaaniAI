package com.vaani.assistant.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaani.assistant.R
import com.vaani.assistant.data.model.BubbleStyle
import com.vaani.assistant.ui.theme.VaaniColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Live 60fps floating bubble customizer preview stage inside Studio → Look.
 * Shows the exact selected BubbleStyle animating over a sleek miniature screen backdrop
 * so the user immediately sees every change live before leaving Studio.
 */
@Composable
fun BubbleStyleLivePreview(
    style: BubbleStyle,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "bubble_preview")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bp_phase"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bp_pulse"
    )

    val accent = VaaniColors.DustyRed

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(106.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    colors = if (VaaniColors.IsLight) {
                        listOf(Color(0xFF231B33), Color(0xFF151221), Color(0xFF2B2140))
                    } else {
                        listOf(Color(0xFF0A0910), Color(0xFF161322), Color(0xFF0F0E18))
                    }
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // Subtle fake app skeleton lines behind floating overlay so context feels real
        Column(
            modifier = Modifier.align(Alignment.CenterStart).fillMaxWidth(0.56f),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF4ADE80)))
                Text(
                    "LIVE PREVIEW",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.0.sp
                    ),
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
            Text(
                style.label,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                color = Color.White
            )
            Text(
                when (style) {
                    BubbleStyle.LIQUID_ORB -> "Obsidian orb with live audio bars"
                    BubbleStyle.AURORA_RING -> "Glowing glass ring around edge"
                    BubbleStyle.STEALTH_DOT -> "Ultra-minimal glowing pearl dot"
                    BubbleStyle.PRISM_PILL -> "Compact pill with live waveform"
                    BubbleStyle.MINI_AVATAR -> "Bhumika portrait floating live"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = Color.White.copy(alpha = 0.56f)
            )
        }

        // Right-aligned live animated bubble replica
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp)
                .size(width = 88.dp, height = 74.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = style,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "bubble_switch"
            ) { activeStyle ->
                when (activeStyle) {
                    BubbleStyle.MINI_AVATAR -> {
                        Box(
                            modifier = Modifier
                                .size(58.dp + (pulse * 2.5f).dp)
                                .shadow(12.dp, CircleShape, ambientColor = accent, spotColor = accent)
                                .clip(CircleShape)
                                .border(2.2.dp, Brush.sweepGradient(listOf(accent, Color(0xFFF0B3D1), accent)), CircleShape)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.vaani_base),
                                contentDescription = "Mini Avatar Preview",
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    BubbleStyle.PRISM_PILL -> {
                        Row(
                            modifier = Modifier
                                .width(78.dp)
                                .height(36.dp)
                                .shadow(10.dp, CircleShape, ambientColor = accent, spotColor = accent)
                                .clip(CircleShape)
                                .background(Color(0xFF14111D).copy(alpha = 0.94f))
                                .border(1.4.dp, Brush.horizontalGradient(listOf(accent, Color(0xFFD8B4FE))), CircleShape)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF4ADE80)))
                            Spacer(Modifier.width(8.dp))
                            Canvas(modifier = Modifier.width(34.dp).height(18.dp)) {
                                val barW = 3.dp.toPx()
                                val gap = 4.dp.toPx()
                                for (i in 0..4) {
                                    val hFactor = 0.35f + 0.65f * ((sin((phase * 2.2f + i * 0.9f).toDouble()).toFloat() + 1f) * 0.5f)
                                    val barH = size.height * hFactor
                                    drawRoundRect(
                                        color = if (i % 2 == 0) accent else Color(0xFFE9D5FF),
                                        topLeft = Offset(i * (barW + gap), (size.height - barH) / 2f),
                                        size = Size(barW, barH),
                                        cornerRadius = CornerRadius(barW, barW)
                                    )
                                }
                            }
                        }
                    }
                    BubbleStyle.STEALTH_DOT -> {
                        Canvas(modifier = Modifier.size(56.dp)) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val glowR = 14.dp.toPx() + pulse * 8.dp.toPx()
                            drawCircle(
                                brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.55f), Color.Transparent)),
                                radius = glowR,
                                center = Offset(cx, cy)
                            )
                            drawCircle(color = Color(0xFF161221), radius = 12.dp.toPx(), center = Offset(cx, cy))
                            drawCircle(color = accent, radius = 6.dp.toPx() + pulse * 1.4.dp.toPx(), center = Offset(cx, cy))
                            drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 2.dp.toPx(), center = Offset(cx - 2.dp.toPx(), cy - 2.dp.toPx()))
                        }
                    }
                    BubbleStyle.AURORA_RING -> {
                        Canvas(modifier = Modifier.size(64.dp)) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val r = 24.dp.toPx()
                            drawCircle(
                                brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.30f + pulse * 0.14f), Color.Transparent)),
                                radius = r + 7.dp.toPx(),
                                center = Offset(cx, cy)
                            )
                            drawCircle(color = Color(0xFF13101B).copy(alpha = 0.90f), radius = r, center = Offset(cx, cy))
                            rotate(phase * (180f / PI.toFloat()), Offset(cx, cy)) {
                                drawCircle(
                                    brush = Brush.sweepGradient(listOf(accent, Color(0xFFF5A9CE), Color(0xFF818CF8), accent)),
                                    radius = r - 1.dp.toPx(),
                                    center = Offset(cx, cy),
                                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                            drawCircle(color = Color.White.copy(alpha = 0.9f), radius = 3.dp.toPx() + pulse * 1.2.dp.toPx(), center = Offset(cx, cy))
                        }
                    }
                    BubbleStyle.LIQUID_ORB -> {
                        Canvas(modifier = Modifier.size(64.dp)) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val r = 25.dp.toPx()
                            drawCircle(
                                brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.32f), Color.Transparent)),
                                radius = r + 6.dp.toPx() + pulse * 3.dp.toPx(),
                                center = Offset(cx, cy)
                            )
                            drawCircle(
                                brush = Brush.radialGradient(listOf(Color(0xFF231B36), Color(0xFF0E0C15))),
                                radius = r,
                                center = Offset(cx, cy)
                            )
                            rotate(phase * 57.3f, Offset(cx, cy)) {
                                drawArc(
                                    brush = Brush.sweepGradient(listOf(Color.Transparent, accent, Color(0xFFE9D5FF), Color.Transparent)),
                                    startAngle = 0f,
                                    sweepAngle = 210f,
                                    useCenter = false,
                                    topLeft = Offset(cx - r, cy - r),
                                    size = Size(r * 2f, r * 2f),
                                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                            val barW = 2.8.dp.toPx()
                            val gap = 3.2.dp.toPx()
                            val startX = cx - (5 * barW + 4 * gap) / 2f
                            for (i in 0..4) {
                                val hFactor = 0.25f + 0.75f * ((sin((phase * 2.1f + i * 0.85f).toDouble()).toFloat() + 1f) * 0.5f)
                                val barH = 18.dp.toPx() * hFactor
                                drawRoundRect(
                                    color = if (i == 2) accent else Color.White.copy(alpha = 0.90f),
                                    topLeft = Offset(startX + i * (barW + gap), cy - barH / 2f),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(barW, barW)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
