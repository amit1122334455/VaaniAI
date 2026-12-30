package com.vaani.assistant.tools

import org.json.JSONArray
import org.json.JSONObject

data class ToolParam(
    val name: String,
    val type: String, // "string", "integer", "boolean"
    val description: String,
    val required: Boolean = false,
    val enumValues: List<String>? = null
)

data class ToolSpec(
    val name: String,
    val description: String,
    val params: List<ToolParam> = emptyList(),
    val requiresConfirmation: Boolean = false,
    val customOpenAiSchema: JSONObject? = null,
    val customGeminiSchema: JSONObject? = null
)

object ToolRegistry {

    val allTools: List<ToolSpec> = listOf(
        ToolSpec(
            name = "open_app",
            description = "Launch an installed Android app by name (supports fuzzy matching like 'yt', 'wa', 'insta', 'camera', 'settings').",
            params = listOf(
                ToolParam("app_name", "string", "Name of the app to open, e.g. YouTube, WhatsApp, Camera, Spotify.", required = true)
            )
        ),
        ToolSpec(
            name = "list_installed_apps",
            description = "List installed launchable apps on the user's phone when an app name is ambiguous or not found.",
            params = listOf(
                ToolParam("query", "string", "Optional filter keyword.")
            )
        ),
        ToolSpec(
            name = "set_flashlight",
            description = "Turn the phone flashlight (torch) on or off.",
            params = listOf(
                ToolParam("enabled", "boolean", "true to turn torch ON, false to turn OFF.", required = true)
            )
        ),
        ToolSpec(
            name = "set_volume",
            description = "Set or adjust device volume for a specific stream.",
            params = listOf(
                ToolParam("stream", "string", "Audio stream to control.", required = false, enumValues = listOf("music", "ring", "alarm", "notification")),
                ToolParam("action", "string", "Use 'set' with level 0-100, or 'up'/'down'/'mute'/'max'.", required = true, enumValues = listOf("set", "up", "down", "mute", "max")),
                ToolParam("level", "integer", "Volume percentage from 0 to 100 when action is 'set'.")
            )
        ),
        ToolSpec(
            name = "set_brightness",
            description = "Set screen brightness percentage (0-100). Requires Modify System Settings permission.",
            params = listOf(
                ToolParam("level", "integer", "Brightness level from 5 to 100.", required = true)
            )
        ),
        ToolSpec(
            name = "get_device_status",
            description = "Get live phone status: battery percentage, charging state, current date, time, day of week, volume levels, and flashlight state."
        ),
        ToolSpec(
            name = "set_alarm",
            description = "Create a real alarm in the Clock app.",
            params = listOf(
                ToolParam("hour", "integer", "Hour in 24-hour format (0-23).", required = true),
                ToolParam("minute", "integer", "Minute (0-59).", required = true),
                ToolParam("label", "string", "Optional label for the alarm.")
            )
        ),
        ToolSpec(
            name = "set_timer",
            description = "Start a real countdown timer in the Clock app.",
            params = listOf(
                ToolParam("seconds", "integer", "Duration in seconds.", required = true),
                ToolParam("label", "string", "Optional label for the timer.")
            )
        ),
        ToolSpec(
            name = "lookup_contact",
            description = "Search the user's contacts by name to retrieve phone numbers before calling or messaging.",
            params = listOf(
                ToolParam("name", "string", "Contact name to search for.", required = true)
            )
        ),
        ToolSpec(
            name = "make_call",
            description = "Place a phone call to a phone number or contact name.",
            params = listOf(
                ToolParam("phone_number", "string", "Phone number to call (digits, optional +country code).", required = true),
                ToolParam("contact_name", "string", "Display name of the person being called.")
            ),
            requiresConfirmation = true
        ),
        ToolSpec(
            name = "send_whatsapp_message",
            description = "Open WhatsApp with a pre-filled message to a contact phone number.",
            params = listOf(
                ToolParam("phone_number", "string", "Recipient phone number with country code if possible (10-digit Indian numbers auto-get +91).", required = true),
                ToolParam("message", "string", "Message text to pre-fill.", required = true),
                ToolParam("contact_name", "string", "Display name of the recipient.")
            ),
            requiresConfirmation = true
        ),
        ToolSpec(
            name = "send_sms",
            description = "Open the SMS app with a pre-filled text message.",
            params = listOf(
                ToolParam("phone_number", "string", "Recipient phone number.", required = true),
                ToolParam("message", "string", "SMS message body.", required = true),
                ToolParam("contact_name", "string", "Display name of the recipient.")
            ),
            requiresConfirmation = true
        ),
        ToolSpec(
            name = "media_control",
            description = "Control currently playing music/media.",
            params = listOf(
                ToolParam("action", "string", "Media command.", required = true, enumValues = listOf("play_pause", "next", "previous", "play", "pause"))
            )
        ),
        ToolSpec(
            name = "open_settings_panel",
            description = "Open an Android settings page or quick internet panel.",
            params = listOf(
                ToolParam(
                    "panel",
                    "string",
                    "Settings screen to open.",
                    required = true,
                    enumValues = listOf("wifi", "internet", "bluetooth", "display", "sound", "battery", "accessibility", "assistant", "settings")
                )
            )
        ),
        ToolSpec(
            name = "web_search",
            description = "Search Google, YouTube, or open a URL in the browser.",
            params = listOf(
                ToolParam("query", "string", "Search query or full https:// URL.", required = true),
                ToolParam("target", "string", "Where to open it.", required = false, enumValues = listOf("google", "youtube", "url"))
            )
        ),
        ToolSpec(
            name = "save_note",
            description = "Save a note locally in Bhumika AI.",
            params = listOf(
                ToolParam("text", "string", "Note text to save.", required = true)
            )
        ),
        ToolSpec(
            name = "list_notes",
            description = "List saved notes and reminders from Bhumika AI."
        ),
        ToolSpec(
            name = "delete_note",
            description = "Delete a note matching text or ID.",
            params = listOf(
                ToolParam("query", "string", "Text keyword or note ID to delete.", required = true)
            )
        ),
        ToolSpec(
            name = "create_reminder",
            description = "Schedule a local notification reminder after a delay in minutes.",
            params = listOf(
                ToolParam("text", "string", "Reminder text.", required = true),
                ToolParam("minutes_from_now", "integer", "Minutes from now to fire the notification (minimum 1).", required = true)
            )
        ),
        ToolSpec(
            name = "remember_fact",
            description = "Save an important preference or fact about the user into long-term memory.",
            params = listOf(
                ToolParam("fact", "string", "Short clear fact to remember, e.g. 'User prefers Hinglish replies'.", required = true)
            )
        ),
        ToolSpec(
            name = "copy_to_clipboard",
            description = "Copy text to the Android clipboard.",
            params = listOf(
                ToolParam("text", "string", "Text to copy.", required = true)
            )
        ),
        ToolSpec(
            name = "calculate",
            description = "Safely evaluate a math expression (supports +, -, *, /, %, ^, parentheses).",
            params = listOf(
                ToolParam("expression", "string", "Math expression such as (250 * 18) / 100.", required = true)
            )
        ),

        // ─── Phase 2: Hands-Free Screen Control & Notifications ─────────
        ToolSpec(
            name = "read_screen",
            description = "Read visible UI elements (buttons, text, descriptions, editable fields, coordinates) on the active screen via AccessibilityService. Always call this before tapping or typing inside WhatsApp, Instagram, YouTube, or Settings."
        ),
        ToolSpec(
            name = "tap_element",
            description = "Tap a button, post icon, chat row, or element on screen by node_id (from read_screen) OR text/content_description (e.g. 'Like', 'Comment', 'Send', 'Rahul').",
            params = listOf(
                ToolParam("node_id", "integer", "Element id returned by read_screen."),
                ToolParam("target_text", "string", "Visible text or content description to tap.")
            )
        ),
        ToolSpec(
            name = "double_tap_screen",
            description = "Double-tap the screen at normalized coordinates (defaults to center 50%, 50%). Perfect for liking Instagram posts, Reels, or YouTube Shorts.",
            params = listOf(
                ToolParam("x_pct", "integer", "Horizontal screen percent 5-95 (default 50)."),
                ToolParam("y_pct", "integer", "Vertical screen percent 5-95 (default 48).")
            )
        ),
        ToolSpec(
            name = "type_text",
            description = "Type text into an editable input box on screen (WhatsApp message box, Instagram comment/DM box, search bar). Optionally tap Send/Post after typing.",
            params = listOf(
                ToolParam("text", "string", "Exact text to type.", required = true),
                ToolParam("node_id", "integer", "Optional editable node id from read_screen."),
                ToolParam("field_hint", "string", "Optional hint/label like 'Message', 'Comment', 'Search'."),
                ToolParam("press_send", "boolean", "If true, also taps Send/Post or presses IME Enter after typing.")
            )
        ),
        ToolSpec(
            name = "scroll_screen",
            description = "Scroll or swipe the screen smoothly (great for Instagram feeds, Reels, chats, or long lists).",
            params = listOf(
                ToolParam("direction", "string", "Scroll direction.", required = true, enumValues = listOf("down", "up", "left", "right"))
            )
        ),
        ToolSpec(
            name = "global_action",
            description = "Perform system navigation action hands-free.",
            params = listOf(
                ToolParam("action", "string", "System action.", required = true, enumValues = listOf("back", "home", "recents", "notifications", "quick_settings", "screenshot"))
            )
        ),
        ToolSpec(
            name = "read_notifications",
            description = "Read recent active notifications (WhatsApp, Instagram, SMS, apps) and see which ones support quick reply.",
            params = listOf(
                ToolParam("filter_app", "string", "Optional app name or sender filter.")
            )
        ),
        ToolSpec(
            name = "reply_notification",
            description = "Send a direct inline reply to a notification (WhatsApp, SMS, Telegram, etc.) by sender name or notification key.",
            params = listOf(
                ToolParam("target", "string", "Notification key or sender name.", required = true),
                ToolParam("message", "string", "Reply text to send.", required = true)
            ),
            requiresConfirmation = true
        ),
        ToolSpec(
            name = "instagram_like_post",
            description = "Fast one-step macro: double-tap the center of the current Instagram post or Reel to like it instantly."
        ),
        ToolSpec(
            name = "instagram_next_reel",
            description = "Fast one-step macro: swipe up smoothly to move to the next Instagram Reel or YouTube Short."
        ),
        ToolSpec(
            name = "open_map_navigation",
            description = "Open Google Maps to search a place or start live turn-by-turn navigation (e.g. 'Patna Junction', 'nearest hospital', 'Delhi').",
            params = listOf(
                ToolParam("place", "string", "Place, address, or landmark name to show on map.", required = true),
                ToolParam("navigate", "boolean", "If true, starts turn-by-turn navigation directly. Default false (search/view on map).")
            )
        ),
        ToolSpec(
            name = "open_website",
            description = "Open any website URL directly in the browser (e.g. 'amazon.in', 'https://youtube.com', 'flipkart.com').",
            params = listOf(
                ToolParam("url", "string", "Website domain or full URL to open.", required = true)
            )
        ),
        ToolSpec(
            name = "in_app_search",
            description = "Fast 1-step search inside the currently open app (YouTube, Flipkart, Instagram, Amazon, Chrome, WhatsApp, Settings). Automatically taps the Search icon if needed, types the query, and submits Enter.",
            params = listOf(
                ToolParam("query", "string", "Clean search query text (never include 'kholo' or 'search bar mein jao').", required = true)
            )
        ),
        ToolSpec(
            name = "look_at_screen",
            description = "Take a live screenshot of the current screen so you can visually SEE unlabeled icons, 3-dot menus, website layouts, video controls, or custom buttons. Use this whenever read_screen does not show the icon/button you need."
        ),
        ToolSpec(
            name = "tap_at_percent",
            description = "Tap exact screen coordinates as percentage from top-left (x_pct: 1-99, y_pct: 1-99). Best paired with look_at_screen for icons, dots, website menus, and buttons.",
            params = listOf(
                ToolParam("x_pct", "integer", "Horizontal screen percent (0=left, 50=center, 100=right).", required = true),
                ToolParam("y_pct", "integer", "Vertical screen percent (0=top, 50=middle, 100=bottom).", required = true),
                ToolParam("label", "string", "Short human-readable label for the live cursor ripple (e.g. '3-dot menu', 'Search icon').")
            )
        ),
        ToolSpec(
            name = "long_press_screen",
            description = "Press and hold exact screen coordinates (useful for recording WhatsApp voice notes, opening reactions, or context menus).",
            params = listOf(
                ToolParam("x_pct", "integer", "Horizontal percent 1-99.", required = true),
                ToolParam("y_pct", "integer", "Vertical percent 1-99.", required = true),
                ToolParam("duration_ms", "integer", "Hold duration in milliseconds (600-12000, default 2500)."),
                ToolParam("label", "string", "Short label shown on live overlay (e.g. 'Hold Mic').")
            )
        ),
        ToolSpec(
            name = "click_sequence",
            description = "Execute 2-4 rapid coordinate taps back-to-back (50-100ms apart) in ONE atomic burst so auto-fading menus, video controls, or transient popups never dismiss before the second tap.",
            params = listOf(
                ToolParam("points_csv", "string", "Semicolon-separated percent pairs 'x1,y1;x2,y2' (e.g. '50,45;88,22').", required = true),
                ToolParam("gap_ms", "integer", "Delay between taps in ms (30-250, default 65)."),
                ToolParam("label", "string", "Short label describing the sequence (e.g. 'Wake video controls & mute').")
            )
        ),
        ToolSpec(
            name = "phone_act",
            description = "FAST BATCH PHONE ENGINE: Execute 1 to 8 sequential screen steps in ONE call (tap, tap_xy, click_sequence, type, double_tap, scroll, scroll_until, key, open, wait, copy, paste). Each step is XML safety-checked & proven via live Accessibility events; stops immediately at the first failure and ALWAYS returns the fresh compact screen snapshot or delta.",
            customOpenAiSchema = phoneActSchema(upperCase = false, compact = false),
            customGeminiSchema = phoneActSchema(upperCase = true, compact = false)
        )
    )

