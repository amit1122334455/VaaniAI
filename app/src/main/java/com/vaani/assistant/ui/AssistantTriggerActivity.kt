package com.vaani.assistant.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vaani.assistant.data.model.MessageRole
import com.vaani.assistant.data.model.VoicePhase
import com.vaani.assistant.ui.components.VaaniAvatar3D
import com.vaani.assistant.ui.components.VoiceOrb
import com.vaani.assistant.ui.theme.VaaniColors
import com.vaani.assistant.ui.theme.VaaniTheme

/**
 * Translucent bottom-sheet overlay launched by:
 * - Default Digital Assistant trigger (long-press power/home button)
 * - Floating bubble orb
 * - Quick Settings tile
 */
class AssistantTriggerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            VaaniTheme {
                OverlayAssistantSheet(
                    onOpenFullApp = {
                        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        finish()
                    },
                    onDismiss = { finish() }
                )
            }
        }
    }
}

@Composable
private fun OverlayAssistantSheet(
    vm: AssistantViewModel = viewModel(),
    onOpenFullApp: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val messages by vm.messages.collectAsState()
    val voicePhase by vm.voicePhase.collectAsState()
    val currentEmotion by vm.currentEmotion.collectAsState()
    val partialText by vm.voiceManager.partialText.collectAsState()
    val rmsLevel by vm.voiceManager.rmsLevel.collectAsState()
    val speechAmp by vm.voiceManager.speechAmplitude.collectAsState()
    val statusHint by vm.statusHint.collectAsState()
    val pendingConfirm by vm.pendingConfirmation.collectAsState()
    val settings by vm.settings.collectAsState()

    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) vm.startVoice()
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            vm.startVoice()
        } else {
            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val lastAssistant = messages.lastOrNull { it.role == MessageRole.ASSISTANT }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    vm.stopVoice()
                    onDismiss()
                }
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(VaaniColors.Surface)
                .border(1.dp, VaaniColors.Border, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {} // swallow clicks inside sheet
                )
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${settings.assistantName} • ${currentEmotion.label}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onOpenFullApp, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.OpenInFull, contentDescription = "Open app", tint = VaaniColors.Taupe, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = {
                        vm.stopVoice()
                        onDismiss()
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = VaaniColors.Taupe, modifier = Modifier.size(20.dp))
                }
            }

            VaaniAvatar3D(
                emotion = currentEmotion,
                voicePhase = voicePhase,
                mouthAmplitude = speechAmp,
                listeningRms = rmsLevel,
                frameStyle = settings.avatarFrame,
                particleStyle = settings.particleStyle,
                pose = settings.avatarPose,
                characterId = settings.characterId,
                size = 132.dp,
                onTap = { vm.onAvatarTap() },
                onDoubleTap = { vm.onAvatarDoubleTap() }
            )

            val displayText = when {
                voicePhase == VoicePhase.LISTENING -> partialText.ifBlank { "Sun rahi hoon..." }
                voicePhase == VoicePhase.THINKING -> "Soch rahi hoon..."
                statusHint != null -> statusHint.orEmpty()
                lastAssistant != null -> lastAssistant.text
                else -> "Tap mic aur bolo..."
            }

            Text(
                text = displayText,
                style = MaterialTheme.typography.bodyLarge,
                color = if (statusHint != null) VaaniColors.DustyRed else VaaniColors.Bone,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 150.dp)
                    .verticalScroll(rememberScrollState())
            )

            pendingConfirm?.let { pending ->
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(VaaniColors.Bone)
                            .clickable { vm.confirmPendingAction() }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Confirm ${pending.title}", style = MaterialTheme.typography.labelMedium, color = VaaniColors.Background)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(VaaniColors.SurfaceElevated)
                            .border(1.dp, VaaniColors.Border, RoundedCornerShape(10.dp))
                            .clickable { vm.cancelPendingAction() }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Cancel", style = MaterialTheme.typography.labelMedium, color = VaaniColors.Taupe)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            VoiceOrb(
                phase = voicePhase,
                rmsLevel = rmsLevel,
                size = 56.dp,
                onClick = {
                    if (voicePhase == VoicePhase.IDLE) vm.startVoice() else vm.stopVoice()
                }
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = when (voicePhase) {
                    VoicePhase.LISTENING -> "Listening • Tap to stop"
                    VoicePhase.THINKING -> "Working..."
                    VoicePhase.SPEAKING -> "Speaking • Tap to stop"
                    VoicePhase.IDLE -> "Tap to speak"
                },
                style = MaterialTheme.typography.labelSmall,
                color = VaaniColors.Muted
            )
            Spacer(Modifier.height(6.dp))
        }
    }
}
