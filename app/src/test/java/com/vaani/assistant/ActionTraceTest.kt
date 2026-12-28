package com.vaani.assistant

import com.vaani.assistant.data.model.ActionTraceEntry
import com.vaani.assistant.data.model.AiProvider
import com.vaani.assistant.data.storage.TraceLogFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionTraceTest {

    @Test
    fun summarizeArgs_emptyAndNormal() {
        assertEquals("—", TraceLogFormatter.summarizeArgs(""))
        assertEquals("—", TraceLogFormatter.summarizeArgs("{}"))
        assertEquals(
            "query=lofi beats, target=youtube",
            TraceLogFormatter.summarizeArgs("""{"query":"lofi beats","target":"youtube"}""")
        )
    }

    @Test
    fun summarizeArgs_redactsSecretsAndTruncatesLongValues() {
        val longText = "a".repeat(90)
        val out = TraceLogFormatter.summarizeArgs(
            """{"api_key":"sk-secret123","otp":"482910","token":"abc","text":"$longText"}"""
        )
        assertFalse(out.contains("sk-secret123"))
        assertFalse(out.contains("482910"))
        assertFalse(out.contains("abc"))
        assertTrue(out.contains("api_key=[redacted]"))
        assertTrue(out.contains("otp=[redacted]"))
        assertTrue(out.contains("token=[redacted]"))
        assertTrue(out.length <= 120)
    }

    @Test
    fun formatLatency_msAndSeconds() {
        assertEquals("0 ms", TraceLogFormatter.formatLatency(-5))
        assertEquals("42 ms", TraceLogFormatter.formatLatency(42))
        assertEquals("1.3 s", TraceLogFormatter.formatLatency(1250))
    }

    @Test
    fun traceEntry_jsonRoundTrip() {
        val original = ActionTraceEntry(
            id = "trace-1",
            timestamp = 1798459000000L,
            providerLabel = "DeepSeek",
            toolName = "in_app_search",
            argsSummary = "query=music",
            latencyMs = 315L,
            success = true,
            detail = "Searched YouTube"
        )
        val restored = TraceLogFormatter.fromJson(TraceLogFormatter.toJson(original))
        assertEquals(original, restored)
    }

    @Test
    fun deepSeekProvider_configuredProperly() {
        assertEquals("DeepSeek", AiProvider.DEEPSEEK.displayName)
        assertEquals("deepseek-chat", AiProvider.DEEPSEEK.defaultModel)
        assertEquals("https://api.deepseek.com/v1/chat/completions", AiProvider.DEEPSEEK.baseUrl)
        assertEquals("platform.deepseek.com", AiProvider.DEEPSEEK.keyConsoleUrl)
    }
}
