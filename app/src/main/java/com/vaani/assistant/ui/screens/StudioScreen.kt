package com.vaani.assistant.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.vaani.assistant.accessibility.VaaniAccessibilityService
import com.vaani.assistant.data.model.AiCreativityPreset
import com.vaani.assistant.data.model.AiProvider
import com.vaani.assistant.data.model.AppThemeId
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.model.AvatarFrame
import com.vaani.assistant.data.model.AvatarMode
import com.vaani.assistant.data.model.AvatarPose
import com.vaani.assistant.data.model.BackgroundStyle
import com.vaani.assistant.data.model.BubbleStyle
import com.vaani.assistant.data.model.CameraFraming
import com.vaani.assistant.data.model.CharacterId
import com.vaani.assistant.data.model.ElevenVoicePreset
import com.vaani.assistant.data.model.GeminiVoice
import com.vaani.assistant.data.model.ParticleStyle
import com.vaani.assistant.data.model.PhoneEngineMode
import com.vaani.assistant.data.model.ReplyLengthPreset
import com.vaani.assistant.data.model.SarvamVoice
import com.vaani.assistant.data.model.VoiceEngine
import com.vaani.assistant.data.model.VoiceLanguage
import com.vaani.assistant.data.model.VoicePhase
import com.vaani.assistant.data.model.VoiceStylePreset
import com.vaani.assistant.notifications.VaaniNotificationService
import com.vaani.assistant.shizuku.ShizukuStatus
import com.vaani.assistant.shizuku.VaaniShizukuBridge
import com.vaani.assistant.ui.SettingsUiState
import com.vaani.assistant.ui.components.BubbleStyleLivePreview
import com.vaani.assistant.ui.components.StudioBadge
import com.vaani.assistant.ui.components.StudioInsetDivider
import com.vaani.assistant.ui.components.StudioSectionHeader
import com.vaani.assistant.ui.components.StudioSegmentedBar
import com.vaani.assistant.ui.components.VaaniAvatar3D
import com.vaani.assistant.ui.components.VrmAvatarView
import com.vaani.assistant.ui.components.springClickable
import com.vaani.assistant.ui.components.studioCard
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
    onUserNicknameChange: (String) -> Unit = {},
    onWakeWordModeChange: (Boolean) -> Unit = {},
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
    onSelectBubbleStyle: (BubbleStyle) -> Unit = {},
    onSelectCharacter: (CharacterId) -> Unit = {},
    onContinuousModeChange: (Boolean) -> Unit = {},
    onSarvamKeyChange: (String) -> Unit = {},
    onSelectSarvamVoice: (SarvamVoice) -> Unit = {},
    onDualBrainModeChange: (Boolean) -> Unit = {},
    onSelectPhoneEngineMode: (PhoneEngineMode) -> Unit = {},
    onWhisperSttChange: (Boolean) -> Unit = {},
    onLiveCallModeChange: (Boolean) -> Unit = {},
    onSelectVoiceStyle: (VoiceStylePreset) -> Unit = {},
    onVoiceSpeedChange: (Float) -> Unit = {},
    onVoicePitchChange: (Float) -> Unit = {},
    onCustomTtsUrlChange: (String) -> Unit = {},
    onCustomLlmBaseUrlChange: (String) -> Unit = {},
    onMorningBriefCityChange: (String) -> Unit = {},
    onPrivacyShieldChange: (Boolean) -> Unit = {},
    onOfflineFirstChange: (Boolean) -> Unit = {},
    onEcoModeChange: (Boolean) -> Unit = {},
    onMaxToolStepsChange: (Int) -> Unit = {},
    onSelectCreativity: (AiCreativityPreset) -> Unit = {},
    onSelectReplyLength: (ReplyLengthPreset) -> Unit = {},
    onBubbleIdleAutoOffChange: (Int) -> Unit = {},
    onOpenTraces: () -> Unit = {}
) {
    val context = LocalContext.current
    var studioTab by remember { mutableIntStateOf(0) } // 0=Look, 1=Voice, 2=AI, 3=Access, 4=Info
    var showKey by remember { mutableStateOf(false) }
    var showElevenKey by remember { mutableStateOf(false) }
    var showSarvamKey by remember { mutableStateOf(false) }

    fun hasPerm(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    val micOk = refreshKey >= 0 && hasPerm(Manifest.permission.RECORD_AUDIO)
    val contactsOk = refreshKey >= 0 && hasPerm(Manifest.permission.READ_CONTACTS)
    val callOk = refreshKey >= 0 && hasPerm(Manifest.permission.CALL_PHONE)
    val answerCallsOk = refreshKey >= 0 && if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        hasPerm(Manifest.permission.ANSWER_PHONE_CALLS)
    } else true
    val notifOk = refreshKey >= 0 && if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        hasPerm(Manifest.permission.POST_NOTIFICATIONS)
    } else true
    val overlayOk = refreshKey >= 0 && Settings.canDrawOverlays(context)
    val brightnessOk = refreshKey >= 0 && Settings.System.canWrite(context)
    val accessOk = refreshKey >= 0 && VaaniAccessibilityService.isEnabled(context)
    val notifListenerOk = refreshKey >= 0 && VaaniNotificationService.isEnabled(context)
    val batteryOk = refreshKey >= 0 && runCatching {
        val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(false)
    val permReadyCount = listOf(
        micOk, contactsOk, callOk, answerCallsOk, notifOk,
        overlayOk, brightnessOk, accessOk, notifListenerOk, batteryOk
    ).count { it }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ─── Studio Header ──────────────────────────────────────────────
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Studio", style = MaterialTheme.typography.headlineSmall, color = VaaniColors.Bone)
                    Text(
                        "Customize look, voice, AI brain & permissions.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = VaaniColors.Muted
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(VaaniColors.SurfaceElevated)
                            .border(0.8.dp, VaaniColors.BorderSubtle, RoundedCornerShape(10.dp))
                            .springClickable(onClick = onOpenTraces)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "Traces →",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.2.sp
                            ),
                            color = VaaniColors.Bone
                        )
                    }
                    StudioBadge(
                        text = if (state.appTheme.isLight) "LIGHT" else "DARK",
                        tint = VaaniColors.DustyRed
                    )
                }
            }
        }

        // ─── Compact Live Preview Hero Card ─────────────────────────────
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .studioCard(cornerRadius = 24.dp, elevation = 12.dp)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.avatarMode == AvatarMode.VRM_3D && customVrmFile != null) {
                    VrmAvatarView(
                        modelFile = customVrmFile,
                        modelVersion = state.vrmVersion,
                        useBuiltinAnime = !state.hasCustomVrm,
                        characterTag = state.characterId.name.lowercase(),
                        emotion = previewEmotion,
                        voicePhase = previewVoicePhase,
                        mouthAmplitude = previewMouthAmp,
                        pose = state.avatarPose,
                        framing = state.cameraFraming,
                        accentHex = state.appTheme.accentHex,
                        size = 104.dp,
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
                        size = 116.dp,
                        onTap = { onTestMood(AvatarEmotion.LAUGH) },
                        onDoubleTap = { onTestMood(AvatarEmotion.SHY) }
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${state.characterId.displayName} • ${state.appTheme.displayName}",
                        style = MaterialTheme.typography.titleMedium,
                        color = VaaniColors.Bone
                    )
                    if (!voiceStatus.isNullOrBlank()) {
                        val isOk = voiceStatus.startsWith("Playing: Sarvam") ||
                            voiceStatus.startsWith("Playing: ElevenLabs") ||
                            voiceStatus.startsWith("Playing: Gemini")
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = voiceStatus,
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                            color = if (isOk) VaaniColors.Sage else VaaniColors.Ochre,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Tap mood to preview voice",
                            style = MaterialTheme.typography.bodyMedium,
                            color = VaaniColors.Muted
                        )
                    }
                    Spacer(Modifier.height(9.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            AvatarEmotion.HAPPY to "Smile",
                            AvatarEmotion.LAUGH to "Laugh",
                            AvatarEmotion.SHY to "Shy",
                            AvatarEmotion.PLAYFUL to "Tease",
                            AvatarEmotion.ANGRY to "Pout",
                            AvatarEmotion.LOVE to "Love"
                        ).forEach { (mood, label) ->
                            val isActive = previewEmotion == mood
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (isActive) VaaniColors.DustyRedSoft else VaaniColors.SurfaceElevated)
                                    .border(
                                        1.dp,
                                        if (isActive) VaaniColors.DustyRed.copy(alpha = 0.55f) else Color.Transparent,
                                        RoundedCornerShape(9.dp)
                                    )
                                    .springClickable { onTestMood(mood) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        letterSpacing = 0.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (isActive) VaaniColors.DustyRed else VaaniColors.Bone,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // ─── Studio Segmented Sub-Tab Bar ───────────────────────────────
        item {
            StudioSegmentedBar(
                items = listOf("Look", "Voice", "AI", "Access", "Info"),
                selectedIndex = studioTab,
                onSelect = { studioTab = it },
                height = 44.dp
            )
        }

        // ─── Active Sub-Tab Panel ───────────────────────────────────────
        item {
            AnimatedContent(
                targetState = studioTab,
                transitionSpec = { fadeIn(tween(190)) togetherWith fadeOut(tween(140)) },
                label = "studio_subtab"
            ) { tab ->
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    when (tab) {
                        0 -> StudioLookTab(
                            state = state,
                            onSelectTheme = onSelectTheme,
                            onSelectBackground = onSelectBackground,
                            onSelectBubbleStyle = onSelectBubbleStyle,
                            onSelectCharacter = onSelectCharacter,
                            onSelectAvatarMode = onSelectAvatarMode,
                            onPickVrmFile = onPickVrmFile,
                            onClearVrmFile = onClearVrmFile,
                            onSelectPose = onSelectPose,
                            onSelectFraming = onSelectFraming,
                            onSelectFrame = onSelectFrame,
                            onSelectParticles = onSelectParticles
                        )
                        1 -> StudioVoiceTab(
                            state = state,
                            showSarvamKey = showSarvamKey,
                            showElevenKey = showElevenKey,
                            onToggleSarvamKey = { showSarvamKey = !showSarvamKey },
                            onToggleElevenKey = { showElevenKey = !showElevenKey },
                            onSelectVoiceEngine = onSelectVoiceEngine,
                            onSelectSarvamVoice = onSelectSarvamVoice,
                            onSarvamKeyChange = onSarvamKeyChange,
                            onSelectGeminiVoice = onSelectGeminiVoice,
                            onElevenLabsKeyChange = onElevenLabsKeyChange,
                            onElevenLabsVoiceIdChange = onElevenLabsVoiceIdChange,
                            onSelectVoiceStyle = onSelectVoiceStyle,
                            onVoiceSpeedChange = onVoiceSpeedChange,
                            onVoicePitchChange = onVoicePitchChange,
                            onCustomTtsUrlChange = onCustomTtsUrlChange,
                            onPreviewVoice = { onTestMood(AvatarEmotion.LAUGH) },
                            onLanguageChange = onLanguageChange,
                            onContinuousModeChange = onContinuousModeChange,
                            onWhisperSttChange = onWhisperSttChange,
                            onLiveCallModeChange = onLiveCallModeChange,
                            onWakeWordModeChange = onWakeWordModeChange,
                            onCutePersonalityChange = onCutePersonalityChange,
                            onAutoSpeakChange = onAutoSpeakChange,
                            onConfirmSensitiveChange = onConfirmSensitiveChange,
                            onBubbleToggle = { enable ->
                                if (enable && !Settings.canDrawOverlays(context)) {
                                    context.startActivity(
                                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                } else {
                                    onBubbleToggle(enable)
                                }
                            }
                        )
                        2 -> StudioAiTab(
                            state = state,
                            showKey = showKey,
                            onToggleKey = { showKey = !showKey },
                            onSelectProvider = onSelectProvider,
                            onApiKeyChange = onApiKeyChange,
                            onModelChange = onModelChange,
                            onAssistantNameChange = onAssistantNameChange,
                            onUserNameChange = onUserNameChange,
                            onUserNicknameChange = onUserNicknameChange,
                            onDualBrainModeChange = onDualBrainModeChange,
                            onSelectPhoneEngineMode = onSelectPhoneEngineMode,
                            onCustomLlmBaseUrlChange = onCustomLlmBaseUrlChange,
                            onMorningBriefCityChange = onMorningBriefCityChange,
                            onPrivacyShieldChange = onPrivacyShieldChange,
                            onOfflineFirstChange = onOfflineFirstChange,
                            onEcoModeChange = onEcoModeChange,
                            onMaxToolStepsChange = onMaxToolStepsChange,
                            onSelectCreativity = onSelectCreativity,
                            onSelectReplyLength = onSelectReplyLength,
                            onBubbleIdleAutoOffChange = onBubbleIdleAutoOffChange
                        )
                        3 -> StudioAccessTab(
                            permReadyCount = permReadyCount,
                            accessOk = accessOk,
                            notifListenerOk = notifListenerOk,
                            batteryOk = batteryOk,
                            micOk = micOk,
                            contactsOk = contactsOk,
                            callOk = callOk,
                            answerCallsOk = answerCallsOk,
                            notifOk = notifOk,
                            overlayOk = overlayOk,
                            brightnessOk = brightnessOk,
                            onRequestRuntimePermissions = onRequestRuntimePermissions
                        )
                        else -> StudioInfoTab(
                            assistantName = state.assistantName,
                            onOpenTraces = onOpenTraces
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioLookTab(
    state: SettingsUiState,
    onSelectTheme: (AppThemeId) -> Unit,
    onSelectBackground: (BackgroundStyle) -> Unit,
    onSelectBubbleStyle: (BubbleStyle) -> Unit,
    onSelectCharacter: (CharacterId) -> Unit,
    onSelectAvatarMode: (AvatarMode) -> Unit,
    onPickVrmFile: () -> Unit,
    onClearVrmFile: () -> Unit,
    onSelectPose: (AvatarPose) -> Unit,
    onSelectFraming: (CameraFraming) -> Unit,
    onSelectFrame: (AvatarFrame) -> Unit,
    onSelectParticles: (ParticleStyle) -> Unit
) {
    // 1. Visual Theme Swatch Carousel (zero orphan rows + accurate live count)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val themes = AppThemeId.entries
        val lightCount = themes.count { it.isLight }
        val darkCount = themes.size - lightCount
        StudioSectionHeader("Studio Palette", badge = "$lightCount LIGHT • $darkCount DARK")
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(themes) { theme ->
                ThemePreviewTile(
                    theme = theme,
                    selected = theme == state.appTheme,
                    modifier = Modifier.width(114.dp),
                    onClick = { onSelectTheme(theme) }
                )
            }
        }
    }

    // 2. Character Selector (2×2 Grid)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioSectionHeader("Companion Character")
        CharacterId.entries.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { ch ->
                    val selected = ch == state.characterId
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .studioCard(
                                cornerRadius = 18.dp,
                                elevation = if (selected) 8.dp else 4.dp,
                                surfaceColor = if (selected) VaaniColors.DustyRedSoft else VaaniColors.Surface,
                                borderColor = if (selected) VaaniColors.DustyRed else VaaniColors.BorderSubtle
                            )
                            .springClickable { onSelectCharacter(ch) }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(ch.displayName, style = MaterialTheme.typography.titleMedium, color = VaaniColors.Bone)
                            if (selected) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(VaaniColors.DustyRed))
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(ch.subtitle, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), color = VaaniColors.Muted)
                    }
                }
            }
        }
    }

    // 3. 2D / 3D VRM Card
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioSectionHeader("Avatar Engine")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 22.dp, elevation = 8.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StudioSegmentedBar(
                items = AvatarMode.entries.map { it.label },
                selectedIndex = AvatarMode.entries.indexOf(state.avatarMode),
                onSelect = { idx ->
                    val mode = AvatarMode.entries[idx]
                    onSelectAvatarMode(mode)
                }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(VaaniColors.SurfaceElevated)
                        .springClickable(onClick = onPickVrmFile)
                        .padding(vertical = 11.dp),
                    contentAlignment = Alignment.Center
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
                            .springClickable(onClick = onClearVrmFile)
                            .padding(vertical = 11.dp, horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Reset", style = MaterialTheme.typography.labelMedium, color = VaaniColors.DustyRed)
                    }
                }
            }
            Text(
                if (state.hasCustomVrm) "Loaded: ${state.vrmModelName} • Drag to rotate, pinch to zoom."
                else "Import free VRoid Studio (.vrm) or GLB avatars for real-time 3D.",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                color = if (state.hasCustomVrm) VaaniColors.Sage else VaaniColors.Muted
            )
        }
    }

    // 4. Dedicated Live Floating Bubble Customizer Card
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioSectionHeader("Floating Bubble", badge = "LIVE PREVIEW")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 22.dp, elevation = 8.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BubbleStyleLivePreview(style = state.bubbleStyle)
            ChipSection("Style", BubbleStyle.entries.map { it.label }, BubbleStyle.entries.indexOf(state.bubbleStyle)) {
                onSelectBubbleStyle(BubbleStyle.entries[it])
            }
        }
    }

    // 5. Styling Controls Card (Pose, Frame/Framing, Mood FX, Background)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioSectionHeader("Styling & Atmosphere")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 22.dp, elevation = 8.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ChipSection("Pose & Motion", AvatarPose.entries.map { it.label }, AvatarPose.entries.indexOf(state.avatarPose)) {
                onSelectPose(AvatarPose.entries[it])
            }
            if (state.avatarMode == AvatarMode.VRM_3D) {
                ChipSection("3D Camera Framing", CameraFraming.entries.map { it.label }, CameraFraming.entries.indexOf(state.cameraFraming)) {
                    onSelectFraming(CameraFraming.entries[it])
                }
            } else {
                ChipSection("Portrait Frame", AvatarFrame.entries.map { it.label }, AvatarFrame.entries.indexOf(state.avatarFrame)) {
                    onSelectFrame(AvatarFrame.entries[it])
                }
                ChipSection("Floating Mood FX", ParticleStyle.entries.map { it.label }, ParticleStyle.entries.indexOf(state.particleStyle)) {
                    onSelectParticles(ParticleStyle.entries[it])
                }
            }
            ChipSection("Ambient Backdrop", BackgroundStyle.entries.map { it.label }, BackgroundStyle.entries.indexOf(state.backgroundStyle)) {
                onSelectBackground(BackgroundStyle.entries[it])
            }
        }
    }
}

