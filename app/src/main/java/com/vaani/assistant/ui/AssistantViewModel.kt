package com.vaani.assistant.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vaani.assistant.VaaniApp
import com.vaani.assistant.data.ai.AgentOrchestrator
import com.vaani.assistant.data.model.ActionTraceEntry
import com.vaani.assistant.data.model.AiCreativityPreset
import com.vaani.assistant.data.model.AiProvider
import com.vaani.assistant.data.model.PhoneEngineMode
import com.vaani.assistant.data.model.ReplyLengthPreset
import com.vaani.assistant.data.model.AppThemeId
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.model.AvatarFrame
import com.vaani.assistant.data.model.AvatarMode
import com.vaani.assistant.data.model.AvatarPose
import com.vaani.assistant.data.model.BackgroundStyle
import com.vaani.assistant.data.model.BubbleStyle
import com.vaani.assistant.data.model.CameraFraming
import com.vaani.assistant.data.model.CharacterId
import com.vaani.assistant.data.model.ChatMessage
import com.vaani.assistant.data.model.GeminiVoice
import com.vaani.assistant.data.model.MemoryFact
import com.vaani.assistant.data.model.MessageRole
import com.vaani.assistant.data.model.NoteItem
import com.vaani.assistant.data.model.ParticleStyle
import com.vaani.assistant.data.model.PendingConfirmation
import com.vaani.assistant.data.model.SarvamVoice
import com.vaani.assistant.data.model.VoiceEngine
import com.vaani.assistant.data.model.VoiceLanguage
import com.vaani.assistant.data.model.VoicePhase
import com.vaani.assistant.data.model.VoiceStylePreset
import com.vaani.assistant.overlay.FloatingBubbleService
import com.vaani.assistant.voice.VoiceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class SettingsUiState(
    val provider: AiProvider = AiProvider.GEMINI,
    val apiKey: String = "",
    val model: String = AiProvider.GEMINI.defaultModel,
    val hasApiKey: Boolean = false,
    val voiceEngine: VoiceEngine = VoiceEngine.SARVAM,
    val sarvamApiKey: String = "",
    val sarvamVoice: SarvamVoice = SarvamVoice.SIMRAN,
    val geminiVoice: GeminiVoice = GeminiVoice.LEDA,
    val elevenLabsApiKey: String = "",
    val elevenLabsVoiceId: String = "",
    val cutePersonality: Boolean = true,
    val voiceLanguage: VoiceLanguage = VoiceLanguage.HINGLISH,
    val autoSpeak: Boolean = true,
    val confirmSensitive: Boolean = true,
    val bubbleEnabled: Boolean = false,
    val userName: String = "",
    val userNickname: String = "Sir ji",
    val wakeWordMode: Boolean = false,
    val assistantName: String = "Bhumika",
    val avatarMode: AvatarMode = AvatarMode.ANIME_2D,
    val vrmModelName: String = "",
    val hasCustomVrm: Boolean = false,
    val vrmVersion: Int = 0,
    val appTheme: AppThemeId = AppThemeId.MATTE_EDITORIAL,
    val avatarPose: AvatarPose = AvatarPose.NATURAL,
    val cameraFraming: CameraFraming = CameraFraming.BUST,
    val avatarFrame: AvatarFrame = AvatarFrame.CIRCLE,
    val particleStyle: ParticleStyle = ParticleStyle.AUTO,
    val backgroundStyle: BackgroundStyle = BackgroundStyle.GLOW,
    val bubbleStyle: BubbleStyle = BubbleStyle.LIQUID_ORB,
    val characterId: CharacterId = CharacterId.BHUMIKA,
    val continuousVoiceMode: Boolean = true,
    val dualBrainMode: Boolean = true,
    val phoneEngineMode: PhoneEngineMode = PhoneEngineMode.AUTO,
    val whisperSttEnabled: Boolean = true,
    val liveCallMode: Boolean = true,
    val voiceStylePreset: VoiceStylePreset = VoiceStylePreset.MINI_CUTE,
    val voiceSpeed: Float = 1.02f,
    val voicePitch: Float = 1.08f,
    val customTtsUrl: String = "",
    val customLlmBaseUrl: String = "",
    val morningBriefCity: String = "",
    val privacyShieldEnabled: Boolean = true,
    val offlineFirstMode: Boolean = true,
    val ecoPerformanceMode: Boolean = false,
    val maxToolSteps: Int = 12,
    val aiCreativityPreset: AiCreativityPreset = AiCreativityPreset.BALANCED,
    val replyLengthPreset: ReplyLengthPreset = ReplyLengthPreset.NORMAL,
    val bubbleIdleAutoOffMin: Int = 5,
    val readyPoolCount: Int = 0,
    val readyProviders: Set<AiProvider> = emptySet(),
    val onboardingDone: Boolean = false
)

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as VaaniApp
    private val prefs = app.preferences
    private val chatStore = app.chatStore
    private val notesStore = app.notesStore
    private val memoryStore = app.memoryStore
    private val actionTraceStore = app.actionTraceStore
    private val morningBriefProvider = app.morningBriefProvider
    private val toolExecutor = app.toolExecutor
    private val orchestrator = AgentOrchestrator(
        prefs,
        memoryStore,
        toolExecutor,
        actionTraceStore,
        morningBriefProvider
    )
    val voiceManager = VoiceManager(application, prefs)

    private val _messages = MutableStateFlow(chatStore.loadMessages())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _notes = MutableStateFlow(notesStore.loadNotes())
    val notes: StateFlow<List<NoteItem>> = _notes.asStateFlow()

    private val _memories = MutableStateFlow(memoryStore.loadFacts())
    val memories: StateFlow<List<MemoryFact>> = _memories.asStateFlow()

    private val _actionTraces = MutableStateFlow(actionTraceStore.loadTraces())
    val actionTraces: StateFlow<List<ActionTraceEntry>> = _actionTraces.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _voicePhase = MutableStateFlow(VoicePhase.IDLE)
    val voicePhase: StateFlow<VoicePhase> = _voicePhase.asStateFlow()

    private val _currentEmotion = MutableStateFlow(AvatarEmotion.HAPPY)
    val currentEmotion: StateFlow<AvatarEmotion> = _currentEmotion.asStateFlow()

    private val _statusHint = MutableStateFlow<String?>(null)
    val statusHint: StateFlow<String?> = _statusHint.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _vrmVersion = MutableStateFlow(0)
    val customVrmFile get() = prefs.customVrmFile

    // Continuous hands-free voice loop state (no need to tap mic every turn!)
    private var continuousSessionActive = false
    private var consecutiveVoiceMisses = 0
    private var awaitingAutoListen = false

    private val _handsFreeActive = MutableStateFlow(false)
    val handsFreeActive: StateFlow<Boolean> = _handsFreeActive.asStateFlow()

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<SettingsUiState> = _settings.asStateFlow()

    init {
        voiceManager.onFinalResult = { spoken ->
            consecutiveVoiceMisses = 0
            viewModelScope.launch {
                submitUserMessage(spoken, fromVoice = true)
            }
        }
        voiceManager.onError = { err ->
            val isHardError = err.contains("permission", true) || err.contains("not available", true)
            if (continuousSessionActive && !isHardError) {
                viewModelScope.launch {
                    delay(320L)
                    if (continuousSessionActive && !_isThinking.value && !voiceManager.isSpeaking.value) {
                        _currentEmotion.value = AvatarEmotion.LISTENING
                        voiceManager.startListening(prefs.voiceLanguage.code)
                    }
                }
            } else {
                stopVoice()
                _statusHint.value = err
                _currentEmotion.value = AvatarEmotion.CURIOUS
            }
        }

        // Auto-reopen mic right after Bhumika finishes speaking in hands-free mode!
        viewModelScope.launch {
            voiceManager.isSpeaking.collect { speaking ->
                if (!speaking && awaitingAutoListen) {
                    awaitingAutoListen = false
                    if (continuousSessionActive && prefs.continuousVoiceMode && _pendingConfirmation.value == null) {
                        delay(420L)
                        if (continuousSessionActive && !_isThinking.value && !voiceManager.isSpeaking.value) {
                            _currentEmotion.value = AvatarEmotion.LISTENING
                            voiceManager.startListening(prefs.voiceLanguage.code)
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            combine(
                voiceManager.isListening,
                _isThinking,
                voiceManager.isSpeaking
            ) { listening, thinking, speaking ->
                when {
                    listening -> VoicePhase.LISTENING
                    thinking -> VoicePhase.THINKING
                    speaking -> VoicePhase.SPEAKING
                    else -> VoicePhase.IDLE
                }
            }.collect { phase ->
                _voicePhase.value = phase
            }
        }
    }

    fun startVoice() {
        _statusHint.value = null
        consecutiveVoiceMisses = 0
        awaitingAutoListen = false
        if (prefs.continuousVoiceMode) {
            continuousSessionActive = true
            _handsFreeActive.value = true
        }
        _currentEmotion.value = AvatarEmotion.LISTENING
        voiceManager.startListening(prefs.voiceLanguage.code)
    }

    fun stopVoice() {
        continuousSessionActive = false
        awaitingAutoListen = false
        consecutiveVoiceMisses = 0
        _handsFreeActive.value = false
        voiceManager.stopListening()
        voiceManager.stopSpeaking()
        if (_currentEmotion.value == AvatarEmotion.LISTENING) {
            _currentEmotion.value = AvatarEmotion.IDLE
        }
    }

    fun clearStatusHint() {
        _statusHint.value = null
    }

    fun onAvatarTap() {
        val isHindi = prefs.voiceLanguage == com.vaani.assistant.data.model.VoiceLanguage.HINDI
        val reactions = if (isHindi) {
            listOf(
                AvatarEmotion.LAUGH to "हेहे... हाँ बोलो ना, मैं यहीं सुन रही हूँ।",
                AvatarEmotion.HAPPY to "आज तुम्हारा दिन कैसा चल रहा है...",
                AvatarEmotion.SURPRISED to "अरे, कुछ खास बात करनी है क्या?"
            )
        } else {
            listOf(
                AvatarEmotion.LAUGH to "Hehe... haan bolo na, main sun rahi hoon.",
                AvatarEmotion.HAPPY to "Aaj kaisa chal raha hai tumhara din...",
                AvatarEmotion.SURPRISED to "Oh, kuch khaas baat karni hai kya?"
            )
        }
        val (mood, line) = reactions.random()
        _currentEmotion.value = mood
        if (prefs.autoSpeak && _voicePhase.value == VoicePhase.IDLE) {
            voiceManager.speak(line, prefs.voiceLanguage.code, mood)
        }
        viewModelScope.launch {
            delay(3200)
            if (_currentEmotion.value == mood && _voicePhase.value == VoicePhase.IDLE) {
                _currentEmotion.value = AvatarEmotion.IDLE
            }
        }
    }

    fun onAvatarDoubleTap() {
        _currentEmotion.value = AvatarEmotion.SHY
        val isHindi = prefs.voiceLanguage == com.vaani.assistant.data.model.VoiceLanguage.HINDI
        val lines = if (isHindi) {
            listOf(
                "अरे... ऐसे मत छेड़ो ना, मुझे थोड़ी शर्म आ रही है...",
                "उफ़, तुम भी ना... मैं सच में शरमा रही हूँ।"
            )
        } else {
            listOf(
                "Arrey... aise mat chhedo na, mujhe sharm aa rahi hai...",
                "Uff, tum bhi na... main sach mein blush kar rahi hoon."
            )
        }
        if (prefs.autoSpeak && _voicePhase.value == VoicePhase.IDLE) {
            voiceManager.speak(lines.random(), prefs.voiceLanguage.code, AvatarEmotion.SHY)
        }
        viewModelScope.launch {
            delay(4000)
            if (_currentEmotion.value == AvatarEmotion.SHY && _voicePhase.value == VoicePhase.IDLE) {
                _currentEmotion.value = AvatarEmotion.IDLE
            }
        }
    }

    fun testCuteVoice() {
        testVoiceMood(AvatarEmotion.LAUGH)
    }

    fun testVoiceMood(mood: AvatarEmotion) {
        val nick = prefs.pickNickname()
        val isHindi = prefs.voiceLanguage == com.vaani.assistant.data.model.VoiceLanguage.HINDI
        val sampleLine = if (isHindi) {
            when (mood) {
                AvatarEmotion.LAUGH -> "हेहे... $nick भी ना, सच में बहुत प्यारे हो। मुझे हँसी आ रही है।"
                AvatarEmotion.SHY -> "अरे $nick... ऐसे मत देखो ना, मुझे थोड़ी शर्म आ रही है..."
                AvatarEmotion.LOVE -> "तुम बहुत अच्छे हो $nick... मैं हमेशा तुम्हारे साथ हूँ।"
                AvatarEmotion.PLAYFUL -> "अच्छा जी... बड़े स्मार्ट बन रहे हो $nick, पकड़ लिया मैंने।"
                AvatarEmotion.ANGRY -> "हम्म... $nick मुझे इतना मत छेड़ो ना, मैं नाराज़ हो जाऊँगी।"
                else -> "नमस्ते $nick... आज तुम्हारा दिन कैसा चल रहा है?"
            }
        } else {
            when (mood) {
                AvatarEmotion.LAUGH -> "Hehe... $nick bhi na, sach mein bahut funny ho. Mujhe hansi aa rahi hai."
                AvatarEmotion.SHY -> "Arrey $nick... aise mat dekho na, mujhe thodi sharm aa rahi hai..."
                AvatarEmotion.LOVE -> "Aww, tum bahut pyaare ho $nick... main hamesha tumhare saath hoon."
                AvatarEmotion.PLAYFUL -> "Achha ji... bade smart ban rahe ho $nick, pakad liya maine."
                AvatarEmotion.ANGRY -> "Hmph... $nick mujhe itna mat chhedo na, main naraz ho jaungi."
                else -> "Hmm... hi $nick, aaj tumhara din kaisa chal raha hai?"
            }
        }
        _currentEmotion.value = mood
        voiceManager.speak(sampleLine, prefs.voiceLanguage.code, mood)
    }

    fun runQuickAction(actionId: String) {
        viewModelScope.launch {
            if (actionId == "morning_brief") {
                val t0 = System.nanoTime()
                val briefText = morningBriefProvider.generateBrief()
                val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(0L)
                actionTraceStore.record("No-Key Brief", "morning_brief", JSONObject().put("city", prefs.morningBriefCity.ifBlank { "unset" }).toString(), elapsedMs, true, briefText.take(120))
                _actionTraces.value = actionTraceStore.loadTraces()
                _currentEmotion.value = AvatarEmotion.HAPPY
                appendMessage(
                    ChatMessage(
                        role = MessageRole.ASSISTANT,
                        text = briefText,
                        actions = listOf(com.vaani.assistant.data.model.ToolActionRecord("morning_brief", "Morning Brief", true, prefs.morningBriefCity.ifBlank { "India headlines" })),
                        emotion = AvatarEmotion.HAPPY
                    )
                )
                if (prefs.autoSpeak) {
                    voiceManager.speak(briefText, prefs.voiceLanguage.code, AvatarEmotion.HAPPY)
                }
                return@launch
            }
            val t0 = System.nanoTime()
            val res = withContext(Dispatchers.IO) {
                when (actionId) {
                    "torch_on" -> toolExecutor.executeSuspend("set_flashlight", JSONObject().put("enabled", true))
                    "status" -> toolExecutor.executeSuspend("get_device_status", JSONObject())
                    "mute" -> toolExecutor.executeSuspend("set_volume", JSONObject().put("stream", "music").put("action", "mute"))
                    "alarm_730" -> toolExecutor.executeSuspend("set_alarm", JSONObject().put("hour", 7).put("minute", 30).put("label", "Morning Alarm"))
                    "timer_5m" -> toolExecutor.executeSuspend("set_timer", JSONObject().put("seconds", 300).put("label", "5 Min Timer"))
                    "screenshot" -> toolExecutor.executeSuspend("global_action", JSONObject().put("action", "screenshot"))
                    else -> null
                }
            } ?: return@launch
            val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(0L)
            actionTraceStore.record("Quick Action", res.toolName, JSONObject().put("id", actionId).toString(), elapsedMs, res.ok, res.message)
            _actionTraces.value = actionTraceStore.loadTraces()

            val mood = if (res.ok) AvatarEmotion.HAPPY else AvatarEmotion.CURIOUS
            _currentEmotion.value = mood
            appendMessage(
                ChatMessage(
                    role = MessageRole.ASSISTANT,
                    text = res.message,
                    actions = listOf(res.toActionRecord()),
                    emotion = mood,
                    isOffline = true,
                    isError = !res.ok
                )
            )
            if (prefs.autoSpeak) {
                voiceManager.speak(res.message, prefs.voiceLanguage.code, mood)
            }
        }
    }

    fun runRoutine(routineId: String) {
        viewModelScope.launch {
            val results = mutableListOf<com.vaani.assistant.tools.ToolExecutionResult>()
            var summary = ""
            var mood = AvatarEmotion.HAPPY

            withContext(Dispatchers.IO) {
                when (routineId) {
                    "good_morning" -> {
                        val st = toolExecutor.executeSuspend("get_device_status", JSONObject())
                        val notes = toolExecutor.executeSuspend("list_notes", JSONObject())
                        val brief = morningBriefProvider.generateBrief()
                        results.add(st)
                        results.add(notes)
                        summary = "Good morning! $brief ${notes.message}"
                        mood = AvatarEmotion.HAPPY
                    }
                    "focus" -> {
                        results.add(toolExecutor.executeSuspend("set_volume", JSONObject().put("stream", "ring").put("action", "mute")))
                        results.add(toolExecutor.executeSuspend("media_control", JSONObject().put("action", "pause")))
                        results.add(toolExecutor.executeSuspend("set_timer", JSONObject().put("seconds", 1500).put("label", "Focus Session")))
                        summary = "Focus mode ON! Ring mute, music pause aur 25-minute timer start kar diya."
                        mood = AvatarEmotion.HAPPY
                    }
                    "night" -> {
                        results.add(toolExecutor.executeSuspend("set_flashlight", JSONObject().put("enabled", false)))
                        results.add(toolExecutor.executeSuspend("set_volume", JSONObject().put("stream", "ring").put("action", "mute")))
                        summary = "Good night! Torch band aur ring mute kar di hai. Achhi neend lena!"
                        mood = AvatarEmotion.SLEEPY
                    }
                    "social" -> {
                        val notifs = toolExecutor.executeSuspend("read_notifications", JSONObject())
                        results.add(notifs)
                        summary = notifs.message
                        mood = AvatarEmotion.CURIOUS
                    }
                }
            }

            if (summary.isBlank()) return@launch
            _currentEmotion.value = mood
            appendMessage(
                ChatMessage(
                    role = MessageRole.ASSISTANT,
                    text = summary,
                    actions = results.map { it.toActionRecord() },
                    emotion = mood,
                    isOffline = true
                )
            )
            if (prefs.autoSpeak) {
                voiceManager.speak(summary, prefs.voiceLanguage.code, mood)
            }
        }
    }

    fun submitUserMessage(text: String, fromVoice: Boolean = false) {
        val clean = text.trim()
        if (clean.isEmpty()) return

        // Support quick voice confirmation when a sensitive action is waiting
        val pending = _pendingConfirmation.value
        if (pending != null) {
            val low = clean.lowercase()
            when {
                low in setOf("yes", "haan", "ha", "han", "ok", "confirm", "bhejo", "kar do", "call karo", "हां", "भेजो") -> {
                    confirmPendingAction()
                    return
                }
                low in setOf("no", "nahi", "nahin", "cancel", "ruko", "mat bhejo", "नहीं", "कैंसल") -> {
                    cancelPendingAction()
                    return
                }
            }
        }

        _statusHint.value = null
        val userMsg = ChatMessage(role = MessageRole.USER, text = clean)
        val historyBefore = _messages.value
        appendMessage(userMsg)

        _isThinking.value = true
        _currentEmotion.value = AvatarEmotion.THINKING
        viewModelScope.launch {
            val response = orchestrator.processMessage(clean, historyBefore)
            _isThinking.value = false
            _currentEmotion.value = response.emotion

            val assistantMsg = ChatMessage(
                role = MessageRole.ASSISTANT,
                text = response.reply,
                actions = response.actions,
                emotion = response.emotion,
                isOffline = response.isOffline,
                isError = response.isError
            )
            appendMessage(assistantMsg)
            _pendingConfirmation.value = response.pendingConfirmation
            refreshLocalData()

            if (prefs.autoSpeak && response.reply.isNotBlank()) {
                awaitingAutoListen = fromVoice && continuousSessionActive && prefs.continuousVoiceMode && response.pendingConfirmation == null
                voiceManager.speak(response.reply, prefs.voiceLanguage.code, response.emotion)
            } else if (fromVoice && continuousSessionActive && prefs.continuousVoiceMode && response.pendingConfirmation == null) {
                delay(450L)
                if (continuousSessionActive && !_isThinking.value) {
                    voiceManager.startListening(prefs.voiceLanguage.code)
                }
            }
        }
    }

    fun confirmPendingAction() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        viewModelScope.launch {
            val args = runCatching { JSONObject(pending.argumentsJson) }.getOrDefault(JSONObject())
            val t0 = System.nanoTime()
            val res = withContext(Dispatchers.IO) { toolExecutor.executeSuspend(pending.toolName, args) }
            val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(0L)
            actionTraceStore.record("Confirmed", pending.toolName, args.toString(), elapsedMs, res.ok, res.message)
            _actionTraces.value = actionTraceStore.loadTraces()
            val mood = if (res.ok) AvatarEmotion.HAPPY else AvatarEmotion.SAD
            _currentEmotion.value = mood
            val msg = ChatMessage(
                role = MessageRole.ASSISTANT,
                text = res.message,
                actions = listOf(res.toActionRecord()),
                emotion = mood,
                isError = !res.ok
            )
            appendMessage(msg)
            if (prefs.autoSpeak) {
                voiceManager.speak(res.message, prefs.voiceLanguage.code, mood)
            }
        }
    }

    fun cancelPendingAction() {
        _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        _currentEmotion.value = AvatarEmotion.IDLE
        val msg = ChatMessage(
            role = MessageRole.ASSISTANT,
            text = "Action cancel kar diya.",
            emotion = AvatarEmotion.IDLE
        )
        appendMessage(msg)
    }

    fun clearChat() {
        chatStore.clear()
        _messages.value = emptyList()
        _pendingConfirmation.value = null
        _currentEmotion.value = AvatarEmotion.HAPPY
        voiceManager.stopSpeaking()
    }

    fun refreshLocalData() {
        _notes.value = notesStore.loadNotes()
        _memories.value = memoryStore.loadFacts()
        _actionTraces.value = actionTraceStore.loadTraces()
    }

    fun clearActionTraces() {
        actionTraceStore.clear()
        _actionTraces.value = emptyList()
    }

    fun addManualNote(text: String) {
        if (text.isBlank()) return
        notesStore.addNote(text)
        _notes.value = notesStore.loadNotes()
    }

    fun toggleNoteDone(id: String) {
        _notes.value = notesStore.toggleDone(id)
    }

    fun deleteNote(id: String) {
        notesStore.deleteById(id)
        _notes.value = notesStore.loadNotes()
    }

    fun deleteMemory(id: String) {
        _memories.value = memoryStore.deleteFact(id)
    }

    // ─── Settings Updates ───────────────────────────────────────────────

    fun selectProvider(provider: AiProvider) {
        prefs.provider = provider
        _settings.value = readSettings()
    }

    fun updateApiKey(key: String) {
        prefs.setApiKey(prefs.provider, key)
        _settings.value = readSettings()
    }

    fun updateModel(model: String) {
        prefs.setModel(prefs.provider, model)
        _settings.value = readSettings()
    }

    fun selectVoiceEngine(engine: VoiceEngine) {
        prefs.voiceEngine = engine
        _settings.value = readSettings()
    }

    fun selectGeminiVoice(voice: GeminiVoice) {
        prefs.geminiVoice = voice
        _settings.value = readSettings()
    }

    fun updateElevenLabsKey(key: String) {
        prefs.elevenLabsApiKey = key
        if (key.trim().isNotEmpty() && prefs.voiceEngine != VoiceEngine.ELEVENLABS) {
            prefs.voiceEngine = VoiceEngine.ELEVENLABS
        }
        _settings.value = readSettings()
    }

    fun updateSarvamKey(key: String) {
        prefs.sarvamApiKey = key
        if (key.trim().isNotEmpty() && prefs.voiceEngine != VoiceEngine.SARVAM) {
            prefs.voiceEngine = VoiceEngine.SARVAM
        }
        _settings.value = readSettings()
    }

    fun selectSarvamVoice(voice: SarvamVoice) {
        prefs.sarvamVoice = voice
        _settings.value = readSettings()
    }

    fun updateElevenLabsVoiceId(id: String) {
        prefs.elevenLabsVoiceId = id
        _settings.value = readSettings()
    }

    fun updateCutePersonality(enabled: Boolean) {
        prefs.cutePersonality = enabled
        _settings.value = readSettings()
    }

    fun updateLanguage(language: VoiceLanguage) {
        prefs.voiceLanguage = language
        _settings.value = readSettings()
    }

    fun updateAutoSpeak(enabled: Boolean) {
        prefs.autoSpeak = enabled
        if (!enabled) voiceManager.stopSpeaking()
        _settings.value = readSettings()
    }

    fun updateConfirmSensitive(enabled: Boolean) {
        prefs.confirmSensitiveActions = enabled
        _settings.value = readSettings()
    }

    fun updateUserName(name: String) {
        prefs.userName = name
        _settings.value = readSettings()
    }

    fun updateUserNickname(nickname: String) {
        prefs.userNickname = nickname
        _settings.value = readSettings()
    }

    fun updateWakeWordMode(enabled: Boolean) {
        prefs.wakeWordMode = enabled
        if (prefs.bubbleEnabled) {
            FloatingBubbleService.refreshStyle(app)
        }
        _settings.value = readSettings()
    }

    fun updateAssistantName(name: String) {
        prefs.assistantName = name
        _settings.value = readSettings()
    }

    fun selectAvatarMode(mode: AvatarMode) {
        if (mode == AvatarMode.VRM_3D && !prefs.hasCustomVrm) {
            _statusHint.value = "Pehle Studio se .vrm ya .glb 3D model import karo!"
            return
        }
        prefs.avatarMode = mode
        _settings.value = readSettings()
    }

    fun importVrmModel(uri: Uri) {
        viewModelScope.launch {
            val displayName = resolveDisplayName(uri) ?: "Custom 3D Model"
            val copied = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        prefs.customVrmFile.outputStream().use { out ->
                            input.copyTo(out)
                        }
                    }
                    prefs.hasCustomVrm
                }.getOrDefault(false)
            }
            if (copied) {
                prefs.vrmModelName = displayName
                prefs.avatarMode = AvatarMode.VRM_3D
                _vrmVersion.value += 1
                _statusHint.value = null
            } else {
                _statusHint.value = "Could not import 3D file. Pick a valid .vrm or .glb file."
            }
            _settings.value = readSettings()
        }
    }

    fun clearVrmModel() {
        runCatching { prefs.customVrmFile.delete() }
        prefs.vrmModelName = ""
        prefs.avatarMode = AvatarMode.ANIME_2D
        _vrmVersion.value += 1
        _settings.value = readSettings()
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    fun setBubbleEnabled(enabled: Boolean) {
        prefs.bubbleEnabled = enabled
        if (enabled) {
            FloatingBubbleService.start(app)
        } else {
            FloatingBubbleService.stop(app)
        }
        _settings.value = readSettings()
    }

    fun selectAppTheme(theme: AppThemeId) {
        prefs.appTheme = theme
        com.vaani.assistant.ui.theme.VaaniColors.applyTheme(theme)
        _settings.value = readSettings()
    }

    fun selectAvatarPose(pose: AvatarPose) {
        prefs.avatarPose = pose
        _settings.value = readSettings()
    }

    fun selectCameraFraming(framing: CameraFraming) {
        prefs.cameraFraming = framing
        _settings.value = readSettings()
    }

    fun selectAvatarFrame(frame: AvatarFrame) {
        prefs.avatarFrame = frame
        _settings.value = readSettings()
    }

    fun selectParticleStyle(style: ParticleStyle) {
        prefs.particleStyle = style
        _settings.value = readSettings()
    }

    fun selectBackgroundStyle(style: BackgroundStyle) {
        prefs.backgroundStyle = style
        _settings.value = readSettings()
    }

    fun selectBubbleStyle(style: BubbleStyle) {
        prefs.bubbleStyle = style
        if (prefs.bubbleEnabled) {
            FloatingBubbleService.refreshStyle(app)
        }
        _settings.value = readSettings()
    }

    fun selectCharacter(character: CharacterId) {
        prefs.characterId = character
        prefs.assistantName = character.displayName
        // Keep built-in 3D Anime mode active when switching characters so colorways update live!
        if (prefs.avatarMode == AvatarMode.VRM_3D && prefs.hasCustomVrm) {
            prefs.avatarMode = AvatarMode.ANIME_2D
        }
        _settings.value = readSettings()
    }

    fun updateContinuousVoiceMode(enabled: Boolean) {
        prefs.continuousVoiceMode = enabled
        if (!enabled) {
            continuousSessionActive = false
            awaitingAutoListen = false
            _handsFreeActive.value = false
        }
        _settings.value = readSettings()
    }

    fun completeOnboarding() {
        prefs.onboardingDone = true
        _settings.value = readSettings()
    }

    fun setDualBrainMode(enabled: Boolean) {
        prefs.dualBrainMode = enabled
        _settings.value = readSettings()
    }

    fun selectPhoneEngineMode(mode: PhoneEngineMode) {
        prefs.phoneEngineMode = mode
        _settings.value = readSettings()
    }

    fun setWhisperSttEnabled(enabled: Boolean) {
        prefs.whisperSttEnabled = enabled
        _settings.value = readSettings()
    }

    fun setLiveCallMode(enabled: Boolean) {
        prefs.liveCallMode = enabled
        _settings.value = readSettings()
    }

    fun selectVoiceStylePreset(style: VoiceStylePreset) {
        prefs.voiceStylePreset = style
        prefs.voiceSpeed = style.paceMult
        prefs.voicePitch = style.pitchMult
        _settings.value = readSettings()
    }

    fun setVoiceSpeed(speed: Float) {
        prefs.voiceSpeed = speed
        _settings.value = readSettings()
    }

    fun setVoicePitch(pitch: Float) {
        prefs.voicePitch = pitch
        _settings.value = readSettings()
    }

    fun setCustomTtsUrl(url: String) {
        prefs.customTtsUrl = url
        _settings.value = readSettings()
    }

    fun setCustomLlmBaseUrl(url: String) {
        prefs.customLlmBaseUrl = url
        _settings.value = readSettings()
    }

    fun setMorningBriefCity(city: String) {
        prefs.morningBriefCity = city
        _settings.value = readSettings()
    }

    fun setPrivacyShieldEnabled(enabled: Boolean) {
        prefs.privacyShieldEnabled = enabled
        _settings.value = readSettings()
    }

    fun setOfflineFirstMode(enabled: Boolean) {
        prefs.offlineFirstMode = enabled
        _settings.value = readSettings()
    }

    fun setEcoPerformanceMode(enabled: Boolean) {
        prefs.ecoPerformanceMode = enabled
        _settings.value = readSettings()
    }

    fun setMaxToolSteps(steps: Int) {
        prefs.maxToolSteps = steps
        _settings.value = readSettings()
    }

    fun selectAiCreativity(preset: AiCreativityPreset) {
        prefs.aiCreativityPreset = preset
        _settings.value = readSettings()
    }

    fun selectReplyLength(preset: ReplyLengthPreset) {
        prefs.replyLengthPreset = preset
        _settings.value = readSettings()
    }

    fun setBubbleIdleAutoOffMin(minutes: Int) {
        prefs.bubbleIdleAutoOffMin = minutes
        _settings.value = readSettings()
    }

    private fun readSettings(): SettingsUiState {
        val provider = prefs.provider
        return SettingsUiState(
            provider = provider,
            apiKey = prefs.getApiKey(provider),
            model = prefs.getModel(provider),
            hasApiKey = prefs.hasActiveApiKey,
            voiceEngine = prefs.voiceEngine,
            sarvamApiKey = prefs.sarvamApiKey,
            sarvamVoice = prefs.sarvamVoice,
            geminiVoice = prefs.geminiVoice,
            elevenLabsApiKey = prefs.elevenLabsApiKey,
            elevenLabsVoiceId = prefs.elevenLabsVoiceId,
            cutePersonality = prefs.cutePersonality,
            voiceLanguage = prefs.voiceLanguage,
            autoSpeak = prefs.autoSpeak,
            confirmSensitive = prefs.confirmSensitiveActions,
            bubbleEnabled = prefs.bubbleEnabled,
            userName = prefs.userName,
            userNickname = prefs.userNickname,
            wakeWordMode = prefs.wakeWordMode,
            assistantName = prefs.assistantName,
            avatarMode = prefs.avatarMode,
            vrmModelName = prefs.vrmModelName,
            hasCustomVrm = prefs.hasCustomVrm,
            vrmVersion = _vrmVersion.value,
            appTheme = prefs.appTheme,
            avatarPose = prefs.avatarPose,
            cameraFraming = prefs.cameraFraming,
            avatarFrame = prefs.avatarFrame,
            particleStyle = prefs.particleStyle,
            backgroundStyle = prefs.backgroundStyle,
            bubbleStyle = prefs.bubbleStyle,
            characterId = prefs.characterId,
            continuousVoiceMode = prefs.continuousVoiceMode,
            dualBrainMode = prefs.dualBrainMode,
            phoneEngineMode = prefs.phoneEngineMode,
            whisperSttEnabled = prefs.whisperSttEnabled,
            liveCallMode = prefs.liveCallMode,
            voiceStylePreset = prefs.voiceStylePreset,
            voiceSpeed = prefs.voiceSpeed,
            voicePitch = prefs.voicePitch,
            customTtsUrl = prefs.customTtsUrl,
            customLlmBaseUrl = prefs.customLlmBaseUrl,
            morningBriefCity = prefs.morningBriefCity,
            privacyShieldEnabled = prefs.privacyShieldEnabled,
            offlineFirstMode = prefs.offlineFirstMode,
            ecoPerformanceMode = prefs.ecoPerformanceMode,
            maxToolSteps = prefs.maxToolSteps,
            aiCreativityPreset = prefs.aiCreativityPreset,
            replyLengthPreset = prefs.replyLengthPreset,
            bubbleIdleAutoOffMin = prefs.bubbleIdleAutoOffMin,
            readyPoolCount = prefs.readyPoolCount(),
            readyProviders = AiProvider.entries.filter { p ->
                if (p == AiProvider.CUSTOM) prefs.customLlmBaseUrl.isNotBlank() else prefs.getApiKey(p).isNotBlank()
            }.toSet(),
            onboardingDone = prefs.onboardingDone
        )
    }

    private fun appendMessage(msg: ChatMessage) {
        _messages.update { current ->
            val updated = (current + msg).takeLast(80)
            chatStore.saveMessages(updated)
            updated
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.release()
    }
}
