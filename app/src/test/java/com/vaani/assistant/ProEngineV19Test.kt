package com.vaani.assistant

import com.vaani.assistant.accessibility.ScreenDelta
import com.vaani.assistant.accessibility.ScreenSettler
import com.vaani.assistant.data.ai.ApiKeyValidator
import com.vaani.assistant.data.model.AiProvider
import com.vaani.assistant.tools.ToolRegistry
import com.vaani.assistant.voice.SpeechActivityDetector
import com.vaani.assistant.voice.SpokenOverClassifier
import com.vaani.assistant.voice.SpokenOverIntent
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class ProEngineV19Test {

    @Test
    fun settlerWaitsUntilCalmWindowAndCapsWait() {
        val profile = ScreenSettler.Profile.ACTION
        // No event yet inside startWindowMs (180ms)
        val wait0 = ScreenSettler.remainingWaitMs(nowMs = 1050, startMs = 1000, sinceMs = 990, lastEventMs = 900, profile = profile)
        assertEquals(130L, wait0)
        // Event arrived at 1050ms; 40ms elapsed since event → 85ms quiet left
        val wait1 = ScreenSettler.remainingWaitMs(nowMs = 1090, startMs = 1000, sinceMs = 990, lastEventMs = 1050, profile = profile)
        assertEquals(85L, wait1)
        // Quiet window passed (130ms since event) → settled!
        val wait2 = ScreenSettler.remainingWaitMs(nowMs = 1180, startMs = 1000, sinceMs = 990, lastEventMs = 1050, profile = profile)
        assertEquals(0L, wait2)
        // Cap hit → settled even during continuous spam events!
        val waitCap = ScreenSettler.remainingWaitMs(nowMs = 1900, startMs = 1000, sinceMs = 990, lastEventMs = 1890, profile = profile)
        assertEquals(0L, waitCap)
    }

    @Test
    fun verifyActionRejectsUnprovenTapAndConfirmsRealEvents() {
        val noChange = ScreenSettler.verifyAction(
            kind = ScreenSettler.ActionKind.TAP,
            beforeFingerprint = "A",
            afterFingerprint = "A",
            clickEventSeen = false,
            scrollEventSeen = false,
            windowChanged = false,
            packageChanged = false
        )
        assertFalse(noChange.verified)

        val clicked = ScreenSettler.verifyAction(
            kind = ScreenSettler.ActionKind.TAP,
            beforeFingerprint = "A",
            afterFingerprint = "A",
            clickEventSeen = true,
            scrollEventSeen = false,
            windowChanged = false,
            packageChanged = false
        )
        assertTrue(clicked.verified)
        assertEquals("click_event_confirmed", clicked.reason)

        val scrolled = ScreenSettler.verifyAction(
            kind = ScreenSettler.ActionKind.SCROLL,
            beforeFingerprint = "A",
            afterFingerprint = "A",
            clickEventSeen = false,
            scrollEventSeen = true,
            windowChanged = false,
            packageChanged = false
        )
        assertTrue(scrolled.verified)
    }

    @Test
    fun screenDeltaCompressesUnchangedAndChangedElements() {
        val makeScreen = { pkg: String, els: List<Triple<Int, String, Int>> ->
            val arr = JSONArray()
            for ((id, text, cy) in els) {
                arr.put(JSONObject().put("id", id).put("text", text).put("cx_pct", 50).put("cy_pct", cy))
            }
            JSONObject().put("ok", true).put("package", pkg).put("element_count", arr.length()).put("elements", arr)
        }
        val s1 = makeScreen("com.app", listOf(Triple(1, "Home", 10), Triple(2, "Search", 20), Triple(3, "Profile", 90), Triple(4, "Post A", 50)))
        val first = ScreenDelta.compact(s1, null)
        assertEquals("full", first.getString("mode"))

        val same = ScreenDelta.compact(s1, s1)
        assertEquals("unchanged", same.getString("mode"))
        assertEquals(4, same.getInt("unchanged_count"))

        val s2 = makeScreen("com.app", listOf(Triple(1, "Home", 10), Triple(2, "Search", 20), Triple(3, "Profile", 90), Triple(4, "Post B", 50)))
        val delta = ScreenDelta.compact(s2, s1)
        assertEquals("delta", delta.getString("mode"))
        assertEquals(3, delta.getInt("unchanged_count"))
        assertEquals(1, delta.getInt("removed_count"))
        assertEquals(1, delta.getJSONArray("changed_or_new").length())

        val otherApp = makeScreen("com.other", listOf(Triple(1, "New", 20)))
        assertEquals("full", ScreenDelta.compact(otherApp, s1).getString("mode"))
    }

    @Test
    fun spokenOverClassifiesHinglishHindiAndEnglish() {
        assertEquals(SpokenOverIntent.IGNORE, SpokenOverClassifier.classify(""))
        assertEquals(SpokenOverIntent.IGNORE, SpokenOverClassifier.classify("hmm mhm"))
        assertEquals(SpokenOverIntent.IGNORE, SpokenOverClassifier.classify("ok haan", assistantAskedQuestion = false))
        assertEquals(SpokenOverIntent.NEW_UTTERANCE, SpokenOverClassifier.classify("haan", assistantAskedQuestion = true))
        assertEquals(SpokenOverIntent.PAUSE_SPEECH, SpokenOverClassifier.classify("wait"))
        assertEquals(SpokenOverIntent.PAUSE_SPEECH, SpokenOverClassifier.classify("chup raho bhumika"))
        assertEquals(SpokenOverIntent.STOP_ALL, SpokenOverClassifier.classify("ruko"))
        assertEquals(SpokenOverIntent.STOP_ALL, SpokenOverClassifier.classify("stop it please"))
        assertEquals(SpokenOverIntent.STOP_ALL, SpokenOverClassifier.classify("बंद करो भूमिका"))
        assertEquals(SpokenOverIntent.NEW_UTTERANCE, SpokenOverClassifier.classify("Instagram khol ke scroll karo"))
    }

    @Test
    fun speechActivityDetectorRejectsSilenceAndDetectsSpeechOscillation() {
        val vad = SpeechActivityDetector(sampleRate = 16000, initialNoiseFloor = 0.010, hangoverFrames = 1)
        val silence = ShortArray(1024) { 0 }
        assertFalse(vad.analyze(silence, silence.size, elapsedMs = 400).isSpeech)

        // Low 50Hz AC hum (small hfRms/rms ratio, low ZCR)
        val hum = ShortArray(1024) { i -> (sin(2 * Math.PI * 50.0 * i / 16000.0) * 1400).toInt().toShort() }
        val humRes = vad.analyze(hum, hum.size, elapsedMs = 500)
        assertTrue(humRes.speechScore < 0.65)

        // Clear speech-band formant mix (650Hz + 1850Hz)
        val speech = ShortArray(1024) { i ->
            ((sin(2 * Math.PI * 650.0 * i / 16000.0) + 0.6 * sin(2 * Math.PI * 1850.0 * i / 16000.0)) * 3200).toInt().toShort()
        }
        assertTrue(vad.analyze(speech, speech.size, elapsedMs = 600).isSpeech)
    }

    @Test
    fun phoneActAndProvidersAreProperlyRegistered() {
        assertNotNull(ToolRegistry.find("phone_act"))
        val groqNames = (0 until ToolRegistry.toOpenAiToolsArray(compact = true).length())
            .map { ToolRegistry.toOpenAiToolsArray(compact = true).getJSONObject(it).getJSONObject("function").getString("name") }
        assertTrue(groqNames.contains("phone_act"))

        val anth = ToolRegistry.toAnthropicToolsArray()
        assertTrue(anth.getJSONObject(anth.length() - 1).has("cache_control"))

        assertNull(ApiKeyValidator.validateProviderKey(AiProvider.ANTHROPIC, "sk-ant-api03-test"))
        assertNotNull(ApiKeyValidator.validateProviderKey(AiProvider.ANTHROPIC, "sk-wrong"))
        assertNull(ApiKeyValidator.validateProviderKey(AiProvider.OPENAI, "sk-proj-test"))
        assertNotNull(ApiKeyValidator.validateProviderKey(AiProvider.DEEPSEEK, "sk-ant-wrong"))
    }

    @Test
    fun sileroFrameBufferCarriesExact64SampleContextAnd512Window() {
        val buf = com.vaani.assistant.voice.SileroFrameBuffer(windowSize = 512, contextSize = 64)
        val seenFrames = mutableListOf<FloatArray>()
        val chunk1 = ShortArray(300) { 1000 }
        val r1 = buf.feed(chunk1, chunk1.size) { f -> seenFrames.add(f.copyOf()); 0.25f }
        assertEquals(-1f, r1, 0.001f)
        assertEquals(0, seenFrames.size)

        val chunk2 = ShortArray(300) { 2000 }
        val r2 = buf.feed(chunk2, chunk2.size) { f -> seenFrames.add(f.copyOf()); 0.80f }
        assertEquals(0.80f, r2, 0.001f)
        assertEquals(1, seenFrames.size)
        assertEquals(576, seenFrames[0].size)
        // First 64 context samples start at 0f; sample 64 is first sample of chunk1
        assertEquals(0f, seenFrames[0][0], 0.0001f)
        assertEquals(1000f / 32768f, seenFrames[0][64], 0.001f)
        // Next frame should carry last 64 samples of chunk2 (2000f/32768f) in its prefix!
        val chunk3 = ShortArray(424) { 3000 }
        buf.feed(chunk3, chunk3.size) { f -> seenFrames.add(f.copyOf()); 0.50f }
        assertEquals(2, seenFrames.size)
        assertEquals(2000f / 32768f, seenFrames[1][0], 0.001f)
        assertEquals(2000f / 32768f, seenFrames[1][64], 0.001f)
    }

    @Test
    fun shizukuEscapingAndUnicodeDetectionAreSafe() {
        val bridge = com.vaani.assistant.shizuku.VaaniShizukuBridge
        assertEquals("hello%sworld", bridge.escapeForInputText("hello world"))
        assertEquals("a\\&b\\\$c\\'d", bridge.escapeForInputText("a&b\$c'd"))
        assertTrue(bridge.isPureAscii("Hello Bhumika 123!"))
        assertFalse(bridge.isPureAscii("नमस्ते भूमिका"))
    }

    @Test
    fun geminiAudioSttPayloadEncodesWavAndHindiVocabulary() {
        val wav = ByteArray(64) { 1 }
        val payload = com.vaani.assistant.voice.GeminiAudioStt.buildRequestPayload(wav, "hi-IN")
        val parts = payload.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
        val prompt = parts.getJSONObject(0).getString("text")
        val inline = parts.getJSONObject(1).getJSONObject("inlineData")
        assertTrue(prompt.contains("Hindi"))
        assertTrue(prompt.contains("Bhumika"))
        assertEquals("audio/wav", inline.getString("mimeType"))
        assertTrue(inline.getString("data").isNotEmpty())
    }
}
