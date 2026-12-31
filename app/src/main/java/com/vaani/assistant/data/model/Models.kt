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
        defaultModel = "gemini-3.8-flash",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta",
        keyHint = "AQ. / AIza...",
        keyConsoleUrl = "aistudio.google.com"
    ),
    GROQ(
        displayName = "Groq",
        defaultModel = "openai/gpt-oss-120b",
        baseUrl = "https://api.groq.com/openai/v1/chat/completions",
        keyHint = "gsk_...",
        keyConsoleUrl = "console.groq.com"
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        defaultModel = "nvidia/nemotron-3.5-super-vl:free",
        baseUrl = "https://openrouter.ai/api/v1/chat/completions",
        keyHint = "sk-or-...",
        keyConsoleUrl = "openrouter.ai"
    ),
    DEEPSEEK(
        displayName = "DeepSeek",
        defaultModel = "deepseek-chat",
        baseUrl = "https://api.deepseek.com/v1/chat/completions",
        keyHint = "sk-...",
        keyConsoleUrl = "platform.deepseek.com"
    ),
    OPENAI(
        displayName = "OpenAI",
        defaultModel = "gpt-4.1-mini",
        baseUrl = "https://api.openai.com/v1/chat/completions",
        keyHint = "sk-...",
        keyConsoleUrl = "platform.openai.com"
    ),
    ANTHROPIC(
        displayName = "Claude",
        defaultModel = "claude-sonnet-4-5",
        baseUrl = "https://api.anthropic.com/v1/messages",
        keyHint = "sk-ant-...",
        keyConsoleUrl = "console.anthropic.com"
    ),
    CEREBRAS(
        displayName = "Cerebras",
        defaultModel = "llama-3.3-70b",
        baseUrl = "https://api.cerebras.ai/v1/chat/completions",
        keyHint = "csk-...",
        keyConsoleUrl = "cloud.cerebras.ai"
    ),
    MISTRAL(
        displayName = "Mistral",
        defaultModel = "mistral-small-latest",
        baseUrl = "https://api.mistral.ai/v1/chat/completions",
        keyHint = "API key...",
        keyConsoleUrl = "console.mistral.ai"
    ),
    CUSTOM(
        displayName = "Custom",
        defaultModel = "auto",
        baseUrl = "http://localhost:3001/v1/chat/completions",
        keyHint = "Optional key (FreeLLMAPI / NIM / GitHub)",
        keyConsoleUrl = "freellmapi.co"
    )
}

enum class VoiceEngine(val displayName: String, val subtitle: String) {
    SARVAM("Sarvam Indian Voice", "Real sweet Hindi girl • India servers • super fast"),
    ELEVENLABS("ElevenLabs", "Ultra-real voice • needs ElevenLabs key"),
    GEMINI_TTS("Gemini 3.8 Natural Voice", "Same Gemini key • Free Tier • expressive Hindi/English"),
    ANDROID_TTS("Offline Voice", "Fast on-device fallback")
}

enum class SarvamVoice(val apiName: String, val label: String) {
    SIMRAN("simran", "Simran (Cute & Sweet)"),
    RITU("ritu", "Ritu (Soft & Warm)"),
    MANISHA("manisha", "Manisha (Clear & Gentle)"),
    ANUSHKA("anushka", "Anushka (Expressive)")
}

enum class VoiceStylePreset(
    val label: String,
    val promptHint: String,
    val paceMult: Float,
    val pitchMult: Float
) {
    MINI_CUTE(
        "Mini Cute ⭐",
        "in a young, super bright, lively, adorable Indian girl voice with sweet energetic warmth, joyful smile, tiny natural giggles, and expressive Hindi cadence",
        1.03f,
        1.09f
    ),
    SOFT_SHY(
        "Soft & Shy",
        "in a soft, gentle, slightly blushing sweet young voice with warm delicate pauses and a shy smile",
        0.95f,
        1.05f
    ),
    WARM_CALM(
        "Warm & Calm",
        "in a warm, soothing, natural conversational Indian companion voice that feels caring and grounded",
        0.98f,
        1.00f
    ),
    PLAYFUL_TEASE(
        "Playful",
        "in a cheeky, teasing, bouncy youthful voice with bright energy and playful charm",
        1.06f,
        1.11f
    )
}

