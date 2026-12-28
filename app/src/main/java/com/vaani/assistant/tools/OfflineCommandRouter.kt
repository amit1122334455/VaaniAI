package com.vaani.assistant.tools

import com.vaani.assistant.accessibility.VaaniAccessibilityService
import com.vaani.assistant.data.model.ToolActionRecord
import org.json.JSONObject

data class OfflineMatch(
    val reply: String,
    val actions: List<ToolActionRecord>,
    val speakReply: Boolean = false
)

/**
 * Supercharged ZERO-API (<40ms) local command router for English / Hinglish / Devanagari Hindi.
 * Handles screen control (scroll, swipe, like, tap, back, home, screenshot), app launching,
 * YouTube/Google search, brightness, volume, flashlight, media, alarms, timers, maps & notes
 * WITHOUT burning Gemini/Groq API quota (eliminates 429 errors on everyday commands!).
 */
object OfflineCommandRouter {

    private val fillerStart = Regex(
        "^(?:hey|hi|ok|okay|sun|suno|zara|please|bhai|yaar|bhumika|bhumki|baby|jaan|thoda|ek baar|aur|भूमिका|हे|सुनो|जरा|ज़रा|थोड़ा|और|एक बार)\\s+",
        RegexOption.IGNORE_CASE
    )
    private val fillerEnd = Regex(
        "\\s+(?:zara|please|na|yaar|bhai|ji|karo na|kar do|kardo|kar de|karo|dijiye|do|de|ज़रा|ना|प्लीज|करो|कर दो|दो)$",
        RegexOption.IGNORE_CASE
    )

