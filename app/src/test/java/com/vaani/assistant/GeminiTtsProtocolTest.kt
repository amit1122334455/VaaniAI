package com.vaani.assistant

import com.vaani.assistant.voice.GeminiTtsProtocol
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class GeminiTtsProtocolTest {

    @Test
    fun buildInteractionsRequest_separatesVerbatimTextAndStyleMetadata() {
        val req = GeminiTtsProtocol.buildInteractionsRequest(
            model = GeminiTtsProtocol.PRIMARY_TTS_MODEL,
            verbatimText = "Namaste, main Bhumika hoon.",
            stylePrompt = "warm cheerful Indian girl voice",
            voiceName = "Leda"
        )
        assertEquals("gemini-3.8-flash-lite-tts", req.getString("model"))
        assertEquals("audio", req.getJSONObject("response_format").getString("type"))
        val voice = req.getJSONObject("generation_config")
            .getJSONArray("speech_config")
            .getJSONObject(0)
            .getString("voice")
        assertEquals("Leda", voice)

        val content = req.getJSONArray("input")
            .getJSONObject(0)
            .getJSONArray("content")
            .getJSONObject(0)
        assertEquals("Namaste, main Bhumika hoon.", content.getString("text"))
        val meta = content.getJSONArray("annotations").getJSONObject(0)
        assertEquals("speech_metadata", meta.getString("type"))
        assertEquals("warm cheerful Indian girl voice", meta.getString("style"))
    }

    @Test
    fun extractAudioFromInteractionsResponse_returnsLastModelOutputAudio() {
        val json = """
            {
              "steps": [
                {
                  "type": "model_output",
                  "content": [
                    { "type": "audio", "data": "FIRST_AUDIO", "mime_type": "audio/wav" }
                  ]
                },
                {
                  "type": "model_output",
                  "content": [
                    { "type": "text", "text": "ignored" },
                    { "type": "audio", "data": "LAST_AUDIO", "mime_type": "audio/wav" }
                  ]
                }
              ]
            }
        """.trimIndent()
        val extracted = GeminiTtsProtocol.extractAudioFromInteractionsResponse(json)
        assertNotNull(extracted)
        assertEquals("LAST_AUDIO", extracted?.first)
        assertEquals("audio/wav", extracted?.second)
    }

    @Test
    fun extractAudioFromInteractionsResponse_supportsOutputAudioFallback() {
        val json = """{ "output_audio": { "data": "PROXY_AUDIO", "mime_type": "audio/wav" } }"""
        val extracted = GeminiTtsProtocol.extractAudioFromInteractionsResponse(json)
        assertEquals("PROXY_AUDIO" to "audio/wav", extracted)
    }

    @Test
    fun extractPcmFromWav_parsesStandard16BitPcmHeader() {
        val pcmSamples = byteArrayOf(0x01, 0x00, 0x02, 0x00, 0x7F, 0x00, 0x00, 0x00)
        val wav = ByteBuffer.allocate(44 + pcmSamples.size).order(ByteOrder.LITTLE_ENDIAN)
        wav.put("RIFF".toByteArray(Charsets.US_ASCII))
        wav.putInt(36 + pcmSamples.size)
        wav.put("WAVE".toByteArray(Charsets.US_ASCII))
        wav.put("fmt ".toByteArray(Charsets.US_ASCII))
        wav.putInt(16) // PCM fmt chunk size
        wav.putShort(1) // PCM format
        wav.putShort(1) // mono
        wav.putInt(24000) // sample rate
        wav.putInt(24000 * 2) // byte rate
        wav.putShort(2) // block align
        wav.putShort(16) // bits per sample
        wav.put("data".toByteArray(Charsets.US_ASCII))
        wav.putInt(pcmSamples.size)
        wav.put(pcmSamples)

        val parsed = GeminiTtsProtocol.extractPcmFromWav(wav.array())
        assertNotNull(parsed)
        assertEquals(24000, parsed?.second)
        assertArrayEquals(pcmSamples, parsed?.first)
    }

    @Test
    fun extractPcmFromWav_rejectsNonWavBytes() {
        assertNull(GeminiTtsProtocol.extractPcmFromWav("not a wav file".toByteArray()))
    }
}
