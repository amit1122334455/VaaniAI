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
        defaultModel = "gemini-2.5-flash",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta",
        keyHint = "AIza...",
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
    GEMINI_TTS("Gemini Cute Voice", "Same Gemini key • laughs, smiles & shy tone"),
    ELEVENLABS("ElevenLabs", "Ultra-real voice • needs ElevenLabs key"),
    ANDROID_TTS("Offline Voice", "Fast on-device fallback")
}

enum class AvatarMode(val label: String) {
    ANIME_2D("Anime Girl"),
    VRM_3D("3D VRM / GLB")
}

enum class GeminiVoice(val apiName: String, val label: String) {
    LEDA("Leda", "Leda (Youthful & Cute)"),
    AOEDE("Aoede", "Aoede (Warm & Breezy)"),
    KORE("Kore", "Kore (Sweet & Gentle)"),
    ZEPHYR("Zephyr", "Zephyr (Bright & Playful)")
}

enum class ElevenVoicePreset(val voiceId: String, val label: String) {
    JESSICA("cgSgspJ2msm6clMCkdW9", "Jessica (Cute & Playful)"),
    ARIA("9BWtsMINqrJLrRacOk9x", "Aria (Expressive & Sweet)"),
    LAURA("FGY2WhTYpPnrIDTdsKH5", "Laura (Bright & Fun)"),
    SARAH("EXAVITQu4vr4xnSDxMaL", "Sarah (Soft & Warm)")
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
    HINGLISH("hi-IN", "Hindi / Hinglish"),
    ENGLISH_IN("en-IN", "English (India)"),
    ENGLISH_US("en-US", "English (US)")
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
