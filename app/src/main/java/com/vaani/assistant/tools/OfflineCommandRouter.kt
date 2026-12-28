package com.vaani.assistant.tools

import com.vaani.assistant.accessibility.VaaniAccessibilityService
import com.vaani.assistant.data.model.ToolActionRecord
import com.vaani.assistant.shizuku.VaaniShizukuBridge
import org.json.JSONObject

data class OfflineMatch(
    val reply: String,
    val actions: List<ToolActionRecord>,
    val speakReply: Boolean = false
)

/**
 * Pure JVM-testable parsed intent representation for zero-API (<30ms) commands.
 */
sealed class ParsedIntent {
    data object AnswerCall : ParsedIntent()
    data object EndCall : ParsedIntent()
    data object NotificationPanel : ParsedIntent()
    data object QuickSettings : ParsedIntent()
    data class Scroll(val direction: String) : ParsedIntent()
    data class AutoScroll(val direction: String) : ParsedIntent()
    data object StopAutoScroll : ParsedIntent()
    data class Swipe(val direction: String) : ParsedIntent()
    data class GlobalAction(val action: String, val label: String) : ParsedIntent()
    data object Like : ParsedIntent()
    data class Tap(val target: String) : ParsedIntent()
    data class Flashlight(val enabled: Boolean) : ParsedIntent()
    data class Brightness(val level: Int) : ParsedIntent()
    data object ReadNotifications : ParsedIntent()
    data object DeviceStatus : ParsedIntent()
    data class Volume(val stream: String, val action: String, val level: Int? = null) : ParsedIntent()
    data object PlayCurrentYouTube : ParsedIntent()
    data class MediaControl(val action: String) : ParsedIntent()
    data class SettingsPanel(val panel: String, val turnOn: Boolean) : ParsedIntent()
    data class Alarm(val hour: Int, val minute: Int) : ParsedIntent()
    data class Timer(val seconds: Int) : ParsedIntent()
    data class Maps(val place: String, val navigate: Boolean) : ParsedIntent()
    data class Website(val url: String) : ParsedIntent()
    data class YouTubeSearch(val query: String, val autoPlay: Boolean) : ParsedIntent()
    data class GoogleSearch(val query: String) : ParsedIntent()
    data class InAppSearch(val query: String) : ParsedIntent()
    data class OpenApp(val appName: String) : ParsedIntent()
    data class SaveNote(val text: String) : ParsedIntent()
    data class Calculate(val expression: String) : ParsedIntent()
    data class DirectCall(val number: String) : ParsedIntent()
}

/**
 * Rebuilt v12.0 ZERO-API (<30ms) local command router for English / Hinglish / Devanagari Hindi.
 * Strict non-conflicting priority order:
 *   1. Notification Panel & Quick Settings (BEFORE generic "upar"/"niche")
 *   2. Call Answer / End (BEFORE filler stripping drops "do" from "kaat do" / "utha do")
 *   3. Left / Right Scroll & Swipe (BEFORE generic Up / Down / Hindi "स्क्रॉल")
 *   4. Up / Down Scroll & Swipe, Navigation, Like, Tap
 *   5. Device controls, YouTube/Google, Open App, Notes, Math, Direct Call
 */
object OfflineCommandRouter {

    private val fillerStart = Regex(
        "^(?:hey|hi|ok|okay|sun|suno|zara|please|bhai|yaar|bhumika|bhumki|baby|jaan|thoda|ek baar|aur|भूमिका|हे|सुनो|जरा|ज़रा|थोड़ा|और|एक बार)\\s+",
        RegexOption.IGNORE_CASE
    )
    private val fillerEnd = Regex(
        "\\s+(?:zara|please|na|yaar|bhai|ji|karo na|kar do|kardo|kar de|karo|dijiye|ज़रा|ना|प्लीज|करो|कर दो)$",
        RegexOption.IGNORE_CASE
    )

