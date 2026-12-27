package com.vaani.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.unit.dp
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
        modifier = Modifier
            .fillMaxSize()
            .background(VaaniColors.Background),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Column {
                Text("Commands & Routines", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Ek tap mein phone control, Instagram/WhatsApp actions, ya multi-step routines chalao.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VaaniColors.Muted
                )
            }
        }

        // ─── Quick Phone Controls Grid ──────────────────────────────────
        item {
            SectionTitle("QUICK CONTROLS")
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile("Torch ON", Icons.Rounded.FlashlightOn, VaaniColors.Ochre, Modifier.weight(1f)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onQuickAction("torch_on")
                    }
                    QuickTile("Status", Icons.Rounded.BatteryChargingFull, VaaniColors.Sage, Modifier.weight(1f)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onQuickAction("status")
                    }
                    QuickTile("Mute", Icons.Rounded.VolumeOff, VaaniColors.Taupe, Modifier.weight(1f)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onQuickAction("mute")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile("Alarm 7:30", Icons.Rounded.Alarm, VaaniColors.Bone, Modifier.weight(1f)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onQuickAction("alarm_730")
                    }
                    QuickTile("Timer 5m", Icons.Rounded.Timer, VaaniColors.Bone, Modifier.weight(1f)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onQuickAction("timer_5m")
                    }
                    QuickTile("Screenshot", Icons.Rounded.Screenshot, VaaniColors.DustyRed, Modifier.weight(1f)) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onQuickAction("screenshot")
                    }
                }
            }
        }

        // ─── Smart Routines ─────────────────────────────────────────────
        item {
            SectionTitle("SMART ROUTINES")
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                RoutineCard(
                    title = "Good Morning",
                    subtitle = "Battery, time, saved notes summary & warm greeting",
                    icon = Icons.Rounded.WbSunny,
                    accent = VaaniColors.Ochre
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRunRoutine("good_morning")
                }
                RoutineCard(
                    title = "Focus Mode",
                    subtitle = "Mute media, pause music & start 25-min timer",
                    icon = Icons.Rounded.CenterFocusStrong,
                    accent = VaaniColors.Sage
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRunRoutine("focus")
                }
                RoutineCard(
                    title = "Night Mode",
                    subtitle = "Mute ring volume, turn torch OFF & cozy goodnight",
                    icon = Icons.Rounded.Bedtime,
                    accent = VaaniColors.Taupe
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRunRoutine("night")
                }
                RoutineCard(
                    title = "Social Check",
                    subtitle = "Read active WhatsApp & Instagram notifications",
                    icon = Icons.Rounded.NotificationsActive,
                    accent = VaaniColors.DustyRed
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRunRoutine("social")
                }
            }
        }

        // ─── Phase 2: WhatsApp & Instagram Actions ──────────────────────
        item {
            SectionTitle("WHATSAPP & INSTAGRAM (PHASE 2)")
            Spacer(Modifier.height(10.dp))
            PromptChipGroup(
                prompts = listOf(
                    "Instagram kholo aur post like karo",
                    "Scroll down karo",
                    "Meri notifications padho",
                    "WhatsApp kholo",
                    "Double tap karo",
                    "Back jao"
                ),
                onTap = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRunPrompt(it)
                }
            )
        }

        // ─── Phone, Media & Everyday ────────────────────────────────────
        item {
            SectionTitle("PHONE & MEDIA")
            Spacer(Modifier.height(10.dp))
            PromptChipGroup(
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
                onTap = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRunPrompt(it)
                }
            )
        }

        // ─── Cute Companion & Fun ───────────────────────────────────────
        item {
            SectionTitle("CUTE CHAT & MOODS")
            Spacer(Modifier.height(10.dp))
            PromptChipGroup(
                prompts = listOf(
                    "Tum bahut cute ho",
                    "Koi funny joke sunao",
                    "Mujhe motivate karo",
                    "Yaad rakhna mujhe chai pasand hai",
                    "Good night Bhumika"
                ),
                accent = Color(0xFFE07D82),
                icon = Icons.Rounded.Favorite,
                onTap = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onRunPrompt(it)
                }
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = VaaniColors.Muted)
}

@Composable
private fun QuickTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(VaaniColors.SurfaceElevated)
            .border(1.dp, VaaniColors.BorderSubtle, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = VaaniColors.Bone)
    }
}

@Composable
private fun RoutineCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(VaaniColors.Surface)
            .border(1.dp, VaaniColors.BorderSubtle, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = VaaniColors.Muted)
        }
        Icon(Icons.Rounded.PlayArrow, contentDescription = "Run", tint = VaaniColors.Taupe, modifier = Modifier.size(20.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PromptChipGroup(
    prompts: List<String>,
    accent: Color = VaaniColors.Border,
    icon: ImageVector? = null,
    onTap: (String) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        prompts.forEach { p ->
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(VaaniColors.SurfaceElevated)
                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .clickable { onTap(p) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(p, style = MaterialTheme.typography.labelMedium, color = VaaniColors.Bone)
            }
        }
    }
}
