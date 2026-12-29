package com.vaani.assistant

import com.vaani.assistant.data.model.AiProvider
import com.vaani.assistant.tools.OfflineCommandRouter
import com.vaani.assistant.tools.ParsedIntent
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoScrollAndModelUpgradeTest {

    @Test
    fun openRouterDefault_usesFreePhoneDriverModel() {
        assertEquals("nvidia/nemotron-3.5-super-vl:free", AiProvider.OPENROUTER.defaultModel)
    }

    @Test
    fun groqDefault_usesActiveModelAndCompactToolsAreSmaller() {
        assertEquals("openai/gpt-oss-120b", AiProvider.GROQ.defaultModel)
        val fullLen = com.vaani.assistant.tools.ToolRegistry.toOpenAiToolsArray(compact = false).toString().length
        val compactLen = com.vaani.assistant.tools.ToolRegistry.toOpenAiToolsArray(compact = true).toString().length
        org.junit.Assert.assertTrue("Compact Groq tools should be much smaller ($compactLen vs $fullLen)", compactLen < fullLen / 2)
    }

    @Test
    fun autoScroll_parsesStartAndStopInEnglishHinglishHindi() {
        assertEquals(ParsedIntent.AutoScroll("down"), OfflineCommandRouter.parseIntent("auto scroll"))
        assertEquals(ParsedIntent.AutoScroll("down"), OfflineCommandRouter.parseIntent("dheere dheere scroll karo"))
        assertEquals(ParsedIntent.AutoScroll("down"), OfflineCommandRouter.parseIntent("scroll down karte raho"))
        assertEquals(ParsedIntent.AutoScroll("up"), OfflineCommandRouter.parseIntent("upar auto scroll karo"))
        assertEquals(ParsedIntent.AutoScroll("down"), OfflineCommandRouter.parseIntent("धीरे धीरे स्क्रॉल करो"))

        assertEquals(ParsedIntent.StopAutoScroll, OfflineCommandRouter.parseIntent("ruko"))
        assertEquals(ParsedIntent.StopAutoScroll, OfflineCommandRouter.parseIntent("ruk jao"))
        assertEquals(ParsedIntent.StopAutoScroll, OfflineCommandRouter.parseIntent("stop scrolling"))
        assertEquals(ParsedIntent.StopAutoScroll, OfflineCommandRouter.parseIntent("scroll roko"))
        assertEquals(ParsedIntent.StopAutoScroll, OfflineCommandRouter.parseIntent("रुको"))
    }

    @Test
    fun singleScroll_remainsDistinctFromAutoScroll() {
        assertEquals(ParsedIntent.Scroll("down"), OfflineCommandRouter.parseIntent("scroll down"))
        assertEquals(ParsedIntent.Scroll("up"), OfflineCommandRouter.parseIntent("scroll up"))
    }

    @Test
    fun hindiHomeAndBackNavigation_routeOfflineZeroApi() {
        assertEquals(ParsedIntent.GlobalAction("home", "Home"), OfflineCommandRouter.parseIntent("होम स्क्रीन पर जाओ"))
        assertEquals(ParsedIntent.GlobalAction("home", "Home"), OfflineCommandRouter.parseIntent("होम पर जाओ"))
        assertEquals(ParsedIntent.GlobalAction("home", "Home"), OfflineCommandRouter.parseIntent("home screen par jao"))
        assertEquals(ParsedIntent.GlobalAction("home", "Home"), OfflineCommandRouter.parseIntent("home pe jao"))
        assertEquals(ParsedIntent.GlobalAction("back", "Back"), OfflineCommandRouter.parseIntent("वापस चले जाओ"))
        assertEquals(ParsedIntent.GlobalAction("screenshot", "Screenshot"), OfflineCommandRouter.parseIntent("स्क्रीनशॉट लो"))
        assertEquals(null, OfflineCommandRouter.parseIntent("home screen par wallpaper badlo"))
    }
}
