package com.vaani.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaani.assistant.ui.components.StudioBadge
import com.vaani.assistant.ui.components.StudioSectionHeader
import com.vaani.assistant.ui.components.springClickable
import com.vaani.assistant.ui.components.studioCard
import com.vaani.assistant.ui.theme.VaaniColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommandsScreen(
    onRunPrompt: (String) -> Unit,
    onRunRoutine: (String) -> Unit,
    onQuickAction: (String) -> Unit
) {
    val haptic = LocalHapticFeedback.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // ─── Studio Header ──────────────────────────────────────────────
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Action Hub", style = MaterialTheme.typography.headlineSmall, color = VaaniColors.Bone)
                    Text(
                        "One-tap controls, smart routines & social macros.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = VaaniColors.Muted
                    )
                }
                StudioBadge("37 TOOLS", tint = VaaniColors.Sage)
            }
        }

        // ─── Bento Quick Controls (3×2) ─────────────────────────────────
        item {
            StudioSectionHeader("Quick Controls")
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile("Brief", "No Key", Icons.Rounded.WbSunny, VaaniColors.Ochre, Modifier.weight(1f)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onQuickAction("morning_brief")
                    }
                    QuickTile("Torch", "ON / OFF", Icons.Rounded.FlashlightOn, VaaniColors.DustyRed, Modifier.weight(1f)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onQuickAction("torch_on")
                    }
                    QuickTile("Status", "Battery", Icons.Rounded.BatteryChargingFull, VaaniColors.Sage, Modifier.weight(1f)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onQuickAction("status")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile("Mute", "Silent", Icons.Rounded.VolumeOff, VaaniColors.Cobalt, Modifier.weight(1f)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onQuickAction("mute")
                    }
                    QuickTile("Alarm", "7:30 AM", Icons.Rounded.Alarm, VaaniColors.Bone, Modifier.weight(1f)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onQuickAction("alarm_730")
                    }
                    QuickTile("Capture", "Screen", Icons.Rounded.Screenshot, VaaniColors.Taupe, Modifier.weight(1f)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onQuickAction("screenshot")
                    }
                }
            }
        }

        // ─── Bento Smart Routines (2×2 Grid) ────────────────────────────
        item {
            StudioSectionHeader("Smart Routines", badge = "AUTO")
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RoutineBentoCard(
                        title = "Morning",
                        subtitle = "Battery, notes & warm hi",
                        icon = Icons.Rounded.WbSunny,
                        accent = VaaniColors.Ochre,
                        modifier = Modifier.weight(1f)
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onRunRoutine("good_morning")
                    }
                    RoutineBentoCard(
                        title = "Focus",
                        subtitle = "Mute & 25-min timer",
                        icon = Icons.Rounded.CenterFocusStrong,
                        accent = VaaniColors.Sage,
                        modifier = Modifier.weight(1f)
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onRunRoutine("focus")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RoutineBentoCard(
                        title = "Night",
                        subtitle = "Silent, torch off & rest",
                        icon = Icons.Rounded.Bedtime,
                        accent = VaaniColors.Cobalt,
                        modifier = Modifier.weight(1f)
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onRunRoutine("night")
                    }
                    RoutineBentoCard(
                        title = "Social",
                        subtitle = "Read WA & IG alerts",
                        icon = Icons.Rounded.NotificationsActive,
                        accent = VaaniColors.DustyRed,
                        modifier = Modifier.weight(1f)
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onRunRoutine("social")
                    }
                }
            }
        }

        // ─── Social Macros Card ─────────────────────────────────────────
        item {
            StudioSectionHeader("WhatsApp & Instagram", badge = "PHASE 2", badgeTint = VaaniColors.Cobalt)
            Spacer(Modifier.height(10.dp))
            PromptStudioCard(
                prompts = listOf(
                    "Morning brief for Pune",
                    "Morning brief",
                    "Instagram kholo aur post like karo",
                    "Scroll down karo",
                    "Meri notifications padho",
                    "WhatsApp kholo",
                    "Double tap karo",
                    "Back jao"
                ),
                chipAccent = VaaniColors.Cobalt,
                onTap = onRunPrompt
            )
        }

        // ─── Phone & Media Card ─────────────────────────────────────────
        item {
            StudioSectionHeader("Phone & Media")
            Spacer(Modifier.height(10.dp))
            PromptStudioCard(
                prompts = listOf(
                    "Open YouTube",
                    "Flashlight band karo",
                    "Volume 50 percent",
                    "Battery kitni hai?",
                    "Agla gaana chalao",
                    "Note buy charger",
                    "Camera kholo",
                    "Home jao"
                ),
                chipAccent = VaaniColors.Taupe,
                onTap = onRunPrompt
            )
        }

        // ─── Cute Moods Card ────────────────────────────────────────────
        item {
            StudioSectionHeader("Companion Moments")
            Spacer(Modifier.height(10.dp))
            PromptStudioCard(
                prompts = listOf(
                    "Tum bahut cute ho",
                    "Koi funny joke sunao",
                    "Mujhe motivate karo",
                    "Yaad rakhna mujhe chai pasand hai",
                    "Good night Bhumika"
                ),
                chipAccent = VaaniColors.DustyRed,
                icon = Icons.Rounded.Favorite,
                onTap = onRunPrompt
            )
        }
    }
}

@Composable
private fun QuickTile(
    label: String,
    caption: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .studioCard(cornerRadius = 20.dp, elevation = 8.dp)
            .springClickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = if (VaaniColors.IsLight) 0.13f else 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = VaaniColors.Bone)
        Text(caption, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), color = VaaniColors.Muted)
    }
}

@Composable
private fun RoutineBentoCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .studioCard(cornerRadius = 22.dp, elevation = 9.dp)
            .springClickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = if (VaaniColors.IsLight) 0.13f else 0.20f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(VaaniColors.SurfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Run", tint = VaaniColors.Bone, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = VaaniColors.Bone)
        Spacer(Modifier.height(2.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = VaaniColors.Muted, maxLines = 2)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PromptStudioCard(
    prompts: List<String>,
    chipAccent: Color,
    icon: ImageVector? = null,
    onTap: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .studioCard(cornerRadius = 22.dp, elevation = 8.dp)
            .padding(14.dp)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            prompts.forEach { p ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(VaaniColors.SurfaceElevated)
                        .springClickable { onTap(p) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (icon != null) {
                        Icon(icon, contentDescription = null, tint = chipAccent, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(6.dp))
                    } else {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(chipAccent.copy(alpha = 0.7f))
                        )
                        Spacer(Modifier.width(7.dp))
                    }
                    Text(p, style = MaterialTheme.typography.labelMedium, color = VaaniColors.Bone)
                }
            }
        }
    }
}