    fun parseIntent(rawInput: String): ParsedIntent? {
        val rawNorm = rawInput.trim().lowercase()
            .replace(Regex("[.,!?।]+$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (rawNorm.isEmpty()) return null

        // Strip conversational greetings/fillers ONLY at boundaries (preserving "kaat do" / "utha do"!)
        var text = rawInput.trim()
        repeat(3) { text = text.replace(fillerStart, "").replace(fillerEnd, "").trim() }
        val low = text.lowercase()
            .replace(Regex("[.,!?।]+$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (low.isEmpty()) return null

        // ─── 1. Notification Panel / Quick Settings (checked FIRST!) ────
        val wantsQuickSettings = low.containsAny(
            "quick settings", "control center", "quick panel", "shortcut panel",
            "wifi panel", "toggle panel", "क्विक सेटिंग", "कंट्रोल सेंटर"
        )
        val wantsNotifPanel = low.containsAny(
            "notification panel", "notification bar", "notifications panel", "notif panel",
            "notifications kholo", "notification kholo", "notification shade", "notification niche",
            "notification neeche", "notification pull", "status bar", "uper wala panel",
            "upar wala panel", "upar wala notification", "uper wala notification",
            "upar ka panel", "uper ka panel", "top panel", "shade kholo", "panel kholo",
            "panel niche", "panel neeche", "panel gira", "panel khinch", "panel kheench",
            "upar se kheench", "upar se khinch", "upar se niche", "uper se niche",
            "नोटिफिकेशन पैनल", "नोटिफिकेशन बार", "ऊपर वाला पैनल", "ऊपर का पैनल", "पैनल खोलो"
        )
        if (wantsQuickSettings) return ParsedIntent.QuickSettings
        if (wantsNotifPanel) return ParsedIntent.NotificationPanel

        // ─── 2. Call Answer / End (checked on rawNorm + low, preserves "do"!) ──
        val wantsAnswerCall = rawNorm.containsAny(
            "answer call", "pick up call", "pickup call", "receive call", "attend call",
            "accept call", "call utha", "call uthao", "call utha do", "call uthana",
            "phone utha", "phone uthao", "phone utha do", "call pick", "call receive",
            "कॉल उठाओ", "कॉल उठा", "कॉल उठा दो", "फोन उठाओ", "फोन उठा", "फ़ोन उठाओ",
            "फ़ोन उठा", "कॉल रिसीव"
        ) || low in setOf("answer", "pickup", "pick up", "uthao", "utha", "utha do", "उठाओ", "उठा")

        val wantsEndCall = rawNorm.containsAny(
            "reject call", "decline call", "end call", "hang up", "hangup",
            "cut call", "call cut", "call kaat", "call kaato", "call kaat do",
            "call kat", "call kato", "call kat do", "phone kaat", "phone kaato",
            "phone kaat do", "phone kat", "phone kato", "phone cut", "call band",
            "call dismiss", "call reject", "call decline",
            "कॉल काटो", "कॉल काट", "कॉल काट दो", "फोन काटो", "फोन काट", "फ़ोन काटो",
            "काट दो", "कॉल बंद करो", "कॉल कट करो", "कॉल रिजेक्ट"
        ) || low in setOf("reject", "decline", "cut", "kaat", "kaato", "kaat do", "kat do", "काटो", "काट दो")

        if (wantsAnswerCall) return ParsedIntent.AnswerCall
        if (wantsEndCall) return ParsedIntent.EndCall

        // ─── 2b. Stop Continuous Auto-Scroll ("ruko", "stop scrolling", "bas") ──
        val wantsStopScroll = rawNorm in setOf(
            "ruk", "ruko", "ruk jao", "stop", "stop scroll", "stop scrolling",
            "scroll stop", "scroll roko", "auto scroll band", "auto scroll stop",
            "bas", "bas karo", "band karo scroll",
            "रुक", "रुको", "रुक जाओ", "स्टॉप", "बस", "बस करो", "स्क्रॉल रोको"
        ) || low in setOf(
            "ruk", "ruko", "ruk jao", "stop", "stop scroll", "stop scrolling",
            "scroll stop", "scroll roko", "bas", "रुक", "रुको", "रुक जाओ", "स्टॉप", "बस"
        )
        if (wantsStopScroll) return ParsedIntent.StopAutoScroll

        // ─── 2c. Continuous Smooth Auto-Scroll ("dheere dheere scroll karo") ──
        val wantsAutoScroll = low.containsAny(
            "auto scroll", "autoscroll", "continuous scroll", "keep scrolling",
            "scroll karte raho", "dheere dheere scroll", "dhire dhire scroll",
            "slowly scroll", "slow scroll", "niche chalte raho", "neeche chalte raho",
            "upar chalte raho", "uper chalte raho",
            "ऑटो स्क्रॉल", "धीरे धीरे स्क्रॉल", "स्क्रॉल करते रहो", "नीचे चलते रहो"
        ) || (low.containsAny("scroll", "स्क्रॉल", "स्क्रोल") && low.containsAny("karte raho", "karti raho", "lagatar", "chalte raho", "dheere", "dhire", "slow", "करते रहो", "लगातार", "धीरे"))
        if (wantsAutoScroll) {
            val dir = if (low.containsAny("up", "upar", "uper", "ऊपर")) "up" else "down"
            return ParsedIntent.AutoScroll(dir)
        }

        // ─── 3. Explicit Left / Right Scroll & Swipe (BEFORE generic up/down/scroll!) ──
        val wantsSwipeLeft = low.containsAny(
            "swipe left", "left swipe", "scroll left", "scrol left", "left scroll",
            "go left", "move left", "slide left", "left jao", "left karo", "left side",
            "baaye", "baayen", "baye", "bayen",
            "बाएं", "बाएँ", "लेफ्ट स्वाइप", "स्वाइप लेफ्ट", "लेफ्ट स्क्रॉल", "स्क्रॉल लेफ्ट", "स्क्रोल लेफ्ट"
        ) || low in setOf("left", "लेफ्ट")

        val wantsSwipeRight = low.containsAny(
            "swipe right", "right swipe", "scroll right", "scrol right", "right scroll",
            "go right", "move right", "slide right", "right jao", "right karo", "right side",
            "daaye", "daayen", "daye", "dayen",
            "दाएं", "दाएँ", "राइट स्वाइप", "स्वाइप राइट", "राइट स्क्रॉल", "स्क्रॉल राइट", "स्क्रोल राइट"
        ) || low in setOf("right", "राइट")

        if (wantsSwipeLeft) {
            return if (low.containsAny("swipe", "स्वाइप")) ParsedIntent.Swipe("left") else ParsedIntent.Scroll("left")
        }
        if (wantsSwipeRight) {
            return if (low.containsAny("swipe", "स्वाइप")) ParsedIntent.Swipe("right") else ParsedIntent.Scroll("right")
        }

        // ─── 4. Navigation & Quick Screen Actions ───────────────────────
        val wantsBack = low in setOf(
            "go back", "back", "back jao", "back karo", "peeche jao", "piche jao",
            "peeche", "piche", "वापस", "वापस जाओ", "वापस चलो", "वापस चले जाओ",
            "बैक", "बैक जाओ", "बैक करो", "पीछे", "पीछे जाओ", "पीछे चलो"
        ) || (low.split(" ").size <= 5 && low.containsAny("go back", "back jao", "back karo", "peeche jao", "piche jao", "वापस जाओ", "वापस चलो", "वापस चले जाओ", "पीछे जाओ", "बैक जाओ"))

        val wantsHome = low in setOf(
            "go home", "home", "home jao", "home screen", "bahar niklo",
            "home par jao", "home pe jao", "home screen par jao", "home screen pe jao",
            "home screen kholo", "go to home", "go to home screen", "return home",
            "होम", "होम स्क्रीन", "होम पर जाओ", "होम पे जाओ", "होम जाओ",
            "होम स्क्रीन पर जाओ", "होम स्क्रीन पे जाओ", "होम स्क्रीन जाओ",
            "होम स्क्रीन खोलो", "बाहर निकलो"
        ) || (low.split(" ").size <= 6 && !low.containsAny("wallpaper", "setting", "widget", "icon", "वॉलपेपर", "सेटिंग", "आइकन") &&
            low.containsAny("home screen par", "home screen pe", "go to home", "home par jao", "home pe jao", "होम स्क्रीन पर जाओ", "होम स्क्रीन पे जाओ", "होम पर जाओ", "होम पे जाओ"))

        val wantsRecents = low.containsAny("recents", "recent apps", "recent kholo", "रीसेंट", "रीसेंट ऐप्स")
        val wantsScreenshot = low.containsAny("screenshot", "screen shot", "स्क्रीनशॉट", "स्क्रीन शॉट")
        val wantsLike = low in setOf(
            "like", "like post", "post like", "reel like", "video like", "double tap",
            "heart", "dil", "pasand", "लाइक", "डबल टैप", "हार्ट", "दिल"
        ) || (low.containsAny("like", "लाइक") && low.containsAny("post", "reel", "video", "photo", "isko", "ye", "पोस्ट", "रील", "वीडियो", "फोटो", "इसको", "ये") && low.split(" ").size <= 5)

        if (wantsBack) return ParsedIntent.GlobalAction("back", "Back")
        if (wantsHome) return ParsedIntent.GlobalAction("home", "Home")
        if (wantsRecents) return ParsedIntent.GlobalAction("recents", "Recents")
        if (wantsScreenshot) return ParsedIntent.GlobalAction("screenshot", "Screenshot")
        if (wantsLike) return ParsedIntent.Like

        // ─── 5. Explicit Swipe Up / Down ────────────────────────────────
        if (low.containsAny("swipe up", "up swipe", "स्वाइप अप", "अप स्वाइप")) {
            return ParsedIntent.Swipe("up")
        }
        if (low.containsAny("swipe down", "down swipe", "स्वाइप डाउन", "डाउन स्वाइप")) {
            return ParsedIntent.Swipe("down")
        }

        // ─── 6. Vertical Scroll UP (checked before Scroll DOWN!) ────────
        val wantsScrollUp = low.containsAny(
            "scroll up", "scrol up", "up scroll", "previous reel", "pichla reel", "pichhla reel",
            "previous video", "pichla video", "upar scroll", "uper scroll", "upar jao", "uper jao",
            "upar karo", "uper karo", "go up", "move up",
            "स्क्रॉल अप", "स्क्रोल अप", "ऊपर स्क्रॉल", "ऊपर स्क्रोल", "ऊपर जाओ",
            "पिछला रील", "पिछला वीडियो"
        ) || low in setOf("up", "upar", "uper", "previous", "prev", "पिछला", "ऊपर", "अप")

        val wantsScrollDown = low.containsAny(
            "scroll down", "scrol down", "down scroll", "next reel", "agla reel", "reel badlo",
            "next video", "agla video", "next short", "neeche scroll", "niche scroll",
            "neeche jao", "niche jao", "neeche karo", "niche karo", "go down", "move down",
            "scroll karo", "thoda niche", "thoda neeche", "page down",
            "स्क्रॉल डाउन", "स्क्रोल डाउन", "नीचे स्क्रॉल", "नीचे स्क्रोल", "नीचे जाओ",
            "अगला रील", "नेक्स्ट रील", "अगला वीडियो", "स्क्रॉल", "स्क्रोल"
        ) || low in setOf("next", "scroll", "scrol", "down", "niche", "neeche", "aage", "अगला", "नेक्स्ट", "आगे", "डाउन", "नीचे")

        if (wantsScrollUp) return ParsedIntent.Scroll("up")
        if (wantsScrollDown) return ParsedIntent.Scroll("down")

        // ─── 7. Direct Voice Tap ("tap Search", "Send dabao") ────────────
        val tapPrefix = Regex("^(?:tap|click|press|दबाओ|टैप)\\s+(.+)$").find(low)
        val tapSuffix = Regex("^(.+?)\\s+(?:dabao|daba|tap|click|press|दबाओ|दबा|टैप|पर क्लिक|पे क्लिक)$").find(low)
        val tapTarget = tapPrefix?.groupValues?.get(1)?.trim() ?: tapSuffix?.groupValues?.get(1)?.trim()
        if (!tapTarget.isNullOrEmpty() && tapTarget.split(" ").size <= 3 && !tapTarget.containsAny("whatsapp", "youtube", "instagram")) {
            return ParsedIntent.Tap(tapTarget)
        }

        // ─── 8. Flashlight ON / OFF ─────────────────────────────────────
        if (low.containsAny("flashlight", "torch", "flash light", "टॉर्च", "फ्लैश")) {
            val turnOff = low.containsAny("off", "band", "bujha", "stop", "बंद", "बुझा")
            val turnOn = low.containsAny("on", "jala", "chalu", "start", "enable", "जला", "चालू", "ऑन")
            if (turnOn || turnOff) {
                return ParsedIntent.Flashlight(enabled = turnOn && !turnOff)
            }
        }

        // ─── 9. Brightness ──────────────────────────────────────────────
        if (low.containsAny("brightness", "roshni", "ब्राइटनेस", "रोशनी")) {
            val pctMatch = Regex("(\\d{1,3})").find(low)?.groupValues?.get(1)?.toIntOrNull()
            val level = when {
                pctMatch != null -> pctMatch.coerceIn(5, 100)
                low.containsAny("max", "full", "zyada", "up", "badha", "tej", "तेज़", "फुल", "बढ़ा") -> 90
                low.containsAny("min", "low", "kam", "down", "dheemi", "कम") -> 18
                else -> return null
            }
            return ParsedIntent.Brightness(level)
        }

        // ─── 10. Notifications Read ─────────────────────────────────────
        if (low.containsAny("notification", "notifications", "koi message aaya", "messages padho", "नोटिफिकेशन") && low.split(" ").size <= 5) {
            return ParsedIntent.ReadNotifications
        }

        // ─── 11. Battery / Time / Date / Status ─────────────────────────
        if (low.containsAny("battery", "charging", "time", "kitne baje", "kya baj", "date", "tarikh", "aaj ki", "बैटरी", "टाइम", "तारीख")) {
            if (low.split(" ").size <= 7) return ParsedIntent.DeviceStatus
        }

        // ─── 12. Volume Controls ────────────────────────────────────────
        if (low.containsAny("volume", "awaaz", "awaz", "sound", "आवाज़", "आवाज", "वॉल्यूम")) {
            val percentMatch = Regex("(\\d{1,3})").find(low)?.groupValues?.get(1)?.toIntOrNull()
            val stream = when {
                low.containsAny("alarm", "अलार्म") -> "alarm"
                low.containsAny("ring", "रिंग") -> "ring"
                low.containsAny("notif") -> "notification"
                else -> "music"
            }
            return when {
                low.containsAny("mute", "silent", "zero", "band", "बंद", "म्यूट") -> ParsedIntent.Volume(stream, "mute")
                low.containsAny("max", "full", "100", "फुल") -> ParsedIntent.Volume(stream, "max")
                percentMatch != null -> ParsedIntent.Volume(stream, "set", percentMatch.coerceIn(0, 100))
                low.containsAny("up", "badha", "zyada", "increase", "loud", "तेज़", "बढ़ा") -> ParsedIntent.Volume(stream, "up")
                low.containsAny("down", "kam", "decrease", "low", "कम") -> ParsedIntent.Volume(stream, "down")
                else -> null
            }
        }

        // ─── 13. YouTube Auto-Play Current Search Result ────────────────
        val wantsPlayThis = low in setOf(
            "isko play karo", "isko play", "iski play", "iski play karo", "ise play karo", "ise play",
            "play this", "play it", "play first", "first video", "pahla video", "pehla video",
            "इसकी प्ले करो", "इसे प्ले करो", "इसको प्ले करो", "इसे चलाओ", "इसको चलाओ",
            "पहला वीडियो", "पहला वाला चलाओ", "प्ले करो"
        )
        if (wantsPlayThis) return ParsedIntent.PlayCurrentYouTube

        // ─── 14. Media Controls ─────────────────────────────────────────
        when {
            low.containsAny("pause", "stop music", "music band", "gaana band", "gana band", "gaana roko", "gana roko", "video band", "video roko", "song stop", "song pause", "रोको", "गाना बंद", "म्यूजिक बंद", "पॉज़") ->
                return ParsedIntent.MediaControl("pause")
            low in setOf("play", "resume", "resume music", "gaana chalao", "gana chalao", "play music", "chalu karo gaana", "प्ले", "चलाओ") ->
                return ParsedIntent.MediaControl("play")
            low.containsAny("next song", "agla gaana", "agla gana", "skip song", "next track") ->
                return ParsedIntent.MediaControl("next")
            low.containsAny("previous song", "pichhla gaana", "pichla gana", "last song", "previous track") ->
                return ParsedIntent.MediaControl("previous")
        }

        // ─── 15. Settings Panels ────────────────────────────────────────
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
                val turnOn = low.containsAny("on", "chalu", "start", "enable", "चालू", "ऑन")
                return ParsedIntent.SettingsPanel(panel, turnOn)
            }
        }

        // ─── 16. Alarm ──────────────────────────────────────────────────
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
                return ParsedIntent.Alarm(hour, minute)
            }
        }

        // ─── 17. Timer ──────────────────────────────────────────────────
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
                return ParsedIntent.Timer(seconds)
            }
        }

        // ─── 18. Maps / Navigation ──────────────────────────────────────
        if (low.containsAny("map", "navigate", "route", "rasta", "रास्ता", "मैप")) {
            val cleaned = low
                .replace(Regex("(open|show|start|lagao|dikhao|kholo|ka|ki|ke|to|for|par|pe|map|maps|google|navigation|navigate|route|rasta|रास्ता|मैप|चलो)"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.length >= 2) {
                val nav = low.containsAny("navigate", "route", "rasta", "रास्ता")
                return ParsedIntent.Maps(cleaned, nav)
            }
        }

        // ─── 19. Direct Website URL ─────────────────────────────────────
        val urlMatch = Regex("([a-z0-9-]+\\.(?:com|in|org|net|io|co|ai|dev|edu|gov)(?:/[^\\s]*)?)").find(low)
        if (urlMatch != null && low.containsAny("open", "kholo", "visit", "website", "site", "jao", "chalo", "खोलो")) {
            return ParsedIntent.Website(urlMatch.groupValues[1])
        }

        // Guard: multi-step natural sentences (e.g. "YouTube kholo aur search bar mein jao aur wahan likho...")
        // must NOT be mangled into a literal YouTube/Google query — send them to the full AI Agent!
        val isMultiStep = low.containsAny(
            " aur ", " और ", " and ", " then ", " uske baad ", " उसके बाद ",
            " phir ", " फिर ", " fir ", " wahan ", " वहां ", " वहाँ ",
            " search bar ", " सर्च बार ", " likho ", " लिखो ", " type karo ", " टाइप करो "
        )

        if (!isMultiStep) {
            // ─── 20. YouTube Search + Auto-Play ─────────────────────────
            val ytMatch = Regex("^(?:youtube|यूट्यूब|यू ट्यूब)(?:\\s+(?:search|pe|par|पर|पे))?\\s+(.+?)(?:\\s+(?:chalao|bajao|play|search|dikhao|lagao|चलाओ|बजाओ|दिखाओ|सर्च|खोजो))?$", RegexOption.IGNORE_CASE).find(low)
                ?: Regex("^(?:play|chalao|bajao|चलाओ|बजाओ)\\s+(.+?)\\s+(?:on youtube|youtube pe|youtube par|यूट्यूब पर|यूट्यूब पे)$", RegexOption.IGNORE_CASE).find(low)
                ?: Regex("^(.+?)\\s+(?:song|gaana|gana|music|गाना|सॉन्ग|म्यूजिक)\\s+(?:play|chalao|bajao|लगाओ|चलाओ|बजाओ)$", RegexOption.IGNORE_CASE).find(low)
            if (ytMatch != null) {
                val q = ytMatch.groupValues[1].trim()
                val looksBad = q.startsWith("खोलो") || q.startsWith("kholo") || q.startsWith("open") ||
                    q.startsWith("जाओ") || q.startsWith("jao") || q.startsWith("के सर्च") ||
                    q in setOf("kholo", "open", "chalu", "खोलो", "ओपन", "चालू")
                if (q.isNotEmpty() && !looksBad) {
                    val shouldAutoPlay = low.containsAny("play", "chalao", "bajao", "lagao", "song", "gaana", "gana", "music", "चलाओ", "बजाओ", "लगाओ", "गाना", "म्यूजिक", "सॉन्ग")
                    return ParsedIntent.YouTubeSearch(q, shouldAutoPlay)
                }
            }

            // ─── 21. Google Search ──────────────────────────────────────
            val googleMatch = Regex("^(?:google|गूगल)(?:\\s+(?:search|pe|par|पर|पे))?\\s+(.+?)(?:\\s+(?:search|dikhao|khojo|सर्च|खोजो|दिखाओ))?$", RegexOption.IGNORE_CASE).find(low)
            if (googleMatch != null) {
                val q = googleMatch.groupValues[1].trim()
                val looksBad = q.startsWith("खोलो") || q.startsWith("kholo") || q.startsWith("open") ||
                    q in setOf("kholo", "open", "chalu", "खोलो", "ओपन", "चालू")
                if (q.isNotEmpty() && !looksBad) {
                    return ParsedIntent.GoogleSearch(q)
                }
            }

            // ─── 21b. Fast Zero-API In-App Search ("shoes search karo", "search earbuds", "जूते खोजो") ──
            val inAppPrefix = Regex("^(?:search|find|खोजो|ढूंढो|सर्च)(?:\\s+(?:for|karo|करो))?\\s+(.+)$", RegexOption.IGNORE_CASE).find(low)
            val inAppSuffix = Regex("^(?:isme|ismein|yahan|इसमें|यहाँ|यहां)?\\s*(.+?)\\s+(?:search karo|search|khojo|dhundho|dhundo|सर्च करो|सर्च|खोजो|ढूंढो)$", RegexOption.IGNORE_CASE).find(low)
            val inAppQ = inAppPrefix?.groupValues?.get(1)?.trim() ?: inAppSuffix?.groupValues?.get(1)?.trim()
            if (!inAppQ.isNullOrEmpty() && inAppQ.split(" ").size <= 5 &&
                !inAppQ.containsAny("youtube", "google", "यूट्यूब", "गूगल", "bar", "बार")
            ) {
                return ParsedIntent.InAppSearch(inAppQ)
            }
        }

        // ─── 22. Open App ───────────────────────────────────────────────
        if (isMultiStep) return null
        val openPrefix = Regex("^(?:open|launch|start|kholo|chalu|खोलो|ओपन)\\s+([a-z0-9\\u0900-\\u097F .'_-]+)$").find(low)
        val openSuffix = Regex("^([a-z0-9\\u0900-\\u097F .'_-]+?)\\s+(?:kholo|khol|khol do|open karo|open|chalu karo|chalu|lagao|खोलो|खोल दो|खोल|ओपन करो|चालू करो|लगाओ)$").find(low)
        val rawApp = openPrefix?.groupValues?.get(1)?.trim() ?: openSuffix?.groupValues?.get(1)?.trim()
        if (!rawApp.isNullOrEmpty() && !rawApp.containsAny("google search", "youtube search", "http", "search") && rawApp.split(" ").size <= 3) {
            return ParsedIntent.OpenApp(normalizeAppName(rawApp))
        }

        // ─── 23. Quick Note ─────────────────────────────────────────────
        val noteMatch = Regex("^(?:save\\s+)?note[:\\s]+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (noteMatch != null) {
            return ParsedIntent.SaveNote(noteMatch.groupValues[1].trim())
        }

        // ─── 24. Quick Math ─────────────────────────────────────────────
        val calcText = low.removePrefix("calculate ").removePrefix("calc ").trim()
        if (Regex("^[0-9+\\-*/().^%\\s×÷]+$").matches(calcText) && calcText.any { it in "+-*/^%×÷" }) {
            return ParsedIntent.Calculate(calcText)
        }

        // ─── 25. Direct Number Call ─────────────────────────────────────
        val callMatch = Regex("^call\\s+(\\+?[0-9\\s-]{7,15})$").find(low)
        if (callMatch != null) {
            return ParsedIntent.DirectCall(callMatch.groupValues[1].trim())
        }

        return null
    }

    private fun normalizeAppName(rawApp: String): String = when (rawApp) {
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

    suspend fun tryHandle(rawInput: String, executor: PhoneToolExecutor): OfflineMatch? {
        val intent = parseIntent(rawInput) ?: return null
        val a11y = VaaniAccessibilityService.instance

        fun a11yOffResult(actionLabel: String): OfflineMatch = OfflineMatch(
            reply = "Screen Control OFF hai — Studio → Access mein ON karo.",
            actions = listOf(ToolActionRecord("accessibility_off", actionLabel, false, "Enable Screen Control in Studio → Access")),
            speakReply = true
        )

        return when (intent) {
            ParsedIntent.AnswerCall -> {
                val res = executor.executeSuspend("answer_call", JSONObject())
                OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
            ParsedIntent.EndCall -> {
                val res = executor.executeSuspend("end_call", JSONObject())
                OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
            ParsedIntent.NotificationPanel -> {
                if (a11y != null) {
                    val j = a11y.doGlobalAction("notifications")
                    if (j.optBoolean("ok")) {
                        return OfflineMatch("Done.", listOf(ToolActionRecord("global_action", "Notification Panel", true, j.optString("message"))))
                    }
                }
                if (VaaniShizukuBridge.isReady() && VaaniShizukuBridge.expandNotifications()) {
                    return OfflineMatch("Done.", listOf(ToolActionRecord("global_action", "Notification Panel", true, "Expanded via Shizuku.")))
                }
                a11yOffResult("Notification Panel")
            }
            ParsedIntent.QuickSettings -> {
                if (a11y != null) {
                    val j = a11y.doGlobalAction("quick_settings")
                    if (j.optBoolean("ok")) {
                        return OfflineMatch("Done.", listOf(ToolActionRecord("global_action", "Quick Settings", true, j.optString("message"))))
                    }
                }
                if (VaaniShizukuBridge.isReady() && VaaniShizukuBridge.expandQuickSettings()) {
                    return OfflineMatch("Done.", listOf(ToolActionRecord("global_action", "Quick Settings", true, "Expanded via Shizuku.")))
                }
                a11yOffResult("Quick Settings")
            }
            is ParsedIntent.Swipe -> {
                if (a11y != null) {
                    val j = a11y.swipeGesture(intent.direction)
                    return OfflineMatch(
                        if (j.optBoolean("ok")) "Done." else j.optString("message"),
                        listOf(ToolActionRecord("scroll_screen", "Swipe ${intent.direction.replaceFirstChar { it.uppercase() }}", j.optBoolean("ok"), j.optString("message")))
                    )
                }
                if (VaaniShizukuBridge.isReady()) {
                    val ok = VaaniShizukuBridge.swipe(
                        when (intent.direction) { "left" -> 900; "right" -> 180; else -> 540 },
                        when (intent.direction) { "up" -> 1850; "down" -> 520; else -> 1200 },
                        when (intent.direction) { "left" -> 180; "right" -> 900; else -> 540 },
                        when (intent.direction) { "up" -> 520; "down" -> 1850; else -> 1200 },
                        220L
                    )
                    return OfflineMatch(if (ok) "Done." else "Swipe failed.", listOf(ToolActionRecord("scroll_screen", "Swipe ${intent.direction}", ok, "Shizuku swipe")))
                }
                a11yOffResult("Swipe ${intent.direction.replaceFirstChar { it.uppercase() }}")
            }
            ParsedIntent.StopAutoScroll -> {
                if (a11y == null) return null
                val stopped = a11y.stopAutoScroll()
                if (stopped) {
                    OfflineMatch("Ruk gayi.", listOf(ToolActionRecord("scroll_screen", "Stop Scroll", true, "Auto-scroll stopped.")))
                } else {
                    OfflineMatch("Paused.", listOf(ToolActionRecord("scroll_screen", "Stop", true, "Stopped.")))
                }
            }
            is ParsedIntent.AutoScroll -> {
                if (a11y == null) return a11yOffResult("Auto Scroll")
                val j = a11y.startAutoScroll(intent.direction)
                OfflineMatch(
                    "Dheere dheere scroll shuru. 'Ruko' bolna jab band karna ho.",
                    listOf(ToolActionRecord("scroll_screen", "Auto Scroll ${intent.direction}", j.optBoolean("ok"), j.optString("message"))),
                    speakReply = true
                )
            }
            is ParsedIntent.Scroll -> {
                if (a11y != null) {
                    val rawLow = rawInput.lowercase()
                    val wantsSingle = rawLow.containsAny("ek baar", "once", "thoda", "थोड़ा", "next reel", "agla reel", "reel badlo", "previous reel", "pichla reel", "short")
                    if (!wantsSingle && (intent.direction == "down" || intent.direction == "up") && a11y.isYouTubeForeground()) {
                        val j = a11y.startAutoScroll(intent.direction)
                        return OfflineMatch(
                            "Auto-scrolling ${intent.direction}. Say 'ruko' to stop.",
                            listOf(ToolActionRecord("scroll_screen", "Auto Scroll ${intent.direction}", j.optBoolean("ok"), j.optString("message")))
                        )
                    }
                    val j = a11y.scrollScreen(intent.direction)
                    return OfflineMatch(
                        if (j.optBoolean("ok")) "Done." else j.optString("message"),
                        listOf(ToolActionRecord("scroll_screen", "Scroll ${intent.direction.replaceFirstChar { it.uppercase() }}", j.optBoolean("ok"), j.optString("message")))
                    )
                }
                if (VaaniShizukuBridge.isReady()) {
                    val ok = VaaniShizukuBridge.swipe(
                        when (intent.direction) { "left" -> 900; "right" -> 180; else -> 540 },
                        when (intent.direction) { "up" -> 550; "down" -> 1850; else -> 1200 },
                        when (intent.direction) { "left" -> 180; "right" -> 900; else -> 540 },
                        when (intent.direction) { "up" -> 1850; "down" -> 550; else -> 1200 },
                        260L
                    )
                    return OfflineMatch(if (ok) "Done." else "Scroll failed.", listOf(ToolActionRecord("scroll_screen", "Scroll ${intent.direction}", ok, "Shizuku scroll")))
                }
                a11yOffResult("Scroll ${intent.direction.replaceFirstChar { it.uppercase() }}")
            }
            is ParsedIntent.GlobalAction -> {
                if (a11y == null) return a11yOffResult(intent.label)
                val j = a11y.doGlobalAction(intent.action)
                OfflineMatch("${intent.label}.", listOf(ToolActionRecord("global_action", intent.label, j.optBoolean("ok"), j.optString("message"))))
            }
            ParsedIntent.Like -> {
                if (a11y == null) return a11yOffResult("Like")
                val j = a11y.doubleTapAtPercent(50, 48)
                OfflineMatch("Liked.", listOf(ToolActionRecord("double_tap_screen", "Like", j.optBoolean("ok"), j.optString("message"))))
            }
            is ParsedIntent.Tap -> {
                if (a11y == null) return a11yOffResult("Tap ${intent.target}")
                val j = a11y.tapElement(null, intent.target)
                if (j.optBoolean("ok")) {
                    OfflineMatch("Done.", listOf(ToolActionRecord("tap_element", "Tap ${intent.target}", true, j.optString("message"))))
                } else null
            }
            is ParsedIntent.Flashlight -> {
                val res = executor.execute("set_flashlight", JSONObject().put("enabled", intent.enabled))
                val reply = if (res.ok) (if (intent.enabled) "Flashlight on." else "Flashlight off.") else res.message
                OfflineMatch(reply, listOf(res.toActionRecord()))
            }
            is ParsedIntent.Brightness -> {
                val res = executor.execute("set_brightness", JSONObject().put("level", intent.level))
                OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
            ParsedIntent.ReadNotifications -> {
                val res = executor.execute("read_notifications", JSONObject())
                OfflineMatch(res.message, listOf(res.toActionRecord()), speakReply = true)
            }
            ParsedIntent.DeviceStatus -> {
                val res = executor.execute("get_device_status", JSONObject())
                OfflineMatch(res.message, listOf(res.toActionRecord()), speakReply = true)
            }
            is ParsedIntent.Volume -> {
                val args = JSONObject().put("stream", intent.stream).put("action", intent.action)
                if (intent.level != null) args.put("level", intent.level)
                val res = executor.execute("set_volume", args)
                OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
            ParsedIntent.PlayCurrentYouTube -> {
                if (a11y != null && a11y.isYouTubeForeground()) {
                    val j = a11y.tapFirstYouTubeVideo()
                    OfflineMatch("Playing.", listOf(ToolActionRecord("tap_element", "Play Video", j.optBoolean("ok"), j.optString("message"))))
                } else null
            }
            is ParsedIntent.MediaControl -> {
                val res = executor.execute("media_control", JSONObject().put("action", intent.action))
                OfflineMatch(intent.action.replaceFirstChar { it.uppercase() } + ".", listOf(res.toActionRecord()))
            }
            is ParsedIntent.SettingsPanel -> {
                val res = executor.execute("open_settings_panel", JSONObject().put("panel", intent.panel))
                if ((intent.panel == "internet" || intent.panel == "wifi") && a11y != null && intent.turnOn) {
                    kotlinx.coroutines.delay(550L)
                    a11y.tapFirstMatchingSync(listOf("Mobile data", "Wi-Fi", "Turn on", "Off"))
                }
                OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
            is ParsedIntent.Alarm -> {
                val res = executor.execute("set_alarm", JSONObject().put("hour", intent.hour).put("minute", intent.minute))
                OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
            is ParsedIntent.Timer -> {
                val res = executor.execute("set_timer", JSONObject().put("seconds", intent.seconds))
                OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
            is ParsedIntent.Maps -> {
                val res = executor.execute("open_map_navigation", JSONObject().put("place", intent.place).put("navigate", intent.navigate))
                OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
            is ParsedIntent.Website -> {
                val res = executor.execute("open_website", JSONObject().put("url", intent.url))
                OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
            is ParsedIntent.YouTubeSearch -> {
                val res = executor.execute("web_search", JSONObject().put("query", intent.query).put("target", "youtube"))
                if (res.ok && intent.autoPlay && a11y != null) {
                    kotlinx.coroutines.delay(1450L)
                    a11y.tapFirstYouTubeVideo()
                }
                OfflineMatch("Playing '${intent.query}'.", listOf(res.toActionRecord()))
            }
            is ParsedIntent.GoogleSearch -> {
                val res = executor.execute("web_search", JSONObject().put("query", intent.query).put("target", "google"))
                OfflineMatch("Google pe '${intent.query}'.", listOf(res.toActionRecord()))
            }
            is ParsedIntent.InAppSearch -> {
                if (a11y == null) return a11yOffResult("Search ${intent.query}")
                val j = a11y.inAppSearch(intent.query)
                val ok = j.optBoolean("ok")
                OfflineMatch(
                    if (ok) "Searching '${intent.query}'." else j.optString("message"),
                    listOf(ToolActionRecord("in_app_search", "Search: ${intent.query}", ok, j.optString("message")))
                )
            }
            is ParsedIntent.OpenApp -> {
                val res = executor.execute("open_app", JSONObject().put("app_name", intent.appName))
                if (res.ok) OfflineMatch(res.message, listOf(res.toActionRecord())) else null
            }
            is ParsedIntent.SaveNote -> {
                val res = executor.execute("save_note", JSONObject().put("text", intent.text))
                OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
            is ParsedIntent.Calculate -> {
                val res = executor.execute("calculate", JSONObject().put("expression", intent.expression))
                if (res.ok) OfflineMatch(res.message, listOf(res.toActionRecord()), speakReply = true) else null
            }
            is ParsedIntent.DirectCall -> {
                val res = executor.execute("make_call", JSONObject().put("phone_number", intent.number))
                OfflineMatch(res.message, listOf(res.toActionRecord()))
            }
        }
    }

    private fun String.containsAny(vararg keywords: String): Boolean =
        keywords.any { this.contains(it) }
}
