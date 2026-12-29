package com.vaani.assistant

import com.vaani.assistant.tools.ToolRegistry
import com.vaani.assistant.voice.GeminiLiveProtocol
import com.vaani.assistant.voice.LiveServerEvent
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiLiveProtocolTest {

    @Test
    fun setupMessage_containsModelVoiceToolsAndAudioModality() {
        val setup = GeminiLiveProtocol.buildSetupMessage(
            model = GeminiLiveProtocol.DEFAULT_LIVE_MODEL,
            voiceName = "Leda",
            systemPrompt = "Be helpful",
            toolsArray = ToolRegistry.toGeminiToolsArray()
        )
        val inner = setup.getJSONObject("setup")
        assertEquals(GeminiLiveProtocol.DEFAULT_LIVE_MODEL, inner.getString("model"))
        val genCfg = inner.getJSONObject("generationConfig")
        assertEquals("AUDIO", genCfg.getJSONArray("responseModalities").getString(0))
        assertEquals(0, genCfg.getJSONObject("thinkingConfig").getInt("thinkingBudget"))
        val voice = genCfg.getJSONObject("speechConfig")
            .getJSONObject("voiceConfig")
            .getJSONObject("prebuiltVoiceConfig")
            .getString("voiceName")
        assertEquals("Leda", voice)
        assertTrue(inner.getJSONArray("tools").length() > 0)
        assertTrue(inner.has("inputAudioTranscription"))
        assertTrue(inner.has("outputAudioTranscription"))
    }

    @Test
    fun realtimeAudioAndToolResponse_encodeExpectedEnvelope() {
        val audio = GeminiLiveProtocol.buildAudioChunkMessage("AAAA")
        val chunk = audio.getJSONObject("realtimeInput").getJSONArray("mediaChunks").getJSONObject(0)
        assertEquals("audio/pcm;rate=16000", chunk.getString("mimeType"))
        assertEquals("AAAA", chunk.getString("data"))

        val toolResp = GeminiLiveProtocol.buildToolResponseMessage(
            callId = "call_1",
            name = "open_app",
            outputPayload = JSONObject().put("ok", true)
        )
        val fn = toolResp.getJSONObject("toolResponse").getJSONArray("functionResponses").getJSONObject(0)
        assertEquals("call_1", fn.getString("id"))
        assertEquals("open_app", fn.getString("name"))
        assertTrue(fn.getJSONObject("response").getJSONObject("output").getBoolean("ok"))
    }

    @Test
    fun parseServerMessage_handlesAudioInterruptedToolCallAndTurnComplete() {
        val raw = """
            {
              "setupComplete": {},
              "toolCall": {
                "functionCalls": [
                  { "id": "c9", "name": "set_flashlight", "args": { "enabled": true } }
                ]
              },
              "serverContent": {
                "interrupted": true,
                "inputTranscription": { "text": "torch jala do" },
                "outputTranscription": { "text": "Ji, jala di." },
                "modelTurn": {
                  "parts": [
                    { "inlineData": { "mimeType": "audio/pcm;rate=24000", "data": "BBBB" } }
                  ]
                },
                "turnComplete": true
              }
            }
        """.trimIndent()

        val events = GeminiLiveProtocol.parseServerMessage(raw)
        assertTrue(events.any { it is LiveServerEvent.SetupComplete })
        assertTrue(events.any { it is LiveServerEvent.Interrupted })
        assertTrue(events.any { it is LiveServerEvent.TurnComplete })
        assertTrue(events.any { it is LiveServerEvent.InputTranscript && it.text == "torch jala do" })
        assertTrue(events.any { it is LiveServerEvent.OutputTranscript && it.text == "Ji, jala di." })
        assertTrue(events.any { it is LiveServerEvent.AudioChunk && it.base64Pcm24k == "BBBB" })
        val tc = events.filterIsInstance<LiveServerEvent.ToolCall>().first()
        assertEquals("c9", tc.calls.first().id)
        assertEquals("set_flashlight", tc.calls.first().name)
        assertTrue(tc.calls.first().args.getBoolean("enabled"))
    }

    @Test
    fun pcmRmsHelpers_stayWithinZeroToOne() {
        val silent = ShortArray(100)
        assertEquals(0f, GeminiLiveProtocol.pcmRmsNormalized(silent, silent.size), 0.001f)
        val loud = ShortArray(100) { 12000 }
        assertTrue(GeminiLiveProtocol.pcmRmsNormalized(loud, loud.size) in 0.5f..1f)
        assertEquals(0f, GeminiLiveProtocol.pcm16LeBytesRmsNormalized(ByteArray(20)), 0.001f)
    }
}
