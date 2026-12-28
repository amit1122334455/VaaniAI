package com.vaani.assistant.tools

/**
 * Pure JVM privacy guard (inspired by OpenUltron's Apache-2.0 scrubbing approach).
 * Redacts API keys, OTP codes, and payment card numbers BEFORE text is sent to any cloud AI model.
 */
object PrivacyScrubber {

    private val API_KEY_REGEX = Regex(
        """\b(?:sk-(?:or-|ant-|proj-)?[A-Za-z0-9_-]{12,}|gsk_[A-Za-z0-9_-]{16,}|csk-[A-Za-z0-9_-]{12,}|AIza[A-Za-z0-9_-]{20,}|AQ\.[A-Za-z0-9._-]{20,})\b"""
    )

    private val OTP_REGEX = Regex(
        """(?i)\b(otp|one[- ]?time(?: password)?|verification code|verify code|pin code|security code|ओटीपी)\s*(?:is|hai|:|=|-)?\s*(\d{4,8})\b"""
    )

    // 13 to 19 digit card numbers with optional spaces or hyphens (ignores 10-digit Indian phone numbers)
    private val CARD_REGEX = Regex(
        """(?<!\d)(?:\d[ -]?){12,18}\d(?!\d)"""
    )

    fun scrub(input: String): String {
        if (input.isBlank()) return input
        var out = API_KEY_REGEX.replace(input, "[API_KEY_HIDDEN]")
        out = OTP_REGEX.replace(out) { m -> "${m.groupValues[1]} [OTP_HIDDEN]" }
        out = CARD_REGEX.replace(out) { m ->
            val digits = m.value.filter { it.isDigit() }
            if (digits.length in 13..19 && passesLuhnCheck(digits)) "[CARD_HIDDEN]" else m.value
        }
        return out
    }

    private fun passesLuhnCheck(digits: String): Boolean {
        var sum = 0
        var doubleDigit = false
        for (i in digits.length - 1 downTo 0) {
            var d = digits[i] - '0'
            if (doubleDigit) {
                d *= 2
                if (d > 9) d -= 9
            }
            sum += d
            doubleDigit = !doubleDigit
        }
        return sum % 10 == 0
    }
}
