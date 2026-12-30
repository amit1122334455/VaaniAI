package com.vaani.assistant

import com.vaani.assistant.accessibility.ActionSafetyNet
import com.vaani.assistant.accessibility.ActionSafetyNet.Bounds
import com.vaani.assistant.accessibility.ActionSafetyNet.SafetyCategory
import com.vaani.assistant.accessibility.ActionSafetyNet.SafetyTarget
import com.vaani.assistant.accessibility.ActionSafetyNet.UiCandidate
import com.vaani.assistant.data.ai.ObservationScrubber
import com.vaani.assistant.data.ai.StagnationTracker
import com.vaani.assistant.data.model.PhoneEngineMode
import com.vaani.assistant.tools.ToolRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtemisEngineV193Test {

    @Test
    fun safetyNetPassesExactMatchAndHealsSmallShift() {
        val target = SafetyTarget(
            resourceId = "com.app:id/send_btn",
            text = "Send (2)",
            bounds = Bounds(800, 1800, 980, 1920),
            origCenterX = 890,
            origCenterY = 1860
        )
        val live = listOf(
            UiCandidate(
                resourceId = "com.app:id/send_btn",
                text = "Send",
                bounds = Bounds(800, 1880, 980, 2000),
                clickable = true
            )
        )
        val verdict = ActionSafetyNet.validate(target, live, 1080, 2400)
        assertTrue(verdict.passed)
        assertEquals(SafetyCategory.NONE, verdict.category)
        assertEquals(890, verdict.healedCenterX)
        assertEquals(1940, verdict.healedCenterY)
    }

    @Test
    fun safetyNetDetectsPopupOccupyingTargetAndIgnoresFullscreenRoot() {
        val target = SafetyTarget(
            resourceId = "com.app:id/play_btn",
            text = "Play",
            bounds = Bounds(400, 900, 680, 1040),
            origCenterX = 540,
            origCenterY = 970
        )
        val liveWithPopup = listOf(
            UiCandidate(resourceId = "android:id/content", bounds = Bounds(0, 0, 1080, 2400), clickable = false),
            UiCandidate(
                resourceId = "com.app:id/update_dialog",
                text = "Update Now",
                bounds = Bounds(200, 800, 880, 1180),
                clickable = true
            )
        )
        val verdict = ActionSafetyNet.validate(target, liveWithPopup, 1080, 2400)
        assertFalse(verdict.passed)
        assertEquals(SafetyCategory.TARGET_OCCUPIED, verdict.category)
        assertEquals("Update Now", verdict.occupantDesc)
    }

    @Test
    fun safetyNetClassifiesMissingAndSizeMismatchProperly() {
        val target = SafetyTarget(
            resourceId = "",
            text = "Subscribe",
            bounds = Bounds(100, 500, 260, 580),
            origCenterX = 180,
            origCenterY = 540
        )
        val giantContainerOnly = listOf(
            UiCandidate(
                resourceId = "com.app:id/feed_card",
                text = "Subscribe to channel video card",
                bounds = Bounds(0, 200, 1080, 1400),
                clickable = true
            )
        )
        val verdict = ActionSafetyNet.validate(target, giantContainerOnly, 1080, 2400)
        assertFalse(verdict.passed)
        assertEquals(SafetyCategory.TARGET_DISAPPEARED, verdict.category)
    }

    @Test
    fun overlapWarningsFlagOccludedSiblingButNotParentChild() {
        val candidates = listOf(
            UiCandidate(text = "ParentRow", bounds = Bounds(0, 400, 1080, 600), clickable = true),
            UiCandidate(text = "ChildLabel", bounds = Bounds(40, 460, 300, 540), clickable = false),
            UiCandidate(text = "FloatingBanner", bounds = Bounds(300, 420, 780, 580), clickable = true)
        )
        val overlapped = ActionSafetyNet.computeOverlappedIndices(candidates, 1080, 2400)
        // ParentRow center (540,500) is covered by FloatingBanner; ChildLabel is NOT covered by ParentRow
        assertTrue(overlapped.contains(0))
        assertFalse(overlapped.contains(1))
        assertFalse(overlapped.contains(2))
    }

    @Test
    fun stagnationTrackerCountsIncidentsAndDetectsNoOpRepeats() {
        val tracker = StagnationTracker(repeatLimit = 2)
        val args = JSONObject().put("target_text", "Next")

        val firstFail = tracker.record(
            stepNumber = 1,
            toolName = "tap_element",
            args = args,
            ok = false,
            verified = false,
            category = "target_occupied",
            reason = "Blocked by Ad",
            screenSig = "sigA",
            evidence = mapOf("occupant" to "Ad")
        )
        assertNotNull(firstFail)
        assertTrue(firstFail!!.contains("INCIDENT #1"))
        assertEquals(1, tracker.consecutiveFailures)

        val secondNoOp = tracker.record(
            stepNumber = 2,
            toolName = "tap_element",
            args = args,
            ok = true,
            verified = false,
            category = "none",
            reason = "no_visible_change",
            screenSig = "sigA"
        )
        assertEquals(0, tracker.consecutiveFailures)
        assertNotNull(secondNoOp)
        assertTrue(secondNoOp!!.contains("STAGNATION GUARD"))

        val recovered = tracker.record(
            stepNumber = 3,
            toolName = "scroll_screen",
            args = JSONObject().put("direction", "down"),
            ok = true,
            verified = true,
            category = "none",
            reason = "scrolled",
            screenSig = "sigB"
        )
        assertNull(recovered)
    }

    @Test
    fun observationScrubberStripsOldUiIdsAndOldScreenshotsForAllProviders() {
        // 1. Gemini
        val gContents = JSONArray()
            .put(JSONObject().put("role", "user").put("parts", JSONArray()
                .put(JSONObject().put("functionResponse", JSONObject().put("name", "read_screen")
                    .put("response", JSONObject().put("package", "com.yt").put("elements", JSONArray().put(JSONObject().put("id", 1))))))
                .put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", "OLDIMG")))))
            .put(JSONObject().put("role", "user").put("parts", JSONArray()
                .put(JSONObject().put("functionResponse", JSONObject().put("name", "read_screen")
                    .put("response", JSONObject().put("package", "com.yt").put("elements", JSONArray().put(JSONObject().put("id", 9))))))
                .put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", "NEWIMG")))))

        ObservationScrubber.scrubGeminiContents(gContents, keepScreenshots = 1, keepUiLists = 1)
        val oldGResp = gContents.getJSONObject(0).getJSONArray("parts").getJSONObject(0)
            .getJSONObject("functionResponse").getJSONObject("response")
        assertTrue(oldGResp.getBoolean("ui_scrubbed"))
        assertFalse(oldGResp.has("elements"))
        assertTrue(gContents.getJSONObject(0).getJSONArray("parts").getJSONObject(1).has("text"))
        val newGResp = gContents.getJSONObject(1).getJSONArray("parts").getJSONObject(0)
            .getJSONObject("functionResponse").getJSONObject("response")
        assertEquals(1, newGResp.getJSONArray("elements").length())
        assertEquals("NEWIMG", gContents.getJSONObject(1).getJSONArray("parts").getJSONObject(1)
            .getJSONObject("inlineData").getString("data"))

        // 2. OpenAI / Groq / OpenRouter
        val oldScreen = JSONObject().put("package", "com.wa").put("elements", JSONArray().put(JSONObject().put("id", 1)).put(JSONObject().put("id", 2)))
        val newScreen = JSONObject().put("package", "com.wa").put("elements", JSONArray().put(JSONObject().put("id", 3)))
        val oMsgs = JSONArray()
            .put(JSONObject().put("role", "tool").put("content", oldScreen.toString()))
            .put(JSONObject().put("role", "user").put("content", JSONArray()
                .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,OLD")))))
            .put(JSONObject().put("role", "tool").put("content", newScreen.toString()))
            .put(JSONObject().put("role", "user").put("content", JSONArray()
                .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,NEW")))))
        ObservationScrubber.scrubOpenAiMessages(oMsgs, keepScreenshots = 1, keepUiLists = 1)
        assertTrue(JSONObject(oMsgs.getJSONObject(0).getString("content")).getBoolean("ui_scrubbed"))
        assertFalse(JSONObject(oMsgs.getJSONObject(2).getString("content")).has("ui_scrubbed"))
        assertEquals("text", oMsgs.getJSONObject(1).getJSONArray("content").getJSONObject(0).getString("type"))
        assertEquals("image_url", oMsgs.getJSONObject(3).getJSONArray("content").getJSONObject(0).getString("type"))

        // 3. Anthropic
        val aMsgs = JSONArray()
            .put(JSONObject().put("role", "user").put("content", JSONArray()
                .put(JSONObject().put("type", "tool_result").put("content", oldScreen.toString()))))
            .put(JSONObject().put("role", "user").put("content", JSONArray()
                .put(JSONObject().put("type", "tool_result").put("content", newScreen.toString()))))
        ObservationScrubber.scrubAnthropicMessages(aMsgs, keepScreenshots = 1, keepUiLists = 1)
        val aOld = aMsgs.getJSONObject(0).getJSONArray("content").getJSONObject(0).getString("content")
        val aNew = aMsgs.getJSONObject(1).getJSONArray("content").getJSONObject(0).getString("content")
        assertTrue(JSONObject(aOld).getBoolean("ui_scrubbed"))
        assertEquals(1, JSONObject(aNew).getJSONArray("elements").length())
    }

    @Test
    fun clickSequenceAndPhoneEngineModesAreRegistered() {
        assertNotNull(ToolRegistry.find("click_sequence"))
        val phoneAct = ToolRegistry.find("phone_act")
        assertNotNull(phoneAct)
        val actEnum = phoneAct!!.customOpenAiSchema!!
            .getJSONObject("properties").getJSONObject("steps")
            .getJSONObject("items").getJSONObject("properties")
            .getJSONObject("act").getJSONArray("enum")
        val acts = (0 until actEnum.length()).map { actEnum.getString(it) }
        assertTrue(acts.contains("tap_xy"))
        assertTrue(acts.contains("click_sequence"))

        assertEquals(PhoneEngineMode.AUTO, PhoneEngineMode.entries.first { it.name == "AUTO" })
        assertTrue(PhoneEngineMode.entries.size == 3)
    }
}