@Composable
private fun ThemePreviewTile(
    theme: AppThemeId,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = Color(theme.bgHex)
    val card = Color(theme.surfaceHex)
    val ink = Color(theme.primaryHex)
    val accent = Color(theme.accentHex)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(card)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) accent else Color(theme.borderHex),
                shape = RoundedCornerShape(16.dp)
            )
            .springClickable(onClick = onClick)
            .padding(8.dp)
    ) {
        // Mini UI preview mockup
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(bg)
                .padding(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.align(Alignment.CenterStart)
            ) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(accent))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.width(26.dp).height(4.dp).clip(CircleShape).background(ink.copy(alpha = 0.85f)))
                    Box(Modifier.width(16.dp).height(3.dp).clip(CircleShape).background(ink.copy(alpha = 0.35f)))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = theme.displayName,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 0.sp
                ),
                color = ink,
                maxLines = 1
            )
            if (theme.isLight) {
                Text("☀", fontSize = 9.sp, color = accent)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipSection(
    label: String,
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.8.sp),
            color = VaaniColors.Muted
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            items.forEachIndexed { idx, text ->
                val active = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) VaaniColors.DustyRedSoft else VaaniColors.SurfaceElevated)
                        .border(1.dp, if (active) VaaniColors.DustyRed else Color.Transparent, RoundedCornerShape(10.dp))
                        .springClickable { onSelect(idx) }
                        .padding(horizontal = 11.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (active) VaaniColors.DustyRed else VaaniColors.Bone
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioVoiceTab(
    state: SettingsUiState,
    showSarvamKey: Boolean,
    showElevenKey: Boolean,
    onToggleSarvamKey: () -> Unit,
    onToggleElevenKey: () -> Unit,
    onSelectVoiceEngine: (VoiceEngine) -> Unit,
    onSelectSarvamVoice: (SarvamVoice) -> Unit,
    onSarvamKeyChange: (String) -> Unit,
    onSelectGeminiVoice: (GeminiVoice) -> Unit,
    onElevenLabsKeyChange: (String) -> Unit,
    onElevenLabsVoiceIdChange: (String) -> Unit,
    onSelectVoiceStyle: (VoiceStylePreset) -> Unit,
    onVoiceSpeedChange: (Float) -> Unit,
    onVoicePitchChange: (Float) -> Unit,
    onCustomTtsUrlChange: (String) -> Unit,
    onPreviewVoice: () -> Unit,
    onLanguageChange: (VoiceLanguage) -> Unit,
    onContinuousModeChange: (Boolean) -> Unit,
    onWhisperSttChange: (Boolean) -> Unit,
    onLiveCallModeChange: (Boolean) -> Unit,
    onWakeWordModeChange: (Boolean) -> Unit,
    onCutePersonalityChange: (Boolean) -> Unit,
    onAutoSpeakChange: (Boolean) -> Unit,
    onConfirmSensitiveChange: (Boolean) -> Unit,
    onBubbleToggle: (Boolean) -> Unit
) {
    // 1. Voice Engine Selector
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioSectionHeader("Voice Engine", badge = "INDIAN HINDI")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 22.dp, elevation = 8.dp)
        ) {
            VoiceEngine.entries.forEachIndexed { idx, engine ->
                val selected = engine == state.voiceEngine
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (selected) VaaniColors.DustyRedSoft else Color.Transparent)
                        .springClickable(scaleDown = 0.985f) { onSelectVoiceEngine(engine) }
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                engine.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) VaaniColors.DustyRed else VaaniColors.Bone
                            )
                            if (engine == VoiceEngine.SARVAM) {
                                Spacer(Modifier.width(7.dp))
                                StudioBadge("BEST", tint = VaaniColors.Sage)
                            }
                        }
                        Text(engine.subtitle, style = MaterialTheme.typography.bodyMedium, color = VaaniColors.Muted)
                    }
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(if (selected) VaaniColors.DustyRed else VaaniColors.SurfaceElevated)
                            .border(1.dp, if (selected) VaaniColors.DustyRed else VaaniColors.Border, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White))
                    }
                }
                if (idx < VoiceEngine.entries.lastIndex) StudioInsetDivider()
            }
        }
    }

    // 2. Active Engine Config Card
    if (state.voiceEngine == VoiceEngine.SARVAM) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 22.dp, elevation = 8.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ChipSection("Indian Hindi Girl Voices", SarvamVoice.entries.map { it.label }, SarvamVoice.entries.indexOf(state.sarvamVoice)) {
                onSelectSarvamVoice(SarvamVoice.entries[it])
            }
            OutlinedTextField(
                value = state.sarvamApiKey,
                onValueChange = onSarvamKeyChange,
                label = { Text("Sarvam AI API Key") },
                placeholder = { Text("sk_... / subscription key", color = VaaniColors.Muted) },
                supportingText = {
                    val warning = com.vaani.assistant.data.ai.ApiKeyValidator.validateVoiceKey("Sarvam", state.sarvamApiKey)
                    if (warning != null) {
                        Text(warning, style = MaterialTheme.typography.labelSmall, color = VaaniColors.DustyRed)
                    } else {
                        val saved = if (state.sarvamApiKey.isNotBlank()) "Saved ✓ • " else ""
                        Text("${saved}Free credits: dashboard.sarvam.ai", style = MaterialTheme.typography.labelSmall, color = if (state.sarvamApiKey.isNotBlank()) VaaniColors.Sage else VaaniColors.Muted)
                    }
                },
                singleLine = true,
                visualTransformation = if (showSarvamKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = onToggleSarvamKey) {
                        Icon(if (showSarvamKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null, tint = VaaniColors.Taupe)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = studioTextFieldColors()
            )
        }
    } else if (state.voiceEngine == VoiceEngine.GEMINI_TTS) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 22.dp, elevation = 8.dp)
                .padding(14.dp)
        ) {
            ChipSection("Gemini Cute Voices", GeminiVoice.entries.map { it.label }, GeminiVoice.entries.indexOf(state.geminiVoice)) {
                onSelectGeminiVoice(GeminiVoice.entries[it])
            }
        }
    } else if (state.voiceEngine == VoiceEngine.ELEVENLABS) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 22.dp, elevation = 8.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ChipSection(
                "Cute Voice Presets",
                ElevenVoicePreset.entries.map { it.label },
                ElevenVoicePreset.entries.indexOfFirst { it.voiceId == state.elevenLabsVoiceId }
            ) {
                onElevenLabsVoiceIdChange(ElevenVoicePreset.entries[it].voiceId)
            }
            OutlinedTextField(
                value = state.elevenLabsApiKey,
                onValueChange = onElevenLabsKeyChange,
                label = { Text("ElevenLabs API Key") },
                placeholder = { Text("sk_...", color = VaaniColors.Muted) },
                supportingText = {
                    val warning = com.vaani.assistant.data.ai.ApiKeyValidator.validateVoiceKey("ElevenLabs", state.elevenLabsApiKey)
                    if (warning != null) {
                        Text(warning, style = MaterialTheme.typography.labelSmall, color = VaaniColors.DustyRed)
                    } else {
                        val saved = if (state.elevenLabsApiKey.isNotBlank()) "Saved ✓ • " else ""
                        Text("${saved}elevenlabs.io → Profile → API Keys", style = MaterialTheme.typography.labelSmall, color = if (state.elevenLabsApiKey.isNotBlank()) VaaniColors.Sage else VaaniColors.Muted)
                    }
                },
                singleLine = true,
                visualTransformation = if (showElevenKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = onToggleElevenKey) {
                        Icon(if (showElevenKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null, tint = VaaniColors.Taupe)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = studioTextFieldColors()
            )
            OutlinedTextField(
                value = state.elevenLabsVoiceId,
                onValueChange = onElevenLabsVoiceIdChange,
                label = { Text("Custom Voice ID (Optional)") },
                supportingText = {
                    Text(
                        "Free API locks community Voice Library IDs (402). App auto-falls back to Jessica / Sarvam Simran / Gemini Leda!",
                        style = MaterialTheme.typography.labelSmall,
                        color = VaaniColors.Ochre
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = studioTextFieldColors()
            )
        }
    }

    // 2b. Custom Voice Panel (Style Presets, Speed/Pitch Sliders, Live Preview & Optional Self-Hosted Server)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioSectionHeader("Custom Voice Panel", badge = "FREE TUNING")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 22.dp, elevation = 8.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ChipSection(
                "Voice Style Preset",
                VoiceStylePreset.entries.map { it.label },
                VoiceStylePreset.entries.indexOf(state.voiceStylePreset)
            ) {
                onSelectVoiceStyle(VoiceStylePreset.entries[it])
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Speed", style = MaterialTheme.typography.labelMedium, color = VaaniColors.Bone)
                    Text("${"%.2f".format(state.voiceSpeed)}x", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = VaaniColors.DustyRed)
                }
                Slider(
                    value = state.voiceSpeed,
                    onValueChange = onVoiceSpeedChange,
                    valueRange = 0.80f..1.28f,
                    colors = SliderDefaults.colors(
                        thumbColor = VaaniColors.DustyRed,
                        activeTrackColor = VaaniColors.DustyRed,
                        inactiveTrackColor = VaaniColors.SurfaceElevated
                    )
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Pitch (Cute Brightness)", style = MaterialTheme.typography.labelMedium, color = VaaniColors.Bone)
                    Text("${"%.2f".format(state.voicePitch)}x", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = VaaniColors.DustyRed)
                }
                Slider(
                    value = state.voicePitch,
                    onValueChange = onVoicePitchChange,
                    valueRange = 0.85f..1.30f,
                    colors = SliderDefaults.colors(
                        thumbColor = VaaniColors.DustyRed,
                        activeTrackColor = VaaniColors.DustyRed,
                        inactiveTrackColor = VaaniColors.SurfaceElevated
                    )
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(VaaniColors.DustyRed)
                    .springClickable(onClick = onPreviewVoice)
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                    Text(
                        "▶ Preview Voice (${state.voiceStylePreset.label})",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (VaaniColors.IsLight) Color.White else Color(0xFF060913)
                    )
            }
            OutlinedTextField(
                value = state.customTtsUrl,
                onValueChange = onCustomTtsUrlChange,
                label = { Text("Custom Voice Server URL (Optional)") },
                placeholder = { Text("https://your-colab-or-hf-space/tts", color = VaaniColors.Muted) },
                supportingText = {
                    Text(
                        "Self-hosted F5-TTS / Chatterbox / XTTS endpoint returning audio/mp3 or wav.",
                        style = MaterialTheme.typography.labelSmall,
                        color = VaaniColors.Muted
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = studioTextFieldColors()
            )
        }
    }

    // 3. Language Segmented Control
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioSectionHeader("Voice Language")
        StudioSegmentedBar(
            items = VoiceLanguage.entries.map { it.label },
            selectedIndex = VoiceLanguage.entries.indexOf(state.voiceLanguage),
            onSelect = { onLanguageChange(VoiceLanguage.entries[it]) }
        )
    }

    // 4. Apple-Style Grouped Inset Behavior Switches
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioSectionHeader("Conversation & Behavior")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 22.dp, elevation = 8.dp)
        ) {
            InsetToggleRow("Real-Time Call Mode (Gemini 3.8 Live)", "Free-tier natural voice, instant barge-in & phone control (needs Gemini key)", state.liveCallMode, onLiveCallModeChange)
            StudioInsetDivider()
            InsetToggleRow("Hands-free continuous chat", "Auto-reopens mic after each reply", state.continuousVoiceMode, onContinuousModeChange)
            StudioInsetDivider()
            InsetToggleRow("HD Hindi Mic (Groq Whisper)", "Sharper Hindi/Hinglish STT when Groq key saved", state.whisperSttEnabled, onWhisperSttChange)
            StudioInsetDivider()
            InsetToggleRow("Wake word (\"Bhumika\")", "Say 'Bhumika' to wake live bubble (uses mic)", state.wakeWordMode, onWakeWordModeChange)
            StudioInsetDivider()
            InsetToggleRow("Sweet & shy mood", "Natural giggles, warmth & soft tone", state.cutePersonality, onCutePersonalityChange)
            StudioInsetDivider()
            InsetToggleRow("Auto-speak replies", "Reads every response out loud", state.autoSpeak, onAutoSpeakChange)
            StudioInsetDivider()
            InsetToggleRow("Confirm calls & replies", "Ask before calls, WA or SMS", state.confirmSensitive, onConfirmSensitiveChange)
            StudioInsetDivider()
            InsetToggleRow("Live Screen Agent bubble", "Tap orb over any app for live voice & tap ripples", state.bubbleEnabled, onBubbleToggle)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioAiTab(
    state: SettingsUiState,
    showKey: Boolean,
    onToggleKey: () -> Unit,
    onSelectProvider: (AiProvider) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onModelChange: (String) -> Unit,
    onAssistantNameChange: (String) -> Unit,
    onUserNameChange: (String) -> Unit,
    onUserNicknameChange: (String) -> Unit,
    onDualBrainModeChange: (Boolean) -> Unit,
    onSelectPhoneEngineMode: (PhoneEngineMode) -> Unit,
    onCustomLlmBaseUrlChange: (String) -> Unit,
    onMorningBriefCityChange: (String) -> Unit,
    onPrivacyShieldChange: (Boolean) -> Unit,
    onOfflineFirstChange: (Boolean) -> Unit,
    onEcoModeChange: (Boolean) -> Unit,
    onMaxToolStepsChange: (Int) -> Unit,
    onSelectCreativity: (AiCreativityPreset) -> Unit,
    onSelectReplyLength: (ReplyLengthPreset) -> Unit,
    onBubbleIdleAutoOffChange: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioSectionHeader(
            "AI Brain Pool (Auto-Failover)",
            badge = "${state.readyPoolCount} POOL${if (state.readyPoolCount == 1) "" else "S"} READY",
            badgeTint = if (state.readyPoolCount >= 2) VaaniColors.Sage else VaaniColors.DustyRed
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            AiProvider.entries.forEach { p ->
                val selected = p == state.provider
                val hasKey = p in state.readyProviders
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) VaaniColors.DustyRedSoft else VaaniColors.SurfaceElevated)
                        .border(
                            1.dp,
                            if (selected) VaaniColors.DustyRed else VaaniColors.BorderSubtle,
                            RoundedCornerShape(12.dp)
                        )
                        .springClickable { onSelectProvider(p) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (hasKey) VaaniColors.Sage else VaaniColors.Muted.copy(alpha = 0.35f))
                    )
                    Text(
                        p.displayName,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) VaaniColors.DustyRed else VaaniColors.Bone
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 22.dp, elevation = 8.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.provider == AiProvider.CUSTOM) {
                OutlinedTextField(
                    value = state.customLlmBaseUrl,
                    onValueChange = onCustomLlmBaseUrlChange,
                    label = { Text("OpenAI-Compatible Base URL") },
                    placeholder = { Text("https://... / http://192.168.x.x:3001/v1", color = VaaniColors.Muted) },
                    supportingText = {
                        Text(
                            "Plug in FreeLLMAPI, NVIDIA NIM, GitHub Models, or any /v1 endpoint.",
                            style = MaterialTheme.typography.labelSmall,
                            color = VaaniColors.Muted
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = studioTextFieldColors()
                )
                val presets = listOf(
                    "Cloudflare Proxy" to "https://bhumika-proxy.your-name.workers.dev/v1",
                    "FreeLLMAPI" to "http://localhost:3001/v1",
                    "NVIDIA NIM" to "https://integrate.api.nvidia.com/v1",
                    "GitHub Models" to "https://models.inference.ai.azure.com"
                )
                ChipSection("Quick Endpoint Presets", presets.map { it.first }, presets.indexOfFirst { it.second == state.customLlmBaseUrl }) {
                    onCustomLlmBaseUrlChange(presets[it].second)
                }
            }
            OutlinedTextField(
                value = state.apiKey,
                onValueChange = onApiKeyChange,
                label = { Text("${state.provider.displayName} API Key") },
                placeholder = { Text(state.provider.keyHint, color = VaaniColors.Muted) },
                supportingText = {
                    val warning = com.vaani.assistant.data.ai.ApiKeyValidator.validateProviderKey(state.provider, state.apiKey)
                    if (warning != null) {
                        Text(
                            warning,
                            style = MaterialTheme.typography.labelSmall,
                            color = VaaniColors.DustyRed
                        )
                    } else {
                        val saved = if (state.apiKey.isNotBlank()) "Saved ✓ • " else ""
                        Text(
                            "${saved}Stored locally • ${state.provider.keyConsoleUrl}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.apiKey.isNotBlank()) VaaniColors.Sage else VaaniColors.Muted
                        )
                    }
                },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = onToggleKey) {
                        Icon(if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null, tint = VaaniColors.Taupe)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = studioTextFieldColors()
            )
            OutlinedTextField(
                value = state.model,
                onValueChange = onModelChange,
                label = { Text("Model ID") },
                placeholder = { Text(state.provider.defaultModel, color = VaaniColors.Muted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = studioTextFieldColors()
            )
            if (state.provider == AiProvider.GEMINI) {
                val quickModels = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-flash-lite-latest")
                ChipSection("Fast Gemini Models (Auto-fallback ON)", quickModels, quickModels.indexOf(state.model)) {
                    onModelChange(quickModels[it])
                }
            } else if (state.provider == AiProvider.GROQ) {
                val groqModels = listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b", "qwen/qwen3.8-27b")
                ChipSection("Active Groq Models (Auto-fallback ON)", groqModels, groqModels.indexOf(state.model)) {
                    onModelChange(groqModels[it])
                }
            } else if (state.provider == AiProvider.OPENROUTER) {
                val orModels = listOf(
                    "nvidia/nemotron-3.5-super-vl:free",
                    "z-ai/glm-5.3:free",
                    "nvidia/nemotron-3.5-lightning:free",
                    "google/gemma-4-31b-it:free",
                    "openrouter/free"
                )
                ChipSection("OpenRouter Free Phone-Agent Models (Auto-fallback ON)", orModels, orModels.indexOf(state.model)) {
                    onModelChange(orModels[it])
                }
            } else if (state.provider == AiProvider.DEEPSEEK) {
                val dsModels = listOf("deepseek-chat", "deepseek-reasoner")
                ChipSection("DeepSeek Models (Chat = Full Tools)", dsModels, dsModels.indexOf(state.model)) {
                    onModelChange(dsModels[it])
                }
            } else if (state.provider == AiProvider.OPENAI) {
                val oaiModels = listOf("gpt-4.1-mini", "gpt-4.1", "gpt-4o-mini")
                ChipSection("OpenAI Models (Fast Tool Calling)", oaiModels, oaiModels.indexOf(state.model)) {
                    onModelChange(oaiModels[it])
                }
            } else if (state.provider == AiProvider.ANTHROPIC) {
                val claudeModels = listOf("claude-sonnet-4-5", "claude-haiku-4-5")
                ChipSection("Claude Models (Prompt Caching ON)", claudeModels, claudeModels.indexOf(state.model)) {
                    onModelChange(claudeModels[it])
                }
            } else if (state.provider == AiProvider.CEREBRAS) {
                val cbModels = listOf("llama-3.3-70b", "llama3.1-8b", "qwen-3-32b")
                ChipSection("Ultra-Fast Cerebras Models (1,000+ tok/s)", cbModels, cbModels.indexOf(state.model)) {
                    onModelChange(cbModels[it])
                }
            } else if (state.provider == AiProvider.MISTRAL) {
                val mModels = listOf("mistral-small-latest", "open-mistral-nemo")
                ChipSection("Free Mistral Models", mModels, mModels.indexOf(state.model)) {
                    onModelChange(mModels[it])
                }
            }
            StudioInsetDivider()
            InsetToggleRow("Dual-Brain Orchestrator", "Fast Groq for quick tasks + Smart Gemini for vision/multi-step", state.dualBrainMode, onDualBrainModeChange)
            StudioInsetDivider()
            ChipSection(
                "Phone Engine Mode (ARTEMIS Reliability)",
                PhoneEngineMode.entries.map { it.label },
                PhoneEngineMode.entries.indexOf(state.phoneEngineMode).coerceAtLeast(0)
            ) { onSelectPhoneEngineMode(PhoneEngineMode.entries[it]) }
            Text(
                state.phoneEngineMode.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = VaaniColors.Muted
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioSectionHeader("Optimization & Safety", badge = "v19.4", badgeTint = VaaniColors.Sage)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 22.dp, elevation = 8.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            InsetToggleRow("Privacy Shield", "Auto-hide API keys, OTPs & card numbers before cloud AI", state.privacyShieldEnabled, onPrivacyShieldChange)
            StudioInsetDivider()
            InsetToggleRow("Offline-First Fast Path", "Run local controls, math & Morning Brief with zero API quota", state.offlineFirstMode, onOfflineFirstChange)
            StudioInsetDivider()
            InsetToggleRow("Eco Performance Mode", "Shorter history (3 turns) & compact tokens for faster replies", state.ecoPerformanceMode, onEcoModeChange)
            StudioInsetDivider()
            val stepOptions = listOf(6, 12, 20)
            ChipSection(
                "Max Tool Steps Per Task",
                stepOptions.map { "$it steps" },
                stepOptions.indexOf(state.maxToolSteps).takeIf { it >= 0 } ?: 1
            ) { onMaxToolStepsChange(stepOptions[it]) }
            ChipSection(
                "AI Creativity (Temperature)",
                AiCreativityPreset.entries.map { it.label },
                AiCreativityPreset.entries.indexOf(state.aiCreativityPreset)
            ) { onSelectCreativity(AiCreativityPreset.entries[it]) }
            ChipSection(
                "Reply Length",
                ReplyLengthPreset.entries.map { it.label },
                ReplyLengthPreset.entries.indexOf(state.replyLengthPreset)
            ) { onSelectReplyLength(ReplyLengthPreset.entries[it]) }
            val idleOptions = listOf(0 to "Never", 5 to "5 min", 15 to "15 min")
            ChipSection(
                "Bubble Quiet Auto-Off (Battery Guard)",
                idleOptions.map { it.second },
                idleOptions.indexOfFirst { it.first == state.bubbleIdleAutoOffMin }.takeIf { it >= 0 } ?: 1
            ) { onBubbleIdleAutoOffChange(idleOptions[it].first) }
            OutlinedTextField(
                value = state.morningBriefCity,
                onValueChange = onMorningBriefCityChange,
                label = { Text("Morning Brief City (No API Key)") },
                placeholder = { Text("e.g. Pune, Delhi, Ranchi", color = VaaniColors.Muted) },
                supportingText = {
                    Text(
                        "Free Open-Meteo weather + top 3 India headlines + low battery alert.",
                        style = MaterialTheme.typography.labelSmall,
                        color = VaaniColors.Muted
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = studioTextFieldColors()
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioSectionHeader("Personalization")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 22.dp, elevation = 8.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = state.assistantName,
                    onValueChange = onAssistantNameChange,
                    label = { Text("Assistant Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = studioTextFieldColors()
                )
                OutlinedTextField(
                    value = state.userName,
                    onValueChange = onUserNameChange,
                    label = { Text("Your Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = studioTextFieldColors()
                )
            }
            val presets = listOf("Jaan", "Sir ji", "Mr.", "Dear", "Boss")
            val activeList = state.userNickname.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "SHE CALLS YOU (TAP MULTIPLE FOR AUTO-MIX)",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.8.sp),
                    color = VaaniColors.Muted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    val allActive = presets.all { p -> activeList.any { it.equals(p, ignoreCase = true) } }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (allActive) VaaniColors.DustyRedSoft else VaaniColors.SurfaceElevated)
                            .border(1.dp, if (allActive) VaaniColors.DustyRed else Color.Transparent, RoundedCornerShape(10.dp))
                            .springClickable { onUserNicknameChange(presets.joinToString(", ")) }
                            .padding(horizontal = 11.dp, vertical = 7.dp)
                    ) {
                        Text(
                            "✦ All Mix",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (allActive) VaaniColors.DustyRed else VaaniColors.Bone
                        )
                    }
                    presets.forEach { preset ->
                        val isOn = activeList.any { it.equals(preset, ignoreCase = true) }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isOn) VaaniColors.DustyRedSoft else VaaniColors.SurfaceElevated)
                                .border(1.dp, if (isOn) VaaniColors.DustyRed else Color.Transparent, RoundedCornerShape(10.dp))
                                .springClickable {
                                    val updated = if (isOn) {
                                        activeList.filterNot { it.equals(preset, ignoreCase = true) }.ifEmpty { listOf(preset) }
                                    } else {
                                        activeList + preset
                                    }
                                    onUserNicknameChange(updated.joinToString(", "))
                                }
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Text(
                                preset,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (isOn) FontWeight.Bold else FontWeight.Medium),
                                color = if (isOn) VaaniColors.DustyRed else VaaniColors.Bone
                            )
                        }
                    }
                }
            }
            OutlinedTextField(
                value = state.userNickname,
                onValueChange = onUserNicknameChange,
                label = { Text("Rotating Nicknames (comma-separated)") },
                placeholder = { Text("Jaan, Sir ji, Mr., Dear, Boss", color = VaaniColors.Muted) },
                supportingText = {
                    Text(
                        "Har baar alag-alag pyaare naam se bulayegi (auto-rotate)!",
                        style = MaterialTheme.typography.labelSmall,
                        color = VaaniColors.Sage
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = studioTextFieldColors()
            )
        }
    }
}

