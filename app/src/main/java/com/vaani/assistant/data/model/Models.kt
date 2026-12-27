package com.vaani.assistant.data.model

import java.util.UUID

enum class AiProvider(
    val displayName: String,
    val defaultModel: String,
    val baseUrl: String,
    val keyHint: String,
    val keyConsoleUrl: String
) {
    GEMINI(
        displayName = "Gemini",
        defaultModel = "gemini-3.5-flash-lite",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta",
        keyHint = "AQ. / AIza...",
        keyConsoleUrl = "aistudio.google.com"
    ),
    GROQ(
        displayName = "Groq",
        defaultModel = "llama-3.3-70b-versatile",
        baseUrl = "https://api.groq.com/openai/v1/chat/completions",
        keyHint = "gsk_...",
        keyConsoleUrl = "console.groq.com"
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        defaultModel = "google/gemini-2.0-flash-001",
        baseUrl = "https://openrouter.ai/api/v1/chat/completions",
        keyHint = "sk-or-...",
        keyConsoleUrl = "openrouter.ai"
    )
}

enum class VoiceEngine(val displayName: String, val subtitle: String) {
    SARVAM("Sarvam Indian Voice", "Real sweet Hindi girl • India servers • super fast"),
    ELEVENLABS("ElevenLabs", "Ultra-real voice • needs ElevenLabs key"),
    GEMINI_TTS("Gemini Cute Voice", "Same Gemini key • laughs, smiles & shy tone"),
    ANDROID_TTS("Offline Voice", "Fast on-device fallback")
}

enum class SarvamVoice(val apiName: String, val label: String) {
    SIMRAN("simran", "Simran (Cute & Sweet)"),
    RITU("ritu", "Ritu (Soft & Warm)"),
    MANISHA("manisha", "Manisha (Clear & Gentle)"),
    ANUSHKA("anushka", "Anushka (Expressive)")
}

enum class AvatarMode(val label: String) {
    ANIME_2D("Anime Girl"),
    VRM_3D("3D VRM / GLB")
}

enum class AppThemeId(
    val displayName: String,
    val bgHex: Long,
    val surfaceHex: Long,
    val elevatedHex: Long,
    val borderHex: Long,
    val primaryHex: Long,
    val secondaryHex: Long,
    val accentHex: Long,
    val isLight: Boolean = false
) {
    // Crisp Premium Light Themes
    IVORY_LIGHT("Ivory", 0xFFFAF7F2, 0xFFFFFFFF, 0xFFF2ECE3, 0xFFE2D9CC, 0xFF1A1816, 0xFF5D564E, 0xFFC85A53, isLight = true),
    SAKURA_LIGHT("Blossom", 0xFFFDF5F8, 0xFFFFFFFF, 0xFFF7E9EE, 0xFFEAD2DB, 0xFF28191F, 0xFF6E505B, 0xFFD9648C, isLight = true),
    FROST_LIGHT("Frost", 0xFFF3F7FC, 0xFFFFFFFF, 0xFFE8F0FA, 0xFFD2DFEE, 0xFF142030, 0xFF4F6278, 0xFF3478B8, isLight = true),
    // Matte Editorial Dark Themes
    MATTE_EDITORIAL("Matte", 0xFF0B0C0E, 0xFF131519, 0xFF1B1E24, 0xFF282B33, 0xFFE6E3DC, 0xFFB8B1A6, 0xFFD65C56),
    SAKURA_NIGHT("Sakura", 0xFF100B0E, 0xFF191116, 0xFF23181F, 0xFF35242E, 0xFFF4E8EC, 0xFFC7AAB4, 0xFFE882A3),
    MIDNIGHT_OCEAN("Ocean", 0xFF080C14, 0xFF0F1622, 0xFF162030, 0xFF25344A, 0xFFE2EBF6, 0xFF9FB4CC, 0xFF64A6D8),
    LAVENDER_DUSK("Lavender", 0xFF0D0A14, 0xFF151021, 0xFF1F182F, 0xFF312647, 0xFFEDE8F5, 0xFFB5A9CA, 0xFFA98BE0),
    EMERALD_SLATE("Emerald", 0xFF080E0C, 0xFF0F1915, 0xFF16241F, 0xFF243831, 0xFFE3EEE9, 0xFF9FB8AD, 0xFF5EAE84),
    GOLDEN_MOCHA("Mocha", 0xFF100C09, 0xFF1A140F, 0xFF241C15, 0xFF382C21, 0xFFF0E6D8, 0xFFC4B097, 0xFFD9A162)
}

