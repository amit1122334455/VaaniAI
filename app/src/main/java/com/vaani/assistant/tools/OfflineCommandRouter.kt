package com.vaani.assistant.tools

import com.vaani.assistant.data.model.ToolActionRecord
import org.json.JSONObject

data class OfflineMatch(
    val reply: String,
    val actions: List<ToolActionRecord>
)

/**
 * Handles common phone commands locally (Hindi / Hinglish / English) so they work
 * instantaneously without needing an API key or internet connection.
 */
object OfflineCommandRouter {

    fun tryHandle(rawInput: String, executor: PhoneToolExecutor): OfflineMatch? {
        val text = rawInput.trim()
        val low = text.lowercase()
        if (low.isEmpty()) return null

        // Flashlight ON / OFF
        if (low.containsAny("flashlight", "torch", "flash light", "टॉर्च", "फ्लैश")) {
            val turnOff = low.containsAny("off", "band", "bujha", "stop", "बंद", "बुझा")
            val turnOn = low.containsAny("on", "jala", "chalu", "start", "enable", "जला", "चालू", "ऑन")
            if (turnOn || turnOff) {
                val res = executor.execute("set_flashlight", JSONObject().put("enabled", turnOn && !turnOff))
                val reply = if (res.ok) {
                    if (turnOn && !turnOff) "Flashlight chalu kar di hai." else "Flashlight band kar di hai."
                } else res.message
                return OfflineMatch(reply, listOf(res.toActionRecord()))
            }
        }

        // Battery / Time / Date / Status
        if (low.containsAny("battery", "charging", "time", "kitne baje", "kya baj", "date", "tarikh", "aaj ki", "बैटरी", "टाइम", "तारीख")) {
            val isSimpleStatus = low.split(" ").size <= 7
            if (isSimpleStatus) {
                val res = executor.execute("get_device_status", JSONObject())
                return OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
        }

        // Volume controls
        if (low.containsAny("volume", "awaaz", "awaz", "sound", "आवाज़", "वॉल्यूम")) {
            val percentMatch = Regex("(\\d{1,3})").find(low)?.groupValues?.get(1)?.toIntOrNull()
            val stream = when {
                low.containsAny("alarm", "अलार्म") -> "alarm"
                low.containsAny("ring", "रिंग") -> "ring"
                low.containsAny("notif") -> "notification"
                else -> "music"
            }
            val args = JSONObject().put("stream", stream)
            when {
                low.containsAny("mute", "silent", "zero", "band", "बंद", "म्यूट") -> args.put("action", "mute")
                low.containsAny("max", "full", "100", "फुल") -> args.put("action", "max")
                percentMatch != null -> args.put("action", "set").put("level", percentMatch.coerceIn(0, 100))
                low.containsAny("up", "badha", "zyada", "increase", "loud", "तेज़", "बढ़ा") -> args.put("action", "up")
                low.containsAny("down", "kam", "decrease", "low", "कम") -> args.put("action", "down")
                else -> return null
            }
            val res = executor.execute("set_volume", args)
            return OfflineMatch(res.message, listOf(res.toActionRecord()))
        }

        // Media controls (instant <40ms even while music is playing!)
        when {
            low.containsAny("pause", "stop music", "music band", "gaana band", "gana band", "gaana roko", "gana roko", "video band", "video roko", "youtube band", "song stop", "song pause", "रोको", "बंद करो गाना", "गाना बंद", "म्यूजिक बंद") -> {
                val res = executor.execute("media_control", JSONObject().put("action", "pause"))
                return OfflineMatch("Paused.", listOf(res.toActionRecord()))
            }
            low in setOf("play", "resume", "resume music", "gaana chalao", "gana chalao", "play music", "chalu karo gaana") -> {
                val res = executor.execute("media_control", JSONObject().put("action", "play"))
                return OfflineMatch("Playing.", listOf(res.toActionRecord()))
            }
            low.containsAny("next song", "agla gaana", "agla gana", "skip song", "next track", "next video") -> {
                val res = executor.execute("media_control", JSONObject().put("action", "next"))
                return OfflineMatch("Next.", listOf(res.toActionRecord()))
            }
            low.containsAny("previous song", "pichhla gaana", "pichla gana", "last song", "previous track") -> {
                val res = executor.execute("media_control", JSONObject().put("action", "previous"))
                return OfflineMatch("Previous.", listOf(res.toActionRecord()))
            }
        }

        // Alarm: "alarm 7:30", "set alarm for 6 am", "subah 7 baje ka alarm lagao"
        if (low.containsAny("alarm", "अलार्म")) {
            val match = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm)?").find(low)
            if (match != null) {
                var hour = match.groupValues[1].toIntOrNull() ?: return null
                val minute = match.groupValues[2].toIntOrNull() ?: 0
                val ampm = match.groupValues[3]
                if (ampm == "pm" && hour < 12) hour += 12
                if (ampm == "am" && hour == 12) hour = 0
                if (low.containsAny("shaam", "raat", "evening", "night") && ampm.isEmpty() && hour < 12) {
                    hour += 12
                }
                val res = executor.execute("set_alarm", JSONObject().put("hour", hour).put("minute", minute))
                return OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
        }

        // Timer: "timer 5 min", "2 minute ka timer"
        if (low.containsAny("timer", "टाइमर")) {
            val match = Regex("(\\d+)\\s*(min|minute|minutes|sec|second|seconds|hr|hour|hours|मिनट|सेकंड)").find(low)
            if (match != null) {
                val qty = match.groupValues[1].toIntOrNull() ?: return null
                val unit = match.groupValues[2]
                val seconds = when {
                    unit.startsWith("hr") || unit.startsWith("hour") -> qty * 3600
                    unit.startsWith("min") || unit.contains("मिनट") -> qty * 60
                    else -> qty
                }
                val res = executor.execute("set_timer", JSONObject().put("seconds", seconds))
                return OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
        }

        // Maps / Navigation: "map patna", "navigate to delhi", "patna ka map lagao"
        if (low.containsAny("map", "navigate", "route", "rasta", "रास्ता", "मैप")) {
            val cleaned = low
                .replace(Regex("(open|show|start|lagao|dikhao|kholo|ka|ki|ke|to|for|par|pe|map|maps|google|navigation|navigate|route|rasta|रास्ता|मैप|चलो)"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.length >= 2) {
                val nav = low.containsAny("navigate", "route", "rasta", "रास्ता")
                val res = executor.execute("open_map_navigation", JSONObject().put("place", cleaned).put("navigate", nav))
                return OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
        }

        // Direct website URL: "open amazon.in", "flipkart.com kholo"
        val urlMatch = Regex("([a-z0-9-]+\\.(?:com|in|org|net|io|co|ai|dev|edu|gov)(?:/[^\\s]*)?)").find(low)
        if (urlMatch != null && low.containsAny("open", "kholo", "visit", "website", "site", "jao", "chalo", "खोलो")) {
            val url = urlMatch.groupValues[1]
            val res = executor.execute("open_website", JSONObject().put("url", url))
            return OfflineMatch(res.message, listOf(res.toActionRecord()))
        }

        // Open app: "open youtube", "youtube kholo", "launch camera"
        val openPrefix = Regex("^(?:open|launch|start)\\s+([a-z0-9 .]+)$").find(low)
        val openSuffix = Regex("^([a-z0-9 .]+?)\\s+(?:kholo|khol do|open karo|chalu karo|खोलो)$").find(low)
        val appName = openPrefix?.groupValues?.get(1)?.trim() ?: openSuffix?.groupValues?.get(1)?.trim()
        if (!appName.isNullOrEmpty() && !appName.containsAny("google search", "youtube search", "http")) {
            val res = executor.execute("open_app", JSONObject().put("app_name", appName))
            if (res.ok) return OfflineMatch(res.message, listOf(res.toActionRecord()))
        }

        // YouTube / Google search
        val ytMatch = Regex("^(?:youtube(?:\\s+search|\\s+pe)?|play on youtube)\\s+(.+)$").find(low)
        if (ytMatch != null) {
            val q = ytMatch.groupValues[1].trim()
            val res = executor.execute("web_search", JSONObject().put("query", q).put("target", "youtube"))
            return OfflineMatch("YouTube pe '$q' search kar diya.", listOf(res.toActionRecord()))
        }
        val googleMatch = Regex("^(?:google|search)\\s+(.+)$").find(low)
        if (googleMatch != null) {
            val q = googleMatch.groupValues[1].trim()
            val res = executor.execute("web_search", JSONObject().put("query", q).put("target", "google"))
            return OfflineMatch("Google pe '$q' search kar diya.", listOf(res.toActionRecord()))
        }

        // Simple note: "note buy milk" / "save note ..."
        val noteMatch = Regex("^(?:save\\s+)?note[:\\s]+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (noteMatch != null) {
            val content = noteMatch.groupValues[1].trim()
            val res = executor.execute("save_note", JSONObject().put("text", content))
            return OfflineMatch(res.message, listOf(res.toActionRecord()))
        }

        // Quick math: "25 * 4", "calculate 100 + 250"
        val calcText = low.removePrefix("calculate ").removePrefix("calc ").trim()
        if (Regex("^[0-9+\\-*/().^%\\s×÷]+$").matches(calcText) && calcText.any { it in "+-*/^%×÷" }) {
            val res = executor.execute("calculate", JSONObject().put("expression", calcText))
            if (res.ok) return OfflineMatch(res.message, listOf(res.toActionRecord()))
        }

        // Direct number call: "call 9876543210"
        val callMatch = Regex("^call\\s+(\\+?[0-9\\s-]{7,15})$").find(low)
        if (callMatch != null) {
            val num = callMatch.groupValues[1].trim()
            val res = executor.execute("make_call", JSONObject().put("phone_number", num))
            return OfflineMatch(res.message, listOf(res.toActionRecord()))
        }

        // Phase 2 quick offline gestures & navigation
        val a11y = com.vaani.assistant.accessibility.VaaniAccessibilityService.instance
        if (a11y != null) {
            when {
                low in setOf("go back", "back", "back jao", "peeche jao", "piche jao") -> {
                    val j = a11y.doGlobalAction("back")
                    return OfflineMatch(j.optString("message"), listOf(com.vaani.assistant.data.model.ToolActionRecord("global_action", "Back", j.optBoolean("ok"), j.optString("message"))))
                }
                low in setOf("go home", "home", "home jao", "home screen") -> {
                    val j = a11y.doGlobalAction("home")
                    return OfflineMatch(j.optString("message"), listOf(com.vaani.assistant.data.model.ToolActionRecord("global_action", "Home", j.optBoolean("ok"), j.optString("message"))))
                }
                low.containsAny("recents", "recent apps") -> {
                    val j = a11y.doGlobalAction("recents")
                    return OfflineMatch(j.optString("message"), listOf(com.vaani.assistant.data.model.ToolActionRecord("global_action", "Recents", j.optBoolean("ok"), j.optString("message"))))
                }
                low.containsAny("screenshot", "screen shot") -> {
                    val j = a11y.doGlobalAction("screenshot")
                    return OfflineMatch("Screenshot le liya.", listOf(com.vaani.assistant.data.model.ToolActionRecord("global_action", "Screenshot", j.optBoolean("ok"), j.optString("message"))))
                }
            }
        }

        return null
    }

    private fun String.containsAny(vararg keywords: String): Boolean =
        keywords.any { this.contains(it) }
}
