package com.vaani.assistant.accessibility

import org.json.JSONArray
import org.json.JSONObject

/**
 * Compact screen delta compressor to avoid re-sending unchanged UI trees every step.
 * Cuts token usage heavily on multi-step phone tasks (critical for Groq free-tier TPM caps).
 */
object ScreenDelta {

    data class ElementSig(
        val id: Int,
        val signature: String,
        val json: JSONObject
    )

    private fun elementKey(el: JSONObject): String {
        val text = el.optString("text")
        val desc = el.optString("desc")
        val hint = el.optString("hint")
        val state = el.optString("state")
        val cx = el.optInt("cx_pct") / 4
        val cy = el.optInt("cy_pct") / 4
        return "$text|$desc|$hint|$state@$cx,$cy"
    }

    /**
     * Compares [currentScreen] (standard `readScreenJson()` output) against [previousScreen].
     * If package changed or delta would be nearly as large as full screen, returns full compact screen.
     */
    fun compact(
        currentScreen: JSONObject,
        previousScreen: JSONObject?,
        maxElements: Int = 48
    ): JSONObject {
        val curPkg = currentScreen.optString("package")
        val curEls = currentScreen.optJSONArray("elements") ?: JSONArray()
        val prevPkg = previousScreen?.optString("package").orEmpty()

        val prevKeys = mutableSetOf<String>()
        if (previousScreen != null && curPkg.isNotBlank() && curPkg == prevPkg) {
            val prevEls = previousScreen.optJSONArray("elements") ?: JSONArray()
            for (i in 0 until prevEls.length()) {
                val el = prevEls.optJSONObject(i) ?: continue
                prevKeys.add(elementKey(el))
            }
        }

        // First read in an app → return compact full list
        if (prevKeys.isEmpty()) {
            val trimmed = JSONArray()
            val limit = curEls.length().coerceAtMost(maxElements)
            for (i in 0 until limit) {
                curEls.optJSONObject(i)?.let { trimmed.put(trimElement(it)) }
            }
            return JSONObject()
                .put("ok", currentScreen.optBoolean("ok", true))
                .put("package", curPkg)
                .put("mode", "full")
                .put("element_count", trimmed.length())
                .put("elements", trimmed)
                .put("has_more_below", curEls.length() > limit)
                .put("message", currentScreen.optString("message"))
        }

        val added = JSONArray()
        val curKeys = mutableSetOf<String>()
        var unchanged = 0
        for (i in 0 until curEls.length()) {
            val el = curEls.optJSONObject(i) ?: continue
            val k = elementKey(el)
            curKeys.add(k)
            if (k in prevKeys) {
                unchanged++
            } else if (added.length() < maxElements) {
                added.put(trimElement(el))
            }
        }

        var removedCount = 0
        for (k in prevKeys) {
            if (k !in curKeys) removedCount++
        }

        // If mostly unchanged → send tiny delta!
        if (added.length() == 0 && removedCount == 0) {
            return JSONObject()
                .put("ok", true)
                .put("package", curPkg)
                .put("mode", "unchanged")
                .put("unchanged_count", unchanged)
                .put("message", "Screen unchanged ($unchanged elements).")
        }

        if (added.length() <= maxOf(10, curEls.length() / 2)) {
            return JSONObject()
                .put("ok", true)
                .put("package", curPkg)
                .put("mode", "delta")
                .put("unchanged_count", unchanged)
                .put("removed_count", removedCount)
                .put("changed_or_new", added)
                .put("message", "${added.length()} new/changed, $removedCount removed, $unchanged unchanged in $curPkg.")
        }

        // Major transition → send full compact snapshot
        val trimmed = JSONArray()
        val limit = curEls.length().coerceAtMost(maxElements)
        for (i in 0 until limit) {
            curEls.optJSONObject(i)?.let { trimmed.put(trimElement(it)) }
        }
        return JSONObject()
            .put("ok", true)
            .put("package", curPkg)
            .put("mode", "full")
            .put("element_count", trimmed.length())
            .put("elements", trimmed)
            .put("message", "Screen changed: ${trimmed.length()} element(s) in $curPkg.")
    }

    private fun trimElement(el: JSONObject): JSONObject {
        val copy = JSONObject()
        copy.put("id", el.optInt("id"))
        copy.put("cx_pct", el.optInt("cx_pct"))
        copy.put("cy_pct", el.optInt("cy_pct"))
        el.optString("text").takeIf { it.isNotBlank() }?.let { copy.put("text", it.take(56)) }
        el.optString("desc").takeIf { it.isNotBlank() }?.let { copy.put("desc", it.take(56)) }
        el.optString("hint").takeIf { it.isNotBlank() }?.let { copy.put("hint", it.take(36)) }
        el.optString("state").takeIf { it.isNotBlank() }?.let { copy.put("state", it.take(28)) }
        el.optString("res_id").takeIf { it.isNotBlank() }?.let { copy.put("res_id", it.take(32)) }
        if (el.optBoolean("overlapped")) copy.put("overlapped", true)
        if (el.optBoolean("editable")) copy.put("editable", true)
        if (el.optBoolean("clickable")) copy.put("clickable", true)
        if (el.optBoolean("scrollable")) copy.put("scrollable", true)
        if (el.has("checked")) copy.put("checked", el.optBoolean("checked"))
        return copy
    }
}
