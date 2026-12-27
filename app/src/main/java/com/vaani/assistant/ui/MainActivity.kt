package com.vaani.assistant.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.model.AvatarMode
import com.vaani.assistant.data.model.ChatMessage
import com.vaani.assistant.data.model.MessageRole
import com.vaani.assistant.data.model.PendingConfirmation
import com.vaani.assistant.data.model.ToolActionRecord
import com.vaani.assistant.data.model.VoicePhase
import com.vaani.assistant.ui.components.CuteAmbientBackground
import com.vaani.assistant.ui.components.MiniWaveBars
import com.vaani.assistant.ui.components.PremiumAccentText
import com.vaani.assistant.ui.components.VaaniAvatar3D
import com.vaani.assistant.ui.components.VoiceOrb
import com.vaani.assistant.ui.components.VrmAvatarView
import com.vaani.assistant.ui.components.springClickable
import com.vaani.assistant.ui.screens.CommandsScreen
import com.vaani.assistant.ui.screens.MemoryScreen
import com.vaani.assistant.ui.screens.StudioScreen
import com.vaani.assistant.ui.screens.WelcomeOverlay
import com.vaani.assistant.ui.theme.VaaniColors
import com.vaani.assistant.ui.theme.VaaniTheme

enum class AppTab(val label: String, val icon: ImageVector) {
    COMPANION("Bhumika", Icons.Rounded.AutoAwesome),
    COMMANDS("Hub", Icons.Rounded.Bolt),
    MEMORY("Memory", Icons.Rounded.Description),
    STUDIO("Studio", Icons.Rounded.Tune)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val isLight = VaaniColors.activeTheme.isLight
            LaunchedEffect(isLight) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = isLight
                controller.isAppearanceLightNavigationBars = isLight
            }
            VaaniTheme(themeId = VaaniColors.activeTheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = VaaniColors.Background) {
                    VaaniMainShell()
                }
            }
        }
    }
}

