package com.vaani.assistant

import com.vaani.assistant.accessibility.AutoScrollSafety
import com.vaani.assistant.data.ai.ApiKeyValidator
import com.vaani.assistant.data.model.AiProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiKeyAndScrollSafetyTest {

    @Test
    fun apiKeyValidator_acceptsValidPrefixes() {
        assertNull(ApiKeyValidator.validateProviderKey(AiProvider.GEMINI, "AIzaSyTestKey1234567890"))
        assertNull(ApiKeyValidator.validateProviderKey(AiProvider.GEMINI, "AQ.Abcdefgh1234567890"))
        assertNull(ApiKeyValidator.validateProviderKey(AiProvider.GROQ, "gsk_1234567890abcdef"))
        assertNull(ApiKeyValidator.validateProviderKey(AiProvider.OPENROUTER, "sk-or-v1-1234567890abcdef"))
        assertNull(ApiKeyValidator.validateProviderKey(AiProvider.DEEPSEEK, "sk-1234567890abcdef"))
        assertNull(ApiKeyValidator.validateProviderKey(AiProvider.CEREBRAS, "csk-1234567890abcdef"))
        assertNull(ApiKeyValidator.validateVoiceKey("Sarvam", "sk_1234567890abcdef"))
        assertNull(ApiKeyValidator.validateProviderKey(AiProvider.OPENROUTER, ""))
    }

    @Test
    fun apiKeyValidator_flagsClipboardMixUpsAndSpaces() {
        assertNotNull(ApiKeyValidator.validateProviderKey(AiProvider.OPENROUTER, "AIzaSyWrongKey12345"))
        assertNotNull(ApiKeyValidator.validateProviderKey(AiProvider.OPENROUTER, "gsk_wrongkey12345"))
        assertNotNull(ApiKeyValidator.validateProviderKey(AiProvider.DEEPSEEK, "sk-or-v1-wrong"))
        assertNotNull(ApiKeyValidator.validateProviderKey(AiProvider.GEMINI, "sk-or-v1-wrong"))
        assertNotNull(ApiKeyValidator.validateProviderKey(AiProvider.GROQ, "sk-or-v1-wrong"))
        assertNotNull(ApiKeyValidator.validateProviderKey(AiProvider.OPENROUTER, "sk-or-v1-abc def"))
        assertNotNull(ApiKeyValidator.validateVoiceKey("Sarvam", "sk-or-v1-wrong"))
    }

    @Test
    fun openRouterAuthError_translatesMisleadingHeaderMessage() {
        val msg = ApiKeyValidator.formatAuthErrorMessage(
            AiProvider.OPENROUTER,
            "HTTP 401: Missing Authentication header"
        )
        assertTrue(msg.contains("sk-or-"))
        assertTrue(msg.contains("401"))
    }

    @Test
    fun autoScrollSafety_stopsOnAppChangeScreenOffBlockedAndCap() {
        assertNull(
            AutoScrollSafety.stopReason(
                originPackage = "com.google.android.youtube",
                currentPackage = "com.google.android.youtube",
                isScreenInteractive = true,
                isKeyguardLocked = false,
                isBlockedApp = false,
                stepCount = 5
            )
        )
        assertNull(
            AutoScrollSafety.stopReason(
                originPackage = "com.google.android.youtube",
                currentPackage = AutoScrollSafety.OWN_PACKAGE,
                isScreenInteractive = true,
                isKeyguardLocked = false,
                isBlockedApp = false,
                stepCount = 5
            )
        )
        assertEquals(
            "app_changed",
            AutoScrollSafety.stopReason(
                originPackage = "com.google.android.youtube",
                currentPackage = "com.nothing.launcher",
                isScreenInteractive = true,
                isKeyguardLocked = false,
                isBlockedApp = false,
                stepCount = 2
            )
        )
        assertEquals(
            "screen_off",
            AutoScrollSafety.stopReason(
                originPackage = "com.google.android.youtube",
                currentPackage = "com.google.android.youtube",
                isScreenInteractive = false,
                isKeyguardLocked = false,
                isBlockedApp = false,
                stepCount = 2
            )
        )
        assertEquals(
            "blocked_app",
            AutoScrollSafety.stopReason(
                originPackage = "com.google.android.youtube",
                currentPackage = "com.google.android.apps.nbu.paisa.user",
                isScreenInteractive = true,
                isKeyguardLocked = false,
                isBlockedApp = true,
                stepCount = 2
            )
        )
        assertEquals(
            "max_steps",
            AutoScrollSafety.stopReason(
                originPackage = "com.google.android.youtube",
                currentPackage = "com.google.android.youtube",
                isScreenInteractive = true,
                isKeyguardLocked = false,
                isBlockedApp = false,
                stepCount = AutoScrollSafety.MAX_AUTO_SCROLL_STEPS
            )
        )
    }
}
