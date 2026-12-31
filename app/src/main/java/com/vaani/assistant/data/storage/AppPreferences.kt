package com.vaani.assistant.data.storage

import android.content.Context
import android.content.SharedPreferences
import com.vaani.assistant.data.model.AiProvider
import com.vaani.assistant.data.model.AppThemeId
import com.vaani.assistant.data.model.AvatarFrame
import com.vaani.assistant.data.model.AvatarMode
import com.vaani.assistant.data.model.AvatarPose
import com.vaani.assistant.data.model.BackgroundStyle
import com.vaani.assistant.data.model.BubbleStyle
import com.vaani.assistant.data.model.CameraFraming
import com.vaani.assistant.data.model.CharacterId
import com.vaani.assistant.data.model.GeminiVoice
import com.vaani.assistant.data.model.ParticleStyle
import com.vaani.assistant.data.model.SarvamVoice
import com.vaani.assistant.data.model.VoiceEngine
import com.vaani.assistant.data.model.VoiceLanguage
import com.vaani.assistant.data.model.VoiceStylePreset
import java.io.File

class AppPreferences(private val context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("vaani_prefs", Context.MODE_PRIVATE)

    var provider: AiProvider
        get() {
            val raw = prefs.getString(KEY_PROVIDER, AiProvider.GEMINI.name)
            return AiProvider.entries.firstOrNull { it.name == raw } ?: AiProvider.GEMINI
        }
        set(value) = prefs.edit().putString(KEY_PROVIDER, value.name).apply()

    fun getApiKey(provider: AiProvider): String =
        prefs.getString("api_key_${provider.name}", "")?.trim() ?: ""

    fun setApiKey(provider: AiProvider, key: String) {
        prefs.edit().putString("api_key_${provider.name}", key.trim()).apply()
    }

    fun getModel(provider: AiProvider): String {
        val saved = prefs.getString("model_${provider.name}", "")?.trim()
        if (saved.isNullOrEmpty()) return provider.defaultModel
        // Auto-migrate retired/older defaults
        if (provider == AiProvider.GEMINI && (saved == "gemini-2.5-flash" || saved == "gemini-3.5-flash-lite")) {
            prefs.edit().putString("model_${provider.name}", provider.defaultModel).apply()
            return provider.defaultModel
        }
        if (provider == AiProvider.OPENROUTER && saved == "google/gemini-2.0-flash-001") {
            prefs.edit().putString("model_${provider.name}", provider.defaultModel).apply()
            return provider.defaultModel
        }
        if (provider == AiProvider.GROQ && saved == "llama-3.3-70b-versatile") {
            prefs.edit().putString("model_${provider.name}", provider.defaultModel).apply()
            return provider.defaultModel
        }
        return saved
    }

    fun setModel(provider: AiProvider, model: String) {
        prefs.edit().putString("model_${provider.name}", model.trim()).apply()
    }

    val activeApiKey: String
        get() = getApiKey(provider)

    val activeModel: String
        get() = getModel(provider)

    val hasActiveApiKey: Boolean
        get() = if (provider == AiProvider.CUSTOM) {
            customLlmBaseUrl.isNotBlank()
        } else {
            activeApiKey.isNotBlank()
        }

    var customLlmBaseUrl: String
        get() = prefs.getString(KEY_CUSTOM_LLM_URL, "")?.trim() ?: ""
        set(value) = prefs.edit().putString(KEY_CUSTOM_LLM_URL, value.trim()).apply()

    // v13.4 Optimization, Privacy & Morning Brief Settings
    var morningBriefCity: String
        get() = prefs.getString(KEY_MORNING_BRIEF_CITY, "")?.trim() ?: ""
        set(value) = prefs.edit().putString(KEY_MORNING_BRIEF_CITY, value.trim()).apply()

    var privacyShieldEnabled: Boolean
        get() = prefs.getBoolean(KEY_PRIVACY_SHIELD, true)
        set(value) = prefs.edit().putBoolean(KEY_PRIVACY_SHIELD, value).apply()

    var offlineFirstMode: Boolean
        get() = prefs.getBoolean(KEY_OFFLINE_FIRST, true)
        set(value) = prefs.edit().putBoolean(KEY_OFFLINE_FIRST, value).apply()

    var ecoPerformanceMode: Boolean
        get() = prefs.getBoolean(KEY_ECO_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_ECO_MODE, value).apply()

    var maxToolSteps: Int
        get() = prefs.getInt(KEY_MAX_TOOL_STEPS, 12).coerceIn(4, 20)
        set(value) = prefs.edit().putInt(KEY_MAX_TOOL_STEPS, value.coerceIn(4, 20)).apply()

    var aiCreativityPreset: com.vaani.assistant.data.model.AiCreativityPreset
        get() {
            val raw = prefs.getString(KEY_AI_CREATIVITY, com.vaani.assistant.data.model.AiCreativityPreset.BALANCED.name)
            return com.vaani.assistant.data.model.AiCreativityPreset.entries.firstOrNull { it.name == raw }
                ?: com.vaani.assistant.data.model.AiCreativityPreset.BALANCED
        }
        set(value) = prefs.edit().putString(KEY_AI_CREATIVITY, value.name).apply()

    var replyLengthPreset: com.vaani.assistant.data.model.ReplyLengthPreset
        get() {
            val raw = prefs.getString(KEY_REPLY_LENGTH, com.vaani.assistant.data.model.ReplyLengthPreset.NORMAL.name)
            return com.vaani.assistant.data.model.ReplyLengthPreset.entries.firstOrNull { it.name == raw }
                ?: com.vaani.assistant.data.model.ReplyLengthPreset.NORMAL
        }
        set(value) = prefs.edit().putString(KEY_REPLY_LENGTH, value.name).apply()

    var bubbleIdleAutoOffMin: Int
        get() = prefs.getInt(KEY_BUBBLE_IDLE_OFF_MIN, 5).coerceIn(0, 60)
        set(value) = prefs.edit().putInt(KEY_BUBBLE_IDLE_OFF_MIN, value.coerceIn(0, 60)).apply()

    fun resolvedCustomLlmEndpoint(): String {
        val raw = customLlmBaseUrl.trim().trimEnd('/')
        if (raw.isEmpty()) return AiProvider.CUSTOM.baseUrl
        return when {
            raw.endsWith("/chat/completions") -> raw
            raw.endsWith("/v1") -> "$raw/chat/completions"
            else -> "$raw/v1/chat/completions"
        }
    }

    fun readyPoolCount(): Int = AiProvider.entries.count { p ->
        if (p == AiProvider.CUSTOM) customLlmBaseUrl.isNotBlank() else getApiKey(p).isNotBlank()
    }

    // Expressive Voice settings
    var voiceEngine: VoiceEngine
        get() {
            val raw = prefs.getString(KEY_VOICE_ENGINE, VoiceEngine.GEMINI_TTS.name)
            val resolved = VoiceEngine.entries.firstOrNull { it.name == raw } ?: VoiceEngine.GEMINI_TTS
            // One-time v19.4 upgrade: move users who have a Gemini key off legacy Sarvam default to Gemini 3.8 natural voice
            if (!prefs.getBoolean(KEY_MIGRATED_V194_GEMINI_VOICE, false)) {
                prefs.edit().putBoolean(KEY_MIGRATED_V194_GEMINI_VOICE, true).apply()
                if (resolved == VoiceEngine.SARVAM && getApiKey(AiProvider.GEMINI).isNotBlank()) {
                    prefs.edit().putString(KEY_VOICE_ENGINE, VoiceEngine.GEMINI_TTS.name).apply()
                    return VoiceEngine.GEMINI_TTS
                }
            }
            return resolved
        }
        set(value) {
            prefs.edit()
                .putString(KEY_VOICE_ENGINE, value.name)
                .putBoolean(KEY_MIGRATED_V194_GEMINI_VOICE, true)
                .apply()
        }

    var geminiVoice: GeminiVoice
        get() {
            val raw = prefs.getString(KEY_GEMINI_VOICE, GeminiVoice.LEDA.name)
            return GeminiVoice.entries.firstOrNull { it.name == raw } ?: GeminiVoice.LEDA
        }
        set(value) = prefs.edit().putString(KEY_GEMINI_VOICE, value.name).apply()

    var elevenLabsApiKey: String
        get() = prefs.getString(KEY_ELEVENLABS_KEY, "")?.trim() ?: ""
        set(value) = prefs.edit().putString(KEY_ELEVENLABS_KEY, value.trim()).apply()

    var elevenLabsVoiceId: String
        get() {
            if (!prefs.getBoolean(KEY_MIGRATED_V13_MINI_VOICE, false)) {
                prefs.edit()
                    .putString(KEY_ELEVENLABS_VOICE_ID, DEFAULT_ELEVENLABS_VOICE)
                    .putBoolean(KEY_MIGRATED_V13_MINI_VOICE, true)
                    .apply()
                return DEFAULT_ELEVENLABS_VOICE
            }
            return prefs.getString(KEY_ELEVENLABS_VOICE_ID, DEFAULT_ELEVENLABS_VOICE)?.trim()
                .takeUnless { it.isNullOrEmpty() } ?: DEFAULT_ELEVENLABS_VOICE
        }
        set(value) {
            prefs.edit()
                .putString(KEY_ELEVENLABS_VOICE_ID, value.trim())
                .putBoolean(KEY_MIGRATED_V13_MINI_VOICE, true)
                .apply()
        }

    var dualBrainMode: Boolean
        get() = prefs.getBoolean(KEY_DUAL_BRAIN, true)
        set(value) = prefs.edit().putBoolean(KEY_DUAL_BRAIN, value).apply()

    var phoneEngineMode: com.vaani.assistant.data.model.PhoneEngineMode
        get() {
            val raw = prefs.getString(KEY_PHONE_ENGINE_MODE, com.vaani.assistant.data.model.PhoneEngineMode.AUTO.name)
            return com.vaani.assistant.data.model.PhoneEngineMode.entries.firstOrNull { it.name == raw }
                ?: com.vaani.assistant.data.model.PhoneEngineMode.AUTO
        }
        set(value) = prefs.edit().putString(KEY_PHONE_ENGINE_MODE, value.name).apply()

    var whisperSttEnabled: Boolean
        get() = prefs.getBoolean(KEY_WHISPER_STT, true)
        set(value) = prefs.edit().putBoolean(KEY_WHISPER_STT, value).apply()

    var liveCallMode: Boolean
        get() = prefs.getBoolean(KEY_LIVE_CALL_MODE, true)
        set(value) = prefs.edit().putBoolean(KEY_LIVE_CALL_MODE, value).apply()

    var voiceStylePreset: VoiceStylePreset
        get() {
            val raw = prefs.getString(KEY_VOICE_STYLE, VoiceStylePreset.MINI_CUTE.name)
            return VoiceStylePreset.entries.firstOrNull { it.name == raw } ?: VoiceStylePreset.MINI_CUTE
        }
        set(value) = prefs.edit().putString(KEY_VOICE_STYLE, value.name).apply()

    var voiceSpeed: Float
        get() = prefs.getFloat(KEY_VOICE_SPEED, 1.02f).coerceIn(0.80f, 1.28f)
        set(value) = prefs.edit().putFloat(KEY_VOICE_SPEED, value.coerceIn(0.80f, 1.28f)).apply()

    var voicePitch: Float
        get() = prefs.getFloat(KEY_VOICE_PITCH, 1.08f).coerceIn(0.85f, 1.30f)
        set(value) = prefs.edit().putFloat(KEY_VOICE_PITCH, value.coerceIn(0.85f, 1.30f)).apply()

    var customTtsUrl: String
        get() = prefs.getString(KEY_CUSTOM_TTS_URL, "")?.trim() ?: ""
        set(value) = prefs.edit().putString(KEY_CUSTOM_TTS_URL, value.trim()).apply()

    // Sarvam AI (India's native sweet Hindi girl TTS)
    var sarvamApiKey: String
        get() = prefs.getString(KEY_SARVAM_KEY, "")?.trim() ?: ""
        set(value) = prefs.edit().putString(KEY_SARVAM_KEY, value.trim()).apply()

    var sarvamVoice: SarvamVoice
        get() {
            val raw = prefs.getString(KEY_SARVAM_VOICE, SarvamVoice.SIMRAN.name)
            return SarvamVoice.entries.firstOrNull { it.name == raw } ?: SarvamVoice.SIMRAN
        }
        set(value) = prefs.edit().putString(KEY_SARVAM_VOICE, value.name).apply()

    var cutePersonality: Boolean
        get() = prefs.getBoolean(KEY_CUTE_PERSONALITY, true)
        set(value) = prefs.edit().putBoolean(KEY_CUTE_PERSONALITY, value).apply()

    var voiceLanguage: VoiceLanguage
        get() {
            val raw = prefs.getString(KEY_LANGUAGE, VoiceLanguage.HINGLISH.name)
            return VoiceLanguage.entries.firstOrNull { it.name == raw } ?: VoiceLanguage.HINGLISH
        }
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value.name).apply()

    var autoSpeak: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SPEAK, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SPEAK, value).apply()

    var confirmSensitiveActions: Boolean
        get() = prefs.getBoolean(KEY_CONFIRM_SENSITIVE, true)
        set(value) = prefs.edit().putBoolean(KEY_CONFIRM_SENSITIVE, value).apply()

    var bubbleEnabled: Boolean
        get() = prefs.getBoolean(KEY_BUBBLE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_BUBBLE_ENABLED, value).apply()

    var userName: String
        get() = prefs.getString(KEY_USER_NAME, "")?.trim() ?: ""
        set(value) = prefs.edit().putString(KEY_USER_NAME, value.trim()).apply()

    var userNickname: String
        get() {
            if (!prefs.getBoolean(KEY_MIGRATED_NICK_MIX, false)) {
                val existing = prefs.getString(KEY_USER_NICKNAME, null)?.trim()
                val migrated = if (existing.isNullOrEmpty() || existing == "Sir ji") DEFAULT_NICKNAME_MIX else existing
                prefs.edit()
                    .putString(KEY_USER_NICKNAME, migrated)
                    .putBoolean(KEY_MIGRATED_NICK_MIX, true)
                    .apply()
                return migrated
            }
            return prefs.getString(KEY_USER_NICKNAME, DEFAULT_NICKNAME_MIX)?.trim()
                .takeUnless { it.isNullOrEmpty() } ?: DEFAULT_NICKNAME_MIX
        }
        set(value) {
            prefs.edit()
                .putString(KEY_USER_NICKNAME, value.trim())
                .putBoolean(KEY_MIGRATED_NICK_MIX, true)
                .apply()
        }

    private var lastPickedNick: String = ""

    fun nicknameList(): List<String> {
        val raw = userNickname
        val parts = raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        return if (parts.isNotEmpty()) parts else DEFAULT_NICKNAME_LIST
    }

    /** Picks a fresh affectionate nickname without repeating the exact same one back-to-back. */
    fun pickNickname(): String {
        val list = nicknameList()
        if (list.size == 1) return list[0]
        val pool = list.filterNot { it.equals(lastPickedNick, ignoreCase = true) }.ifEmpty { list }
        val chosen = pool.random()
        lastPickedNick = chosen
        return chosen
    }

    fun nicknameBadgeLabel(): String {
        val list = nicknameList()
        return if (list.size > 1) "Mix (${list.size})" else list.first()
    }

    var wakeWordMode: Boolean
        get() = prefs.getBoolean(KEY_WAKE_WORD, false)
        set(value) = prefs.edit().putBoolean(KEY_WAKE_WORD, value).apply()

    var assistantName: String
        get() {
            val saved = prefs.getString(KEY_ASSISTANT_NAME, null)?.trim()
            if (saved.isNullOrEmpty()) return "Bhumika"
            if (!prefs.getBoolean(KEY_MIGRATED_BHUMIKA, false) && saved == "Vaani") {
                prefs.edit()
                    .putString(KEY_ASSISTANT_NAME, "Bhumika")
                    .putBoolean(KEY_MIGRATED_BHUMIKA, true)
                    .apply()
                return "Bhumika"
            }
            return saved
        }
        set(value) {
            prefs.edit()
                .putString(KEY_ASSISTANT_NAME, value.trim())
                .putBoolean(KEY_MIGRATED_BHUMIKA, true)
                .apply()
        }

    // 3D VRM / 2D Anime Avatar Mode (v10.0 defaults to bespoke pixel-consistent Lavender Bhumika 2D!)
    var avatarMode: AvatarMode
        get() {
            if (!prefs.getBoolean(KEY_MIGRATED_V10_LAVENDER, false)) {
                prefs.edit()
                    .putString(KEY_AVATAR_MODE, AvatarMode.ANIME_2D.name)
                    .putString(KEY_THEME, AppThemeId.LAVENDER_SILK.name)
                    .putString(KEY_FRAME, AvatarFrame.ROUNDED.name)
                    .putString(KEY_CHARACTER, CharacterId.BHUMIKA.name)
                    .putBoolean(KEY_MIGRATED_V10_LAVENDER, true)
                    .apply()
                return AvatarMode.ANIME_2D
            }
            val raw = prefs.getString(KEY_AVATAR_MODE, AvatarMode.ANIME_2D.name)
            return AvatarMode.entries.firstOrNull { it.name == raw } ?: AvatarMode.ANIME_2D
        }
        set(value) {
            prefs.edit()
                .putString(KEY_AVATAR_MODE, value.name)
                .putBoolean(KEY_MIGRATED_V10_LAVENDER, true)
                .apply()
        }

    var vrmModelName: String
        get() = prefs.getString(KEY_VRM_NAME, "")?.trim() ?: ""
        set(value) = prefs.edit().putString(KEY_VRM_NAME, value.trim()).apply()

    val avatarsDir: File
        get() = File(context.filesDir, "avatars").apply { if (!exists()) mkdirs() }

    val customVrmFile: File
        get() = File(avatarsDir, "custom_avatar.vrm")

    val hasCustomVrm: Boolean
        get() = customVrmFile.exists() && customVrmFile.length() > 1024L

    // Theme & Character Customization (v15.0 defaults to minimal Atelier Noir studio theme)
    var appTheme: AppThemeId
        get() {
            if (!prefs.getBoolean(KEY_MIGRATED_V15_ATELIER, false)) {
                prefs.edit()
                    .putString(KEY_THEME, AppThemeId.ATELIER_NOIR.name)
                    .putString(KEY_BG_STYLE, BackgroundStyle.CLEAN.name)
                    .putBoolean(KEY_MIGRATED_V15_ATELIER, true)
                    .putBoolean(KEY_MIGRATED_V12_AURORA, true)
                    .apply()
                return AppThemeId.ATELIER_NOIR
            }
            val raw = prefs.getString(KEY_THEME, AppThemeId.ATELIER_NOIR.name)
            return AppThemeId.entries.firstOrNull { it.name == raw } ?: AppThemeId.ATELIER_NOIR
        }
        set(value) {
            prefs.edit()
                .putString(KEY_THEME, value.name)
                .putBoolean(KEY_MIGRATED_V15_ATELIER, true)
                .putBoolean(KEY_MIGRATED_V12_AURORA, true)
                .apply()
        }

    var avatarPose: AvatarPose
        get() {
            val raw = prefs.getString(KEY_POSE, AvatarPose.NATURAL.name)
            return AvatarPose.entries.firstOrNull { it.name == raw } ?: AvatarPose.NATURAL
        }
        set(value) = prefs.edit().putString(KEY_POSE, value.name).apply()

    var cameraFraming: CameraFraming
        get() {
            val raw = prefs.getString(KEY_FRAMING, CameraFraming.BUST.name)
            return CameraFraming.entries.firstOrNull { it.name == raw } ?: CameraFraming.BUST
        }
        set(value) = prefs.edit().putString(KEY_FRAMING, value.name).apply()

    var avatarFrame: AvatarFrame
        get() {
            val raw = prefs.getString(KEY_FRAME, AvatarFrame.ROUNDED.name)
            return AvatarFrame.entries.firstOrNull { it.name == raw } ?: AvatarFrame.ROUNDED
        }
        set(value) = prefs.edit().putString(KEY_FRAME, value.name).apply()

    var particleStyle: ParticleStyle
        get() {
            val raw = prefs.getString(KEY_PARTICLES, ParticleStyle.AUTO.name)
            return ParticleStyle.entries.firstOrNull { it.name == raw } ?: ParticleStyle.AUTO
        }
        set(value) = prefs.edit().putString(KEY_PARTICLES, value.name).apply()

    var backgroundStyle: BackgroundStyle
        get() {
            val raw = prefs.getString(KEY_BG_STYLE, BackgroundStyle.GLOW.name)
            return BackgroundStyle.entries.firstOrNull { it.name == raw } ?: BackgroundStyle.GLOW
        }
        set(value) = prefs.edit().putString(KEY_BG_STYLE, value.name).apply()

    var bubbleStyle: BubbleStyle
        get() {
            val raw = prefs.getString(KEY_BUBBLE_STYLE, BubbleStyle.LIQUID_ORB.name)
            return BubbleStyle.entries.firstOrNull { it.name == raw } ?: BubbleStyle.LIQUID_ORB
        }
        set(value) = prefs.edit().putString(KEY_BUBBLE_STYLE, value.name).apply()

    var characterId: CharacterId
        get() {
            val raw = prefs.getString(KEY_CHARACTER, CharacterId.BHUMIKA.name)
            return CharacterId.entries.firstOrNull { it.name == raw } ?: CharacterId.BHUMIKA
        }
        set(value) = prefs.edit().putString(KEY_CHARACTER, value.name).apply()

    var continuousVoiceMode: Boolean
        get() = prefs.getBoolean(KEY_CONTINUOUS_VOICE, true)
        set(value) = prefs.edit().putBoolean(KEY_CONTINUOUS_VOICE, value).apply()

    var onboardingDone: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING_DONE, value).apply()

    companion object {
        private const val KEY_PROVIDER = "active_provider"
        private const val KEY_VOICE_ENGINE = "voice_engine"
        private const val KEY_GEMINI_VOICE = "gemini_voice"
        private const val KEY_ELEVENLABS_KEY = "elevenlabs_api_key"
        private const val KEY_ELEVENLABS_VOICE_ID = "elevenlabs_voice_id"
        private const val KEY_SARVAM_KEY = "sarvam_api_key"
        private const val KEY_SARVAM_VOICE = "sarvam_voice"
        private const val KEY_CUTE_PERSONALITY = "cute_personality"
        private const val KEY_LANGUAGE = "voice_language"
        private const val KEY_AUTO_SPEAK = "auto_speak"
        private const val KEY_CONFIRM_SENSITIVE = "confirm_sensitive"
        private const val KEY_BUBBLE_ENABLED = "bubble_enabled"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_USER_NICKNAME = "user_nickname"
        private const val KEY_MIGRATED_NICK_MIX = "nickname_mix_migrated_v102"
        private const val KEY_WAKE_WORD = "wake_word_mode"
        private const val KEY_ASSISTANT_NAME = "assistant_name"
        private const val KEY_MIGRATED_BHUMIKA = "name_migrated_bhumika"
        private const val KEY_AVATAR_MODE = "avatar_mode"
        private const val KEY_MIGRATED_V9_3D = "ui_v9_builtin_3d_migrated"
        private const val KEY_MIGRATED_V10_LAVENDER = "ui_v10_lavender_2d_migrated"
        private const val KEY_MIGRATED_V12_AURORA = "ui_v12_aurora_migrated"
        private const val KEY_MIGRATED_V15_ATELIER = "ui_v15_atelier_migrated"
        private const val KEY_MIGRATED_V13_MINI_VOICE = "voice_v13_mini_migrated"
        private const val KEY_MIGRATED_V194_GEMINI_VOICE = "voice_v194_gemini38_migrated"
        private const val KEY_DUAL_BRAIN = "ai_dual_brain_mode"
        private const val KEY_PHONE_ENGINE_MODE = "ai_phone_engine_mode"
        private const val KEY_WHISPER_STT = "voice_whisper_stt_enabled"
        private const val KEY_LIVE_CALL_MODE = "voice_gemini_live_call_mode"
        private const val KEY_VOICE_STYLE = "voice_style_preset"
        private const val KEY_VOICE_SPEED = "voice_speed_mult"
        private const val KEY_VOICE_PITCH = "voice_pitch_mult"
        private const val KEY_CUSTOM_TTS_URL = "voice_custom_tts_url"
        private const val KEY_CUSTOM_LLM_URL = "ai_custom_llm_base_url"
        private const val KEY_MORNING_BRIEF_CITY = "brief_city"
        private const val KEY_PRIVACY_SHIELD = "ai_privacy_shield"
        private const val KEY_OFFLINE_FIRST = "ai_offline_first"
        private const val KEY_ECO_MODE = "ai_eco_mode"
        private const val KEY_MAX_TOOL_STEPS = "ai_max_tool_steps"
        private const val KEY_AI_CREATIVITY = "ai_creativity_preset"
        private const val KEY_REPLY_LENGTH = "ai_reply_length_preset"
        private const val KEY_BUBBLE_IDLE_OFF_MIN = "bubble_idle_auto_off_min"
        private const val KEY_VRM_NAME = "vrm_model_name"
        private const val KEY_THEME = "app_theme"
        private const val KEY_MIGRATED_V4_LIGHT = "ui_v4_porcelain_migrated"
        private const val KEY_POSE = "avatar_pose"
        private const val KEY_FRAMING = "camera_framing"
        private const val KEY_FRAME = "avatar_frame"
        private const val KEY_PARTICLES = "particle_style"
        private const val KEY_BG_STYLE = "background_style"
        private const val KEY_BUBBLE_STYLE = "bubble_style"
        private const val KEY_CHARACTER = "character_id"
        private const val KEY_CONTINUOUS_VOICE = "continuous_voice_mode"
        private const val KEY_ONBOARDING_DONE = "onboarding_done"
        // Default user-requested cute lively Hindi voice: Mini (ElevenLabs)
        const val DEFAULT_ELEVENLABS_VOICE = "nUX4UWK0Tf1qh5zvFZWR"
        const val DEFAULT_NICKNAME_MIX = "Jaan, Sir ji, Mr., Dear, Boss"
        val DEFAULT_NICKNAME_LIST = listOf("Jaan", "Sir ji", "Mr.", "Dear", "Boss")
    }
}
