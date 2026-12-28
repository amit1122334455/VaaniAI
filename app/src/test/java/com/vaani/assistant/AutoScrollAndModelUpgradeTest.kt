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
}
