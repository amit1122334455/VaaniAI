package com.vaani.assistant.ui.screens

import android.Manifest
import android.os.Build
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaani.assistant.data.model.AppThemeId
import com.vaani.assistant.data.model.BackgroundStyle
import com.vaani.assistant.data.model.CharacterId
import com.vaani.assistant.ui.components.springClickable
import com.vaani.assistant.ui.theme.VaaniColors

/**
 * v18.0 First-Launch 4-Step Guided Setup Wizard.
 *   Step 0: Pure kinetic typography welcome (ZERO avatar photo, shimmer display text)
 *   Step 1: Capabilities walkthrough (voice speed, A-to-Z phone control, privacy)
 *   Step 2: Personalize (name for future greetings + Atelier Noir/Paper + companion)
 *   Step 3: Essential permissions & Launch
 */
@Composable
fun WelcomeOverlay(
    selectedCharacter: CharacterId,
    selectedTheme: AppThemeId,
    backgroundStyle: BackgroundStyle,
    userName: String = "",
    onUserNameChange: (String) -> Unit = {},
    onSelectCharacter: (CharacterId) -> Unit,
    onSelectTheme: (AppThemeId) -> Unit,
    onRequestPermissions: (Array<String>) -> Unit,
    onStart: () -> Unit
) {
    var step by remember { mutableIntStateOf(0) } // 0..3
    var nameDraft by remember(userName) { mutableStateOf(userName) }
    var permsRequested by remember { mutableStateOf(false) }

    val inf = rememberInfiniteTransition(label = "wiz_shimmer")
    val shimmerX by inf.animateFloat(
        initialValue = -260f,
        targetValue = 980f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmer"
    )
    val pulse by inf.animateFloat(
        initialValue = 0.5f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "pulse"
    )

    val isLight = VaaniColors.IsLight
    val bgTop = if (isLight) Color(0xFFF6F4EF) else Color(0xFF141114)
    val bgBottom = VaaniColors.Background
    val primaryInk = VaaniColors.Bone
    val accent = VaaniColors.DustyRed

    val displayBrush = Brush.linearGradient(
        colors = listOf(
            primaryInk,
            primaryInk,
            accent,
            if (isLight) Color(0xFFFFA58C) else Color(0xFFFFC1A6),
            primaryInk
        ),
        start = Offset(shimmerX - 220f, 0f),
        end = Offset(shimmerX + 260f, 200f)
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(colors = listOf(bgTop, bgBottom, bgBottom))
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 18.dp)
        ) {
            // Top Progress Bar & Skip / Back
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (step > 0) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(VaaniColors.SurfaceElevated)
                            .border(0.8.dp, VaaniColors.BorderSubtle, CircleShape)
                            .springClickable { step-- },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = primaryInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.size(36.dp))
                }

                // 4 Crisp Step Segments
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(4) { idx ->
                        val active = idx <= step
                        val frac by animateFloatAsState(
                            targetValue = if (active) 1f else 0f,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "prog_$idx"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(VaaniColors.BorderSubtle)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(frac)
                                    .clip(CircleShape)
                                    .background(if (idx == step) accent else primaryInk.copy(alpha = 0.72f))
                            )
                        }
                    }
                }

                if (step < 3) {
                    Text(
                        text = "Skip",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = VaaniColors.Muted,
                        modifier = Modifier
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (nameDraft.isNotBlank()) onUserNameChange(nameDraft.trim())
                                onStart()
                            }
                            .padding(horizontal = 6.dp, vertical = 8.dp)
                    )
                } else {
                    Spacer(Modifier.width(36.dp))
                }
            }

            // Step Body (Animated horizontal glide)
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val forward = targetState >= initialState
                    (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) {
                        if (forward) it / 5 else -it / 5
                    } + fadeIn(tween(260)))
                        .togetherWith(
                            slideOutHorizontally(tween(220)) {
                                if (forward) -it / 8 else it / 8
                            } + fadeOut(tween(180))
                        )
                },
                label = "wizard_step",
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { current ->
                when (current) {
                    0 -> StepWelcomeText(displayBrush = displayBrush, pulse = pulse)
                    1 -> StepCapabilities(accent = accent)
                    2 -> StepPersonalize(
                        nameDraft = nameDraft,
                        onNameChange = {
                            nameDraft = it
                            onUserNameChange(it.trim())
                        },
                        selectedTheme = selectedTheme,
                        onSelectTheme = onSelectTheme,
                        selectedCharacter = selectedCharacter,
                        onSelectCharacter = onSelectCharacter,
                        accent = accent
                    )
                    else -> StepPermissions(
                        permsRequested = permsRequested,
                        onAllowEssentials = {
                            permsRequested = true
                            val req = buildList {
                                add(Manifest.permission.RECORD_AUDIO)
                                add(Manifest.permission.READ_CONTACTS)
                                add(Manifest.permission.CALL_PHONE)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    add(Manifest.permission.ANSWER_PHONE_CALLS)
                                }
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    add(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }.toTypedArray()
                            onRequestPermissions(req)
                        },
                        accent = accent
                    )
                }
            }

            // Bottom Action Bar
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val ctaLabel = when (step) {
                    0 -> "Get Started"
                    3 -> "Enter Bhumika"
                    else -> "Next"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .clip(CircleShape)
                        .background(if (step == 3) accent else primaryInk)
                        .springClickable {
                            if (step < 3) {
                                if (step == 2 && nameDraft.isNotBlank()) {
                                    onUserNameChange(nameDraft.trim())
                                }
                                step++
                            } else {
                                if (nameDraft.isNotBlank()) onUserNameChange(nameDraft.trim())
                                onStart()
                            }
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val ctaInk = if (step == 3) Color.White else VaaniColors.Background
                    Text(
                        text = ctaLabel,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.1.sp
                        ),
                        color = ctaInk
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = ctaInk,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "MADE WITH AMMUAICREATION",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        letterSpacing = 2.0.sp
                    ),
                    color = VaaniColors.Muted.copy(alpha = 0.72f)
                )
            }
        }
    }
}

