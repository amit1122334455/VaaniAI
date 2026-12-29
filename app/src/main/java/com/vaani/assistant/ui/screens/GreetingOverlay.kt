package com.vaani.assistant.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaani.assistant.R
import com.vaani.assistant.ui.components.StudioBrandMark
import com.vaani.assistant.ui.theme.VaaniColors
import kotlinx.coroutines.delay
import java.util.Calendar

/**
 * Unmissable 2-phase cinematic opening intro (v17.1):
 *   Phase 0 (0.0s -> 1.15s): Matte Atelier brand sting ("b." monogram + BHUMIKA + AMMUCREATION)
 *   Phase 1 (1.15s -> 3.25s): Circular portrait + pulsing coral ring + waving hand + time-aware greeting
 *   Tap anywhere to skip instantly into the app.
 */
@Composable
fun GreetingSplashOverlay(
    visible: Boolean,
    assistantName: String,
    userName: String,
    onDismiss: () -> Unit
) {
    var phase by remember { mutableIntStateOf(0) } // 0 = Brand Intro, 1 = Greeting Hello
    val progress = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (visible) {
            phase = 0
            progress.snapTo(0f)
            // Start smooth progress bar in parallel while advancing phases deterministically
            delay(1150L)
            phase = 1
            delay(2150L)
            onDismiss()
        }
    }
    LaunchedEffect(visible) {
        if (visible) {
            progress.animateTo(1f, animationSpec = tween(durationMillis = 3250, easing = LinearEasing))
        }
    }

    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val (greeting, subline) = remember(hour, userName) {
        val namePart = if (userName.isNotBlank()) ", $userName" else ""
        when (hour) {
            in 4..11 -> "Good Morning$namePart" to "Namaste! Aaj kya help karoon?"
            in 12..16 -> "Good Afternoon$namePart" to "Hello! Boliye, main taiyaar hoon."
            in 17..21 -> "Good Evening$namePart" to "Welcome back! Kaise ho?"
            else -> "Good Night$namePart" to "Hello! Koi kaam ho to batao."
        }
    }

    val logoScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.92f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "intro_logo_scale"
    )
    val inf = rememberInfiniteTransition(label = "intro_loop")
    val waveDeg by inf.animateFloat(
        initialValue = -16f,
        targetValue = 20f,
        animationSpec = infiniteRepeatable(tween(400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "wave"
    )
    val ringScale by inf.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(tween(1050, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "ring"
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(420))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF09090B)) // Deep cinematic matte obsidian intro stage
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            AnimatedContent(
                targetState = phase,
                transitionSpec = {
                    (fadeIn(tween(360)) + scaleIn(initialScale = 0.92f, animationSpec = tween(360)))
                        .togetherWith(fadeOut(tween(260)))
                },
                label = "intro_phase",
                modifier = Modifier.fillMaxSize()
            ) { currentPhase ->
                if (currentPhase == 0) {
                    // ─── Phase 0: Minimal Luxury Studio Brand Sting ─────────
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(116.dp)
                                    .graphicsLayer {
                                        scaleX = ringScale
                                        scaleY = ringScale
                                        alpha = (1.22f - ringScale).coerceIn(0.10f, 0.42f)
                                    }
                                    .clip(RoundedCornerShape(34.dp))
                                    .border(1.4.dp, VaaniColors.DustyRed, RoundedCornerShape(34.dp))
                            )
                            StudioBrandMark(
                                size = 84.dp,
                                accent = VaaniColors.DustyRed,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = logoScale
                                    scaleY = logoScale
                                }
                            )
                        }
                        Spacer(Modifier.height(26.dp))
                        Text(
                            text = assistantName.uppercase(),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 6.sp
                            ),
                            color = Color(0xFFF5F2EB)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "STUDIO VOICE COMPANION",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 2.4.sp
                            ),
                            color = Color(0xFF938E86)
                        )
                    }
                } else {
                    // ─── Phase 1: Personalized Time-Aware Greeting & Wave ───
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(152.dp)
                                    .graphicsLayer {
                                        scaleX = ringScale
                                        scaleY = ringScale
                                        alpha = (1.20f - ringScale).coerceIn(0.14f, 0.48f)
                                    }
                                    .clip(CircleShape)
                                    .border(2.dp, VaaniColors.DustyRed, CircleShape)
                            )
                            Image(
                                painter = painterResource(id = R.drawable.vaani_happy),
                                contentDescription = assistantName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(126.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF8F4F1))
                                    .border(2.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            )
                        }
                        Spacer(Modifier.height(24.dp))
                        Text(
                            text = "👋",
                            fontSize = 32.sp,
                            modifier = Modifier.graphicsLayer { rotationZ = waveDeg }
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = greeting,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.7).sp
                            ),
                            color = Color(0xFFF5F2EB),
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = subline,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color(0xFF938E86),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Bottom subtle progress bar + creator credit + skip hint
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 40.dp, vertical = 42.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                            .clip(CircleShape)
                            .background(VaaniColors.DustyRed)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "MADE WITH AMMUCREATION",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        letterSpacing = 1.8.sp
                    ),
                    color = Color(0xFF938E86).copy(alpha = 0.78f)
                )
            }
        }
    }
}
