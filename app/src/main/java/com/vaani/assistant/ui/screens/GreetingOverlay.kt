package com.vaani.assistant.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.vaani.assistant.ui.theme.VaaniColors
import kotlinx.coroutines.delay
import java.util.Calendar

/**
 * Smooth, lightweight opening greeting animation ("Good morning/afternoon/evening" + waving hello).
 * Auto-dismisses after ~2.1s and can be tapped anytime to jump straight in.
 */
@Composable
fun GreetingSplashOverlay(
    visible: Boolean,
    assistantName: String,
    userName: String,
    onDismiss: () -> Unit
) {
    var entered by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (visible) {
            entered = true
            delay(2100L)
            onDismiss()
        }
    }

    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val (greeting, subline) = remember(hour, userName, assistantName) {
        val namePart = if (userName.isNotBlank()) ", $userName" else ""
        when (hour) {
            in 4..11 -> "Good Morning$namePart" to "Namaste! Aaj kya help karoon?"
            in 12..16 -> "Good Afternoon$namePart" to "Hello! Boliye, main taiyaar hoon."
            in 17..21 -> "Good Evening$namePart" to "Welcome back! Kaise ho?"
            else -> "Good Night$namePart" to "Hello! Koi kaam ho to batao."
        }
    }

    val portraitScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.84f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "greet_scale"
    )
    val inf = rememberInfiniteTransition(label = "greet_wave")
    val waveDeg by inf.animateFloat(
        initialValue = -14f,
        targetValue = 18f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "wave"
    )
    val ringScale by inf.animateFloat(
        initialValue = 1f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "ring"
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(240)),
        exit = fadeOut(tween(340))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(VaaniColors.Background.copy(alpha = 0.96f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(horizontal = 32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .graphicsLayer {
                                scaleX = ringScale
                                scaleY = ringScale
                                alpha = (1.18f - ringScale).coerceIn(0.12f, 0.45f)
                            }
                            .clip(CircleShape)
                            .border(2.dp, VaaniColors.DustyRed, CircleShape)
                    )
                    Image(
                        painter = painterResource(id = R.drawable.vaani_happy),
                        contentDescription = assistantName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(118.dp)
                            .graphicsLayer {
                                scaleX = portraitScale
                                scaleY = portraitScale
                            }
                            .clip(CircleShape)
                            .background(Color(0xFFF8F4F1))
                            .border(2.dp, VaaniColors.BorderSubtle, CircleShape)
                    )
                }

                Spacer(Modifier.height(22.dp))

                Text(
                    text = "👋",
                    fontSize = 30.sp,
                    modifier = Modifier.graphicsLayer { rotationZ = waveDeg }
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = greeting,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 27.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.7).sp
                    ),
                    color = VaaniColors.Bone,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subline,
                    style = MaterialTheme.typography.bodyLarge,
                    color = VaaniColors.Muted,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(28.dp))

                Text(
                    text = "MADE WITH AMMUCREATION",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        letterSpacing = 1.6.sp
                    ),
                    color = VaaniColors.Muted.copy(alpha = 0.65f)
                )
            }
        }
    }
}