@Composable
private fun StepWelcomeText(displayBrush: Brush, pulse: Float) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .graphicsLayer { alpha = pulse }
                    .clip(CircleShape)
                    .background(VaaniColors.DustyRed)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "STUDIO VOICE COMPANION",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.8.sp
                ),
                color = VaaniColors.Muted
            )
        }
        Spacer(Modifier.height(22.dp))
        Text(
            text = "Welcome",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 46.sp,
                lineHeight = 50.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.8).sp
            ),
            color = VaaniColors.Bone
        )
        Text(
            text = "to Bhumika.",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 46.sp,
                lineHeight = 50.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.8).sp,
                brush = displayBrush
            )
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Speak naturally in Hindi or English. Real-time calls, instant barge-in, and complete A-to-Z Android control — crafted to feel effortless.",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.5.sp,
                lineHeight = 23.sp
            ),
            color = VaaniColors.Muted
        )
    }
}

@Composable
private fun StepCapabilities(accent: Color) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "CAPABILITIES",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.4.sp),
            color = accent
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Built for speed.",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.2).sp
            ),
            color = VaaniColors.Bone
        )
        Spacer(Modifier.height(28.dp))
        CapabilityRow(
            index = "01",
            icon = Icons.Rounded.GraphicEq,
            title = "Real-Time Voice Calls",
            subtitle = "Zero-thinking Gemini Live streaming with instant mid-sentence interruption."
        )
        Spacer(Modifier.height(14.dp))
        CapabilityRow(
            index = "02",
            icon = Icons.Rounded.Bolt,
            title = "A-to-Z Phone Control",
            subtitle = "Open apps, read screens, scroll, set alarms, timers, brightness & torch."
        )
        Spacer(Modifier.height(14.dp))
        CapabilityRow(
            index = "03",
            icon = Icons.Rounded.Shield,
            title = "Private by Design",
            subtitle = "API keys stay locally on your phone. UPI, banking & passwords stay blocked."
        )
    }
}

