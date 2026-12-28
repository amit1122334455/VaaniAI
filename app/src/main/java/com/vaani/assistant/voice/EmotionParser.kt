package com.vaani.assistant.voice

import com.vaani.assistant.data.model.AvatarEmotion

data class ParsedEmotionText(
    val emotion: AvatarEmotion,
    val cleanText: String
)

/**
 * Extracts lightweight leading emotion tags like `[shy]`, `[laugh]`, `[happy]`
 * and falls back to natural Hinglish/English keyword cues.
 */
object EmotionParser {

    private val leadingTagRegex = Regex("^\\s*\\[([a-z_]+)\\]\\s*", RegexOption.IGNORE_CASE)
    private val anyTagRegex = Regex("\\[(happy|laugh|giggle|shy|blush|love|warm|curious|surprised|sleepy|sad|angry|annoyed|pout|jealous|playful|wink|tease|calm|smile|idle)\\]", RegexOption.IGNORE_CASE)

    fun parse(raw: String): ParsedEmotionText {
        val trimmed = raw.trim()
        var detected: AvatarEmotion? = null

        val leadingMatch = leadingTagRegex.find(trimmed)
        if (leadingMatch != null) {
            detected = tagToEmotion(leadingMatch.groupValues[1])
        }

        val cleaned = trimmed
            .replace(anyTagRegex, "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
            .ifEmpty { trimmed }

        val finalEmotion = detected ?: inferFromText(cleaned)
        return ParsedEmotionText(finalEmotion, cleaned)
    }

    private fun tagToEmotion(tag: String): AvatarEmotion? = when (tag.lowercase()) {
        "laugh", "giggle", "funny" -> AvatarEmotion.LAUGH
        "shy", "blush", "embarrassed" -> AvatarEmotion.SHY
        "love", "warm", "aww", "sweet", "cute", "affection" -> AvatarEmotion.LOVE
        "happy", "smile", "cheerful", "excited", "proud" -> AvatarEmotion.HAPPY
        "playful", "wink", "tease", "mischievous", "silly" -> AvatarEmotion.PLAYFUL
        "angry", "annoyed", "pout", "jealous", "mad", "grumpy" -> AvatarEmotion.ANGRY
        "curious", "hmm", "thinking" -> AvatarEmotion.CURIOUS
        "surprised", "wow", "oh", "shocked" -> AvatarEmotion.SURPRISED
        "sleepy", "tired", "night" -> AvatarEmotion.SLEEPY
        "sad", "sorry", "soft", "cry" -> AvatarEmotion.SAD
        "calm", "idle", "neutral" -> AvatarEmotion.IDLE
        else -> null
    }

    fun inferFromText(text: String): AvatarEmotion {
        val low = text.lowercase()
        return when {
            low.containsAny("haha", "hehe", "hihi", "lol", "😂", "😄", "🤣", "giggle", "hass", "hasne", "mazaa") ->
                AvatarEmotion.LAUGH
            low.containsAny("gussa", "naraz", "hmpf", "hmph", "pout", "😤", "😠", "😡", "jealous", "jalan", "jao mat") ->
                AvatarEmotion.ANGRY
            low.containsAny("wink", "😉", "😜", "😝", "chhed", "naught", "tease", "pakad liya") ->
                AvatarEmotion.PLAYFUL
            low.containsAny("sharm", "blush", "shy", "🤭", "😳", "🙈", "arrey nahi", "uff", "chup", "tareef") ->
                AvatarEmotion.SHY
            low.containsAny("aww", "sweet", "pyaar", "love", "cute", "jaan", "❤️", "💖", "🥰", "miss you", "best friend") ->
                AvatarEmotion.LOVE
            low.containsAny("wow", "whoa", "sach mein", "seriously", "oh!", "😮", "😲") ->
                AvatarEmotion.SURPRISED
            low.containsAny("good night", "so jao", "neend", "sleep", "tired", "😴", "🥱") ->
                AvatarEmotion.SLEEPY
            low.containsAny("sorry", "maaf", "sad", "dukhi", "miss", "problem", "error", "nahi ho pa") ->
                AvatarEmotion.SAD
            low.containsAny("great", "done", "yay", "mast", "badhiya", "awesome", "😊", "✨", "chalu kar diya", "set ho gaya") ->
                AvatarEmotion.HAPPY
            low.endsWith("?") -> AvatarEmotion.CURIOUS
            else -> AvatarEmotion.HAPPY
        }
    }

    private fun String.containsAny(vararg keys: String): Boolean = keys.any { this.contains(it) }
}
