package com.vaani.assistant.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vaani.assistant.data.model.ActionTraceEntry
import com.vaani.assistant.data.model.MemoryFact
import com.vaani.assistant.data.model.NoteItem
import com.vaani.assistant.data.storage.TraceLogFormatter
import com.vaani.assistant.ui.components.StudioBadge
import com.vaani.assistant.ui.components.StudioSegmentedBar
import com.vaani.assistant.ui.components.springClickable
import com.vaani.assistant.ui.components.studioCard
import com.vaani.assistant.ui.theme.VaaniColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MemoryScreen(
    notes: List<NoteItem>,
    memories: List<MemoryFact>,
    actionTraces: List<ActionTraceEntry> = emptyList(),
    initialTab: Int = 0,
    initialTabTrigger: Int = 0,
    onAddNote: (String) -> Unit,
    onToggleNote: (String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onClearTraces: () -> Unit = {}
) {
    var newNote by remember { mutableStateOf("") }
    var tabIndex by remember { mutableIntStateOf(initialTab) } // 0 = Notes, 1 = Memory, 2 = Traces
    androidx.compose.runtime.LaunchedEffect(initialTabTrigger) {
        if (initialTabTrigger > 0) {
            tabIndex = initialTab.coerceIn(0, 2)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 14.dp, bottom = 88.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 4.dp)) {
            Text("Memory", style = MaterialTheme.typography.headlineSmall, color = VaaniColors.Bone)
            Text(
                "Notes, reminders & personal facts Bhumika remembers.",
                style = MaterialTheme.typography.bodyMedium,
                color = VaaniColors.Muted
            )
        }

        Spacer(Modifier.height(14.dp))

        // ─── Bento Metric Summary Row ───────────────────────────────────
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile(
                count = notes.count { !it.isDone },
                label = "Notes",
                icon = Icons.Rounded.Description,
                tint = VaaniColors.Cobalt,
                modifier = Modifier.weight(1f)
            ) { tabIndex = 0 }
            MetricTile(
                count = memories.size,
                label = "Facts",
                icon = Icons.Rounded.Psychology,
                tint = VaaniColors.DustyRed,
                modifier = Modifier.weight(1f)
            ) { tabIndex = 1 }
            MetricTile(
                count = actionTraces.size,
                label = "Traces",
                icon = Icons.Rounded.History,
                tint = VaaniColors.Sage,
                modifier = Modifier.weight(1f)
            ) { tabIndex = 2 }
        }

        Spacer(Modifier.height(14.dp))

        // ─── Animated Sliding Segmented Control ─────────────────────────
        StudioSegmentedBar(
            items = listOf("Notes (${notes.size})", "Memory (${memories.size})", "Traces (${actionTraces.size})"),
            selectedIndex = tabIndex,
            onSelect = { tabIndex = it }
        )

        Spacer(Modifier.height(14.dp))

        AnimatedContent(
            targetState = tabIndex,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "memory_pane",
            modifier = Modifier.weight(1f)
        ) { pane ->
            if (pane == 0) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Sleek Floating Add-Note Capsule
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .studioCard(cornerRadius = 24.dp, elevation = 6.dp)
                            .padding(start = 16.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (newNote.isEmpty()) {
                                Text("Add a quick note or task...", style = MaterialTheme.typography.bodyLarge, color = VaaniColors.Muted)
                            }
                            BasicTextField(
                                value = newNote,
                                onValueChange = { newNote = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = VaaniColors.Bone),
                                cursorBrush = SolidColor(VaaniColors.DustyRed),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(VaaniColors.DustyRed)
                                .springClickable {
                                    if (newNote.isNotBlank()) {
                                        onAddNote(newNote)
                                        newNote = ""
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    if (notes.isEmpty()) {
                        EmptyStudioCard(
                            icon = Icons.Rounded.Description,
                            title = "No notes yet",
                            subtitle = "Say \"note buy charger\" or \"remind me in 10 min\" — everything lands cleanly here."
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(9.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            items(notes, key = { it.id }) { note ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .studioCard(cornerRadius = 18.dp, elevation = 6.dp)
                                        .springClickable(scaleDown = 0.98f) { onToggleNote(note.id) }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (note.isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (note.isDone) VaaniColors.Sage else VaaniColors.Muted,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = note.text,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                textDecoration = if (note.isDone) TextDecoration.LineThrough else TextDecoration.None
                                            ),
                                            color = if (note.isDone) VaaniColors.Muted else VaaniColors.Bone
                                        )
                                        note.reminderAt?.let { ts ->
                                            val formatted = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(ts))
                                            Spacer(Modifier.height(4.dp))
                                            Row(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(VaaniColors.OchreSoft)
                                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = VaaniColors.Ochre, modifier = Modifier.size(11.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(formatted, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), color = VaaniColors.Ochre)
                                            }
                                        }
                                    }
                                    IconButton(onClick = { onDeleteNote(note.id) }, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = VaaniColors.Muted, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (pane == 1) {
                if (memories.isEmpty()) {
                    EmptyStudioCard(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Memory is empty",
                        subtitle = "Tell Bhumika \"yaad rakhna mujhe chai pasand hai\" and she'll keep it in mind."
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                        items(memories, key = { it.id }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .studioCard(cornerRadius = 18.dp, elevation = 6.dp)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(VaaniColors.DustyRedSoft),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = VaaniColors.DustyRed, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(item.fact, style = MaterialTheme.typography.bodyLarge, color = VaaniColors.Bone, modifier = Modifier.weight(1f))
                                IconButton(onClick = { onDeleteMemory(item.id) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = VaaniColors.Muted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (actionTraces.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Last ${actionTraces.size} tool runs • secrets auto-redacted",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                                color = VaaniColors.Muted
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(VaaniColors.DustyRedSoft)
                                    .springClickable(onClick = onClearTraces)
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    "Clear Log",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
                                    color = VaaniColors.DustyRed
                                )
                            }
                        }
                    }
                    if (actionTraces.isEmpty()) {
                        EmptyStudioCard(
                            icon = Icons.Rounded.History,
                            title = "No action traces yet",
                            subtitle = "Every tool call, provider (Fast-Path, Gemini, Groq, DeepSeek), latency & pass/fail result is logged here."
                        )
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 12.dp)
                        ) {
                            items(actionTraces, key = { it.id }) { trace ->
                                val timeLabel = SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).format(Date(trace.timestamp))
                                val statusColor = if (trace.success) VaaniColors.Sage else VaaniColors.DustyRed
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .studioCard(cornerRadius = 16.dp, elevation = 5.dp)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(statusColor)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                trace.toolName,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                color = VaaniColors.Bone
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                            StudioBadge(trace.providerLabel, tint = VaaniColors.Cobalt)
                                            StudioBadge(TraceLogFormatter.formatLatency(trace.latencyMs), tint = statusColor)
                                        }
                                    }
                                    if (trace.argsSummary.isNotBlank() && trace.argsSummary != "—") {
                                        Text(
                                            trace.argsSummary,
                                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                                            color = VaaniColors.Muted
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            trace.detail.ifBlank { if (trace.success) "OK" else "Failed" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = VaaniColors.Bone.copy(alpha = 0.85f),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            timeLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.sp),
                                            color = VaaniColors.Muted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    count: Int,
    label: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .studioCard(cornerRadius = 18.dp, elevation = 6.dp)
            .springClickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = if (VaaniColors.IsLight) 0.12f else 0.18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                text = "$count",
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                color = VaaniColors.Bone
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp, fontSize = 10.sp),
                color = VaaniColors.Muted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EmptyStudioCard(icon: ImageVector, title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .studioCard(cornerRadius = 22.dp, elevation = 6.dp)
            .padding(horizontal = 24.dp, vertical = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(VaaniColors.SurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = VaaniColors.DustyRed, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = VaaniColors.Bone)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = VaaniColors.Muted)
    }
}
