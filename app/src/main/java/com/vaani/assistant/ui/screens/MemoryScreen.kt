package com.vaani.assistant.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.vaani.assistant.data.model.MemoryFact
import com.vaani.assistant.data.model.NoteItem
import com.vaani.assistant.ui.theme.VaaniColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MemoryScreen(
    notes: List<NoteItem>,
    memories: List<MemoryFact>,
    onAddNote: (String) -> Unit,
    onToggleNote: (String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onDeleteMemory: (String) -> Unit
) {
    var newNote by remember { mutableStateOf("") }
    var tabIndex by remember { mutableIntStateOf(0) } // 0 = Notes, 1 = Memory

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(VaaniColors.Background)
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Text("Notes & Memory", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            "Aapke voice notes, scheduled reminders, aur Bhumika ki personal memory.",
            style = MaterialTheme.typography.bodyMedium,
            color = VaaniColors.Muted
        )
        Spacer(Modifier.height(14.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MemoryTabChip("Notes (${notes.size})", selected = tabIndex == 0) { tabIndex = 0 }
            MemoryTabChip("Memory (${memories.size})", selected = tabIndex == 1) { tabIndex = 1 }
        }

        Spacer(Modifier.height(16.dp))

        if (tabIndex == 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newNote,
                    onValueChange = { newNote = it },
                    placeholder = { Text("Naya note likho...", color = VaaniColors.Muted) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = VaaniColors.SurfaceInput,
                        unfocusedContainerColor = VaaniColors.SurfaceInput,
                        focusedBorderColor = VaaniColors.Taupe,
                        unfocusedBorderColor = VaaniColors.Border,
                        focusedTextColor = VaaniColors.Bone,
                        unfocusedTextColor = VaaniColors.Bone,
                        cursorColor = VaaniColors.DustyRed
                    )
                )
                IconButton(
                    onClick = {
                        if (newNote.isNotBlank()) {
                            onAddNote(newNote)
                            newNote = ""
                        }
                    },
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(VaaniColors.Bone)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add", tint = VaaniColors.Background)
                }
            }

            Spacer(Modifier.height(14.dp))

            if (notes.isEmpty()) {
                EmptyCard(
                    title = "Abhi koi note nahi hai",
                    subtitle = "Bolo \"note buy milk\" ya \"remind me in 10 min\" — sab yahan dikhega."
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 18.dp)
                ) {
                    items(notes, key = { it.id }) { note ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(VaaniColors.Surface)
                                .border(1.dp, VaaniColors.BorderSubtle, RoundedCornerShape(14.dp))
                                .clickable { onToggleNote(note.id) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (note.isDone) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (note.isDone) VaaniColors.Sage else VaaniColors.Muted,
                                modifier = Modifier.size(21.dp)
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
                                    Spacer(Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.Schedule,
                                            contentDescription = null,
                                            tint = VaaniColors.Ochre,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(formatted, style = MaterialTheme.typography.labelSmall, color = VaaniColors.Ochre)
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
        } else {
            if (memories.isEmpty()) {
                EmptyCard(
                    title = "Memory khaali hai",
                    subtitle = "Chat mein bolo \"yaad rakhna mujhe chai pasand hai\" — Bhumika hamesha yaad rakhegi."
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 18.dp)
                ) {
                    items(memories, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(VaaniColors.Surface)
                                .border(1.dp, VaaniColors.BorderSubtle, RoundedCornerShape(14.dp))
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = VaaniColors.Ochre, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(item.fact, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            IconButton(onClick = { onDeleteMemory(item.id) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = VaaniColors.Muted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryTabChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) VaaniColors.Bone else VaaniColors.SurfaceElevated)
            .border(1.dp, if (selected) VaaniColors.Bone else VaaniColors.Border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) VaaniColors.Background else VaaniColors.Taupe
        )
    }
}

@Composable
private fun EmptyCard(title: String, subtitle: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(VaaniColors.Surface)
            .border(1.dp, VaaniColors.BorderSubtle, RoundedCornerShape(14.dp))
            .padding(horizontal = 18.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = VaaniColors.Muted)
    }
}