@Composable
private fun StudioAccessTab(
    permReadyCount: Int,
    accessOk: Boolean,
    notifListenerOk: Boolean,
    batteryOk: Boolean,
    micOk: Boolean,
    contactsOk: Boolean,
    callOk: Boolean,
    answerCallsOk: Boolean,
    notifOk: Boolean,
    overlayOk: Boolean,
    brightnessOk: Boolean,
    onRequestRuntimePermissions: (Array<String>) -> Unit
) {
    val context = LocalContext.current
    val totalPerms = 10
    val progress = permReadyCount / totalPerms.toFloat()

    // 1. All Access Readiness Hero Card
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .studioCard(cornerRadius = 22.dp, elevation = 10.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("All Access Control", style = MaterialTheme.typography.titleMedium, color = VaaniColors.Bone)
                Text(
                    if (permReadyCount == totalPerms) "All powers active — zero interruptions!" else "Enable missing items for full hands-free control.",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                    color = VaaniColors.Muted
                )
            }
            StudioBadge(
                "$permReadyCount / $totalPerms READY",
                tint = if (permReadyCount == totalPerms) VaaniColors.Sage else if (permReadyCount >= 7) VaaniColors.DustyRed else VaaniColors.Ochre
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(VaaniColors.SurfaceElevated)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0.05f, 1f))
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(if (permReadyCount == totalPerms) VaaniColors.Sage else VaaniColors.DustyRed)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(VaaniColors.DustyRed)
                    .springClickable {
                        val perms = buildList {
                            add(Manifest.permission.RECORD_AUDIO)
                            add(Manifest.permission.READ_CONTACTS)
                            add(Manifest.permission.CALL_PHONE)
                            add(Manifest.permission.READ_PHONE_STATE)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                add(Manifest.permission.ANSWER_PHONE_CALLS)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }.toTypedArray()
                        onRequestRuntimePermissions(perms)
                    }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Allow All Basic", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = Color(0xFF060913))
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(VaaniColors.SurfaceElevated)
                    .springClickable {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                    .padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("App Info (Unlock)", style = MaterialTheme.typography.labelMedium, color = VaaniColors.Bone)
            }
        }
        Text(
            "Android 13+ tip: Accessibility/Notification greyed out? Tap 'App Info (Unlock)' → top 3 dots → Allow restricted settings.",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
            color = VaaniColors.Muted
        )
    }

    // 2. Inset Permission Rows Card (10 essential capabilities)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StudioSectionHeader("System Access & Services", badge = "$permReadyCount/$totalPerms")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 22.dp, elevation = 8.dp)
        ) {
            InsetPermissionRow("Screen Control (Required)", "Scroll, swipe, tap, panel & call fallback", accessOk, "Open") {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            StudioInsetDivider()
            InsetPermissionRow("Battery Unrestricted", "Prevents Android from killing scroll/orb", batteryOk, "Open") {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                            .setData(Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }.onFailure {
                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            StudioInsetDivider()
            InsetPermissionRow("Answer / End Calls", "Hands-free 'call uthao / kaat do'", answerCallsOk) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    onRequestRuntimePermissions(arrayOf(Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.READ_PHONE_STATE))
                }
            }
            StudioInsetDivider()
            InsetPermissionRow("Notification Reader", "Read & voice-reply alerts", notifListenerOk, "Open") {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            StudioInsetDivider()
            InsetPermissionRow("Microphone", "Hands-free voice listening", micOk) {
                onRequestRuntimePermissions(arrayOf(Manifest.permission.RECORD_AUDIO))
            }
            StudioInsetDivider()
            InsetPermissionRow("Contacts", "Call/WhatsApp by name", contactsOk) {
                onRequestRuntimePermissions(arrayOf(Manifest.permission.READ_CONTACTS))
            }
            StudioInsetDivider()
            InsetPermissionRow("Direct Call", "Place call after confirm", callOk) {
                onRequestRuntimePermissions(arrayOf(Manifest.permission.CALL_PHONE))
            }
            StudioInsetDivider()
            InsetPermissionRow("Notifications", "Reminders & bubble alerts", notifOk) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    onRequestRuntimePermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                }
            }
            StudioInsetDivider()
            InsetPermissionRow("Floating Bubble Overlay", "Draw over other apps", overlayOk, "Open") {
                context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            StudioInsetDivider()
            InsetPermissionRow("Brightness Control", "Adjust screen brightness", brightnessOk, "Open") {
                context.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            StudioInsetDivider()
            InsetPermissionRow("Default Assistant", "Hold power/home trigger", false, "Open") {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure {
                    context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            StudioInsetDivider()
            val shizukuStatus = remember(permReadyCount, accessOk, batteryOk) { VaaniShizukuBridge.status(context) }
            InsetPermissionRow(
                title = "Shizuku Power Mode",
                subtitle = "Optional boost for scroll, panel & call control",
                granted = shizukuStatus == ShizukuStatus.READY,
                actionLabel = shizukuStatus.label
            ) {
                when (shizukuStatus) {
                    ShizukuStatus.NEEDS_PERMISSION -> VaaniShizukuBridge.requestPermission { }
                    ShizukuStatus.NOT_RUNNING -> {
                        val launch = context.packageManager.getLaunchIntentForPackage(VaaniShizukuBridge.SHIZUKU_PACKAGE)
                        if (launch != null) context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    ShizukuStatus.NOT_INSTALLED -> {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                    ShizukuStatus.READY -> Unit
                }
            }
        }
    }

    // 3. Safety Notice Card
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .studioCard(
                cornerRadius = 18.dp,
                elevation = 4.dp,
                surfaceColor = VaaniColors.SageSoft,
                borderColor = VaaniColors.Sage.copy(alpha = 0.25f)
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Shield, contentDescription = null, tint = VaaniColors.Sage, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            "Built-in safety: Banking, UPI, wallets, lock screen & password fields are always skipped.",
            style = MaterialTheme.typography.bodyMedium,
            color = VaaniColors.Bone
        )
    }
}

@Composable
private fun InsetToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = VaaniColors.Bone)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = VaaniColors.Muted)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = VaaniColors.DustyRed,
                uncheckedThumbColor = if (VaaniColors.IsLight) Color.White else VaaniColors.Taupe,
                uncheckedTrackColor = VaaniColors.Border
            )
        )
    }
}