    private fun phoneActSchema(upperCase: Boolean, compact: Boolean): JSONObject {
        val tObj = if (upperCase) "OBJECT" else "object"
        val tArr = if (upperCase) "ARRAY" else "array"
        val tStr = if (upperCase) "STRING" else "string"
        val tInt = if (upperCase) "INTEGER" else "integer"
        val tBool = if (upperCase) "BOOLEAN" else "boolean"

        fun prop(type: String, desc: String, enumVals: List<String>? = null): JSONObject {
            val o = JSONObject().put("type", type)
            if (!enumVals.isNullOrEmpty()) o.put("enum", JSONArray(enumVals))
            if (!compact) o.put("description", desc)
            return o
        }

        val stepProps = JSONObject()
            .put("act", prop(tStr, "Step action.", listOf("tap", "tap_xy", "click_sequence", "type", "double_tap", "scroll", "scroll_until", "key", "open", "wait", "copy", "paste")))
            .put("element", prop(tInt, "Element id from latest screen."))
            .put("find", prop(tStr, "Visible text/desc to match (auto-waits briefly if appearing)."))
            .put("text", prop(tStr, "Text to type."))
            .put("press_send", prop(tBool, "Tap Send/Post/Enter after typing."))
            .put("direction", prop(tStr, "Scroll direction.", listOf("down", "up", "left", "right")))
            .put("until", prop(tStr, "scroll_until target text to bring into view."))
            .put("count", prop(tInt, "Max scroll repeats (1-5)."))
            .put("key", prop(tStr, "System key.", listOf("back", "home", "recents", "notifications", "quick_settings", "screenshot")))
            .put("app", prop(tStr, "open: app name to launch."))
            .put("seconds", prop(tInt, "wait seconds (1-5)."))
            .put("name", prop(tStr, "copy/paste slot name."))
            .put("x_pct", prop(tInt, "tap_xy/double_tap horizontal percent 1-99."))
            .put("y_pct", prop(tInt, "tap_xy/double_tap vertical percent 1-99."))
            .put("points_csv", prop(tStr, "click_sequence percent pairs 'x1,y1;x2,y2'."))

        val stepSchema = JSONObject()
            .put("type", tObj)
            .put("properties", stepProps)
            .put("required", JSONArray().put("act"))

        val itemsObj = JSONObject()
            .put("type", tArr)
            .put("items", stepSchema)
        if (!compact) itemsObj.put("description", "Ordered list of 1-8 phone steps.")

        return JSONObject()
            .put("type", tObj)
            .put("properties", JSONObject().put("steps", itemsObj))
            .put("required", JSONArray().put("steps"))
    }

