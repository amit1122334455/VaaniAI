package com.vaani.assistant.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vaani.assistant.data.model.AppThemeId
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.model.AvatarMode
import com.vaani.assistant.data.model.ChatMessage
import com.vaani.assistant.data.model.MessageRole
import com.vaani.assistant.data.model.PendingConfirmation
import com.vaani.assistant.data.model.ToolActionRecord
import com.vaani.assistant.data.model.VoicePhase
import com.vaani.assistant.ui.components.CuteAmbientBackground
import com.vaani.assistant.ui.components.MiniWaveBars
import com.vaani.assistant.ui.components.StudioBrandMark
import com.vaani.assistant.ui.components.VaaniAvatar3D
import com.vaani.assistant.ui.components.VoiceOrb
import com.vaani.assistant.ui.components.VrmAvatarView
import com.vaani.assistant.ui.components.springClickable
import com.vaani.assistant.ui.components.studioCard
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

private fun togglePairedTheme(current: AppThemeId): AppThemeId = when (current) {
    AppThemeId.ATELIER_NOIR -> AppThemeId.ATELIER_PAPER
    AppThemeId.ATELIER_PAPER -> AppThemeId.ATELIER_NOIR
    AppThemeId.AURORA_GLASS -> AppThemeId.AURORA_LIGHT
    AppThemeId.AURORA_LIGHT -> AppThemeId.AURORA_GLASS
    AppThemeId.LAVENDER_SILK -> AppThemeId.LAVENDER_DUSK
    AppThemeId.IVORY_LIGHT -> AppThemeId.MATTE_EDITORIAL
    AppThemeId.SAKURA_LIGHT -> AppThemeId.SAKURA_NIGHT
    AppThemeId.FROST_LIGHT -> AppThemeId.MIDNIGHT_OCEAN
    AppThemeId.LAVENDER_DUSK -> AppThemeId.LAVENDER_SILK
    AppThemeId.MATTE_EDITORIAL -> AppThemeId.IVORY_LIGHT
    AppThemeId.SAKURA_NIGHT -> AppThemeId.SAKURA_LIGHT
    AppThemeId.MIDNIGHT_OCEAN -> AppThemeId.FROST_LIGHT
    else -> AppThemeId.ATELIER_NOIR
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: AssistantViewModel = viewModel()
            val settings by vm.settings.collectAsState()
            val activeTheme = settings.appTheme
            LaunchedEffect(activeTheme) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.isAppearanceLightStatusBars = activeTheme.isLight
                controller.isAppearanceLightNavigationBars = activeTheme.isLight
            }
            VaaniTheme(themeId = activeTheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = VaaniColors.Background) {
                    var showIntro by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
                    Box(modifier = Modifier.fillMaxSize()) {
                        VaaniMainShell(
                            vm = vm,
                            onOnboardingFinished = { showIntro = false }
                        )
                        // Runs FIRST on cold launches AFTER onboarding (first launch plays the 4-step guided WelcomeOverlay!)
                        if (settings.onboardingDone) {
                            com.vaani.assistant.ui.screens.GreetingSplashOverlay(
                                visible = showIntro,
                                assistantName = settings.assistantName,
                                userName = settings.userName,
                                onDismiss = { showIntro = false }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VaaniMainShell(
    vm: AssistantViewModel = viewModel(),
    onOnboardingFinished: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val messages by vm.messages.collectAsState()
    val notes by vm.notes.collectAsState()
    val memories by vm.memories.collectAsState()
    val actionTraces by vm.actionTraces.collectAsState()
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
    var memoryInitialTab by remember { mutableIntStateOf(0) }
    var memoryTabTrigger by remember { mutableIntStateOf(0) }
    var permRefreshKey by remember { mutableIntStateOf(0) }
    var pendingBubbleStart by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permRefreshKey++
                vm.refreshLocalData()
                // Auto-spawn floating Live Orb right after user grants Display over other apps!
                val canOverlay = android.provider.Settings.canDrawOverlays(context)
                if (canOverlay && (pendingBubbleStart || (settings.bubbleEnabled && !com.vaani.assistant.overlay.FloatingBubbleService.isRunning))) {
                    pendingBubbleStart = false
                    vm.setBubbleEnabled(true)
                }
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
            userName = settings.userName,
            onUserNameChange = vm::updateUserName,
            onSelectCharacter = vm::selectCharacter,
            onSelectTheme = vm::selectAppTheme,
            onRequestPermissions = { perms -> multiPermLauncher.launch(perms) },
            onStart = {
                onOnboardingFinished()
                vm.completeOnboarding()
            }
        )
        return
    }

    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Box(modifier = Modifier.fillMaxSize()) {
        CuteAmbientBackground(style = settings.backgroundStyle)

        // ─── Active Tab with Silky Directional Transition ────────────────
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            AnimatedContent(
                targetState = currentTab,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val enter = slideInHorizontally(
                        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
                    ) { width -> if (forward) width / 9 else -width / 9 } +
                        fadeIn(tween(220)) +
                        scaleIn(initialScale = 0.985f, animationSpec = tween(220))
                    val exit = slideOutHorizontally(
                        animationSpec = tween(170)
                    ) { width -> if (forward) -width / 12 else width / 12 } +
                        fadeOut(tween(150))
                    enter togetherWith exit
                },
                label = "studio_tab_switch",
                modifier = Modifier.fillMaxSize()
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
                        onToggleLightDark = { vm.selectAppTheme(togglePairedTheme(settings.appTheme)) },
                        onToggleLiveBubble = {
                            if (settings.bubbleEnabled && com.vaani.assistant.overlay.FloatingBubbleService.isRunning) {
                                pendingBubbleStart = false
                                vm.setBubbleEnabled(false)
                            } else if (!android.provider.Settings.canDrawOverlays(context)) {
                                pendingBubbleStart = true
                                context.startActivity(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        android.net.Uri.parse("package:${context.packageName}")
                                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            } else {
                                pendingBubbleStart = false
                                vm.setBubbleEnabled(true)
                            }
                        },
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
                        actionTraces = actionTraces,
                        initialTab = memoryInitialTab,
                        initialTabTrigger = memoryTabTrigger,
                        onAddNote = vm::addManualNote,
                        onToggleNote = vm::toggleNoteDone,
                        onDeleteNote = vm::deleteNote,
                        onDeleteMemory = vm::deleteMemory,
                        onClearTraces = vm::clearActionTraces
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
                        onUserNicknameChange = vm::updateUserNickname,
                        onWakeWordModeChange = vm::updateWakeWordMode,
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
                        onSelectBubbleStyle = vm::selectBubbleStyle,
                        onSelectCharacter = vm::selectCharacter,
                        onContinuousModeChange = vm::updateContinuousVoiceMode,
                        onSarvamKeyChange = vm::updateSarvamKey,
                        onSelectSarvamVoice = vm::selectSarvamVoice,
                        onDualBrainModeChange = vm::setDualBrainMode,
                        onSelectPhoneEngineMode = vm::selectPhoneEngineMode,
                        onWhisperSttChange = vm::setWhisperSttEnabled,
                        onLiveCallModeChange = vm::setLiveCallMode,
                        onSelectVoiceStyle = vm::selectVoiceStylePreset,
                        onVoiceSpeedChange = vm::setVoiceSpeed,
                        onVoicePitchChange = vm::setVoicePitch,
                        onCustomTtsUrlChange = vm::setCustomTtsUrl,
                        onCustomLlmBaseUrlChange = vm::setCustomLlmBaseUrl,
                        onMorningBriefCityChange = vm::setMorningBriefCity,
                        onPrivacyShieldChange = vm::setPrivacyShieldEnabled,
                        onOfflineFirstChange = vm::setOfflineFirstMode,
                        onEcoModeChange = vm::setEcoPerformanceMode,
                        onMaxToolStepsChange = vm::setMaxToolSteps,
                        onSelectCreativity = vm::selectAiCreativity,
                        onSelectReplyLength = vm::selectReplyLength,
                        onOpenTraces = {
                            memoryInitialTab = 2
                            memoryTabTrigger++
                            currentTab = AppTab.MEMORY
                            vm.refreshLocalData()
                        },
                        onBubbleIdleAutoOffChange = vm::setBubbleIdleAutoOffMin
                    )
                }
            }

            // ─── Floating Glass Capsule Dock ─────────────────────────────
            AnimatedVisibility(
                visible = !imeOpen,
                enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
                exit = fadeOut(tween(120)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                VaaniFloatingDock(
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
private fun VaaniFloatingDock(
    currentTab: AppTab,
    companionLabel: String,
    onSelect: (AppTab) -> Unit
) {
    val tabs = AppTab.entries
    val selectedIdx = tabs.indexOf(currentTab).coerceAtLeast(0)
    val dockShape = RoundedCornerShape(28.dp)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(dockShape)
            .background(VaaniColors.GlassDock)
            .border(0.8.dp, VaaniColors.BorderSubtle, dockShape)
            .padding(4.dp)
    ) {
        val tabWidth = maxWidth / tabs.size
        val pillOffset by animateDpAsState(
            targetValue = tabWidth * selectedIdx,
            animationSpec = spring(
                dampingRatio = 0.84f,
                stiffness = Spring.StiffnessMedium
            ),
            label = "dock_slide"
        )

        // Minimal editorial capsule indicator
        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(tabWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    if (VaaniColors.IsLight) Color(0xFF141312).copy(alpha = 0.08f)
                    else Color(0xFFF5F2EB).copy(alpha = 0.09f)
                )
                .border(
                    0.7.dp,
                    VaaniColors.BorderSubtle,
                    RoundedCornerShape(24.dp)
                )
        )

        Row(modifier = Modifier.fillMaxSize()) {
            tabs.forEach { tab ->
                val selected = tab == currentTab
                val tint by animateColorAsState(
                    targetValue = if (selected) VaaniColors.DustyRed else VaaniColors.Muted,
                    animationSpec = tween(180),
                    label = "dock_tint"
                )
                val labelColor by animateColorAsState(
                    targetValue = if (selected) VaaniColors.Bone else VaaniColors.Muted,
                    animationSpec = tween(180),
                    label = "dock_label"
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (selected) 1.08f else 0.96f,
                    animationSpec = spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium),
                    label = "dock_scale"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(25.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(tab) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = tint,
                        modifier = Modifier
                            .size(20.dp)
                            .scale(iconScale)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (tab == AppTab.COMPANION) companionLabel else tab.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.1.sp
                        ),
                        color = labelColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private data class StarterTile(
    val title: String,
    val subtitle: String,
    val prompt: String,
    val icon: ImageVector,
    val tint: Color
)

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
    onToggleLightDark: () -> Unit,
    onToggleLiveBubble: () -> Unit,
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
    var showTypeComposer by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val cinemaStage = messages.isEmpty() && !imeOpen && !showTypeComposer

    val targetAvatarSize = when {
        imeOpen -> 76.dp
        messages.isEmpty() -> 320.dp
        else -> 108.dp
    }
    val avatarSize by animateDpAsState(
        targetValue = targetAvatarSize,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessLow),
        label = "avatarSize"
    )

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            showTypeComposer = false
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    if (cinemaStage) {
        // ─── v16.0 Concept A: Full-Bleed Cinema Voice Stage (Pi / Arc Voice Style) ───
        val starters = listOf(
            StarterTile("Chat", "Sweet reply", "Tum bahut cute ho", Icons.Rounded.Favorite, VaaniColors.Bone),
            StarterTile("Instagram", "Like post", "Instagram kholo aur post like karo", Icons.Rounded.ThumbUp, VaaniColors.Bone),
            StarterTile("Joke", "Make me laugh", "Koi funny joke sunao", Icons.Rounded.SentimentSatisfiedAlt, VaaniColors.Bone),
            StarterTile("Alerts", "Read msgs", "Meri notifications padho", Icons.Rounded.NotificationsActive, VaaniColors.Bone),
            StarterTile("Torch", "Toggle", "Flashlight on karo", Icons.Rounded.FlashlightOn, VaaniColors.Bone),
            StarterTile("Battery", "Status", "Battery kitni hai?", Icons.Rounded.BatteryChargingFull, VaaniColors.Bone)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 82.dp)
        ) {
            // 1. Edge-to-edge full-bleed portrait backdrop
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.76f)
                    .align(Alignment.TopCenter)
                    .clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp))
                    .background(Color(0xFFF8F4F1))
            ) {
                CompanionAvatarSlot(
                    settings = settings,
                    customVrmFile = customVrmFile,
                    currentEmotion = currentEmotion,
                    voicePhase = voicePhase,
                    speechAmp = speechAmp,
                    rmsLevel = rmsLevel,
                    size = 420.dp,
                    fullStage = true,
                    onTap = onAvatarTap,
                    onDoubleTap = onAvatarDoubleTap
                )
                // Soft top vignette so overlaid header reads razor-sharp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.34f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }

            // 2. Silky multi-stop vertical scrim merging portrait smoothly into canvas
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.38f to Color.Transparent,
                                0.60f to VaaniColors.Background.copy(alpha = 0.88f),
                                0.72f to VaaniColors.Background,
                                1.0f to VaaniColors.Background
                            )
                        )
                    )
            )

            // 3. Minimal floating overlaid top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .springClickable(onClick = onOpenStudio),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFF101013).copy(alpha = 0.62f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioBrandMark(size = 28.dp, accent = VaaniColors.DustyRed)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = settings.assistantName,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                letterSpacing = (-0.2).sp
                            ),
                            color = Color.White
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (settings.hasApiKey) Color(0xFF4ADE80) else Color(0xFFFBBF24))
                        )
                    }
                }
                // Minimal circular theme toggle over portrait
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF101013).copy(alpha = 0.62f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .springClickable(onClick = onToggleLightDark),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (VaaniColors.IsLight) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                        contentDescription = "Toggle theme",
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            // 4. Bottom-anchored Cinema Voice Call Stage
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Live mood / voice status pill
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(VaaniColors.SurfaceElevated)
                        .border(0.8.dp, VaaniColors.BorderSubtle, CircleShape)
                ) {
                    MoodStatusBadge(
                        voicePhase = voicePhase,
                        currentEmotion = currentEmotion,
                        handsFreeActive = handsFreeActive,
                        compact = false
                    )
                }
                Spacer(Modifier.height(10.dp))

                // Editorial headline
                Text(
                    text = when {
                        voicePhase == VoicePhase.LISTENING -> partialText.ifBlank { "Sun rahi hoon…" }
                        voicePhase == VoicePhase.THINKING -> "Soch rahi hoon…"
                        voicePhase == VoicePhase.SPEAKING -> "Bol rahi hoon…"
                        settings.userName.isNotBlank() -> "Hey, ${settings.userName}."
                        else -> "Hey, boliye."
                    },
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 30.sp,
                        lineHeight = 35.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.9).sp
                    ),
                    color = VaaniColors.Bone,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (settings.hasApiKey) {
                        "${settings.provider.displayName} • Tap orb for live call"
                    } else {
                        "Tap Studio to connect Gemini key"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = VaaniColors.Muted
                )

                if (statusHint != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = statusHint,
                        style = MaterialTheme.typography.labelMedium,
                        color = VaaniColors.DustyRed,
                        modifier = Modifier
                            .padding(horizontal = 24.dp)
                            .clickable(onClick = onClearStatusHint)
                    )
                }

                Spacer(Modifier.height(18.dp))

                // Single monochrome horizontal starter strip (zero rainbow grid!)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(starters) { tile ->
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(VaaniColors.Surface)
                                .border(0.8.dp, VaaniColors.BorderSubtle, CircleShape)
                                .springClickable { onSubmitMessage(tile.prompt) }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = tile.icon,
                                contentDescription = null,
                                tint = VaaniColors.Bone,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = tile.title,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = VaaniColors.Bone,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(Modifier.height(22.dp))

                // Centerpiece Arc / Pi Call Control Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 36.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Keyboard / Type toggle
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(VaaniColors.Surface)
                            .border(0.9.dp, VaaniColors.BorderSubtle, CircleShape)
                            .springClickable { showTypeComposer = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Keyboard,
                            contentDescription = "Type message",
                            tint = VaaniColors.Bone,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Center: Iconic 76dp Voice Call Orb inside subtle breathing halo
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .background(VaaniColors.DustyRed.copy(alpha = if (VaaniColors.IsLight) 0.10f else 0.14f))
                            .border(
                                1.dp,
                                VaaniColors.DustyRed.copy(alpha = if (voicePhase != VoicePhase.IDLE) 0.55f else 0.24f),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        VoiceOrb(phase = voicePhase, rmsLevel = rmsLevel, size = 76.dp, onClick = onTriggerMic)
                    }

                    // Right: Live Screen Bubble toggle
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(if (settings.bubbleEnabled) VaaniColors.SageSoft else VaaniColors.Surface)
                            .border(
                                0.9.dp,
                                if (settings.bubbleEnabled) VaaniColors.Sage.copy(alpha = 0.5f) else VaaniColors.BorderSubtle,
                                CircleShape
                            )
                            .springClickable(onClick = onToggleLiveBubble),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "Toggle Live Bubble",
                            tint = if (settings.bubbleEnabled) VaaniColors.Sage else VaaniColors.Bone,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = if (imeOpen) 0.dp else 82.dp)
    ) {
        // ─── Minimal Studio Top Bar ─────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .springClickable(onClick = onOpenStudio),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioBrandMark(size = 34.dp, accent = VaaniColors.DustyRed)
                Spacer(Modifier.width(10.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = settings.assistantName,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                letterSpacing = (-0.3).sp
                            ),
                            color = VaaniColors.Bone
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (settings.hasApiKey) VaaniColors.Sage else VaaniColors.Ochre)
                        )
                    }
                    Text(
                        text = if (settings.hasApiKey) {
                            "${settings.provider.displayName} • ${settings.voiceEngine.displayName}"
                        } else {
                            "Offline • Tap to setup Studio"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.1.sp),
                        color = VaaniColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // 1-Tap Live Screen Agent Bubble Toggle
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (settings.bubbleEnabled) VaaniColors.SageSoft else VaaniColors.DustyRedSoft)
                    .border(
                        1.dp,
                        (if (settings.bubbleEnabled) VaaniColors.Sage else VaaniColors.DustyRed).copy(alpha = 0.35f),
                        RoundedCornerShape(12.dp)
                    )
                    .springClickable(onClick = onToggleLiveBubble)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (settings.bubbleEnabled) VaaniColors.Sage else VaaniColors.DustyRed)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (settings.bubbleEnabled) "Live ON" else "Live",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.2.sp
                    ),
                    color = if (settings.bubbleEnabled) VaaniColors.Sage else VaaniColors.DustyRed
                )
            }
            Spacer(Modifier.width(8.dp))

            // 1-Tap Light / Dark Studio Theme Toggle
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .studioCard(cornerRadius = 12.dp, elevation = 4.dp)
                    .springClickable(onClick = onToggleLightDark),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (VaaniColors.IsLight) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                    contentDescription = "Toggle theme",
                    tint = VaaniColors.Bone,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (messages.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .studioCard(cornerRadius = 12.dp, elevation = 4.dp)
                        .springClickable(onClick = onClearChat),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = "Clear chat",
                        tint = VaaniColors.Taupe,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // ─── Companion Hero Stage Card (Editorial Full-Width Showcase) ──
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .studioCard(cornerRadius = 28.dp, elevation = 14.dp)
        ) {
            if (messages.isNotEmpty() && !imeOpen) {
                // Sleek horizontal portrait strip while chatting
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    VaaniColors.Bone.copy(alpha = if (VaaniColors.IsLight) 0.03f else 0.045f),
                                    Color.Transparent
                                )
                            )
                        )
                        .animateContentSize(spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow))
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompanionAvatarSlot(
                        settings = settings,
                        customVrmFile = customVrmFile,
                        currentEmotion = currentEmotion,
                        voicePhase = voicePhase,
                        speechAmp = speechAmp,
                        rmsLevel = rmsLevel,
                        size = avatarSize,
                        fullStage = false,
                        onTap = onAvatarTap,
                        onDoubleTap = onAvatarDoubleTap
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        MoodStatusBadge(
                            voicePhase = voicePhase,
                            currentEmotion = currentEmotion,
                            handsFreeActive = handsFreeActive,
                            compact = true
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = when (voicePhase) {
                                VoicePhase.LISTENING -> "Sun rahi hoon..."
                                VoicePhase.THINKING -> "Soch rahi hoon..."
                                VoicePhase.SPEAKING -> "Bol rahi hoon..."
                                VoicePhase.IDLE -> "Tap portrait to talk or tease"
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = VaaniColors.Taupe
                        )
                    }
                }
            } else if (imeOpen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompanionAvatarSlot(
                        settings = settings,
                        customVrmFile = customVrmFile,
                        currentEmotion = currentEmotion,
                        voicePhase = voicePhase,
                        speechAmp = speechAmp,
                        rmsLevel = rmsLevel,
                        size = avatarSize,
                        fullStage = false,
                        onTap = onAvatarTap,
                        onDoubleTap = onAvatarDoubleTap
                    )
                    Spacer(Modifier.width(12.dp))
                    MoodStatusBadge(
                        voicePhase = voicePhase,
                        currentEmotion = currentEmotion,
                        handsFreeActive = handsFreeActive,
                        compact = true
                    )
                }
            } else {
                // Big, breathtaking editorial full-width Hero Portrait Stage!
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(targetAvatarSize)
                        .background(Color(0xFFF8F4F1))
                ) {
                    CompanionAvatarSlot(
                        settings = settings,
                        customVrmFile = customVrmFile,
                        currentEmotion = currentEmotion,
                        voicePhase = voicePhase,
                        speechAmp = speechAmp,
                        rmsLevel = rmsLevel,
                        size = avatarSize,
                        fullStage = true,
                        onTap = onAvatarTap,
                        onDoubleTap = onAvatarDoubleTap
                    )
                    // Floating translucent glass pill on bottom-center over her portrait
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                            .shadow(8.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.14f), spotColor = Color.Black.copy(alpha = 0.14f))
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.88f))
                            .border(0.8.dp, Color.White, CircleShape)
                    ) {
                        MoodStatusBadge(
                            voicePhase = voicePhase,
                            currentEmotion = currentEmotion,
                            handsFreeActive = handsFreeActive,
                            compact = false
                        )
                    }
                    // Minimal top-left identity tag
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1E1729).copy(alpha = 0.62f))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (settings.hasApiKey) Color(0xFF4ADE80) else Color(0xFFFBBF24))
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = settings.assistantName + " • " + run {
                                val list = settings.userNickname.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                if (list.size > 1) "Mix (${list.size})" else list.firstOrNull() ?: "Jaan"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.2.sp
                            ),
                            color = Color.White
                        )
                    }
                }
            }
        }

        // ─── Conversation or Bento Quick Starters ───────────────────────
        if (messages.isEmpty()) {
            val starters = listOf(
                StarterTile("Cute Chat", "Sweet shy reply", "Tum bahut cute ho", Icons.Rounded.Favorite, VaaniColors.DustyRed),
                StarterTile("Instagram Like", "Open & like post", "Instagram kholo aur post like karo", Icons.Rounded.ThumbUp, VaaniColors.Cobalt),
                StarterTile("Tell a Joke", "Fun playful laugh", "Koi funny joke sunao", Icons.Rounded.SentimentSatisfiedAlt, VaaniColors.Ochre),
                StarterTile("Notifications", "Read latest msgs", "Meri notifications padho", Icons.Rounded.NotificationsActive, VaaniColors.Sage),
                StarterTile("Flashlight", "Quick torch toggle", "Flashlight on karo", Icons.Rounded.FlashlightOn, VaaniColors.Ochre),
                StarterTile("Phone Status", "Battery & summary", "Battery kitni hai?", Icons.Rounded.BatteryChargingFull, VaaniColors.Sage)
            )
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                        Text(
                            text = if (settings.userName.isNotBlank()) "Hey, ${settings.userName}" else "How can I help?",
                            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 23.sp),
                            color = VaaniColors.Bone
                        )
                        Text(
                            text = "Bolo ya ek tap mein koi smart action start karo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = VaaniColors.Muted
                        )
                    }
                }
                items(starters.chunked(2)) { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { tile ->
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .studioCard(cornerRadius = 18.dp, elevation = 6.dp)
                                    .springClickable { onSubmitMessage(tile.prompt) }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(tile.tint.copy(alpha = if (VaaniColors.IsLight) 0.12f else 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(tile.icon, contentDescription = null, tint = tile.tint, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(9.dp))
                                Column {
                                    Text(
                                        tile.title,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = VaaniColors.Bone,
                                        maxLines = 1
                                    )
                                    Text(
                                        tile.subtitle,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                        color = VaaniColors.Muted,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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

        // ─── Confirmation Banner ────────────────────────────────────────
        AnimatedVisibility(
            visible = pendingConfirm != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut()
        ) {
            pendingConfirm?.let { pending ->
                ConfirmationBanner(pending, onConfirmPending, onCancelPending)
            }
        }

        // ─── Live Listening / Thinking / Error Hint ─────────────────────
        AnimatedVisibility(
            visible = voicePhase == VoicePhase.LISTENING || voicePhase == VoicePhase.THINKING || statusHint != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when {
                    voicePhase == VoicePhase.LISTENING -> {
                        MiniWaveBars(rmsLevel = rmsLevel, color = VaaniColors.DustyRed)
                        Spacer(Modifier.height(3.dp))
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

        // ─── Floating Studio Pill Composer ──────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .studioCard(
                    cornerRadius = 28.dp,
                    elevation = 10.dp,
                    surfaceColor = VaaniColors.GlassSurface
                )
                .padding(start = 18.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (messages.isEmpty() && showTypeComposer) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Back to voice stage",
                    tint = VaaniColors.Muted,
                    modifier = Modifier
                        .size(20.dp)
                        .springClickable { showTypeComposer = false }
                )
                Spacer(Modifier.width(8.dp))
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (inputText.isEmpty()) {
                    Text(
                        text = "Ask ${settings.assistantName} anything...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = VaaniColors.Muted
                    )
                }
                BasicTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = VaaniColors.Bone),
                    cursorBrush = SolidColor(VaaniColors.DustyRed),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.width(8.dp))
            if (inputText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(VaaniColors.DustyRed)
                        .springClickable {
                            val text = inputText
                            inputText = ""
                            onSubmitMessage(text)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Send", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            } else {
                VoiceOrb(phase = voicePhase, rmsLevel = rmsLevel, size = 44.dp, onClick = onTriggerMic)
            }
        }
    }
}

@Composable
private fun CompanionAvatarSlot(
    settings: SettingsUiState,
    customVrmFile: java.io.File,
    currentEmotion: AvatarEmotion,
    voicePhase: VoicePhase,
    speechAmp: Float,
    rmsLevel: Float,
    size: androidx.compose.ui.unit.Dp,
    fullStage: Boolean = false,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit
) {
    if (settings.avatarMode == AvatarMode.VRM_3D) {
        VrmAvatarView(
            modelFile = customVrmFile,
            modelVersion = settings.vrmVersion,
            useBuiltinAnime = !settings.hasCustomVrm,
            characterTag = settings.characterId.name.lowercase(),
            emotion = currentEmotion,
            voicePhase = voicePhase,
            mouthAmplitude = speechAmp,
            pose = settings.avatarPose,
            framing = settings.cameraFraming,
            accentHex = settings.appTheme.accentHex,
            size = size,
            onDoubleTap = onDoubleTap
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
            size = size,
            fullStage = fullStage,
            onTap = onTap,
            onDoubleTap = onDoubleTap
        )
    }
}

@Composable
private fun MoodStatusBadge(
    voicePhase: VoicePhase,
    currentEmotion: AvatarEmotion,
    handsFreeActive: Boolean,
    compact: Boolean
) {
    val moodColor = when (if (voicePhase == VoicePhase.LISTENING) AvatarEmotion.LISTENING else currentEmotion) {
        AvatarEmotion.SHY, AvatarEmotion.LOVE -> Color(0xFFD14B86)
        AvatarEmotion.PLAYFUL -> VaaniColors.DustyRed
        AvatarEmotion.ANGRY -> Color(0xFFD45263)
        AvatarEmotion.LAUGH, AvatarEmotion.HAPPY -> VaaniColors.Sage
        AvatarEmotion.LISTENING -> VaaniColors.DustyRed
        AvatarEmotion.THINKING -> VaaniColors.Ochre
        else -> VaaniColors.Taupe
    }
    val moodLabel = when {
        handsFreeActive && voicePhase == VoicePhase.LISTENING -> "Hands-Free • Listening"
        handsFreeActive && voicePhase == VoicePhase.SPEAKING -> "Hands-Free • ${currentEmotion.label}"
        voicePhase == VoicePhase.LISTENING -> "Listening"
        voicePhase == VoicePhase.THINKING -> "Thinking"
        else -> currentEmotion.label
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(moodColor.copy(alpha = if (VaaniColors.IsLight) 0.11f else 0.18f))
            .padding(horizontal = 11.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(moodColor))
        Spacer(Modifier.width(6.dp))
        Text(
            text = if (compact) moodLabel else "$moodLabel  •  Tap ya double-tap",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.15.sp
            ),
            color = moodColor
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatBubble(msg: ChatMessage, modifier: Modifier = Modifier) {
    val isUser = msg.role == MessageRole.USER
    val shape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (isUser) 20.dp else 6.dp,
        bottomEnd = if (isUser) 6.dp else 20.dp
    )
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
                .widthIn(max = 304.dp)
                .shadow(
                    elevation = if (VaaniColors.IsLight) 5.dp else 2.dp,
                    shape = shape,
                    ambientColor = VaaniColors.CardShadow,
                    spotColor = VaaniColors.CardShadow
                )
                .clip(shape)
                .background(
                    when {
                        msg.isError -> VaaniColors.DustyRedSoft
                        isUser -> VaaniColors.Bone
                        else -> VaaniColors.Surface
                    }
                )
                .border(
                    width = if (isUser && !msg.isError) 0.dp else 1.dp,
                    color = when {
                        msg.isError -> VaaniColors.DustyRed.copy(alpha = 0.45f)
                        else -> VaaniColors.BorderSubtle
                    },
                    shape = shape
                )
                .padding(horizontal = 15.dp, vertical = 11.dp)
        ) {
            Column {
                Text(
                    text = msg.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = when {
                        msg.isError -> VaaniColors.Bone
                        isUser -> if (VaaniColors.IsLight) Color.White else VaaniColors.Background
                        else -> VaaniColors.Bone
                    }
                )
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
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, tint.copy(alpha = 0.30f), CircleShape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (action.success) Icons.Rounded.Check else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(12.dp)
        )
        Spacer(Modifier.width(4.dp))
        Text(action.label, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.1.sp), color = tint)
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
            .studioCard(cornerRadius = 18.dp, elevation = 10.dp, borderColor = VaaniColors.DustyRed.copy(alpha = 0.45f))
            .padding(14.dp)
    ) {
        Text(pending.title, style = MaterialTheme.typography.titleMedium, color = VaaniColors.Bone)
        if (pending.description.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(pending.description, style = MaterialTheme.typography.bodyMedium, color = VaaniColors.Taupe)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(VaaniColors.DustyRed)
                    .springClickable(onClick = onConfirm)
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Confirm", style = MaterialTheme.typography.labelMedium, color = Color.White)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(VaaniColors.SurfaceElevated)
                    .springClickable(onClick = onCancel)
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
