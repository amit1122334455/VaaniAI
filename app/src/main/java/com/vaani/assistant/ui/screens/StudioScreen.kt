package com.vaani.assistant.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.vaani.assistant.accessibility.VaaniAccessibilityService
import com.vaani.assistant.data.model.AiProvider
import com.vaani.assistant.data.model.AppThemeId
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.model.AvatarFrame
import com.vaani.assistant.data.model.AvatarMode
import com.vaani.assistant.data.model.AvatarPose
import com.vaani.assistant.data.model.BackgroundStyle
import com.vaani.assistant.data.model.CameraFraming
import com.vaani.assistant.data.model.CharacterId
import com.vaani.assistant.data.model.ElevenVoicePreset
import com.vaani.assistant.data.model.GeminiVoice
import com.vaani.assistant.data.model.ParticleStyle
import com.vaani.assistant.data.model.SarvamVoice
import com.vaani.assistant.data.model.VoiceEngine
import com.vaani.assistant.data.model.VoiceLanguage
import com.vaani.assistant.data.model.VoicePhase
import com.vaani.assistant.notifications.VaaniNotificationService
import com.vaani.assistant.ui.SettingsUiState
import com.vaani.assistant.ui.components.VaaniAvatar3D
import com.vaani.assistant.ui.components.VrmAvatarView
import com.vaani.assistant.ui.components.springClickable
import com.vaani.assistant.ui.theme.VaaniColors
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    state: SettingsUiState,
    previewEmotion: AvatarEmotion,
    previewVoicePhase: VoicePhase,
    previewMouthAmp: Float,
    voiceStatus: String? = null,
    refreshKey: Int,
    onSelectProvider: (AiProvider) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onModelChange: (String) -> Unit,
    onSelectVoiceEngine: (VoiceEngine) -> Unit,
    onSelectGeminiVoice: (GeminiVoice) -> Unit,
    onElevenLabsKeyChange: (String) -> Unit,
    onElevenLabsVoiceIdChange: (String) -> Unit,
    onCutePersonalityChange: (Boolean) -> Unit,
    onTestMood: (AvatarEmotion) -> Unit,
    onLanguageChange: (VoiceLanguage) -> Unit,
    onAutoSpeakChange: (Boolean) -> Unit,
    onConfirmSensitiveChange: (Boolean) -> Unit,
    onBubbleToggle: (Boolean) -> Unit,
    onRequestRuntimePermissions: (Array<String>) -> Unit,
    onUserNameChange: (String) -> Unit,
    onAssistantNameChange: (String) -> Unit,
    customVrmFile: File? = null,
    onSelectAvatarMode: (AvatarMode) -> Unit = {},
    onPickVrmFile: () -> Unit = {},
    onClearVrmFile: () -> Unit = {},
    onSelectTheme: (AppThemeId) -> Unit = {},
    onSelectPose: (AvatarPose) -> Unit = {},
    onSelectFraming: (CameraFraming) -> Unit = {},
    onSelectFrame: (AvatarFrame) -> Unit = {},
    onSelectParticles: (ParticleStyle) -> Unit = {},
    onSelectBackground: (BackgroundStyle) -> Unit = {},
    onSelectCharacter: (CharacterId) -> Unit = {},
    onContinuousModeChange: (Boolean) -> Unit = {},
    onSarvamKeyChange: (String) -> Unit = {},
    onSelectSarvamVoice: (SarvamVoice) -> Unit = {}
) {
    val context = LocalContext.current
    var showKey by remember { mutableStateOf(false) }
    var showElevenKey by remember { mutableStateOf(false) }
    var showSarvamKey by remember { mutableStateOf(false) }

    fun hasPerm(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    val micOk = refreshKey >= 0 && hasPerm(Manifest.permission.RECORD_AUDIO)
    val contactsOk = refreshKey >= 0 && hasPerm(Manifest.permission.READ_CONTACTS)
    val callOk = refreshKey >= 0 && hasPerm(Manifest.permission.CALL_PHONE)
    val notifOk = refreshKey >= 0 && if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        hasPerm(Manifest.permission.POST_NOTIFICATIONS)
    } else true
    val overlayOk = refreshKey >= 0 && Settings.canDrawOverlays(context)
    val brightnessOk = refreshKey >= 0 && Settings.System.canWrite(context)
    val accessOk = refreshKey >= 0 && VaaniAccessibilityService.isEnabled(context)
    val notifListenerOk = refreshKey >= 0 && VaaniNotificationService.isEnabled(context)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Voice Studio & Settings", style = MaterialTheme.typography.headlineSmall)
        }

        // ─── Live Voice & Mood Preview Card ─────────────────────────────
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(VaaniColors.Surface)
                    .border(1.dp, VaaniColors.BorderSubtle, RoundedCornerShape(18.dp))
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (state.avatarMode == AvatarMode.VRM_3D && state.hasCustomVrm && customVrmFile != null) {
                    VrmAvatarView(
                        modelFile = customVrmFile,
                        modelVersion = state.vrmVersion,
                        emotion = previewEmotion,
                        voicePhase = previewVoicePhase,
                        mouthAmplitude = previewMouthAmp,
                        pose = state.avatarPose,
                        framing = state.cameraFraming,
                        accentHex = state.appTheme.accentHex,
                        size = 196.dp,
                        onDoubleTap = { onTestMood(AvatarEmotion.SHY) }
                    )
                } else {
                    VaaniAvatar3D(
                        emotion = previewEmotion,
                        voicePhase = previewVoicePhase,
                        mouthAmplitude = previewMouthAmp,
                        listeningRms = 0f,
                        frameStyle = state.avatarFrame,
                        particleStyle = state.particleStyle,
                        pose = state.avatarPose,
                        characterId = state.characterId,
                        size = 152.dp,
                        onTap = { onTestMood(AvatarEmotion.LAUGH) },
                        onDoubleTap = { onTestMood(AvatarEmotion.SHY) }
                    )
                }
                Text("Preview Voice & Mood", style = MaterialTheme.typography.labelMedium, color = VaaniColors.Taupe)
                if (!voiceStatus.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    val isPlayingCute = voiceStatus.startsWith("Playing: Sarvam") ||
                        voiceStatus.startsWith("Playing: ElevenLabs") ||
                        voiceStatus.startsWith("Playing: Gemini")
                    Text(
                        text = voiceStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPlayingCute) VaaniColors.Sage else VaaniColors.Ochre
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        AvatarEmotion.HAPPY to "Smile",
                        AvatarEmotion.LAUGH to "Laugh",
                        AvatarEmotion.SHY to "Shy",
                        AvatarEmotion.LOVE to "Warm"
                    ).forEach { (mood, label) ->
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(VaaniColors.SurfaceElevated)
                                .border(1.dp, VaaniColors.Border, RoundedCornerShape(10.dp))
                                .springClickable { onTestMood(mood) }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = VaaniColors.DustyRed, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(label, style = MaterialTheme.typography.labelSmall, color = VaaniColors.Bone)
                        }
                    }
                }
            }
        }

        // ─── 4 Selectable Characters ────────────────────────────────────
        item {
            SectionLabel("CHOOSE CHARACTER (4 OPTIONS)")
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CharacterId.entries.forEach { ch ->
                    val selected = state.avatarMode == AvatarMode.ANIME_2D && ch == state.characterId
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) VaaniColors.DustyRedSoft else VaaniColors.SurfaceElevated)
                            .border(1.dp, if (selected) VaaniColors.DustyRed else VaaniColors.Border, RoundedCornerShape(12.dp))
                            .clickable { onSelectCharacter(ch) }
                            .padding(horizontal = 13.dp, vertical = 9.dp)
                    ) {
                        Text(ch.displayName, style = MaterialTheme.typography.labelMedium, color = VaaniColors.Bone)
                        Text(ch.subtitle, style = MaterialTheme.typography.labelSmall, color = VaaniColors.Muted)
                    }
                }
            }
        }

        // ─── Avatar Mode & True 3D VRM Import ───────────────────────────
        item {
            SectionLabel("COMPANION AVATAR (2D ANIME / TRUE 3D)")
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AvatarMode.entries.forEach { mode ->
                    val selected = mode == state.avatarMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) VaaniColors.Bone else VaaniColors.SurfaceElevated)
                            .border(1.dp, if (selected) VaaniColors.Bone else VaaniColors.Border, RoundedCornerShape(10.dp))
                            .clickable {
                                if (mode == AvatarMode.VRM_3D && !state.hasCustomVrm) {
                                    onPickVrmFile()
                                } else {
                                    onSelectAvatarMode(mode)
                                }
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            mode.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) VaaniColors.Background else VaaniColors.Taupe
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(VaaniColors.Surface)
                        .border(1.dp, VaaniColors.Border, RoundedCornerShape(12.dp))
                        .clickable(onClick = onPickVrmFile)
                        .padding(vertical = 11.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (state.hasCustomVrm) "Change 3D Model (.vrm/.glb)" else "Import 3D Model (.vrm / .glb)",
                        style = MaterialTheme.typography.labelMedium,
                        color = VaaniColors.Bone
                    )
                }
                if (state.hasCustomVrm) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(VaaniColors.DustyRedSoft)
                            .border(1.dp, VaaniColors.DustyRed.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .clickable(onClick = onClearVrmFile)
                            .padding(vertical = 11.dp, horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Reset", style = MaterialTheme.typography.labelMedium, color = VaaniColors.DustyRed)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (state.hasCustomVrm) {
                    "Loaded: ${state.vrmModelName} • Drag to rotate 360°, pinch to zoom!"
                } else {
                    "Free cute 3D anime girls: VRoid Studio (free app) ya hub.vroid.com se .vrm download karke yahan import karo!"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (state.hasCustomVrm) VaaniColors.Sage else VaaniColors.Muted
            )

            // ─── Character Pose, Framing, Frame & Particles ─────────────
            Spacer(Modifier.height(14.dp))
            Text("Character Pose & Motion", style = MaterialTheme.typography.labelSmall, color = VaaniColors.Muted)
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AvatarPose.entries.forEach { pose ->
                    val selected = pose == state.avatarPose
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) VaaniColors.DustyRedSoft else VaaniColors.SurfaceElevated)
                            .border(1.dp, if (selected) VaaniColors.DustyRed else VaaniColors.Border, RoundedCornerShape(10.dp))
                            .clickable { onSelectPose(pose) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(pose.label, style = MaterialTheme.typography.labelMedium, color = if (selected) VaaniColors.Bone else VaaniColors.Taupe)
                    }
                }
            }

            if (state.avatarMode == AvatarMode.VRM_3D && state.hasCustomVrm) {
                Spacer(Modifier.height(12.dp))
                Text("3D Camera Framing", style = MaterialTheme.typography.labelSmall, color = VaaniColors.Muted)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CameraFraming.entries.forEach { fr ->
                        val selected = fr == state.cameraFraming
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) VaaniColors.Bone else VaaniColors.SurfaceElevated)
                                .border(1.dp, if (selected) VaaniColors.Bone else VaaniColors.Border, RoundedCornerShape(10.dp))
                                .clickable { onSelectFraming(fr) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(fr.label, style = MaterialTheme.typography.labelMedium, color = if (selected) VaaniColors.Background else VaaniColors.Taupe)
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(12.dp))
                Text("Portrait Frame Style", style = MaterialTheme.typography.labelSmall, color = VaaniColors.Muted)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AvatarFrame.entries.forEach { fr ->
                        val selected = fr == state.avatarFrame
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) VaaniColors.Bone else VaaniColors.SurfaceElevated)
                                .border(1.dp, if (selected) VaaniColors.Bone else VaaniColors.Border, RoundedCornerShape(10.dp))
                                .clickable { onSelectFrame(fr) }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(fr.label, style = MaterialTheme.typography.labelSmall, color = if (selected) VaaniColors.Background else VaaniColors.Taupe)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Floating Mood Effects", style = MaterialTheme.typography.labelSmall, color = VaaniColors.Muted)
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ParticleStyle.entries.forEach { ps ->
                        val selected = ps == state.particleStyle
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) VaaniColors.Bone else VaaniColors.SurfaceElevated)
                                .border(1.dp, if (selected) VaaniColors.Bone else VaaniColors.Border, RoundedCornerShape(10.dp))
                                .clickable { onSelectParticles(ps) }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(ps.label, style = MaterialTheme.typography.labelMedium, color = if (selected) VaaniColors.Background else VaaniColors.Taupe)
                        }
                    }
                }
            }
        }

        // ─── Cool App Color Themes (Light + Dark) & Cute Backgrounds ────
        item {
            SectionLabel("COLOR THEME (LIGHT & DARK)")
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppThemeId.entries.forEach { theme ->
                    val selected = theme == state.appTheme
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(theme.surfaceHex))
                            .border(
                                width = if (selected) 1.8.dp else 1.dp,
                                color = if (selected) Color(theme.accentHex) else Color(theme.borderHex),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .springClickable { onSelectTheme(theme) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(Color(theme.accentHex))
                                .border(1.dp, Color(theme.primaryHex).copy(alpha = 0.6f), androidx.compose.foundation.shape.CircleShape)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = if (theme.isLight) "${theme.displayName} ☀" else theme.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(theme.primaryHex)
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("Cute Background Style", style = MaterialTheme.typography.labelSmall, color = VaaniColors.Muted)
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BackgroundStyle.entries.forEach { bg ->
                    val selected = bg == state.backgroundStyle
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) VaaniColors.Bone else VaaniColors.SurfaceElevated)
                            .border(1.dp, if (selected) VaaniColors.Bone else VaaniColors.Border, RoundedCornerShape(10.dp))
                            .clickable { onSelectBackground(bg) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(bg.label, style = MaterialTheme.typography.labelMedium, color = if (selected) VaaniColors.Background else VaaniColors.Taupe)
                    }
                }
            }
        }

        // ─── AI Provider ────────────────────────────────────────────────
        item {
            SectionLabel("AI PROVIDER")
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiProvider.entries.forEach { provider ->
                    val selected = provider == state.provider
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) VaaniColors.Bone else VaaniColors.SurfaceElevated)
                            .border(1.dp, if (selected) VaaniColors.Bone else VaaniColors.Border, RoundedCornerShape(10.dp))
                            .clickable { onSelectProvider(provider) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = provider.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) VaaniColors.Background else VaaniColors.Taupe
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = state.apiKey,
                onValueChange = onApiKeyChange,
                label = { Text("${state.provider.displayName} API Key") },
                placeholder = { Text(state.provider.keyHint, color = VaaniColors.Muted) },
                supportingText = {
                    val savedTag = if (state.apiKey.isNotBlank()) "Saved ✓ • " else ""
                    Text(
                        "${savedTag}Local save only • Free key: ${state.provider.keyConsoleUrl}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (state.apiKey.isNotBlank()) VaaniColors.Sage else VaaniColors.Muted
                    )
                },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle key",
                            tint = VaaniColors.Taupe
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = studioTextFieldColors()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = state.model,
                onValueChange = onModelChange,
                label = { Text("Model ID") },
                placeholder = { Text(state.provider.defaultModel, color = VaaniColors.Muted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = studioTextFieldColors()
            )
        }

        // ─── Expressive Voice Engine ────────────────────────────────────
        item {
            SectionLabel("EXPRESSIVE CUTE VOICE")
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VoiceEngine.entries.forEach { engine ->
                    val selected = engine == state.voiceEngine
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) VaaniColors.DustyRedSoft else VaaniColors.SurfaceElevated)
                            .border(
                                1.dp,
                                if (selected) VaaniColors.DustyRed else VaaniColors.BorderSubtle,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectVoiceEngine(engine) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                engine.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) VaaniColors.Bone else VaaniColors.Taupe
                            )
                            Text(engine.subtitle, style = MaterialTheme.typography.labelSmall, color = VaaniColors.Muted)
                        }
                    }
                }
            }
            if (state.voiceEngine == VoiceEngine.SARVAM) {
                Spacer(Modifier.height(10.dp))
                Text("Real Indian Hindi Girl Voices", style = MaterialTheme.typography.labelSmall, color = VaaniColors.Muted)
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SarvamVoice.entries.forEach { v ->
                        val selected = v == state.sarvamVoice
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) VaaniColors.Bone else VaaniColors.SurfaceElevated)
                                .border(1.dp, if (selected) VaaniColors.Bone else VaaniColors.Border, RoundedCornerShape(10.dp))
                                .springClickable { onSelectSarvamVoice(v) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                v.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) VaaniColors.Surface else VaaniColors.Taupe
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.sarvamApiKey,
                    onValueChange = onSarvamKeyChange,
                    label = { Text("Sarvam AI API Key") },
                    placeholder = { Text("sk_... / subscription key", color = VaaniColors.Muted) },
                    supportingText = {
                        val savedTag = if (state.sarvamApiKey.isNotBlank()) "Saved ✓ • " else ""
                        Text(
                            "${savedTag}India's #1 native Hindi TTS • Free credits: dashboard.sarvam.ai",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.sarvamApiKey.isNotBlank()) VaaniColors.Sage else VaaniColors.Muted
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (showSarvamKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showSarvamKey = !showSarvamKey }) {
                            Icon(
                                if (showSarvamKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle key",
                                tint = VaaniColors.Taupe
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = studioTextFieldColors()
                )
            }
            if (state.voiceEngine == VoiceEngine.GEMINI_TTS) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GeminiVoice.entries.forEach { v ->
                        val selected = v == state.geminiVoice
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) VaaniColors.Bone else VaaniColors.SurfaceElevated)
                                .border(1.dp, if (selected) VaaniColors.Bone else VaaniColors.Border, RoundedCornerShape(10.dp))
                                .clickable { onSelectGeminiVoice(v) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                v.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) VaaniColors.Background else VaaniColors.Taupe
                            )
                        }
                    }
                }
            }
            if (state.voiceEngine == VoiceEngine.ELEVENLABS) {
                Spacer(Modifier.height(10.dp))
                Text("Cute Voice Presets", style = MaterialTheme.typography.labelSmall, color = VaaniColors.Muted)
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ElevenVoicePreset.entries.forEach { preset ->
                        val selected = preset.voiceId == state.elevenLabsVoiceId
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) VaaniColors.Bone else VaaniColors.SurfaceElevated)
                                .border(1.dp, if (selected) VaaniColors.Bone else VaaniColors.Border, RoundedCornerShape(10.dp))
                                .clickable { onElevenLabsVoiceIdChange(preset.voiceId) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                preset.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) VaaniColors.Background else VaaniColors.Taupe
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.elevenLabsApiKey,
                    onValueChange = onElevenLabsKeyChange,
                    label = { Text("ElevenLabs API Key") },
                    placeholder = { Text("sk_...", color = VaaniColors.Muted) },
                    supportingText = {
                        val savedTag = if (state.elevenLabsApiKey.isNotBlank()) "Saved ✓ • " else ""
                        Text(
                            "${savedTag}Free key: elevenlabs.io → Profile → API Keys (10k chars/month free)",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.elevenLabsApiKey.isNotBlank()) VaaniColors.Sage else VaaniColors.Muted
                        )
                    },
                    singleLine = true,
                    visualTransformation = if (showElevenKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showElevenKey = !showElevenKey }) {
                            Icon(
                                if (showElevenKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle key",
                                tint = VaaniColors.Taupe
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = studioTextFieldColors()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.elevenLabsVoiceId,
                    onValueChange = onElevenLabsVoiceIdChange,
                    label = { Text("Custom Voice ID (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = studioTextFieldColors()
                )
            }
        }

        // ─── Language & Personalization ─────────────────────────────────
        item {
            SectionLabel("LANGUAGE & PERSONALIZATION")
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VoiceLanguage.entries.forEach { lang ->
                    val selected = lang == state.voiceLanguage
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) VaaniColors.DustyRedSoft else VaaniColors.SurfaceElevated)
                            .border(1.dp, if (selected) VaaniColors.DustyRed else VaaniColors.Border, RoundedCornerShape(10.dp))
                            .clickable { onLanguageChange(lang) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lang.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) VaaniColors.Bone else VaaniColors.Taupe
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = state.assistantName,
                    onValueChange = onAssistantNameChange,
                    label = { Text("Assistant Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = studioTextFieldColors()
                )
                OutlinedTextField(
                    value = state.userName,
                    onValueChange = onUserNameChange,
                    label = { Text("Your Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    colors = studioTextFieldColors()
                )
            }
        }

        // ─── Behavior Toggles ───────────────────────────────────────────
        item {
            SectionLabel("BEHAVIOR")
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioToggle("Hands-free continuous chat", "Jawab ke baad mic apne aap phir khulega", state.continuousVoiceMode, onContinuousModeChange)
                StudioToggle("Sweet & shy best-friend mood", "Hansi, muskaan aur sharmile reactions", state.cutePersonality, onCutePersonalityChange)
                StudioToggle("Auto-speak replies", "Expressive voice mein jawab sunayegi", state.autoSpeak, onAutoSpeakChange)
                StudioToggle("Confirm calls & replies", "Call / WhatsApp / SMS se pehle poochhegi", state.confirmSensitive, onConfirmSensitiveChange)
                StudioToggle("Floating bubble orb", "Dusre apps ke upar draggable Bhumika button", state.bubbleEnabled) { enable ->
                    if (enable && !Settings.canDrawOverlays(context)) {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } else {
                        onBubbleToggle(enable)
                    }
                }
            }
        }

        // ─── Permissions & Phase 2 Services ─────────────────────────────
        item {
            SectionLabel("PERMISSIONS & PHASE 2 CONTROL")
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(VaaniColors.Bone)
                        .clickable {
                            val perms = buildList {
                                add(Manifest.permission.RECORD_AUDIO)
                                add(Manifest.permission.READ_CONTACTS)
                                add(Manifest.permission.CALL_PHONE)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    add(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }.toTypedArray()
                            onRequestRuntimePermissions(perms)
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Allow Basic (1 Tap)", style = MaterialTheme.typography.labelMedium, color = VaaniColors.Background)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(VaaniColors.SurfaceElevated)
                        .border(1.dp, VaaniColors.Border, RoundedCornerShape(10.dp))
                        .clickable {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("App Info (Unlock)", style = MaterialTheme.typography.labelMedium, color = VaaniColors.Bone)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Android 13+ tip: Accessibility/Notification greyed out ho toh 'App Info (Unlock)' → upar 3 dots → Allow restricted settings!",
                style = MaterialTheme.typography.labelSmall,
                color = VaaniColors.Muted
            )
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioPermissionRow("Screen Control (Accessibility)", "WhatsApp/Insta tap, like, scroll & type", accessOk, "Open") {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                StudioPermissionRow("Notification Reader", "Read & voice-reply notifications", notifListenerOk, "Open") {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                StudioPermissionRow("Microphone", "Voice commands sunne ke liye", micOk) {
                    onRequestRuntimePermissions(arrayOf(Manifest.permission.RECORD_AUDIO))
                }
                StudioPermissionRow("Contacts", "Naam bolkar call/WhatsApp", contactsOk) {
                    onRequestRuntimePermissions(arrayOf(Manifest.permission.READ_CONTACTS))
                }
                StudioPermissionRow("Direct Call", "Confirm ke baad seedha call", callOk) {
                    onRequestRuntimePermissions(arrayOf(Manifest.permission.CALL_PHONE))
                }
                StudioPermissionRow("Notifications", "Reminders & bubble alert", notifOk) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        onRequestRuntimePermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                    }
                }
                StudioPermissionRow("Floating Bubble Overlay", "Overlay over other apps", overlayOk, "Open") {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                StudioPermissionRow("Brightness Control", "Bolkar brightness badalna", brightnessOk, "Open") {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                StudioPermissionRow("Default Assistant Trigger", "Power/Home hold karke launch", false, "Open") {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }.onFailure {
                        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(VaaniColors.SageSoft)
                    .border(1.dp, VaaniColors.Sage.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(14.dp)
            ) {
                Text(
                    "Safety built-in: Banking/UPI/wallet apps, lock screen aur password fields automatically skipped rehte hain.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VaaniColors.Taupe
                )
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = VaaniColors.Muted)
}

@Composable
private fun StudioToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(VaaniColors.Surface)
            .border(1.dp, VaaniColors.BorderSubtle, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = VaaniColors.Muted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = VaaniColors.Background,
                checkedTrackColor = VaaniColors.Bone,
                uncheckedThumbColor = VaaniColors.Taupe,
                uncheckedTrackColor = VaaniColors.Border
            )
        )
    }
}

@Composable
private fun StudioPermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String = "Allow",
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(VaaniColors.Surface)
            .border(1.dp, VaaniColors.BorderSubtle, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = VaaniColors.Muted)
        }
        Spacer(Modifier.width(10.dp))
        if (granted) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "Granted", tint = VaaniColors.Sage, modifier = Modifier.size(22.dp))
        } else {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(VaaniColors.Bone)
                    .clickable(onClick = onClick)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium, color = VaaniColors.Background)
                if (actionLabel == "Open") {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = VaaniColors.Background, modifier = Modifier.size(13.dp))
                }
            }
        }
    }
}

@Composable
private fun studioTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = VaaniColors.SurfaceInput,
    unfocusedContainerColor = VaaniColors.SurfaceInput,
    focusedBorderColor = VaaniColors.Taupe,
    unfocusedBorderColor = VaaniColors.Border,
    focusedTextColor = VaaniColors.Bone,
    unfocusedTextColor = VaaniColors.Bone,
    focusedLabelColor = VaaniColors.Taupe,
    unfocusedLabelColor = VaaniColors.Muted,
    cursorColor = VaaniColors.DustyRed
)
