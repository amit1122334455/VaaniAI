package com.vaani.assistant.data.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * Context & observation scrubber modeled on Google ARTEMIS's ScrubEdgeCompressor (Apache-2.0).
 *
 * Enforces two scrub edges before each LLM turn without breaking provider role/tool invariants:
 *  1. UI-list edge (depth 1): removes old `elements` / `changed_or_new` arrays as soon as a newer
 *     screen snapshot exists, preventing the model from picking stale `[id]` numbers.
 *  2. Screenshot edge (depth K): replaces older base64 JPEG images with a 1-line text summary,
 *     dramatically cutting token usage and HTTP 429 rate-limits on multi-step phone tasks.
 */
object ObservationScrubber {

    const val IMAGE_SCRUBBED_NOTE =
        "[Historical screenshot scrubbed to save context; rely on your earlier observation or call look_at_screen for a fresh frame.]"
    const val UI_SCRUBBED_NOTE =
        "[Old UI element IDs removed — never reuse old node IDs; read latest screen.]"

    /** Scrubs Gemini `contents` array in place. */
    fun scrubGeminiContents(contents: JSONArray, keepScreenshots: Int = 2, keepUiLists: Int = 1) {
        val uiSlots = mutableListOf<JSONObject>()
        val imgLocations = mutableListOf<Pair<JSONArray, Int>>()

        for (i in 0 until contents.length()) {
            val turn = contents.optJSONObject(i) ?: continue
            val parts = turn.optJSONArray("parts") ?: continue
            for (j in 0 until parts.length()) {
                val part = parts.optJSONObject(j) ?: continue
                if (part.has("inlineData")) {
                    val mime = part.optJSONObject("inlineData")?.optString("mimeType").orEmpty()
                    if (mime.startsWith("image/")) imgLocations.add(parts to j)
                } else if (part.has("functionResponse")) {
                    val resp = part.optJSONObject("functionResponse")?.optJSONObject("response") ?: continue
                    if (hasHeavyUiPayload(resp)) uiSlots.add(resp)
                }
            }
        }

        val uiToScrub = (uiSlots.size - keepUiLists.coerceAtLeast(1)).coerceAtLeast(0)
        for (idx in 0 until uiToScrub) scrubUiObject(uiSlots[idx])

        val imgsToScrub = (imgLocations.size - keepScreenshots.coerceAtLeast(1)).coerceAtLeast(0)
        for (idx in 0 until imgsToScrub) {
            val (parts, partIdx) = imgLocations[idx]
            parts.put(partIdx, JSONObject().put("text", IMAGE_SCRUBBED_NOTE))
        }
    }

    /** Scrubs Anthropic `messages` array in place. */
    fun scrubAnthropicMessages(messages: JSONArray, keepScreenshots: Int = 2, keepUiLists: Int = 1) {
        val uiSlots = mutableListOf<Triple<JSONObject, String, JSONObject>>() // (toolResultObj, key, parsed)
        val imgSlots = mutableListOf<Pair<JSONArray, Int>>()

        for (i in 0 until messages.length()) {
            val msg = messages.optJSONObject(i) ?: continue
            val content = msg.opt("content")
            if (content !is JSONArray) continue
            for (j in 0 until content.length()) {
                val block = content.optJSONObject(j) ?: continue
                if (block.optString("type") != "tool_result") continue
                val inner = block.opt("content")
                when (inner) {
                    is String -> parseHeavyJson(inner)?.let { uiSlots.add(Triple(block, "string", it)) }
                    is JSONArray -> {
                        for (k in 0 until inner.length()) {
                            val sub = inner.optJSONObject(k) ?: continue
                            when (sub.optString("type")) {
                                "image" -> imgSlots.add(inner to k)
                                "text" -> parseHeavyJson(sub.optString("text"))?.let { uiSlots.add(Triple(sub, "text", it)) }
                            }
                        }
                    }
                }
            }
        }

        val uiToScrub = (uiSlots.size - keepUiLists.coerceAtLeast(1)).coerceAtLeast(0)
        for (idx in 0 until uiToScrub) {
            val (holder, mode, parsed) = uiSlots[idx]
            scrubUiObject(parsed)
            if (mode == "string") holder.put("content", parsed.toString())
            else holder.put("text", parsed.toString())
        }

        val imgsToScrub = (imgSlots.size - keepScreenshots.coerceAtLeast(1)).coerceAtLeast(0)
        for (idx in 0 until imgsToScrub) {
            val (arr, arrIdx) = imgSlots[idx]
            arr.put(arrIdx, JSONObject().put("type", "text").put("text", IMAGE_SCRUBBED_NOTE))
        }
    }