    fun find(name: String): ToolSpec? = allTools.firstOrNull { it.name == name }

    fun toGeminiToolsArray(): JSONArray {
        val declarations = JSONArray()
        for (tool in allTools) {
            val decl = JSONObject().apply {
                put("name", tool.name)
                put("description", tool.description)
                if (tool.customGeminiSchema != null) {
                    put("parameters", tool.customGeminiSchema)
                } else if (tool.params.isNotEmpty()) {
                    val properties = JSONObject()
                    val required = JSONArray()
                    for (p in tool.params) {
                        val prop = JSONObject().apply {
                            put("type", p.type.uppercase())
                            put("description", p.description)
                            if (!p.enumValues.isNullOrEmpty()) {
                                put("enum", JSONArray(p.enumValues))
                            }
                        }
                        properties.put(p.name, prop)
                        if (p.required) required.put(p.name)
                    }
                    put(
                        "parameters",
                        JSONObject().apply {
                            put("type", "OBJECT")
                            put("properties", properties)
                            if (required.length() > 0) put("required", required)
                        }
                    )
                }
            }
            declarations.put(decl)
        }
        return JSONArray().put(JSONObject().put("functionDeclarations", declarations))
    }

    private val compactGroqToolNames = setOf(
        "open_app", "set_flashlight", "set_volume", "set_brightness", "get_device_status",
        "set_alarm", "set_timer", "lookup_contact", "make_call", "send_whatsapp_message",
        "media_control", "web_search", "in_app_search", "read_screen", "tap_element",
        "type_text", "scroll_screen", "global_action", "read_notifications", "save_note", "click_sequence",
        "remember_fact", "calculate", "open_map_navigation", "open_website", "phone_act"
    )

