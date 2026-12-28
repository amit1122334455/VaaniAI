package com.vaani.assistant

import com.vaani.assistant.tools.OfflineCommandRouter
import com.vaani.assistant.tools.ParsedIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineCommandRouterTest {

    @Test
    fun notificationPanelPrioritizedOverScrollUp() {
        assertEquals(ParsedIntent.NotificationPanel, OfflineCommandRouter.parseIntent("upar wala notification panel kholo"))
        assertEquals(ParsedIntent.NotificationPanel, OfflineCommandRouter.parseIntent("uper wala notification panel"))
        assertEquals(ParsedIntent.NotificationPanel, OfflineCommandRouter.parseIntent("notification niche karo"))
        assertEquals(ParsedIntent.NotificationPanel, OfflineCommandRouter.parseIntent("status bar kholo"))
        assertEquals(ParsedIntent.NotificationPanel, OfflineCommandRouter.parseIntent("ऊपर वाला पैनल खोलो"))
        assertEquals(ParsedIntent.QuickSettings, OfflineCommandRouter.parseIntent("quick settings kholo"))
    }

    @Test
    fun callAnswerAndEndPreserveDoFiller() {
        assertEquals(ParsedIntent.AnswerCall, OfflineCommandRouter.parseIntent("call utha"))
        assertEquals(ParsedIntent.AnswerCall, OfflineCommandRouter.parseIntent("call utha do"))
        assertEquals(ParsedIntent.AnswerCall, OfflineCommandRouter.parseIntent("phone uthao"))
        assertEquals(ParsedIntent.AnswerCall, OfflineCommandRouter.parseIntent("कॉल उठाओ"))
        assertEquals(ParsedIntent.EndCall, OfflineCommandRouter.parseIntent("kaat do"))
        assertEquals(ParsedIntent.EndCall, OfflineCommandRouter.parseIntent("call kaat do"))
        assertEquals(ParsedIntent.EndCall, OfflineCommandRouter.parseIntent("call kaat"))
        assertEquals(ParsedIntent.EndCall, OfflineCommandRouter.parseIntent("phone kat do"))
        assertEquals(ParsedIntent.EndCall, OfflineCommandRouter.parseIntent("cut call"))
        assertEquals(ParsedIntent.EndCall, OfflineCommandRouter.parseIntent("कॉल काट दो"))
    }

    @Test
    fun scrollAndSwipeAllFourDirectionsWorkInEnglishHinglishHindi() {
        assertEquals(ParsedIntent.Scroll("down"), OfflineCommandRouter.parseIntent("scroll down"))
        assertEquals(ParsedIntent.Scroll("down"), OfflineCommandRouter.parseIntent("niche scroll karo"))
        assertEquals(ParsedIntent.Scroll("down"), OfflineCommandRouter.parseIntent("next reel"))
        assertEquals(ParsedIntent.Scroll("up"), OfflineCommandRouter.parseIntent("scroll up"))
        assertEquals(ParsedIntent.Scroll("up"), OfflineCommandRouter.parseIntent("upar jao"))
        assertEquals(ParsedIntent.Scroll("up"), OfflineCommandRouter.parseIntent("ऊपर स्क्रॉल"))
        assertEquals(ParsedIntent.Scroll("left"), OfflineCommandRouter.parseIntent("scroll left"))
        assertEquals(ParsedIntent.Scroll("left"), OfflineCommandRouter.parseIntent("scrol left"))
        assertEquals(ParsedIntent.Scroll("left"), OfflineCommandRouter.parseIntent("स्क्रॉल लेफ्ट"))
        assertEquals(ParsedIntent.Scroll("right"), OfflineCommandRouter.parseIntent("scroll right"))
        assertEquals(ParsedIntent.Scroll("right"), OfflineCommandRouter.parseIntent("राइट स्क्रॉल"))
        assertEquals(ParsedIntent.Swipe("left"), OfflineCommandRouter.parseIntent("swipe left"))
        assertEquals(ParsedIntent.Swipe("right"), OfflineCommandRouter.parseIntent("swipe right"))
        assertEquals(ParsedIntent.Swipe("up"), OfflineCommandRouter.parseIntent("swipe up"))
        assertEquals(ParsedIntent.Swipe("down"), OfflineCommandRouter.parseIntent("swipe down"))
    }

    @Test
    fun everydayAppMediaAndUtilityCommandsParseCleanly() {
        assertEquals(ParsedIntent.OpenApp("instagram"), OfflineCommandRouter.parseIntent("insta kholo"))
        assertEquals(ParsedIntent.OpenApp("whatsapp"), OfflineCommandRouter.parseIntent("व्हाट्सएप खोलो"))
        val yt = OfflineCommandRouter.parseIntent("youtube pe kesariya chalao")
        assertTrue(yt is ParsedIntent.YouTubeSearch && yt.query == "kesariya" && yt.autoPlay)
        val vol = OfflineCommandRouter.parseIntent("volume 70")
        assertEquals(ParsedIntent.Volume("music", "set", 70), vol)
        assertEquals(ParsedIntent.Flashlight(true), OfflineCommandRouter.parseIntent("torch on karo"))
        assertEquals(ParsedIntent.Flashlight(false), OfflineCommandRouter.parseIntent("flashlight band"))
        assertEquals(ParsedIntent.Calculate("12*5"), OfflineCommandRouter.parseIntent("calculate 12*5"))
        assertEquals(ParsedIntent.PlayCurrentYouTube, OfflineCommandRouter.parseIntent("isko play karo"))
    }

    @Test
    fun multiStepHindiSentencesDoNotGetMangledIntoSearchQueries() {
        // Exact bug caught in 6m36s screen recording at 05:12 & 05:32!
        assertEquals(null, OfflineCommandRouter.parseIntent("यूट्यूब खोलो और यूट्यूब के सर्च बार में जाओ और वहां लिखो kesariya"))
        assertEquals(null, OfflineCommandRouter.parseIntent("youtube kholo aur search bar mein jao"))
        assertEquals(null, OfflineCommandRouter.parseIntent("google kholo aur weather search karo"))
    }

    @Test
    fun inAppSearchParsesDirectlyWithoutLlm() {
        assertEquals(ParsedIntent.InAppSearch("wireless earbuds"), OfflineCommandRouter.parseIntent("search wireless earbuds"))
        assertEquals(ParsedIntent.InAppSearch("running shoes"), OfflineCommandRouter.parseIntent("running shoes search karo"))
        assertEquals(ParsedIntent.InAppSearch("जूते"), OfflineCommandRouter.parseIntent("जूते खोजो"))
    }
}