@Composable
private fun InsetPermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String = "Allow",
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = VaaniColors.Bone)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = VaaniColors.Muted)
        }
        Spacer(Modifier.width(10.dp))
        if (granted) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "Granted", tint = VaaniColors.Sage, modifier = Modifier.size(22.dp))
        } else {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(VaaniColors.SurfaceElevated)
                    .springClickable(onClick = onClick)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = VaaniColors.Bone)
                if (actionLabel == "Open") {
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = VaaniColors.Bone, modifier = Modifier.size(12.dp))
                }
            }
        }
    }
}

@Composable
private fun studioTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = VaaniColors.SurfaceInput,
    unfocusedContainerColor = VaaniColors.SurfaceInput,
    focusedBorderColor = VaaniColors.DustyRed,
    unfocusedBorderColor = VaaniColors.BorderSubtle,
    focusedTextColor = VaaniColors.Bone,
    unfocusedTextColor = VaaniColors.Bone,
    focusedLabelColor = VaaniColors.DustyRed,
    unfocusedLabelColor = VaaniColors.Muted,
    cursorColor = VaaniColors.DustyRed
)

@Composable
private fun StudioInfoTab(
    assistantName: String,
    onOpenTraces: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Brand Identity Hero (Clean, zero emoji, studio editorial)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 24.dp)
                .padding(horizontal = 22.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            com.vaani.assistant.ui.components.StudioBrandMark(size = 56.dp, accent = VaaniColors.DustyRed)
            Spacer(Modifier.height(14.dp))
            Text(
                text = "$assistantName AI",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.6).sp
                ),
                color = VaaniColors.Bone
            )
            Spacer(Modifier.height(6.dp))
            StudioBadge(text = "VERSION 19.2 • SMART STT", tint = VaaniColors.DustyRed)
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Made with AmmuAicreation",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.2.sp
                ),
                color = VaaniColors.Bone
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "A calm, voice-first AI companion crafted for natural conversations and seamless everyday assistance on Android.",
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                color = VaaniColors.Muted,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }

        // Concise Professional Overview (no excessive internal tool dump)
        StudioSectionHeader("Overview")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 22.dp)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            InfoRow("Creator", "AmmuAicreation")
            StudioInsetDivider()
            InfoRow("Design System", "Atelier Studio")
            StudioInsetDivider()
            InfoRow("Platform", "Android 8.0+ (Kotlin & Compose)")
            StudioInsetDivider()
            InfoRow("Voice Engine", "Silero VAD • Whisper • Gemini Audio • Sarvam")
            StudioInsetDivider()
            InfoRow("AI Models", "Gemini • Claude • OpenAI • DeepSeek • Groq")
            StudioInsetDivider()
            InfoRow("Shared Access", "Personal Keys or Cloud Proxy")
            StudioInsetDivider()
            InfoRow("Release", "v19.2.0 (build 51)")
        }

        // Privacy & Trust Card
        StudioSectionHeader("Privacy & Trust")
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(cornerRadius = 22.dp)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Built with privacy at its core. Personal API keys remain stored strictly on your device, and sensitive banking, UPI, and password screens stay protected at all times.",
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 19.sp),
                color = VaaniColors.Muted
            )
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(VaaniColors.SurfaceElevated)
                    .border(0.8.dp, VaaniColors.BorderSubtle, RoundedCornerShape(12.dp))
                    .springClickable(onClick = onOpenTraces)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "View Activity Logs →",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = VaaniColors.Bone
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = VaaniColors.Muted
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = VaaniColors.Bone,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}
