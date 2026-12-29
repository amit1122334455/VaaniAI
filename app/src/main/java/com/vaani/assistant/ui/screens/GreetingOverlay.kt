package com.vaani.assistant.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * v18.0 Pure Typographic Re-Open Greeting (ZERO avatar photo, ZERO emoji).
 * Masked kinetic slide-up + velvet shimmer headline + hairline progress rule.
 * Shown on cold launches after initial setup; tap anywhere to enter immediately.
 */
@Composable
fun GreetingSplashOverlay(
    visible: Boolean,
    assistantName: String,
    userName: String,
    onDismiss: () -> Unit
) {
    val reveal = remember { Animatable(0f) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            reveal.snapTo(0f)
            progress.snapTo(0f)
            launch {
                reveal.animateTo(1f, animationSpec = tween(durationMillis = 820, easing = FastOutSlowInEasing))
            }
            launch {
                progress.animateTo(1f, animationSpec = tween(durationMillis = 2350, easing = LinearEasing))
            }
            delay(2400L)
            onDismiss()
        }
    }

    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val (eyebrow, headline, subline) = remember(hour, userName) {
        val greetWord = when (hour) {
            in 4..11 -> "GOOD MORNING"
            in 12..16 -> "GOOD AFTERNOON"
            in 17..21 -> "GOOD EVENING"
            else -> "GOOD NIGHT"
        }
        val main = if (userName.isNotBlank()) "Hello, $userName." else "Namaste."
        val sub = when (hour) {
            in 4..11 -> "Ready when you are."
            in 12..16 -> "Let's get things done."
            in 17..21 -> "Welcome back."
            else -> "Quiet mode standing by."
        }
        Triple(greetWord, main, sub)
    }

    val inf = rememberInfiniteTransition(label = "type_shimmer")
    val shimmerX by inf.animateFloat(
        initialValue = -300f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmer_x"
    )
    val dotPulse by inf.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dot_pulse"
    )

    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFF7F4EE),
            Color(0xFFF7F4EE),
            Color(0xFFFF6D4A),
            Color(0xFFFFC1A6),
            Color(0xFFF7F4EE)
        ),
        start = Offset(shimmerX - 240f, 0f),
        end = Offset(shimmerX + 240f, 180f)
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(420))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF1A1416), Color(0xFF070709)),
                        center = Offset(540f, 760f),
                        radius = 1200f
                    )
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.graphicsLayer {
                        alpha = reveal.value
                        translationY = (1f - reveal.value) * 26f
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .graphicsLayer { alpha = dotPulse }
                            .clip(CircleShape)
                            .background(Color(0xFFFF5A36))
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = eyebrow,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 3.2.sp
                        ),
                        color = Color(0xFFA09B93)
                    )
                }

                Spacer(Modifier.height(18.dp))

                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 42.sp,
                        lineHeight = 46.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-1.6).sp,
                        brush = shimmerBrush
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.graphicsLayer {
                        alpha = reveal.value
                        translationY = (1f - reveal.value) * 44f
                    }
                )

                Spacer(Modifier.height(14.dp))

                Text(
                    text = subline,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                        letterSpacing = 0.2.sp
                    ),
                    color = Color(0xFF8C877F),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.graphicsLayer {
                        val delayed = ((reveal.value - 0.25f) / 0.75f).coerceIn(0f, 1f)
                        alpha = delayed
                        translationY = (1f - delayed) * 24f
                    }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 48.dp, vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                            .clip(CircleShape)
                            .background(Color(0xFFFF5A36))
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "${assistantName.uppercase()}  •  AMMUAICREATION",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        letterSpacing = 2.0.sp
                    ),
                    color = Color(0xFF7D7870)
                )
            }
        }
    }
}