    fun toOpenAiToolsArray(compact: Boolean = false): JSONArray {
        val tools = JSONArray()
        val source = if (compact) allTools.filter { it.name in compactGroqToolNames } else allTools
        for (tool in source) {
            val schema = when {
                compact && tool.name == "phone_act" -> phoneActSchema(upperCase = false, compact = true)
                tool.customOpenAiSchema != null -> tool.customOpenAiSchema
                else -> run {
                val properties = JSONObject()
                val required = JSONArray()
                for (p in tool.params) {
                    val prop = JSONObject().apply {
                        put("type", p.type)
                        if (!compact) put("description", p.description)
                        if (!p.enumValues.isNullOrEmpty()) {
                            put("enum", JSONArray(p.enumValues))
                        }
                    }
                    properties.put(p.name, prop)
                    if (p.required) required.put(p.name)
                }
                JSONObject().apply {
                    put("type", "object")
                    put("properties", properties)
                    if (required.length() > 0) put("required", required)
                }
                }
            }
            val functionObj = JSONObject().apply {
                put("name", tool.name)
                put("description", if (compact) tool.description.take(90) else tool.description)
                put("parameters", schema)
            }
            tools.put(
                JSONObject().apply {
                    put("type", "function")
                    put("function", functionObj)
                }
            )
        }
        return tools
    }

    fun toAnthropicToolsArray(): JSONArray {
        val tools = JSONArray()
        for ((idx, tool) in allTools.withIndex()) {
            val schema = tool.customOpenAiSchema ?: run {
                val properties = JSONObject()
                val required = JSONArray()
                for (p in tool.params) {
                    val prop = JSONObject().apply {
                        put("type", p.type)
                        put("description", p.description)
                        if (!p.enumValues.isNullOrEmpty()) {
                            put("enum", JSONArray(p.enumValues))
                        }
                    }
                    properties.put(p.name, prop)
                    if (p.required) required.put(p.name)
                }
                JSONObject().apply {
                    put("type", "object")
                    put("properties", properties)
                    if (required.length() > 0) put("required", required)
                }
            }
            val obj = JSONObject()
                .put("name", tool.name)
                .put("description", tool.description)
                .put("input_schema", schema)
            // Cache all tool definitions across multi-step phone loops (cuts ~75% repeated tool cost!)
            if (idx == allTools.lastIndex) {
                obj.put("cache_control", JSONObject().put("type", "ephemeral"))
            }
            tools.put(obj)
        }
        return tools
    }
}