    suspend fun tryHandle(rawInput: String, executor: PhoneToolExecutor): OfflineMatch? {
        var text = rawInput.trim()
        repeat(3) { text = text.replace(fillerStart, "").replace(fillerEnd, "").trim() }
        val low = text.lowercase()
            .replace(Regex("[.,!?।]+$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (low.isEmpty()) return null

        val a11y = VaaniAccessibilityService.instance

        fun a11yOffResult(actionLabel: String): OfflineMatch = OfflineMatch(
            reply = "Screen Control OFF hai — Studio → Access mein ON karo.",
            actions = listOf(ToolActionRecord("accessibility_off", actionLabel, false, "Enable Screen Control in Studio → Access")),
            speakReply = true
        )

        // ─── Incoming Call Answer / Reject (ZERO API, Instant!) ─────────
        val wantsAnswerCall = low in setOf(
            "answer", "answer call", "pick up", "pickup", "receive call", "attend call",
            "call uthao", "phone uthao", "call pick", "uthao",
            "कॉल उठाओ", "फोन उठाओ", "फ़ोन उठाओ", "उठाओ", "कॉल रिसीव करो"
        )
        val wantsEndCall = low in setOf(
            "reject", "reject call", "decline", "decline call", "end call", "hang up", "hangup",
            "cut call", "call cut", "call kaato", "call kato", "phone kaato", "phone kato", "kaat do",
            "कॉल काटो", "फोन काटो", "फ़ोन काटो", "काट दो", "कॉल बंद करो", "कॉल कट करो"
        )
        if (wantsAnswerCall) {
            val res = executor.execute("answer_call", JSONObject())
            return OfflineMatch(res.message, listOf(res.toActionRecord()))
        }
        if (wantsEndCall) {
            val res = executor.execute("end_call", JSONObject())
            return OfflineMatch(res.message, listOf(res.toActionRecord()))
        }

        // ─── Live Screen Gestures (ZERO API! Always check even if a11y is off so we warn clearly!) ───
        val wantsNotifPanel = low.containsAny(
            "notification panel", "notification bar", "notifications kholo", "notification shade",
            "status bar", "panel kholo", "नोटिफिकेशन पैनल", "नोटिफिकेशन बार", "पैनल खोलो"
        )
        val wantsQuickSettings = low.containsAny(
            "quick settings", "control center", "quick panel", "क्विक सेटिंग", "कंट्रोल सेंटर"
        )
        val wantsBack = low in setOf("go back", "back", "back jao", "back karo", "peeche jao", "piche jao", "peeche", "piche", "वापस", "वापस जाओ", "बैक", "पीछे", "पीछे जाओ")
        val wantsHome = low in setOf("go home", "home", "home jao", "home screen", "bahar niklo", "होम", "होम स्क्रीन")
        val wantsRecents = low.containsAny("recents", "recent apps", "recent kholo", "रीसेंट")
        val wantsScreenshot = low.containsAny("screenshot", "screen shot", "स्क्रीनशॉट", "स्क्रीन शॉट")
        val wantsLike = low in setOf(
            "like", "like post", "post like", "reel like", "video like", "double tap",
            "heart", "dil", "pasand", "लाइक", "डबल टैप", "हार्ट", "दिल"
        ) || (low.containsAny("like", "लाइक") && low.containsAny("post", "reel", "video", "photo", "isko", "ye", "पोस्ट", "रील", "वीडियो", "फोटो", "इसको", "ये") && low.split(" ").size <= 5)

        val wantsScrollDown = low.containsAny(
            "scroll down", "scrol down", "swipe up", "next reel", "agla reel", "reel badlo",
            "next video", "agla video", "next short", "neeche scroll", "niche scroll",
            "neeche jao", "niche jao", "niche", "neeche", "स्क्रॉल डाउन", "स्क्रोल डाउन",
            "स्क्रॉल", "स्क्रोल", "नीचे स्क्रॉल", "नीचे स्क्रोल", "नीचे जाओ", "नीचे",
            "अगला रील", "नेक्स्ट रील", "अगला वीडियो", "स्वाइप अप"
        ) || low in setOf("next", "scroll", "down", "aage", "अगला", "नेक्स्ट", "आगे", "डाउन")

        val wantsScrollUp = low.containsAny(
            "scroll up", "scrol up", "swipe down", "previous reel", "pichla reel", "pichhla reel",
            "previous video", "upar scroll", "upar jao", "upar", "स्क्रॉल अप", "स्क्रोल अप",
            "ऊपर स्क्रॉल", "ऊपर स्क्रोल", "ऊपर जाओ", "ऊपर", "पिछला रील", "पिछला वीडियो", "स्वाइप डाउन"
        ) || low in setOf("up", "previous", "prev", "पिछला", "अप")

        val wantsSwipeLeft = low.containsAny("swipe left", "left swipe", "baaye", "बाएं", "बाएँ", "लेफ्ट स्वाइप", "स्वाइप लेफ्ट")
        val wantsSwipeRight = low.containsAny("swipe right", "right swipe", "daaye", "दाएं", "दाएँ", "राइट स्वाइप", "स्वाइप राइट")

        // Note: check Scroll UP before Scroll DOWN because "स्क्रॉल अप" contains "स्क्रॉल"
        if (wantsNotifPanel) {
            if (a11y == null) return a11yOffResult("Notifications Panel")
            val j = a11y.doGlobalAction("notifications")
            return OfflineMatch("Done.", listOf(ToolActionRecord("global_action", "Notification Panel", j.optBoolean("ok"), j.optString("message"))))
        }
        if (wantsQuickSettings) {
            if (a11y == null) return a11yOffResult("Quick Settings")
            val j = a11y.doGlobalAction("quick_settings")
            return OfflineMatch("Done.", listOf(ToolActionRecord("global_action", "Quick Settings", j.optBoolean("ok"), j.optString("message"))))
        }
        // Raw directional swipes ("swipe up", "swipe left", "swipe right", "swipe down")
        if (low.containsAny("swipe left", "left swipe", "स्वाइप लेफ्ट", "लेफ्ट स्वाइप", "बाएं स्वाइप", "बाएँ स्वाइप")) {
            if (a11y == null) return a11yOffResult("Swipe Left")
            val j = a11y.swipeGesture("left")
            return OfflineMatch("Done.", listOf(ToolActionRecord("scroll_screen", "Swipe Left", j.optBoolean("ok"), j.optString("message"))))
        }
        if (low.containsAny("swipe right", "right swipe", "स्वाइप राइट", "राइट स्वाइप", "दाएं स्वाइप", "दाएँ स्वाइप")) {
            if (a11y == null) return a11yOffResult("Swipe Right")
            val j = a11y.swipeGesture("right")
            return OfflineMatch("Done.", listOf(ToolActionRecord("scroll_screen", "Swipe Right", j.optBoolean("ok"), j.optString("message"))))
        }
        if (low.containsAny("swipe up", "स्वाइप अप", "अप स्वाइप")) {
            if (a11y == null) return a11yOffResult("Swipe Up")
            val j = a11y.swipeGesture("up")
            return OfflineMatch("Done.", listOf(ToolActionRecord("scroll_screen", "Swipe Up", j.optBoolean("ok"), j.optString("message"))))
        }
        if (low.containsAny("swipe down", "स्वाइप डाउन", "डाउन स्वाइप")) {
            if (a11y == null) return a11yOffResult("Swipe Down")
            val j = a11y.swipeGesture("down")
            return OfflineMatch("Done.", listOf(ToolActionRecord("scroll_screen", "Swipe Down", j.optBoolean("ok"), j.optString("message"))))
        }
        if (wantsBack) {
            if (a11y == null) return a11yOffResult("Back")
            val j = a11y.doGlobalAction("back")
            return OfflineMatch("Back.", listOf(ToolActionRecord("global_action", "Back", j.optBoolean("ok"), j.optString("message"))))
        }
        if (wantsHome) {
            if (a11y == null) return a11yOffResult("Home")
            val j = a11y.doGlobalAction("home")
            return OfflineMatch("Home.", listOf(ToolActionRecord("global_action", "Home", j.optBoolean("ok"), j.optString("message"))))
        }
        if (wantsRecents) {
            if (a11y == null) return a11yOffResult("Recents")
            val j = a11y.doGlobalAction("recents")
            return OfflineMatch("Recents.", listOf(ToolActionRecord("global_action", "Recents", j.optBoolean("ok"), j.optString("message"))))
        }
        if (wantsScreenshot) {
            if (a11y == null) return a11yOffResult("Screenshot")
            val j = a11y.doGlobalAction("screenshot")
            return OfflineMatch("Screenshot.", listOf(ToolActionRecord("global_action", "Screenshot", j.optBoolean("ok"), j.optString("message"))))
        }
        if (wantsLike) {
            if (a11y == null) return a11yOffResult("Like")
            val j = a11y.doubleTapAtPercent(50, 48)
            return OfflineMatch("Liked.", listOf(ToolActionRecord("double_tap_screen", "Like", j.optBoolean("ok"), j.optString("message"))))
        }
        if (wantsScrollUp) {
            if (a11y == null) return a11yOffResult("Scroll Up")
            val j = a11y.scrollScreen("up")
            return OfflineMatch("Done.", listOf(ToolActionRecord("scroll_screen", "Scroll Up", j.optBoolean("ok"), j.optString("message"))))
        }
        if (wantsScrollDown) {
            if (a11y == null) return a11yOffResult("Scroll Down")
            val j = a11y.scrollScreen("down")
            return OfflineMatch("Done.", listOf(ToolActionRecord("scroll_screen", "Scroll Down", j.optBoolean("ok"), j.optString("message"))))
        }
        if (wantsSwipeLeft) {
            if (a11y == null) return a11yOffResult("Swipe Left")
            val j = a11y.scrollScreen("left")
            return OfflineMatch("Done.", listOf(ToolActionRecord("scroll_screen", "Swipe Left", j.optBoolean("ok"), j.optString("message"))))
        }
        if (wantsSwipeRight) {
            if (a11y == null) return a11yOffResult("Swipe Right")
            val j = a11y.scrollScreen("right")
            return OfflineMatch("Done.", listOf(ToolActionRecord("scroll_screen", "Swipe Right", j.optBoolean("ok"), j.optString("message"))))
        }

        // Direct voice Tap: "tap Search", "click Send", "Send dabao", "सर्च दबाओ"
        val tapPrefix = Regex("^(?:tap|click|press|दबाओ|टैप)\\s+(.+)$").find(low)
        val tapSuffix = Regex("^(.+?)\\s+(?:dabao|daba|tap|click|press|दबाओ|दबा|टैप|पर क्लिक|पे क्लिक)$").find(low)
        val tapTarget = tapPrefix?.groupValues?.get(1)?.trim() ?: tapSuffix?.groupValues?.get(1)?.trim()
        if (!tapTarget.isNullOrEmpty() && tapTarget.split(" ").size <= 3 && !tapTarget.containsAny("whatsapp", "youtube", "instagram")) {
            if (a11y == null) return a11yOffResult("Tap $tapTarget")
            val j = a11y.tapElement(null, tapTarget)
            if (j.optBoolean("ok")) {
                return OfflineMatch("Done.", listOf(ToolActionRecord("tap_element", "Tap $tapTarget", true, j.optString("message"))))
            }
        }

        // ─── Flashlight ON / OFF ────────────────────────────────────────
        if (low.containsAny("flashlight", "torch", "flash light", "टॉर्च", "फ्लैश")) {
            val turnOff = low.containsAny("off", "band", "bujha", "stop", "बंद", "बुझा")
            val turnOn = low.containsAny("on", "jala", "chalu", "start", "enable", "जला", "चालू", "ऑन")
            if (turnOn || turnOff) {
                val res = executor.execute("set_flashlight", JSONObject().put("enabled", turnOn && !turnOff))
                val reply = if (res.ok) {
                    if (turnOn && !turnOff) "Flashlight on." else "Flashlight off."
                } else res.message
                return OfflineMatch(reply, listOf(res.toActionRecord()))
            }
        }

        // ─── Brightness ─────────────────────────────────────────────────
        if (low.containsAny("brightness", "roshni", "ब्राइटनेस", "रोशनी")) {
            val pctMatch = Regex("(\\d{1,3})").find(low)?.groupValues?.get(1)?.toIntOrNull()
            val level = when {
                pctMatch != null -> pctMatch.coerceIn(5, 100)
                low.containsAny("max", "full", "zyada", "up", "badha", "tej", "तेज़", "फुल", "बढ़ा") -> 90
                low.containsAny("min", "low", "kam", "down", "dheemi", "कम") -> 18
                else -> return null
            }
            val res = executor.execute("set_brightness", JSONObject().put("level", level))
            return OfflineMatch(res.message, listOf(res.toActionRecord()))
        }

        // ─── Notifications Read ─────────────────────────────────────────
        if (low.containsAny("notification", "notifications", "koi message aaya", "messages padho", "नोटिफिकेशन") && low.split(" ").size <= 5) {
            val res = executor.execute("read_notifications", JSONObject())
            return OfflineMatch(res.message, listOf(res.toActionRecord()), speakReply = true)
        }

        // ─── Battery / Time / Date / Status ─────────────────────────────
        if (low.containsAny("battery", "charging", "time", "kitne baje", "kya baj", "date", "tarikh", "aaj ki", "बैटरी", "टाइम", "तारीख")) {
            if (low.split(" ").size <= 7) {
                val res = executor.execute("get_device_status", JSONObject())
                return OfflineMatch(res.message, listOf(res.toActionRecord()), speakReply = true)
            }
        }

        // ─── Volume controls ────────────────────────────────────────────
        if (low.containsAny("volume", "awaaz", "awaz", "sound", "आवाज़", "आवाज", "वॉल्यूम")) {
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

        // ─── YouTube Auto-Play Current Search Result ("isko/iski play karo") ─
        val wantsPlayThis = low in setOf(
            "isko play karo", "isko play", "iski play", "iski play karo", "ise play karo", "ise play",
            "play this", "play it", "play first", "first video", "pahla video", "pehla video",
            "इसकी प्ले करो", "इसे प्ले करो", "इसको प्ले करो", "इसे चलाओ", "इसको चलाओ",
            "पहला वीडियो", "पहला वाला चलाओ", "प्ले करो"
        )
        if (wantsPlayThis && a11y != null && a11y.isYouTubeForeground()) {
            val j = a11y.tapFirstYouTubeVideo()
            return OfflineMatch("Playing.", listOf(ToolActionRecord("tap_element", "Play Video", j.optBoolean("ok"), j.optString("message"))))
        }

        // ─── Media controls ─────────────────────────────────────────────
        when {
            low.containsAny("pause", "stop music", "music band", "gaana band", "gana band", "gaana roko", "gana roko", "video band", "video roko", "song stop", "song pause", "रोको", "गाना बंद", "म्यूजिक बंद", "पॉज़") -> {
                val res = executor.execute("media_control", JSONObject().put("action", "pause"))
                return OfflineMatch("Paused.", listOf(res.toActionRecord()))
            }
            low in setOf("play", "resume", "resume music", "gaana chalao", "gana chalao", "play music", "chalu karo gaana", "प्ले", "चलाओ") -> {
                val res = executor.execute("media_control", JSONObject().put("action", "play"))
                return OfflineMatch("Playing.", listOf(res.toActionRecord()))
            }
            low.containsAny("next song", "agla gaana", "agla gana", "skip song", "next track") -> {
                val res = executor.execute("media_control", JSONObject().put("action", "next"))
                return OfflineMatch("Next.", listOf(res.toActionRecord()))
            }
            low.containsAny("previous song", "pichhla gaana", "pichla gana", "last song", "previous track") -> {
                val res = executor.execute("media_control", JSONObject().put("action", "previous"))
                return OfflineMatch("Previous.", listOf(res.toActionRecord()))
            }
        }

        // ─── Settings Panels (Internet / Data / Wi-Fi / Bluetooth / Hotspot!) ─
        if (low.split(" ").size <= 5) {
            val panel = when {
                low.containsAny("internet", "mobile data", "net on", "net off", "data on", "data off", "data chalu", "data band", "net chalu", "net band", "इंटरनेट", "डेटा", "नेट चालू", "नेट बंद") -> "internet"
                low.containsAny("wifi", "wi-fi", "वाईफाई", "वाई-फाई") -> "wifi"
                low.containsAny("bluetooth", "ब्लूटूथ") -> "bluetooth"
                low.containsAny("hotspot", "हॉटस्पॉट") -> "hotspot"
                low in setOf("settings", "settings kholo", "open settings", "सेटिंग्स", "सेटिंग") -> "settings"
                else -> null
            }
            if (panel != null) {
                val res = executor.execute("open_settings_panel", JSONObject().put("panel", panel))
                // If user asked to turn Internet / Wi-Fi ON and Screen Control is enabled, open panel & try clicking toggle!
                if ((panel == "internet" || panel == "wifi") && a11y != null &&
                    low.containsAny("on", "chalu", "start", "enable", "चालू", "ऑन")
                ) {
                    kotlinx.coroutines.delay(750L)
                    a11y.tapFirstMatchingSync(listOf("Mobile data", "Wi-Fi", "Turn on", "Off"))
                }
                return OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
        }

        // ─── Alarm ──────────────────────────────────────────────────────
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

        // ─── Timer ──────────────────────────────────────────────────────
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

        // ─── Maps / Navigation ──────────────────────────────────────────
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

        // ─── Direct Website URL ─────────────────────────────────────────
        val urlMatch = Regex("([a-z0-9-]+\\.(?:com|in|org|net|io|co|ai|dev|edu|gov)(?:/[^\\s]*)?)").find(low)
        if (urlMatch != null && low.containsAny("open", "kholo", "visit", "website", "site", "jao", "chalo", "खोलो")) {
            val url = urlMatch.groupValues[1]
            val res = executor.execute("open_website", JSONObject().put("url", url))
            return OfflineMatch(res.message, listOf(res.toActionRecord()))
        }

        // ─── YouTube Search + REAL AUTO-PLAY (English + Hinglish + Devanagari!) ──
        val ytMatch = Regex("^(?:youtube|यूट्यूब|यू ट्यूब)(?:\\s+(?:search|pe|par|पर|पे))?\\s+(.+?)(?:\\s+(?:chalao|bajao|play|search|dikhao|lagao|चलाओ|बजाओ|दिखाओ|सर्च|खोजो))?$", RegexOption.IGNORE_CASE).find(low)
            ?: Regex("^(?:play|chalao|bajao|चलाओ|बजाओ)\\s+(.+?)\\s+(?:on youtube|youtube pe|youtube par|यूट्यूब पर|यूट्यूब पे)$", RegexOption.IGNORE_CASE).find(low)
            ?: Regex("^(.+?)\\s+(?:song|gaana|gana|music|गाना|सॉन्ग|म्यूजिक)\\s+(?:play|chalao|bajao|लगाओ|चलाओ|बजाओ)$", RegexOption.IGNORE_CASE).find(low)
        if (ytMatch != null) {
            val q = ytMatch.groupValues[1].trim()
            if (q.isNotEmpty() && q !in setOf("kholo", "open", "chalu", "खोलो", "ओपन", "चालू")) {
                val res = executor.execute("web_search", JSONObject().put("query", q).put("target", "youtube"))
                // Wait for YouTube results to render, then auto-tap the first real video so it actually PLAYS!
                val shouldAutoPlay = low.containsAny("play", "chalao", "bajao", "lagao", "song", "gaana", "gana", "music", "चलाओ", "बजाओ", "लगाओ", "गाना", "म्यूजिक", "सॉन्ग")
                if (res.ok && shouldAutoPlay && a11y != null) {
                    kotlinx.coroutines.delay(1650L)
                    a11y.tapFirstYouTubeVideo()
                }
                return OfflineMatch("Playing '$q'.", listOf(res.toActionRecord()))
            }
        }

        // ─── Google Search (English + Hinglish + Devanagari!) ───────────
        val googleMatch = Regex("^(?:google|search|गूगल|सर्च)(?:\\s+(?:pe|par|पर|पे))?\\s+(.+?)(?:\\s+(?:search|dikhao|khojo|सर्च|खोजो|दिखाओ))?$", RegexOption.IGNORE_CASE).find(low)
        if (googleMatch != null) {
            val q = googleMatch.groupValues[1].trim()
            if (q.isNotEmpty() && q !in setOf("kholo", "open", "chalu", "खोलो", "ओपन", "चालू")) {
                val res = executor.execute("web_search", JSONObject().put("query", q).put("target", "google"))
                return OfflineMatch("Google pe '$q'.", listOf(res.toActionRecord()))
            }
        }

        // ─── Open App (smart English + Hinglish + Devanagari Hindi!) ────
        val openPrefix = Regex("^(?:open|launch|start|kholo|chalu|खोलो|ओपन)\\s+([a-z0-9\\u0900-\\u097F .'_-]+)$").find(low)
        val openSuffix = Regex("^([a-z0-9\\u0900-\\u097F .'_-]+?)\\s+(?:kholo|khol|khol do|open karo|open|chalu karo|chalu|lagao|खोलो|खोल दो|खोल|ओपन करो|चालू करो|लगाओ)$").find(low)
        val rawApp = openPrefix?.groupValues?.get(1)?.trim() ?: openSuffix?.groupValues?.get(1)?.trim()
        if (!rawApp.isNullOrEmpty() && !rawApp.containsAny("google search", "youtube search", "http", "search") && rawApp.split(" ").size <= 3) {
            val appName = when (rawApp) {
                "insta", "ig", "इंस्टाग्राम", "इंस्टा", "इन्स्टाग्राम" -> "instagram"
                "wp", "wa", "what's app", "whats app", "व्हाट्सएप", "व्हाट्स ऐप", "वाट्सएप", "व्हाट्सऐप" -> "whatsapp"
                "yt", "यूट्यूब", "यू ट्यूब", "यूटुब" -> "youtube"
                "fb", "फेसबुक", "फ़ेसबुक" -> "facebook"
                "gm", "maps", "मैप", "मैप्स", "गूगल मैप", "गूगल मैप्स" -> "maps"
                "cam", "selfie", "कैमरा", "सेल्फी" -> "camera"
                "गैलरी", "फ़ोटो", "फोटो", "फ़ोटोज़", "फोटोज" -> "photos"
                "क्रोम", "गूगल क्रोम" -> "chrome"
                "गूगल" -> "google"
                "स्पॉटिफाई", "स्पॉटीफाई" -> "spotify"
                "टेलीग्राम" -> "telegram"
                "स्नैपचैट" -> "snapchat"
                "जीमेल" -> "gmail"
                "सेटिंग", "सेटिंग्स" -> "settings"
                "कैलकुलेटर" -> "calculator"
                "कैलेंडर" -> "calendar"
                "फोन", "फ़ोन", "डायलर", "कॉल" -> "phone"
                "मैसेज", "मैसेजेस", "एसएमएस" -> "messages"
                "प्ले स्टोर", "प्लेस्टोर" -> "play store"
                "अमेज़न", "अमेज़ॉन", "अमज़न" -> "amazon"
                "फ्लिपकार्ट", "फ़्लिपकार्ट" -> "flipkart"
                "ज़ोमैटो", "जोमैटो" -> "zomato"
                "स्विगी" -> "swiggy"
                "बीजीएमआई", "पबजी" -> "bgmi"
                else -> rawApp
            }
            val res = executor.execute("open_app", JSONObject().put("app_name", appName))
            if (res.ok) return OfflineMatch(res.message, listOf(res.toActionRecord()))
        }

        // ─── Quick Note ─────────────────────────────────────────────────
        val noteMatch = Regex("^(?:save\\s+)?note[:\\s]+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (noteMatch != null) {
            val content = noteMatch.groupValues[1].trim()
            val res = executor.execute("save_note", JSONObject().put("text", content))
            return OfflineMatch(res.message, listOf(res.toActionRecord()))
        }

        // ─── Quick Math ─────────────────────────────────────────────────
        val calcText = low.removePrefix("calculate ").removePrefix("calc ").trim()
        if (Regex("^[0-9+\\-*/().^%\\s×÷]+$").matches(calcText) && calcText.any { it in "+-*/^%×÷" }) {
            val res = executor.execute("calculate", JSONObject().put("expression", calcText))
            if (res.ok) return OfflineMatch(res.message, listOf(res.toActionRecord()), speakReply = true)
        }

        // ─── Direct Number Call ─────────────────────────────────────────
        val callMatch = Regex("^call\\s+(\\+?[0-9\\s-]{7,15})$").find(low)
        if (callMatch != null) {
            val num = callMatch.groupValues[1].trim()
            val res = executor.execute("make_call", JSONObject().put("phone_number", num))
            return OfflineMatch(res.message, listOf(res.toActionRecord()))
        }

        return null
    }

    private fun String.containsAny(vararg keywords: String): Boolean =
        keywords.any { this.contains(it) }
}