@Composable
private fun CapabilityRow(
    index: String,
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(VaaniColors.Surface)
            .border(0.8.dp, VaaniColors.BorderSubtle, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(VaaniColors.SurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = VaaniColors.Bone, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = VaaniColors.Bone)
                Text(index, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp), color = VaaniColors.Muted)
            }
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 19.sp), color = VaaniColors.Muted)
        }
    }
}

@Composable
private fun StepPersonalize(
    nameDraft: String,
    onNameChange: (String) -> Unit,
    selectedTheme: AppThemeId,
    onSelectTheme: (AppThemeId) -> Unit,
    selectedCharacter: CharacterId,
    onSelectCharacter: (CharacterId) -> Unit,
    accent: Color
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "PERSONALIZE",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.4.sp),
            color = accent
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Make it yours.",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.2).sp
            ),
            color = VaaniColors.Bone
        )
        Spacer(Modifier.height(22.dp))

        Text("YOUR NAME", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp), color = VaaniColors.Muted)
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(VaaniColors.Surface)
                .border(0.8.dp, VaaniColors.BorderSubtle, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 15.dp)
        ) {
            if (nameDraft.isEmpty()) {
                Text("e.g. Amit (shown in opening greeting)", style = MaterialTheme.typography.bodyLarge, color = VaaniColors.Muted)
            }
            BasicTextField(
                value = nameDraft,
                onValueChange = onNameChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = VaaniColors.Bone, fontWeight = FontWeight.Medium),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(22.dp))
        Text("THEME", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp), color = VaaniColors.Muted)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                AppThemeId.ATELIER_NOIR to "Atelier Noir",
                AppThemeId.ATELIER_PAPER to "Atelier Paper"
            ).forEach { (id, label) ->
                val active = selectedTheme == id
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(id.bgHex))
                        .border(
                            width = if (active) 1.6.dp else 0.8.dp,
                            color = if (active) accent else VaaniColors.BorderSubtle,
                            shape = RoundedCornerShape(18.dp)
                        )
                        .springClickable { onSelectTheme(id) }
                        .padding(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Color(id.accentHex))
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color(id.primaryHex)
                    )
                }
            }
        }

        Spacer(Modifier.height(22.dp))
        Text("PERSONA", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp), color = VaaniColors.Muted)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CharacterId.entries.forEach { ch ->
                val active = ch == selectedCharacter
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (active) VaaniColors.Bone else VaaniColors.Surface)
                        .border(0.8.dp, if (active) VaaniColors.Bone else VaaniColors.BorderSubtle, CircleShape)
                        .springClickable { onSelectCharacter(ch) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ch.displayName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.sp
                        ),
                        color = if (active) VaaniColors.Background else VaaniColors.Bone
                    )
                }
            }
        }
    }
}

@Composable
private fun StepPermissions(
    permsRequested: Boolean,
    onAllowEssentials: () -> Unit,
    accent: Color
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "FINAL STEP",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.4.sp),
            color = accent
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Almost ready.",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.2).sp
            ),
            color = VaaniColors.Bone
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Grant mic, contacts, calls & notifications so Bhumika can respond and act right away. You can add Accessibility & Shizuku anytime in Studio → Access.",
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 22.sp),
            color = VaaniColors.Muted
        )
        Spacer(Modifier.height(24.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(if (permsRequested) VaaniColors.SageSoft else VaaniColors.Surface)
                .border(
                    0.9.dp,
                    if (permsRequested) VaaniColors.Sage.copy(alpha = 0.45f) else VaaniColors.BorderSubtle,
                    RoundedCornerShape(18.dp)
                )
                .springClickable(onClick = onAllowEssentials)
                .padding(vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (permsRequested) "Permissions Prompted ✓" else "Allow Essential Permissions",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (permsRequested) VaaniColors.Sage else VaaniColors.Bone
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Next launch will open directly with your personalized kinetic text greeting.",
            style = MaterialTheme.typography.bodyMedium,
            color = VaaniColors.Muted
        )
    }
}
