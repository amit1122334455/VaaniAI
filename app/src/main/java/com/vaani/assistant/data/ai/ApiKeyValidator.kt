package com.vaani.assistant.data.ai

import com.vaani.assistant.data.model.AiProvider

/**
 * Lightweight client-side prefix validation to catch clipboard mix-ups immediately
 * (e.g., pasting a Gemini/Groq key into OpenRouter, or a dash-key into Sarvam).
 */
object ApiKeyValidator {

    fun validateProviderKey(provider: AiProvider, rawKey: String): String? {
        val key = rawKey.trim()
        if (key.isEmpty()) return null
        if (key.any { it.isWhitespace() }) {
            return "Warning: key mein extra space/newline hai — phir se paste karo"
        }
        return when (provider) {
            AiProvider.GEMINI -> {
                if (key.startsWith("AIza") || key.startsWith("AQ.")) null
                else "Wrong key? Gemini key 'AIza...' ya 'AQ....' se shuru hoti hai"
            }
            AiProvider.GROQ -> {
                if (key.startsWith("gsk_")) null
                else "Wrong key? Groq key 'gsk_...' se shuru hoti hai"
            }
            AiProvider.OPENROUTER -> {
                if (key.startsWith("sk-or-")) null
                else "Wrong key? OpenRouter key 'sk-or-...' se shuru hoti hai"
            }
            AiProvider.DEEPSEEK -> {
                if (key.startsWith("sk-") && !key.startsWith("sk-or-") && !key.startsWith("sk-ant-")) null
                else "Wrong key? DeepSeek key 'sk-...' se shuru hoti hai ('sk-or-'/'sk-ant-' nahi)"
            }
            AiProvider.OPENAI -> {
                if (key.startsWith("sk-") && !key.startsWith("sk-or-") && !key.startsWith("sk-ant-")) null
                else "Wrong key? OpenAI key 'sk-...' se shuru hoti hai"
            }
            AiProvider.ANTHROPIC -> {
                if (key.startsWith("sk-ant-")) null
                else "Wrong key? Claude key 'sk-ant-...' se shuru hoti hai"
            }
            AiProvider.CEREBRAS -> {
                if (key.startsWith("csk-")) null
                else "Wrong key? Cerebras key 'csk-...' se shuru hoti hai"
            }
            AiProvider.MISTRAL, AiProvider.CUSTOM -> null
        }
    }

    fun validateVoiceKey(engineLabel: String, rawKey: String): String? {
        val key = rawKey.trim()
        if (key.isEmpty()) return null
        if (key.any { it.isWhitespace() }) {
            return "Warning: key mein extra space/newline hai"
        }
        val looksLikeLlmKey = key.startsWith("sk-") ||
            key.startsWith("AIza") ||
            key.startsWith("AQ.") ||
            key.startsWith("gsk_") ||
            key.startsWith("csk-")
        return if (looksLikeLlmKey) {
            "Wrong key? $engineLabel key mein 'sk_' (underscore) hota hai, LLM key nahi"
        } else {
            null
        }
    }

    fun formatAuthErrorMessage(provider: AiProvider, rawMsg: String): String {
        val msg = rawMsg.trim()
        return if (provider == AiProvider.OPENROUTER && msg.contains("Missing Authentication header", true)) {
            "OpenRouter key galat ya expired hai — 'sk-or-...' key check karo (HTTP 401)"
        } else {
            msg
        }
    }
}