@Composable
fun VaaniMainShell(vm: AssistantViewModel = viewModel()) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val messages by vm.messages.collectAsState()
    val notes by vm.notes.collectAsState()
    val memories by vm.memories.collectAsState()
    val voicePhase by vm.voicePhase.collectAsState()
    val currentEmotion by vm.currentEmotion.collectAsState()
    val partialText by vm.voiceManager.partialText.collectAsState()
    val rmsLevel by vm.voiceManager.rmsLevel.collectAsState()
    val speechAmp by vm.voiceManager.speechAmplitude.collectAsState()
    val voiceStatus by vm.voiceManager.voiceStatus.collectAsState()
    val handsFreeActive by vm.handsFreeActive.collectAsState()
    val statusHint by vm.statusHint.collectAsState()
    val pendingConfirm by vm.pendingConfirmation.collectAsState()
    val settings by vm.settings.collectAsState()

    var currentTab by remember { mutableStateOf(AppTab.COMPANION) }
    var permRefreshKey by remember { mutableIntStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permRefreshKey++
                vm.refreshLocalData()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permRefreshKey++
        if (granted) vm.startVoice()
    }

    val multiPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permRefreshKey++ }

    val vrmPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importVrmModel(uri)
    }

    fun triggerMic() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (voicePhase != VoicePhase.IDLE) {
            vm.stopVoice()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            vm.startVoice()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    if (!settings.onboardingDone) {
        WelcomeOverlay(
            selectedCharacter = settings.characterId,
            selectedTheme = settings.appTheme,
            backgroundStyle = settings.backgroundStyle,
            onSelectCharacter = vm::selectCharacter,
            onSelectTheme = vm::selectAppTheme,
            onRequestPermissions = { perms -> multiPermLauncher.launch(perms) },
            onStart = vm::completeOnboarding
        )
        return
    }

    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Box(modifier = Modifier.fillMaxSize()) {
        CuteAmbientBackground(style = settings.backgroundStyle)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
        // ─── Active Screen with Smooth Crossfade ────────────────────────
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Crossfade(
                targetState = currentTab,
                animationSpec = tween(220),
                label = "tab_fade"
            ) { tab ->
                when (tab) {
                    AppTab.COMPANION -> CompanionTabContent(
                        messages = messages,
                        voicePhase = voicePhase,
                        currentEmotion = currentEmotion,
                        partialText = partialText,
                        rmsLevel = rmsLevel,
                        speechAmp = speechAmp,
                        statusHint = statusHint,
                        pendingConfirm = pendingConfirm,
                        settings = settings,
                        handsFreeActive = handsFreeActive,
                        customVrmFile = vm.customVrmFile,
                        imeOpen = imeOpen,
                        onClearChat = vm::clearChat,
                        onOpenStudio = { currentTab = AppTab.STUDIO },
                        onAvatarTap = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            vm.onAvatarTap()
                        },
                        onAvatarDoubleTap = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            vm.onAvatarDoubleTap()
                        },
                        onSubmitMessage = vm::submitUserMessage,
                        onConfirmPending = vm::confirmPendingAction,
                        onCancelPending = vm::cancelPendingAction,
                        onClearStatusHint = vm::clearStatusHint,
                        onTriggerMic = ::triggerMic
                    )
                    AppTab.COMMANDS -> CommandsScreen(
                        onRunPrompt = { prompt ->
                            currentTab = AppTab.COMPANION
                            vm.submitUserMessage(prompt)
                        },
                        onRunRoutine = { routineId ->
                            currentTab = AppTab.COMPANION
                            vm.runRoutine(routineId)
                        },
                        onQuickAction = { actionId ->
                            currentTab = AppTab.COMPANION
                            vm.runQuickAction(actionId)
                        }
                    )
                    AppTab.MEMORY -> MemoryScreen(
                        notes = notes,
                        memories = memories,
                        onAddNote = vm::addManualNote,
                        onToggleNote = vm::toggleNoteDone,
                        onDeleteNote = vm::deleteNote,
                        onDeleteMemory = vm::deleteMemory
                    )
                    AppTab.STUDIO -> StudioScreen(
                        state = settings,
                        previewEmotion = currentEmotion,
                        previewVoicePhase = voicePhase,
                        previewMouthAmp = speechAmp,
                        voiceStatus = voiceStatus,
                        refreshKey = permRefreshKey,
                        onSelectProvider = vm::selectProvider,
                        onApiKeyChange = vm::updateApiKey,
                        onModelChange = vm::updateModel,
                        onSelectVoiceEngine = vm::selectVoiceEngine,
                        onSelectGeminiVoice = vm::selectGeminiVoice,
                        onElevenLabsKeyChange = vm::updateElevenLabsKey,
                        onElevenLabsVoiceIdChange = vm::updateElevenLabsVoiceId,
                        onCutePersonalityChange = vm::updateCutePersonality,
                        onTestMood = vm::testVoiceMood,
                        onLanguageChange = vm::updateLanguage,
                        onAutoSpeakChange = vm::updateAutoSpeak,
                        onConfirmSensitiveChange = vm::updateConfirmSensitive,
                        onBubbleToggle = vm::setBubbleEnabled,
                        onRequestRuntimePermissions = { perms -> multiPermLauncher.launch(perms) },
                        onUserNameChange = vm::updateUserName,
                        onAssistantNameChange = vm::updateAssistantName,
                        customVrmFile = vm.customVrmFile,
                        onSelectAvatarMode = vm::selectAvatarMode,
                        onPickVrmFile = { vrmPickerLauncher.launch(arrayOf("*/*")) },
                        onClearVrmFile = vm::clearVrmModel,
                        onSelectTheme = vm::selectAppTheme,
                        onSelectPose = vm::selectAvatarPose,
                        onSelectFraming = vm::selectCameraFraming,
                        onSelectFrame = vm::selectAvatarFrame,
                        onSelectParticles = vm::selectParticleStyle,
                        onSelectBackground = vm::selectBackgroundStyle,
                        onSelectCharacter = vm::selectCharacter,
                        onContinuousModeChange = vm::updateContinuousVoiceMode,
                        onSarvamKeyChange = vm::updateSarvamKey,
                        onSelectSarvamVoice = vm::selectSarvamVoice
                    )
                }
            }
        }

        // ─── Flagship Bottom Navigation Bar ─────────────────────────────
        AnimatedVisibility(visible = !imeOpen, enter = fadeIn(), exit = fadeOut()) {
            VaaniBottomNavBar(
                currentTab = currentTab,
                companionLabel = settings.characterId.displayName,
                onSelect = { tab ->
                    if (tab != currentTab) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentTab = tab
                        if (tab == AppTab.MEMORY) vm.refreshLocalData()
                    }
                }
            )
        }
    }
    }
}