enum class AvatarPose(val tag: String, val label: String) {
    NATURAL("idle", "Natural"),
    WAVE("wave", "Wave Hi"),
    SHY("shy", "Shy Lean"),
    CUTE("cute", "Cute Tilt"),
    CHEER("cheer", "Cheerful")
}

enum class CameraFraming(val tag: String, val label: String) {
    CLOSE_UP("closeup", "Close-Up"),
    BUST("bust", "Bust"),
    FULL("full", "Full Body")
}

enum class AvatarFrame(val label: String) {
    CIRCLE("Halo Circle"),
    ARCH("Soft Arch"),
    ROUNDED("Editorial Card")
}

enum class ParticleStyle(val label: String) {
    AUTO("Mood Auto"),
    HEARTS("Hearts"),
    SPARKLES("Sparkles"),
    PETALS("Sakura Petals"),
    OFF("Clean")
}

enum class BackgroundStyle(val label: String) {
    CLEAN("Clean Matte"),
    GLOW("Soft Glow"),
    SAKURA("Sakura Drift"),
    STARRY("Starry Night"),
    VELVET("Velvet Fade")
}

enum class CharacterId(
    val displayName: String,
    val subtitle: String,
    val tintHex: Long,
    val tintAlpha: Float,
    val isCeramicMascot: Boolean = false
) {
    BHUMIKA("Bhumika", "Warm Classic Anime", 0xFFD65C56, 0.0f),
    ARIA("Aria", "Soft Sakura Anime", 0xFFE882A3, 0.14f),
    MEERA("Meera", "Calm Twilight Anime", 0xFF8B9FE8, 0.14f),
    KIRA("Kira", "Cute 3D Ceramic Bot", 0xFFE6E3DC, 0.0f, isCeramicMascot = true)
}

enum class GeminiVoice(val apiName: String, val label: String) {
    LEDA("Leda", "Leda (Youthful & Cute)"),
    AOEDE("Aoede", "Aoede (Warm & Breezy)"),
    KORE("Kore", "Kore (Sweet & Gentle)"),
    ZEPHYR("Zephyr", "Zephyr (Bright & Playful)")
}

enum class ElevenVoicePreset(val voiceId: String, val label: String) {
    SARAH("EXAVITQu4vr4xnSDxMaL", "Sarah (Soft & Shy)"),
    ARIA("9BWtsMINqrJLrRacOk9x", "Aria (Warm & Sweet)"),
    JESSICA("cgSgspJ2msm6clMCkdW9", "Jessica (Playful)"),
    LAURA("FGY2WhTYpPnrIDTdsKH5", "Laura (Bright)")
}

enum class AvatarEmotion(val tag: String, val label: String) {
    IDLE("idle", "Calm"),
    HAPPY("happy", "Smiling"),
    LAUGH("laugh", "Laughing"),
    SHY("shy", "Shy"),
    LOVE("love", "Warm"),
    CURIOUS("curious", "Curious"),
    THINKING("thinking", "Thinking"),
    LISTENING("listening", "Listening"),
    SPEAKING("speaking", "Speaking"),
    SURPRISED("surprised", "Surprised"),
    SLEEPY("sleepy", "Sleepy"),
    SAD("sad", "Soft")
}

enum class VoiceLanguage(val code: String, val label: String) {
    HINDI("hi-IN", "हिंदी"),
    HINGLISH("hi-IN", "Hinglish"),
    ENGLISH_IN("en-IN", "EN-IN"),
    ENGLISH_US("en-US", "EN-US")
}

enum class MessageRole {
    USER,
    ASSISTANT
}

data class ToolActionRecord(
    val toolName: String,
    val label: String,
    val success: Boolean,
    val detail: String
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val actions: List<ToolActionRecord> = emptyList(),
    val emotion: AvatarEmotion = AvatarEmotion.IDLE,
    val isOffline: Boolean = false,
    val isError: Boolean = false
)

data class NoteItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
    val reminderAt: Long? = null,
    val isDone: Boolean = false
)

data class MemoryFact(
    val id: String = UUID.randomUUID().toString(),
    val fact: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class PendingConfirmation(
    val id: String = UUID.randomUUID().toString(),
    val toolName: String,
    val title: String,
    val description: String,
    val argumentsJson: String
)

enum class VoicePhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}