    /** Scrubs OpenAI-compatible (Groq / OpenRouter / OpenAI / DeepSeek) `messages` array in place. */
    fun scrubOpenAiMessages(messages: JSONArray, keepScreenshots: Int = 2, keepUiLists: Int = 1) {
        val uiSlots = mutableListOf<Pair<JSONObject, JSONObject>>() // (msgObj, parsedPayload)
        val imgSlots = mutableListOf<Pair<JSONArray, Int>>()

        for (i in 0 until messages.length()) {
            val msg = messages.optJSONObject(i) ?: continue
            val role = msg.optString("role")
            if (role == "tool") {
                parseHeavyJson(msg.optString("content"))?.let { uiSlots.add(msg to it) }
            } else if (role == "user") {
                val content = msg.opt("content")
                if (content is JSONArray) {
                    for (j in 0 until content.length()) {
                        val part = content.optJSONObject(j) ?: continue
                        if (part.optString("type") == "image_url") {
                            imgSlots.add(content to j)
                        }
                    }
                }
            }
        }

        val uiToScrub = (uiSlots.size - keepUiLists.coerceAtLeast(1)).coerceAtLeast(0)
        for (idx in 0 until uiToScrub) {
            val (msg, parsed) = uiSlots[idx]
            scrubUiObject(parsed)
            msg.put("content", parsed.toString())
        }

        val imgsToScrub = (imgSlots.size - keepScreenshots.coerceAtLeast(1)).coerceAtLeast(0)
        for (idx in 0 until imgsToScrub) {
            val (arr, arrIdx) = imgSlots[idx]
            arr.put(arrIdx, JSONObject().put("type", "text").put("text", IMAGE_SCRUBBED_NOTE))
        }
    }

    private fun parseHeavyJson(raw: String): JSONObject? {
        if (raw.length < 40 || !raw.startsWith("{")) return null
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        return obj.takeIf { hasHeavyUiPayload(it) }
    }

    private fun hasHeavyUiPayload(obj: JSONObject): Boolean {
        if (obj.optBoolean("ui_scrubbed", false)) return false
        if ((obj.optJSONArray("elements")?.length() ?: 0) > 0) return true
        if ((obj.optJSONArray("changed_or_new")?.length() ?: 0) > 0) return true
        val nested = obj.optJSONObject("screen") ?: return false
        if (nested.optBoolean("ui_scrubbed", false)) return false
        return (nested.optJSONArray("elements")?.length() ?: 0) > 0 ||
            (nested.optJSONArray("changed_or_new")?.length() ?: 0) > 0
    }

    private fun scrubUiObject(obj: JSONObject) {
        val nested = obj.optJSONObject("screen")
        val target = if (nested != null && (nested.has("elements") || nested.has("changed_or_new"))) nested else obj
        val count = target.optJSONArray("elements")?.length()
            ?: target.optJSONArray("changed_or_new")?.length()
            ?: 0
        val pkg = target.optString("package")
        target.remove("elements")
        target.remove("changed_or_new")
        target.put("ui_scrubbed", true)
        target.put("old_element_count", count)
        target.put(
            "message",
            if (pkg.isNotBlank()) "[$pkg: $count old items] $UI_SCRUBBED_NOTE"
            else "[$count old items] $UI_SCRUBBED_NOTE"
        )
    }
}
