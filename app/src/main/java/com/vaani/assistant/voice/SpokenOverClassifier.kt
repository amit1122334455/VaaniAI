package com.vaani.assistant.voice

/**
 * Hinglish + Hindi + English smart barge-in classifier.
 * Prevents background noise, coughs, or casual "hmm / ok / haan" from cancelling running phone work.
 * Only explicit stop commands abort active tasks.
 */
enum class SpokenOverIntent {
    IGNORE,
    PAUSE_SPEECH,
    STOP_ALL,
    NEW_UTTERANCE
}

object SpokenOverClassifier {

    private val FILLERS = setOf(
        "uh", "um", "er", "ah", "hmm", "hm", "mhm", "mhmm", "mm", "mm-hmm", "uh-huh",
        "हम्म", "अं", "अ", "उम"
    )

    private val BACKCHANNELS = setOf(
        "yes", "yeah", "yep", "yup", "ok", "okay", "right", "sure", "cool", "nice", "good", "great", "got it",
        "haan", "han", "ha", "ji", "accha", "achha", "acha", "theek", "thik", "theek hai", "thik hai", "sahi",
        "हाँ", "हां", "जी", "अच्छा", "ठीक", "ठीक है", "सही"
    )

    private val PAUSE_PHRASES = setOf(
        "wait", "hold on", "one second", "one sec", "quiet", "be quiet", "shush", "shh", "stop talking", "enough",
        "chup", "chup raho", "shaant", "shant", "ek second", "ek minute", "thoda ruko", "sun", "suno",
        "चुप", "चुप रहो", "शांत", "एक सेकंड", "सुनो"
    )

    private val STOP_PHRASES = setOf(
        "stop", "stop it", "stop that", "stop now", "stop scrolling", "cancel", "cancel it", "abort", "never mind", "nevermind", "forget it",
        "ruko", "ruk", "ruk jao", "bas", "bas karo", "band", "band karo", "band kar do", "chhod do", "chodo", "rehne do", "nahi chahiye", "mat karo",
        "रुको", "रुक", "रुक जाओ", "बस", "बस करो", "बंद", "बंद करो", "बंद कर दो", "छोड़ दो", "रहने दो", "मत करो"
    )

    private val POLITE_TOKENS = setOf(
        "please", "pls", "now", "hey", "bhumika", "vaani", "yaar", "bhai", "ji", "zara", "plz",
        "भूमिका", "वाणी", "भाई", "यार", "जरा"
    )

    private val TOKEN_REGEX = Regex("[\\p{L}\\p{M}\\p{N}'-]+")

    fun classify(rawTranscript: String?, assistantAskedQuestion: Boolean = false): SpokenOverIntent {
        val normalized = rawTranscript.orEmpty().lowercase().trim()
        if (normalized.isEmpty()) return SpokenOverIntent.IGNORE

        val tokens = TOKEN_REGEX.findAll(normalized)
            .map { it.value }
            .filter { it !in FILLERS }
            .toList()
        if (tokens.isEmpty()) return SpokenOverIntent.IGNORE

        val full = tokens.joinToString(" ")
        val bareTokens = tokens.filter { it !in POLITE_TOKENS }
        val bare = bareTokens.joinToString(" ")
        val key = bare.ifEmpty { full }

        if (key in STOP_PHRASES || full in STOP_PHRASES) return SpokenOverIntent.STOP_ALL
        if (key in PAUSE_PHRASES || full in PAUSE_PHRASES) return SpokenOverIntent.PAUSE_SPEECH
        val allBackchannel = (bareTokens.isNotEmpty() && bareTokens.all { it in BACKCHANNELS }) ||
            key in BACKCHANNELS || full in BACKCHANNELS
        if (allBackchannel) {
            return if (assistantAskedQuestion) SpokenOverIntent.NEW_UTTERANCE else SpokenOverIntent.IGNORE
        }
        return SpokenOverIntent.NEW_UTTERANCE
    }
}
