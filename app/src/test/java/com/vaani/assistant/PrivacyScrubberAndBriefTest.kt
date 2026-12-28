package com.vaani.assistant

import com.vaani.assistant.tools.MorningBriefParser
import com.vaani.assistant.tools.PrivacyScrubber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyScrubberAndBriefTest {

    @Test
    fun scrubber_hidesApiKeysAndOtp() {
        val text = "Mera key sk-1234567890abcdef aur groq gsk_abcdefghijklmnop123456 aur OTP is 482910 hai"
        val out = PrivacyScrubber.scrub(text)
        assertFalse(out.contains("sk-1234567890abcdef"))
        assertFalse(out.contains("gsk_abcdefghijklmnop123456"))
        assertFalse(out.contains("482910"))
        assertTrue(out.contains("[API_KEY_HIDDEN]"))
        assertTrue(out.contains("[OTP_HIDDEN]"))
    }

    @Test
    fun scrubber_hidesValidLuhnCardButKeepsPhoneNumber() {
        val text = "Call 9876543210, card 4111 1111 1111 1111"
        val out = PrivacyScrubber.scrub(text)
        assertTrue(out.contains("9876543210"))
        assertFalse(out.contains("4111 1111 1111 1111"))
        assertTrue(out.contains("[CARD_HIDDEN]"))
    }

    @Test
    fun briefParser_detectsIntentAndExtractsCity() {
        assertTrue(MorningBriefParser.isMorningBriefRequest("morning brief for Pune"))
        assertTrue(MorningBriefParser.isMorningBriefRequest("subah ki khabar Ranchi"))
        assertFalse(MorningBriefParser.isMorningBriefRequest("open youtube"))
        assertEquals("Pune", MorningBriefParser.extractCity("morning brief for Pune"))
        assertEquals("New Delhi", MorningBriefParser.extractCity("Morning brief in New Delhi!"))
        assertNull(MorningBriefParser.extractCity("morning brief"))
    }

    @Test
    fun briefParser_parsesRssAndFormatsLowBattery() {
        val rss = """
            <rss><channel>
              <item><title>India launches new satellite - Times of India</title></item>
              <item><title><![CDATA[Tech stocks rise &amp; shine - Reuters]]></title></item>
              <item><title>Monsoon update for Mumbai - NDTV</title></item>
              <item><title>Fourth item ignored - BBC</title></item>
            </channel></rss>
        """.trimIndent()
        val titles = MorningBriefParser.parseNewsHeadlines(rss, limit = 3)
        assertEquals(3, titles.size)
        assertEquals("India launches new satellite", titles[0])
        assertEquals("Tech stocks rise & shine", titles[1])

        val text = MorningBriefParser.buildBriefText(
            dayLabel = "Monday, 28 December",
            city = "Pune",
            tempC = 24.4,
            weatherLabel = "Clear sky",
            headlines = titles,
            batteryPct = 18,
            isCharging = false
        )
        assertTrue(text.contains("Pune mein 24°C, Clear sky"))
        assertTrue(text.contains("Top headlines:"))
        assertTrue(text.contains("Battery low hai (18%)"))
    }
}