enum class AvatarMode(val label: String) {
    ANIME_2D("Anime 2D"),
    VRM_3D("3D Anime")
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
    // v15.0 / v18.0 Atelier Studio Minimal Themes (Default — velvet carbon + warm ivory + luminous coral)
    ATELIER_NOIR("Atelier Noir", 0xFF070709, 0xFF121216, 0xFF1A1A20, 0xFF26262E, 0xFFF7F4EE, 0xFF9A958D, 0xFFFF5A36),
    ATELIER_PAPER("Atelier Paper", 0xFFF6F4EF, 0xFFFFFFFF, 0xFFECE9E2, 0xFFDFDBD2, 0xFF141312, 0xFF6B6760, 0xFFE84C2C, isLight = true),
    // v12.0 Flagship Glassy Aurora Themes
    AURORA_GLASS("Aurora Glass", 0xFF060913, 0xFF0E1526, 0xFF151F35, 0xFF263452, 0xFFF0F6FF, 0xFF93A8CA, 0xFF22D3EE),
    AURORA_LIGHT("Aurora Mist", 0xFFF1F7FD, 0xFFFFFFFF, 0xFFE3EEF9, 0xFFCBE0F4, 0xFF0B1424, 0xFF4A6280, 0xFF0284C7, isLight = true),
    // Designer Editorial Light Themes
    LAVENDER_SILK("Lavender", 0xFFF7F4FA, 0xFFFFFFFF, 0xFFEEE8F5, 0xFFDED4EB, 0xFF1E1729, 0xFF6B5D7F, 0xFF8358C7, isLight = true),
    IVORY_LIGHT("Porcelain", 0xFFF6F4F0, 0xFFFFFFFF, 0xFFEDEAE3, 0xFFE0DCD3, 0xFF171513, 0xFF66615A, 0xFFD45542, isLight = true),
    SAKURA_LIGHT("Blossom", 0xFFFCF4F7, 0xFFFFFFFF, 0xFFF4E6EC, 0xFFE7D0DA, 0xFF24161D, 0xFF775565, 0xFFD14C7B, isLight = true),
    FROST_LIGHT("Cerulean", 0xFFF2F6FC, 0xFFFFFFFF, 0xFFE6EEF9, 0xFFD2DFEF, 0xFF111D2C, 0xFF4F647B, 0xFF2A67E5, isLight = true),
    // Refined Studio Dark Themes
    LAVENDER_DUSK("Plum Dusk", 0xFF0E0B16, 0xFF171225, 0xFF211A34, 0xFF33294E, 0xFFF1ECF9, 0xFFB5A7D1, 0xFFAA89F0),
    MATTE_EDITORIAL("Obsidian", 0xFF0C0D11, 0xFF15181F, 0xFF1D212A, 0xFF2A2F3A, 0xFFF2F1ED, 0xFF9EA2AE, 0xFFEF6C58),
    SAKURA_NIGHT("Velvet", 0xFF120C12, 0xFF1C131C, 0xFF251A25, 0xFF392839, 0xFFF7EDF4, 0xFFB99DB2, 0xFFEC7BA5),
    MIDNIGHT_OCEAN("Midnight", 0xFF080D16, 0xFF101828, 0xFF172236, 0xFF273752, 0xFFEAF1FC, 0xFF92A8C6, 0xFF5A9BFF),
    GOLDEN_MOCHA("Espresso", 0xFF110D0A, 0xFF1B1511, 0xFF261E18, 0xFF3A2E25, 0xFFF3EAE0, 0xFFC2AE98, 0xFFDEA25E)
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

enum class BubbleStyle(val label: String) {
    LIQUID_ORB("Liquid Orb"),
    AURORA_RING("Aurora Ring"),
    STEALTH_DOT("Stealth Dot"),
    PRISM_PILL("Prism Pill"),
    MINI_AVATAR("Mini Avatar")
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
    MINI("nUX4UWK0Tf1qh5zvFZWR", "Mini (Cute & Lively Hindi) ⭐"),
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
    PLAYFUL("playful", "Playful"),
    ANGRY("angry", "Annoyed"),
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

data class ActionTraceEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val providerLabel: String,
    val toolName: String,
    val argsSummary: String,
    val latencyMs: Long,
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

enum class AiCreativityPreset(val label: String, val temperature: Double) {
    PRECISE("Precise", 0.2),
    BALANCED("Balanced", 0.5),
    CREATIVE("Creative", 0.8)
}

enum class ReplyLengthPreset(val label: String, val promptHint: String) {
    SHORT("Short", "Keep replies ultra-short: 1 crisp spoken sentence unless asked for detail."),
    NORMAL("Normal", "Keep replies concise and natural: 1-3 short spoken sentences."),
    DETAILED("Detailed", "Give helpful, clear explanations with slightly more detail when useful.")
}

enum class PhoneEngineMode(val label: String, val subtitle: String) {
    FLASH("Flash", "Fast reactive loop + XML Safety Net"),
    AUTO("Auto", "Flash on quick tasks, Pro checks on multi-step"),
    PRO("Pro", "Strict milestones + Pixel Safety Net + final verify")
}