@Composable
private fun VaaniBottomNavBar(
    currentTab: AppTab,
    companionLabel: String = "Bhumika",
    onSelect: (AppTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(VaaniColors.Surface)
            .border(1.dp, VaaniColors.BorderSubtle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppTab.entries.forEach { tab ->
            val selected = tab == currentTab
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) VaaniColors.DustyRedSoft else Color.Transparent)
                    .springClickable { onSelect(tab) }
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = if (selected) VaaniColors.DustyRed else VaaniColors.Muted,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (tab == AppTab.COMPANION) companionLabel else tab.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (selected) VaaniColors.Bone else VaaniColors.Muted
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompanionTabContent(
    messages: List<ChatMessage>,
    voicePhase: VoicePhase,
    currentEmotion: AvatarEmotion,
    partialText: String,
    rmsLevel: Float,
    speechAmp: Float,
    statusHint: String?,
    pendingConfirm: PendingConfirmation?,
    settings: SettingsUiState,
    handsFreeActive: Boolean = false,
    customVrmFile: java.io.File,
    imeOpen: Boolean,
    onClearChat: () -> Unit,
    onOpenStudio: () -> Unit,
    onAvatarTap: () -> Unit,
    onAvatarDoubleTap: () -> Unit,
    onSubmitMessage: (String) -> Unit,
    onConfirmPending: () -> Unit,
    onCancelPending: () -> Unit,
    onClearStatusHint: () -> Unit,
    onTriggerMic: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val targetAvatarSize = when {
        imeOpen -> 86.dp
        messages.isEmpty() -> 240.dp
        else -> 134.dp
    }
    val avatarSize by animateDpAsState(
        targetValue = targetAvatarSize,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "avatarSize"
    )

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Minimal Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (settings.hasApiKey) VaaniColors.Sage else VaaniColors.Ochre)
            )
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenStudio)
            ) {
                PremiumAccentText(
                    text = settings.assistantName,
                    style = MaterialTheme.typography.titleMedium.copy(
                        letterSpacing = 0.2.sp
                    )
                )
                Text(
                    text = if (settings.hasApiKey) {
                        "${settings.provider.displayName} • ${settings.voiceEngine.displayName}"
                    } else {
                        "Offline mode • Tap to open Studio"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = VaaniColors.Muted
                )
            }
            if (messages.isNotEmpty()) {
                IconButton(onClick = onClearChat, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear chat", tint = VaaniColors.Taupe, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Live Companion Stage (2D Anime Girl OR True 3D VRM/GLB Model)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (settings.avatarMode == AvatarMode.VRM_3D && settings.hasCustomVrm) {
                VrmAvatarView(
                    modelFile = customVrmFile,
                    modelVersion = settings.vrmVersion,
                    emotion = currentEmotion,
                    voicePhase = voicePhase,
                    mouthAmplitude = speechAmp,
                    pose = settings.avatarPose,
                    framing = settings.cameraFraming,
                    accentHex = settings.appTheme.accentHex,
                    size = avatarSize,
                    onDoubleTap = onAvatarDoubleTap
                )
            } else {
                VaaniAvatar3D(
                    emotion = currentEmotion,
                    voicePhase = voicePhase,
                    mouthAmplitude = speechAmp,
                    listeningRms = rmsLevel,
                    frameStyle = settings.avatarFrame,
                    particleStyle = settings.particleStyle,
                    pose = settings.avatarPose,
                    characterId = settings.characterId,
                    size = avatarSize,
                    onTap = onAvatarTap,
                    onDoubleTap = onAvatarDoubleTap
                )
            }

            AnimatedVisibility(visible = !imeOpen, enter = fadeIn(), exit = fadeOut()) {
                val moodColor = when (if (voicePhase == VoicePhase.LISTENING) AvatarEmotion.LISTENING else currentEmotion) {
                    AvatarEmotion.SHY, AvatarEmotion.LOVE -> Color(0xFFE07D82)
                    AvatarEmotion.LAUGH, AvatarEmotion.HAPPY -> VaaniColors.Bone
                    AvatarEmotion.LISTENING -> VaaniColors.DustyRed
                    AvatarEmotion.THINKING -> VaaniColors.Ochre
                    else -> VaaniColors.Taupe
                }
                val moodLabel = when {
                    handsFreeActive && voicePhase == VoicePhase.LISTENING -> "Hands-Free • Listening"
                    handsFreeActive && voicePhase == VoicePhase.SPEAKING -> "Hands-Free • ${currentEmotion.label}"
                    voicePhase == VoicePhase.LISTENING -> "Listening"
                    voicePhase == VoicePhase.THINKING -> "Thinking"
                    voicePhase == VoicePhase.SPEAKING -> currentEmotion.label
                    else -> currentEmotion.label
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(VaaniColors.SurfaceElevated)
                        .border(1.dp, VaaniColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (messages.isEmpty()) "$moodLabel • Tap ya double-tap karo" else moodLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = moodColor
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(VaaniColors.BorderSubtle))

        // Messages / Empty State
        if (messages.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (settings.userName.isNotBlank()) "Namaste, ${settings.userName}" else "Bolo, kya karna hai?",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Phone control, WhatsApp/Insta actions & cute expressive chat.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = VaaniColors.Muted
                    )
                    Spacer(Modifier.height(16.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "Tum bahut cute ho",
                            "Koi funny joke sunao",
                            "Instagram kholo aur post like karo",
                            "Flashlight on karo",
                            "Battery kitni hai?",
                            "Meri notifications padho"
                        ).forEach { sample ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(VaaniColors.SurfaceElevated)
                                    .border(1.dp, VaaniColors.Border, RoundedCornerShape(10.dp))
                                    .springClickable { onSubmitMessage(sample) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(sample, style = MaterialTheme.typography.labelMedium, color = VaaniColors.Bone)
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    ChatBubble(
                        msg = msg,
                        modifier = Modifier.animateItem(
                            fadeInSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            placementSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
                        )
                    )
                }
            }
        }

        // Confirmation Banner
        AnimatedVisibility(
            visible = pendingConfirm != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut()
        ) {
            pendingConfirm?.let { pending ->
                ConfirmationBanner(pending, onConfirmPending, onCancelPending)
            }
        }

        // Live Listening / Thinking / Error Hint
        AnimatedVisibility(
            visible = voicePhase == VoicePhase.LISTENING || voicePhase == VoicePhase.THINKING || statusHint != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when {
                    voicePhase == VoicePhase.LISTENING -> {
                        MiniWaveBars(rmsLevel = rmsLevel, color = VaaniColors.DustyRed)
                        Spacer(Modifier.height(4.dp))
                        Text(partialText.ifBlank { "Sun rahi hoon..." }, style = MaterialTheme.typography.bodyMedium, color = VaaniColors.Bone)
                    }
                    voicePhase == VoicePhase.THINKING -> {
                        Text("Soch rahi hoon...", style = MaterialTheme.typography.labelMedium, color = VaaniColors.Ochre)
                    }
                    statusHint != null -> {
                        Text(
                            text = statusHint.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = VaaniColors.DustyRed,
                            modifier = Modifier.clickable(onClick = onClearStatusHint)
                        )
                    }
                }
            }
        }

        // Bottom Input Composer + Voice Orb
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(VaaniColors.Surface)
                .border(1.dp, VaaniColors.BorderSubtle)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Command likho ya mic dabao...", color = VaaniColors.Muted) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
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

            if (inputText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(VaaniColors.DustyRed)
                        .springClickable {
                            val text = inputText
                            inputText = ""
                            onSubmitMessage(text)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Send", tint = Color.White)
                }
            } else {
                VoiceOrb(phase = voicePhase, rmsLevel = rmsLevel, size = 48.dp, onClick = onTriggerMic)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatBubble(msg: ChatMessage, modifier: Modifier = Modifier) {
    val isUser = msg.role == MessageRole.USER
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        if (msg.actions.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                msg.actions.forEach { action -> ActionChip(action) }
            }
        }

        Box(
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isUser) 14.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 14.dp
                    )
                )
                .background(
                    when {
                        isUser -> VaaniColors.SurfaceElevated
                        msg.isError -> VaaniColors.DustyRedSoft
                        else -> VaaniColors.Surface
                    }
                )
                .border(
                    width = 1.dp,
                    color = when {
                        msg.isError -> VaaniColors.DustyRed.copy(alpha = 0.45f)
                        isUser -> VaaniColors.Border
                        else -> VaaniColors.BorderSubtle
                    },
                    shape = RoundedCornerShape(
                        topStart = 14.dp,
                        topEnd = 14.dp,
                        bottomStart = if (isUser) 14.dp else 4.dp,
                        bottomEnd = if (isUser) 4.dp else 14.dp
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Column {
                Text(msg.text, style = MaterialTheme.typography.bodyLarge, color = VaaniColors.Bone)
                if (msg.isOffline && !isUser) {
                    Spacer(Modifier.height(4.dp))
                    Text("OFFLINE", style = MaterialTheme.typography.labelSmall, color = VaaniColors.Ochre)
                }
            }
        }
    }
}

@Composable
private fun ActionChip(action: ToolActionRecord) {
    val tint = if (action.success) VaaniColors.Sage else VaaniColors.DustyRed
    val bg = if (action.success) VaaniColors.SageSoft else VaaniColors.DustyRedSoft
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (action.success) Icons.Rounded.Check else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(13.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(action.label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
private fun ConfirmationBanner(
    pending: PendingConfirmation,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(VaaniColors.SurfaceElevated)
            .border(1.dp, VaaniColors.DustyRed.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Text(pending.title, style = MaterialTheme.typography.titleMedium)
        if (pending.description.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(pending.description, style = MaterialTheme.typography.bodyMedium, color = VaaniColors.Taupe)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(VaaniColors.Bone)
                    .clickable(onClick = onConfirm)
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = VaaniColors.Background, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Confirm", style = MaterialTheme.typography.labelMedium, color = VaaniColors.Background)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(VaaniColors.Surface)
                    .border(1.dp, VaaniColors.Border, RoundedCornerShape(10.dp))
                    .clickable(onClick = onCancel)
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Close, contentDescription = null, tint = VaaniColors.Taupe, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Cancel", style = MaterialTheme.typography.labelMedium, color = VaaniColors.Taupe)
            }
        }
    }
}
