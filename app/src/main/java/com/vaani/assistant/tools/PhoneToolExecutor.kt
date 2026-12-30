package com.vaani.assistant.tools

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.vaani.assistant.accessibility.VaaniAccessibilityService
import com.vaani.assistant.data.model.ToolActionRecord
import com.vaani.assistant.data.storage.AppPreferences
import com.vaani.assistant.data.storage.MemoryStore
import com.vaani.assistant.data.storage.NotesStore
import com.vaani.assistant.notifications.VaaniNotificationService
import com.vaani.assistant.shizuku.VaaniShizukuBridge
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ToolExecutionResult(
    val toolName: String,
    val ok: Boolean,
    val actionLabel: String,
    val message: String,
    val payload: JSONObject,
    val visionImageBase64: String? = null
) {
    fun toActionRecord(): ToolActionRecord = ToolActionRecord(
        toolName = toolName,
        label = actionLabel,
        success = ok,
        detail = message
    )
}

class PhoneToolExecutor(
    private val context: Context,
    private val notesStore: NotesStore,
    private val memoryStore: MemoryStore,
    private val preferences: AppPreferences
) {
    @Volatile
    private var torchEnabled: Boolean = false
    @Volatile
    private var lastScreenSnapshot: JSONObject? = null
    private val taskClipboard = java.util.concurrent.ConcurrentHashMap<String, String>()

    suspend fun executeSuspend(toolName: String, args: JSONObject): ToolExecutionResult {
        return when (toolName) {
            "read_screen" -> readScreen()
            "phone_act" -> runPhoneActBatch(args)
            "tap_element" -> tapElement(
                nodeId = if (args.has("node_id")) args.optInt("node_id") else null,
                targetText = args.optString("target_text")
            )
            "double_tap_screen" -> doubleTapScreen(
                xPct = args.optInt("x_pct", 50),
                yPct = args.optInt("y_pct", 48)
            )
            "click_sequence" -> clickSequence(args)
            "type_text" -> typeTextOnScreen(
                text = args.optString("text"),
                nodeId = if (args.has("node_id")) args.optInt("node_id") else null,
                fieldHint = args.optString("field_hint"),
                pressSend = args.optBoolean("press_send", false)
            )
            "scroll_screen" -> scrollScreen(args.optString("direction", "down"))
            "global_action" -> globalAction(args.optString("action", "back"))
            "read_notifications" -> readNotifications(args.optString("filter_app"))
            "reply_notification" -> replyNotification(
                target = args.optString("target"),
                message = args.optString("message")
            )
            "instagram_like_post" -> doubleTapScreen(50, 48)
            "instagram_next_reel" -> scrollScreen("down")
            "look_at_screen" -> lookAtScreen()
            "in_app_search" -> run {
                val svc = VaaniAccessibilityService.instance
                    ?: return@run fail("in_app_search", "Screen Control OFF", "Enable Screen Control in Studio → Access first.")
                val q = args.optString("query")
                val payload = svc.inAppSearch(q)
                val isOk = payload.optBoolean("ok", false)
                if (isOk) delay(350L)
                ToolExecutionResult("in_app_search", isOk, if (isOk) "Searched: $q" else "Search failed", payload.optString("message"), payload)
            }
            "tap_at_percent" -> tapAtPercent(
                xPct = args.optInt("x_pct", 50),
                yPct = args.optInt("y_pct", 50),
                label = args.optString("label")
            )
            "long_press_screen" -> longPressAtPercent(
                xPct = args.optInt("x_pct", 50),
                yPct = args.optInt("y_pct", 50),
                durationMs = args.optLong("duration_ms", 2500L),
                label = args.optString("label")
            )
            "answer_call" -> handleCallActionSuspend(answer = true)
            "end_call" -> handleCallActionSuspend(answer = false)
            "open_website" -> {
                val r = openWebsite(args.optString("url"))
                if (r.ok) delay(600L)
                r
            }
            else -> {
                val r = execute(toolName, args)
                if (toolName == "open_app" && r.ok) delay(600L)
                r
            }
        }
    }

    fun execute(toolName: String, args: JSONObject): ToolExecutionResult {
        return runCatching {
            when (toolName) {
                "open_app" -> openApp(args.optString("app_name"))
                "list_installed_apps" -> listInstalledApps(args.optString("query"))
                "set_flashlight" -> setFlashlight(args.optBoolean("enabled", false))
                "set_volume" -> setVolume(
                    stream = args.optString("stream", "music"),
                    action = args.optString("action", "set"),
                    level = if (args.has("level")) args.optInt("level", 50) else null
                )
                "set_brightness" -> setBrightness(args.optInt("level", 50))
                "get_device_status" -> getDeviceStatus()
                "set_alarm" -> setAlarm(
                    hour = args.optInt("hour", 7),
                    minute = args.optInt("minute", 0),
                    label = args.optString("label", "Bhumika Alarm")
                )
                "set_timer" -> setTimer(
                    seconds = args.optInt("seconds", 60),
                    label = args.optString("label", "Bhumika Timer")
                )
                "lookup_contact" -> lookupContact(args.optString("name"))
                "make_call" -> makeCall(
                    number = args.optString("phone_number"),
                    contactName = args.optString("contact_name")
                )
                "send_whatsapp_message" -> sendWhatsApp(
                    number = args.optString("phone_number"),
                    message = args.optString("message"),
                    contactName = args.optString("contact_name")
                )
                "send_sms" -> sendSms(
                    number = args.optString("phone_number"),
                    message = args.optString("message"),
                    contactName = args.optString("contact_name")
                )
                "media_control" -> mediaControl(args.optString("action", "play_pause"))
                "open_settings_panel" -> openSettingsPanel(args.optString("panel", "settings"))
                "answer_call" -> handleCallAction(answer = true)
                "end_call" -> handleCallAction(answer = false)
                "web_search" -> webSearch(
                    query = args.optString("query"),
                    target = args.optString("target", "google")
                )
                "save_note" -> saveNote(args.optString("text"))
                "list_notes" -> listNotes()
                "delete_note" -> deleteNote(args.optString("query"))
                "create_reminder" -> createReminder(
                    text = args.optString("text"),
                    minutesFromNow = args.optInt("minutes_from_now", 5)
                )
                "remember_fact" -> rememberFact(args.optString("fact"))
                "copy_to_clipboard" -> copyToClipboard(args.optString("text"))
                "calculate" -> calculate(args.optString("expression"))
                "open_map_navigation" -> openMapNavigation(
                    place = args.optString("place"),
                    navigate = args.optBoolean("navigate", false)
                )
                else -> fail(toolName, "Unknown tool", "Tool '$toolName' is not implemented.")
            }
        }.getOrElse { ex ->
            fail(toolName, toolName, "Error: ${ex.message ?: "unexpected failure"}")
        }
    }

    fun describeConfirmation(toolName: String, args: JSONObject): Pair<String, String> {
        return when (toolName) {
            "make_call" -> {
                val target = args.optString("contact_name").ifBlank { args.optString("phone_number") }
                "Call $target?" to "Number: ${args.optString("phone_number")}"
            }
            "send_whatsapp_message" -> {
                val target = args.optString("contact_name").ifBlank { args.optString("phone_number") }
                "Send WhatsApp to $target?" to args.optString("message")
            }
            "send_sms" -> {
                val target = args.optString("contact_name").ifBlank { args.optString("phone_number") }
                "Send SMS to $target?" to args.optString("message")
            }
            "reply_notification" -> {
                "Reply to ${args.optString("target")}?" to args.optString("message")
            }
            else -> "Confirm action?" to args.toString()
        }
    }

    // ─── App Discovery & Launching ──────────────────────────────────────

    private val appAliases = mapOf(
        "yt" to "youtube",
        "wa" to "whatsapp",
        "insta" to "instagram",
        "ig" to "instagram",
        "fb" to "facebook",
        "tg" to "telegram",
        "cam" to "camera",
        "calc" to "calculator",
        "maps" to "maps",
        "gmap" to "maps",
        "gpay" to "google pay",
        "paytm" to "paytm",
        "chrome" to "chrome",
        "browser" to "chrome",
        "mail" to "gmail",
        "clock" to "clock",
        "alarm" to "clock",
        "msg" to "messages",
        "sms" to "messages",
        "gal" to "gallery"
    )

    private fun getLaunchableApps(): List<Pair<String, String>> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = pm.queryIntentActivities(intent, 0)
        return resolveInfos.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            if (pkg == context.packageName) return@mapNotNull null
            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
            if (label.isEmpty()) null else label to pkg
        }.distinctBy { it.second }.sortedBy { it.first.lowercase() }
    }

    private fun openApp(rawName: String): ToolExecutionResult {
        val cleaned = rawName.trim().lowercase()
        if (cleaned.isEmpty()) return fail("open_app", "Open app", "App name is empty.")
        val normalized = appAliases[cleaned] ?: cleaned
        val apps = getLaunchableApps()

        val exact = apps.firstOrNull { it.first.lowercase() == normalized }
        val starts = exact ?: apps.firstOrNull { it.first.lowercase().startsWith(normalized) }
        val contains = starts ?: apps.firstOrNull {
            it.first.lowercase().contains(normalized) || it.second.lowercase().contains(normalized)
        }
        val match = contains ?: run {
            // Try matching against any alias token inside rawName
            val tokenMatch = apps.firstOrNull { (label, _) ->
                normalized.split(" ").any { token -> token.length >= 3 && label.lowercase().contains(token) }
            }
            tokenMatch
        }

        if (match == null) {
            return fail(
                "open_app",
                "Open $rawName",
                "Could not find an installed app matching '$rawName'. Use list_installed_apps to check available names."
            )
        }

        val launchIntent = context.packageManager.getLaunchIntentForPackage(match.second)
            ?: return fail("open_app", "Open ${match.first}", "No launcher activity found for ${match.first}.")
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        return ok("open_app", "Opened ${match.first}", "Launched ${match.first}.")
    }

    private fun listInstalledApps(query: String): ToolExecutionResult {
        val q = query.trim().lowercase()
        val apps = getLaunchableApps()
            .filter { q.isEmpty() || it.first.lowercase().contains(q) || it.second.lowercase().contains(q) }
            .take(50)
        val arr = JSONArray()
        apps.forEach { (label, _) -> arr.put(label) }
        val payload = JSONObject()
            .put("ok", true)
            .put("count", arr.length())
            .put("apps", arr)
            .put("message", "Found ${arr.length()} apps.")
        return ToolExecutionResult("list_installed_apps", true, "${arr.length()} apps found", "Found ${arr.length()} apps.", payload)
    }

    // ─── Flashlight, Volume, Brightness, Status ─────────────────────────

    private fun setFlashlight(enabled: Boolean): ToolExecutionResult {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val cameraId = cm.cameraIdList.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return fail("set_flashlight", "Flashlight", "No flashlight hardware found on this device.")

        return runCatching {
            cm.setTorchMode(cameraId, enabled)
            torchEnabled = enabled
            val state = if (enabled) "ON" else "OFF"
            ok("set_flashlight", "Flashlight $state", "Flashlight turned $state.")
        }.getOrElse {
            fail("set_flashlight", "Flashlight", "Could not toggle flashlight: ${it.message}")
        }
    }

    private fun setVolume(stream: String, action: String, level: Int?): ToolExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val streamType = when (stream.lowercase()) {
            "ring" -> AudioManager.STREAM_RING
            "alarm" -> AudioManager.STREAM_ALARM
            "notification" -> AudioManager.STREAM_NOTIFICATION
            else -> AudioManager.STREAM_MUSIC
        }
        val max = am.getStreamMaxVolume(streamType).coerceAtLeast(1)
        val current = am.getStreamVolume(streamType)

        val target = when (action.lowercase()) {
            "up" -> (current + (max / 6).coerceAtLeast(1)).coerceAtMost(max)
            "down" -> (current - (max / 6).coerceAtLeast(1)).coerceAtLeast(0)
            "mute" -> 0
            "max" -> max
            else -> {
                val pct = (level ?: 50).coerceIn(0, 100)
                ((pct / 100.0) * max).toInt().coerceIn(0, max)
            }
        }
        am.setStreamVolume(streamType, target, AudioManager.FLAG_SHOW_UI)
        val pctNow = ((target * 100.0) / max).toInt()
        return ok("set_volume", "${stream.replaceFirstChar { it.uppercase() }} vol $pctNow%", "Set $stream volume to $pctNow%.")
    }

    private fun setBrightness(level: Int): ToolExecutionResult {
        if (!Settings.System.canWrite(context)) {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return fail(
                "set_brightness",
                "Brightness permission",
                "Modify System Settings permission is needed. Opened the permission screen for you."
            )
        }
        val pct = level.coerceIn(5, 100)
        val value = ((pct / 100.0) * 255).toInt().coerceIn(10, 255)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
        return ok("set_brightness", "Brightness $pct%", "Screen brightness set to $pct%.")
    }

    private fun getDeviceStatus(): ToolExecutionResult {
        val bmIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = bmIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = bmIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = bmIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val musicVol = (am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100) /
            am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

        val now = Date()
        val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(now)
        val dateStr = SimpleDateFormat("EEEE, dd MMM yyyy", Locale.getDefault()).format(now)

        val summary = "Battery: $batteryPct%${if (charging) " (charging)" else ""}, Time: $timeStr, Date: $dateStr, Media Volume: $musicVol%, Torch: ${if (torchEnabled) "ON" else "OFF"}"
        val payload = JSONObject()
            .put("ok", true)
            .put("battery_percent", batteryPct)
            .put("charging", charging)
            .put("time", timeStr)
            .put("date", dateStr)
            .put("media_volume_percent", musicVol)
            .put("flashlight_on", torchEnabled)
            .put("message", summary)
        return ToolExecutionResult("get_device_status", true, "Battery $batteryPct% • $timeStr", summary, payload)
    }

    // ─── Clock: Alarm & Timer ───────────────────────────────────────────

    private fun setAlarm(hour: Int, minute: Int, label: String): ToolExecutionResult {
        val h = hour.coerceIn(0, 23)
        val m = minute.coerceIn(0, 59)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, h)
            putExtra(AlarmClock.EXTRA_MINUTES, m)
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Bhumika Alarm" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val formatted = formatTime12h(h, m)
        return if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            ok("set_alarm", "Alarm $formatted", "Alarm set for $formatted${if (label.isNotBlank()) " ($label)" else ""}.")
        } else {
            fail("set_alarm", "Alarm", "No clock app available to set alarms.")
        }
    }

    private fun setTimer(seconds: Int, label: String): ToolExecutionResult {
        val sec = seconds.coerceAtLeast(1)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, sec)
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Bhumika Timer" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val readable = if (sec >= 60) "${sec / 60}m ${if (sec % 60 > 0) "${sec % 60}s" else ""}".trim() else "${sec}s"
        return if (intent.resolveActivity(context.packageManager) != null) {
            context.startActivity(intent)
            ok("set_timer", "Timer $readable", "Started a $readable timer.")
        } else {
            fail("set_timer", "Timer", "No clock app available to start timers.")
        }
    }

    // ─── Contacts, Calls, WhatsApp, SMS ─────────────────────────────────

    private fun lookupContact(name: String): ToolExecutionResult {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return fail(
                "lookup_contact",
                "Contacts permission",
                "Contacts permission is not granted yet. Ask the user to enable Contacts in Permissions."
            )
        }
        val q = name.trim()
        if (q.isEmpty()) return fail("lookup_contact", "Lookup contact", "Contact name is empty.")

        val results = JSONArray()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$q%")

        context.contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
            val seen = mutableSetOf<String>()
            while (cursor.moveToNext() && results.length() < 6) {
                val displayName = cursor.getString(0)?.trim().orEmpty()
                val phone = cursor.getString(1)?.replace(Regex("\\s+"), "").orEmpty()
                val key = "$displayName|$phone"
                if (phone.isNotEmpty() && seen.add(key)) {
                    results.put(JSONObject().put("name", displayName).put("phone", phone))
                }
            }
        }

        return if (results.length() == 0) {
            fail("lookup_contact", "Contact not found", "No contact found matching '$q'.")
        } else {
            val payload = JSONObject()
                .put("ok", true)
                .put("contacts", results)
                .put("message", "Found ${results.length()} matching contact(s).")
            ToolExecutionResult("lookup_contact", true, "Found ${results.length()} contact(s)", "Found ${results.length()} match(es).", payload)
        }
    }

    private fun makeCall(number: String, contactName: String): ToolExecutionResult {
        val clean = number.replace(Regex("[^0-9+]"), "")
        if (clean.isEmpty()) return fail("make_call", "Call", "Invalid phone number.")
        val label = contactName.ifBlank { clean }
        val hasCallPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:$clean")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        return if (hasCallPerm) {
            ok("make_call", "Calling $label", "Calling $label ($clean).")
        } else {
            ok("make_call", "Dialer: $label", "Opened dialer for $label (grant Call permission for direct calling).")
        }
    }

    private fun sendWhatsApp(number: String, message: String, contactName: String): ToolExecutionResult {
        var digits = number.replace(Regex("[^0-9]"), "")
        if (digits.isEmpty()) return fail("send_whatsapp_message", "WhatsApp", "Invalid phone number.")
        if (digits.length == 10) digits = "91$digits" // Default India country code for 10-digit numbers
        val encoded = URLEncoder.encode(message, "UTF-8")
        val uri = Uri.parse("https://wa.me/$digits?text=$encoded")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val waPkg = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { isPackageInstalled(it) }
        if (waPkg != null) intent.setPackage(waPkg)
        context.startActivity(intent)
        val label = contactName.ifBlank { "+$digits" }
        return ok("send_whatsapp_message", "WhatsApp → $label", "Opened WhatsApp chat for $label with message ready.")
    }

    private fun sendSms(number: String, message: String, contactName: String): ToolExecutionResult {
        val clean = number.replace(Regex("[^0-9+]"), "")
        if (clean.isEmpty()) return fail("send_sms", "SMS", "Invalid phone number.")
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$clean")).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        val label = contactName.ifBlank { clean }
        return ok("send_sms", "SMS → $label", "Opened SMS composer for $label.")
    }

    // ─── Media, Settings, Web ───────────────────────────────────────────

    private fun mediaControl(action: String): ToolExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val keyCode = when (action.lowercase()) {
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        val nice = action.replace("_", "/").replaceFirstChar { it.uppercase() }
        return ok("media_control", "Media: $nice", "Sent media command: $nice.")
    }

    private fun openSettingsPanel(panel: String): ToolExecutionResult {
        val action = when (panel.lowercase()) {
            "wifi" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            "internet", "data", "mobile_data", "net" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "assistant" -> Settings.ACTION_VOICE_INPUT_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        val label = panel.replaceFirstChar { it.uppercase() }
        return ok("open_settings_panel", "Opened $label panel", "Opened $label panel.")
    }

    private suspend fun handleCallActionSuspend(answer: Boolean): ToolExecutionResult {
        val primary = handleCallAction(answer)
        if (primary.ok) return primary
        // Tier 2: Shizuku shell keyevent (works even if TelecomManager is restricted on OEM ROMs!)
        if (VaaniShizukuBridge.isReady()) {
            val shizukuOk = if (answer) VaaniShizukuBridge.answerCall() else VaaniShizukuBridge.endCall()
            if (shizukuOk) {
                val label = if (answer) "Answered call" else "Ended call"
                return ok(if (answer) "answer_call" else "end_call", label, "$label (Shizuku).")
            }
        }
        // Tier 3: Swipe-to-answer/decline handle fallback on Nothing OS & Google Dialer
        val a11y = VaaniAccessibilityService.instance ?: return primary
        val swiped = a11y.swipeHandleForCall(answer)
        return if (swiped) {
            val label = if (answer) "Answered call" else "Declined call"
            ok(if (answer) "answer_call" else "end_call", label, "$label (swipe).")
        } else {
            primary
        }
    }

    @android.annotation.SuppressLint("MissingPermission", "NewApi")
    private fun handleCallAction(answer: Boolean): ToolExecutionResult {
        val tm = context.getSystemService(Context.TELECOM_SERVICE) as? android.telecom.TelecomManager
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) == PackageManager.PERMISSION_GRANTED
        if (tm != null && hasPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val acted = runCatching {
                if (answer) {
                    tm.acceptRingingCall()
                    true
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    tm.endCall()
                } else false
            }.getOrDefault(false)
            if (acted) {
                val label = if (answer) "Answered call" else "Ended call"
                return ok(if (answer) "answer_call" else "end_call", label, label)
            }
        }
        // Fallback: click Answer / Decline / End button directly via AccessibilityService
        val a11y = VaaniAccessibilityService.instance
            ?: return fail(if (answer) "answer_call" else "end_call", "Call control", "Allow 'Answer Calls' or enable Screen Control in Studio → Access.")
        val keywords = if (answer) {
            listOf("Answer call", "Answer", "Accept", "Pick up", "Swipe up to answer", "उत्तर", "स्वीकार", "उठाएँ", "उठाएं")
        } else {
            listOf("Decline call", "Decline", "Reject", "End call", "End", "Hang up", "Dismiss", "Swipe down to decline", "अस्वीकार", "काटें", "बंद करें")
        }
        val tapped = a11y.tapFirstMatchingSync(keywords)
        return if (tapped) {
            val label = if (answer) "Answered call" else "Ended call"
            ok(if (answer) "answer_call" else "end_call", label, label)
        } else {
            fail(if (answer) "answer_call" else "end_call", "No call button", "Could not find an active call button on screen.")
        }
    }

    private fun webSearch(query: String, target: String): ToolExecutionResult {
        val q = query.trim()
        if (q.isEmpty()) return fail("web_search", "Web search", "Search query is empty.")
        val url = when {
            target == "url" || q.startsWith("http://") || q.startsWith("https://") -> q
            target == "youtube" -> "https://www.youtube.com/results?search_query=${URLEncoder.encode(q, "UTF-8")}"
            else -> "https://www.google.com/search?q=${URLEncoder.encode(q, "UTF-8")}"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        val label = when (target) {
            "youtube" -> "YouTube: $q"
            "url" -> "Opened link"
            else -> "Search: $q"
        }
        return ok("web_search", label, "Opened $label.")
    }

    // ─── Notes, Reminders, Memory, Utilities ────────────────────────────

    private fun saveNote(text: String): ToolExecutionResult {
        val clean = text.trim()
        if (clean.isEmpty()) return fail("save_note", "Save note", "Note text is empty.")
        notesStore.addNote(clean)
        return ok("save_note", "Saved note", "Saved note: \"$clean\".")
    }

    private fun listNotes(): ToolExecutionResult {
        val notes = notesStore.loadNotes()
        val arr = JSONArray()
        notes.take(25).forEach { n ->
            arr.put(
                JSONObject()
                    .put("id", n.id)
                    .put("text", n.text)
                    .put("done", n.isDone)
            )
        }
        val payload = JSONObject()
            .put("ok", true)
            .put("count", notes.size)
            .put("notes", arr)
            .put("message", if (notes.isEmpty()) "No notes saved yet." else "You have ${notes.size} note(s).")
        return ToolExecutionResult("list_notes", true, "${notes.size} note(s)", payload.optString("message"), payload)
    }

    private fun deleteNote(query: String): ToolExecutionResult {
        val removed = notesStore.deleteByQuery(query)
            ?: return fail("delete_note", "Delete note", "No note found matching '$query'.")
        return ok("delete_note", "Deleted note", "Deleted note: \"${removed.text}\".")
    }

    private fun createReminder(text: String, minutesFromNow: Int): ToolExecutionResult {
        val clean = text.trim()
        if (clean.isEmpty()) return fail("create_reminder", "Reminder", "Reminder text is empty.")
        val mins = minutesFromNow.coerceAtLeast(1)
        val triggerAt = System.currentTimeMillis() + mins * 60_000L
        notesStore.addNote(clean, reminderAt = triggerAt)

        val requestCode = (System.currentTimeMillis() and 0x7fffffff).toInt()
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_TEXT, clean)
            putExtra(ReminderReceiver.EXTRA_ID, requestCode)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        }.onFailure {
            am.set(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }

        val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(triggerAt))
        return ok("create_reminder", "Reminder at $timeStr", "Reminder set for $timeStr (in $mins min): \"$clean\".")
    }

    private fun rememberFact(fact: String): ToolExecutionResult {
        val clean = fact.trim()
        if (clean.isEmpty()) return fail("remember_fact", "Memory", "Fact is empty.")
        memoryStore.addFact(clean)
        return ok("remember_fact", "Remembered", "Saved to memory: \"$clean\".")
    }

    private fun copyToClipboard(text: String): ToolExecutionResult {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cb.setPrimaryClip(ClipData.newPlainText("Bhumika AI", text))
        return ok("copy_to_clipboard", "Copied", "Copied text to clipboard.")
    }

    private fun calculate(expression: String): ToolExecutionResult {
        val value = SafeMathEvaluator.evaluate(expression)
        val formatted = if (value % 1.0 == 0.0 && kotlin.math.abs(value) < 1e15) {
            value.toLong().toString()
        } else {
            DecimalFormat("#.######").format(value)
        }
        val payload = JSONObject()
            .put("ok", true)
            .put("expression", expression)
            .put("result", formatted)
            .put("message", "$expression = $formatted")
        return ToolExecutionResult("calculate", true, "= $formatted", "$expression = $formatted", payload)
    }

    // ─── Phase 2: Accessibility Screen Control & Notifications ──────────

    private suspend fun readScreen(): ToolExecutionResult {
        val svc = VaaniAccessibilityService.instance
            ?: return fail(
                "read_screen",
                "Screen Control OFF",
                "Bhumika AI Screen Control (Accessibility) is not enabled. Ask the user to enable it in Permissions."
            )
        val full = svc.readScreenWithOcrFallback()
        val isOk = full.optBoolean("ok", false)
        val compact = if (isOk) {
            com.vaani.assistant.accessibility.ScreenDelta.compact(full, lastScreenSnapshot).also {
                if (full.optBoolean("ocr_used", false)) {
                    it.put("ocr_used", true)
                    it.put("ocr_elements", full.optJSONArray("ocr_elements"))
                }
                lastScreenSnapshot = full
            }
        } else full
        val count = full.optInt("element_count", 0)
        return ToolExecutionResult(
            toolName = "read_screen",
            ok = isOk,
            actionLabel = if (isOk) {
                if (full.optBoolean("ocr_used", false)) "Read + OCR ($count)" else "Read screen ($count)"
            } else "Screen blocked",
            message = compact.optString("message"),
            payload = compact
        )
    }

    private fun parsePointsCsv(csv: String, defaultLabel: String = ""): List<Triple<Int, Int, String>> =
        csv.split(';')
            .mapNotNull { token ->
                val parts = token.trim().split(',')
                if (parts.size < 2) return@mapNotNull null
                val x = parts[0].trim().toIntOrNull() ?: return@mapNotNull null
                val y = parts[1].trim().toIntOrNull() ?: return@mapNotNull null
                Triple(x.coerceIn(1, 99), y.coerceIn(1, 99), defaultLabel)
            }

    private suspend fun clickSequence(args: JSONObject): ToolExecutionResult {
        val svc = VaaniAccessibilityService.instance
            ?: return fail("click_sequence", "Screen Control OFF", "Enable Bhumika AI Screen Control in Studio → Access first.")
        val csv = args.optString("points_csv").trim()
        val label = args.optString("label").trim()
        val gapMs = args.optLong("gap_ms", 65L)
        val pts = parsePointsCsv(csv, label)
        if (pts.isEmpty()) return fail("click_sequence", "click_sequence", "Invalid points_csv; use 'x1,y1;x2,y2'.")
        val payload = svc.clickSequence(pts, gapMs)
        val isOk = payload.optBoolean("ok", false)
        return ToolExecutionResult(
            toolName = "click_sequence",
            ok = isOk,
            actionLabel = if (isOk) "Burst (${pts.size} taps)" else "Burst failed",
            message = payload.optString("message"),
            payload = payload
        )
    }

    /**
     * Unified v19.0 batch phone-action engine (`phone_act`):
     * Executes up to 8 sequential steps with live event verification.
     * Stops immediately on the first failed/blocked step and ALWAYS returns
     * the fresh compact screen snapshot or delta so the model never wastes a round-trip.
     */
    private suspend fun runPhoneActBatch(args: JSONObject): ToolExecutionResult {
        val svc = VaaniAccessibilityService.instance
            ?: return fail("phone_act", "Screen Control OFF", "Enable Bhumika AI Screen Control in Studio → Access first.")
        val steps = args.optJSONArray("steps")
            ?: return fail("phone_act", "phone_act", "Missing 'steps' array.")
        val total = steps.length().coerceAtMost(8)
        if (total == 0) return fail("phone_act", "phone_act", "No steps provided.")

        val report = JSONArray()
        var aborted = false
        var abortReason = ""
        var doneCount = 0

        for (i in 0 until total) {
            val step = steps.optJSONObject(i) ?: continue
            val act = step.optString("act").trim().lowercase()
            val stepRes: JSONObject = when (act) {
                "tap" -> {
                    val elem = if (step.has("element")) step.optInt("element") else null
                    val find = step.optString("find").trim()
                    if (elem == null && find.isNotEmpty()) {
                        svc.waitForElement(find, timeoutMs = 1500L)
                    }
                    svc.tapElement(elem, find)
                }
                "double_tap" -> svc.doubleTapAtPercent(step.optInt("x_pct", 50), step.optInt("y_pct", 48))
                "tap_xy" -> svc.tapAtPercent(step.optInt("x_pct", 50), step.optInt("y_pct", 50), step.optString("find"))
                "click_sequence" -> {
                    val pts = parsePointsCsv(step.optString("points_csv"), step.optString("find"))
                    if (pts.isEmpty()) JSONObject().put("ok", false).put("message", "Invalid points_csv.")
                    else svc.clickSequence(pts, gapMs = 65L)
                }
                "type" -> {
                    val text = step.optString("text")
                    val elem = if (step.has("element")) step.optInt("element") else null
                    val hint = step.optString("find").trim()
                    if (text.isBlank()) JSONObject().put("ok", false).put("message", "Empty text.")
                    else {
                        if (elem == null && hint.isNotEmpty()) svc.waitForElement(hint, timeoutMs = 1200L)
                        svc.typeText(text, elem, hint, step.optBoolean("press_send", false))
                    }
                }
                "scroll" -> {
                    val dir = step.optString("direction", "down")
                    val count = step.optInt("count", 1).coerceIn(1, 5)
                    var last = JSONObject().put("ok", true).put("message", "Scrolled $dir.")
                    repeat(count) {
                        last = svc.scrollScreen(dir)
                        if (!last.optBoolean("ok", false)) return@repeat
                    }
                    last
                }
                "scroll_until" -> svc.scrollUntilText(
                    targetText = step.optString("until").ifBlank { step.optString("find") },
                    direction = step.optString("direction", "down"),
                    maxScrolls = step.optInt("count", 5)
                )
                "key" -> svc.doGlobalAction(step.optString("key", "back"))
                "open" -> {
                    val app = step.optString("app").ifBlank { step.optString("text") }
                    val beforeOpenMs = android.os.SystemClock.uptimeMillis()
                    val r = openApp(app)
                    if (r.ok) {
                        svc.awaitSettled(beforeOpenMs, com.vaani.assistant.accessibility.ScreenSettler.Profile.NAVIGATION)
                    }
                    r.payload
                }
                "wait" -> {
                    val sec = step.optInt("seconds", 1).coerceIn(1, 5)
                    delay(sec * 1000L)
                    JSONObject().put("ok", true).put("message", "Waited ${sec}s.")
                }
                "copy" -> {
                    val slot = step.optString("name", "default").ifBlank { "default" }
                    val elem = if (step.has("element")) step.optInt("element") else null
                    val find = step.optString("find").trim()
                    val copied = svc.readNodeText(elem, find)
                    if (copied.isNullOrEmpty()) JSONObject().put("ok", false).put("message", "Could not read text to copy.")
                    else {
                        taskClipboard[slot] = copied.take(2000)
                        JSONObject().put("ok", true).put("message", "Copied into '$slot' (${copied.length} chars).")
                    }
                }
                "paste" -> {
                    val slot = step.optString("name", "default").ifBlank { "default" }
                    val saved = taskClipboard[slot]
                    if (saved.isNullOrEmpty()) JSONObject().put("ok", false).put("message", "Nothing saved in '$slot'.")
                    else {
                        val elem = if (step.has("element")) step.optInt("element") else null
                        val hint = step.optString("find").trim()
                        svc.typeText(saved, elem, hint, step.optBoolean("press_send", false))
                    }
                }
                else -> JSONObject().put("ok", false).put("message", "Unknown act '$act'.")
            }

            val okStep = stepRes.optBoolean("ok", false)
            val errCat = stepRes.optString("error_category")
            val stepObj = JSONObject()
                .put("step", i + 1)
                .put("act", act)
                .put("ok", okStep)
                .put("verified", stepRes.optBoolean("verified", okStep))
                .put("message", stepRes.optString("message"))
            if (errCat.isNotBlank() && errCat != "none") stepObj.put("error_category", errCat)
            if (stepRes.has("occupant")) stepObj.put("occupant", stepRes.optString("occupant"))
            if (stepRes.optBoolean("healed", false)) stepObj.put("healed", true)
            report.put(stepObj)
            if (okStep) {
                doneCount++
            } else {
                aborted = true
                abortReason = "Stopped at step ${i + 1} ($act): ${stepRes.optString("message")}"
                break
            }
        }

        // Always attach the settled compact screen / delta so the model never needs an extra read_screen!
        val fullAfter = svc.readScreenWithOcrFallback()
        val screenView = if (fullAfter.optBoolean("ok", false)) {
            com.vaani.assistant.accessibility.ScreenDelta.compact(fullAfter, lastScreenSnapshot).also {
                if (fullAfter.optBoolean("ocr_used", false)) {
                    it.put("ocr_used", true)
                    it.put("ocr_elements", fullAfter.optJSONArray("ocr_elements"))
                }
                lastScreenSnapshot = fullAfter
            }
        } else fullAfter

        val summary = if (aborted) {
            "$doneCount/$total step(s) done. $abortReason"
        } else {
            "Completed $doneCount/$total phone step(s)."
        }

        val lastErrCat = if (aborted && report.length() > 0) {
            report.optJSONObject(report.length() - 1)?.optString("error_category").orEmpty()
        } else "none"
        val payload = JSONObject()
            .put("ok", !aborted)
            .put("completed_steps", doneCount)
            .put("total_steps", total)
            .put("aborted", aborted)
            .put("error_category", lastErrCat.ifBlank { "none" })
            .put("screen_fp", fullAfter.optString("screen_fp"))
            .put("steps", report)
            .put("screen", screenView)
            .put("message", summary)

        return ToolExecutionResult(
            toolName = "phone_act",
            ok = !aborted,
            actionLabel = if (!aborted) "Done ($doneCount steps)" else "Stopped ($doneCount/$total)",
            message = summary,
            payload = payload
        )
    }

    private suspend fun tapElement(nodeId: Int?, targetText: String): ToolExecutionResult {
        val svc = VaaniAccessibilityService.instance
            ?: return fail("tap_element", "Screen Control OFF", "Enable Bhumika AI Screen Control in Permissions first.")
        val payload = svc.tapElement(nodeId, targetText)
        val isOk = payload.optBoolean("ok", false)
        if (isOk) delay(220L)
        return ToolExecutionResult(
            toolName = "tap_element",
            ok = isOk,
            actionLabel = if (isOk) payload.optString("message", "Tapped").take(26) else "Tap failed",
            message = payload.optString("message"),
            payload = payload
        )
    }

    private suspend fun doubleTapScreen(xPct: Int, yPct: Int): ToolExecutionResult {
        val svc = VaaniAccessibilityService.instance
            ?: return fail("double_tap_screen", "Screen Control OFF", "Enable Bhumika AI Screen Control in Permissions first.")
        val payload = svc.doubleTapAtPercent(xPct, yPct)
        val isOk = payload.optBoolean("ok", false)
        if (isOk) delay(200L)
        return ToolExecutionResult(
            toolName = "double_tap_screen",
            ok = isOk,
            actionLabel = if (isOk) "Double-tapped ♥" else "Double-tap failed",
            message = payload.optString("message"),
            payload = payload
        )
    }

    private suspend fun typeTextOnScreen(
        text: String,
        nodeId: Int?,
        fieldHint: String,
        pressSend: Boolean
    ): ToolExecutionResult {
        val svc = VaaniAccessibilityService.instance
            ?: return fail("type_text", "Screen Control OFF", "Enable Bhumika AI Screen Control in Permissions first.")
        if (text.isBlank()) return fail("type_text", "Type text", "Text to type is empty.")
        val payload = svc.typeText(text, nodeId, fieldHint, pressSend)
        val isOk = payload.optBoolean("ok", false)
        if (isOk) delay(180L)
        return ToolExecutionResult(
            toolName = "type_text",
            ok = isOk,
            actionLabel = if (isOk) "Typed text" else "Type failed",
            message = payload.optString("message"),
            payload = payload
        )
    }

    private suspend fun scrollScreen(direction: String): ToolExecutionResult {
        val svc = VaaniAccessibilityService.instance
            ?: return fail("scroll_screen", "Screen Control OFF", "Enable Bhumika AI Screen Control in Permissions first.")
        val payload = svc.scrollScreen(direction)
        val isOk = payload.optBoolean("ok", false)
        if (isOk) delay(180L)
        return ToolExecutionResult(
            toolName = "scroll_screen",
            ok = isOk,
            actionLabel = if (isOk) "Scrolled $direction" else "Scroll failed",
            message = payload.optString("message"),
            payload = payload
        )
    }

    private suspend fun globalAction(action: String): ToolExecutionResult {
        val svc = VaaniAccessibilityService.instance
            ?: return fail("global_action", "Screen Control OFF", "Enable Bhumika AI Screen Control in Permissions first.")
        val payload = svc.doGlobalAction(action)
        val isOk = payload.optBoolean("ok", false)
        if (isOk) delay(180L)
        return ToolExecutionResult(
            toolName = "global_action",
            ok = isOk,
            actionLabel = action.replace("_", " ").replaceFirstChar { it.uppercase() },
            message = payload.optString("message"),
            payload = payload
        )
    }

    private fun readNotifications(filterApp: String): ToolExecutionResult {
        val svc = VaaniNotificationService.instance
            ?: return fail(
                "read_notifications",
                "Notification access OFF",
                "Notification Reader is not enabled. Ask the user to enable Notification access in Permissions."
            )
        val payload = svc.getActiveNotificationsJson(filterApp)
        val count = payload.optInt("count", 0)
        return ToolExecutionResult(
            toolName = "read_notifications",
            ok = true,
            actionLabel = "$count notification(s)",
            message = payload.optString("message"),
            payload = payload
        )
    }

    private fun replyNotification(target: String, message: String): ToolExecutionResult {
        val svc = VaaniNotificationService.instance
            ?: return fail("reply_notification", "Notification access OFF", "Enable Notification Reader in Permissions first.")
        val payload = svc.replyToNotification(target, message)
        val isOk = payload.optBoolean("ok", false)
        return ToolExecutionResult(
            toolName = "reply_notification",
            ok = isOk,
            actionLabel = if (isOk) "Replied → $target" else "Reply failed",
            message = payload.optString("message"),
            payload = payload
        )
    }

    private fun openMapNavigation(place: String, navigate: Boolean): ToolExecutionResult {
        val clean = place.trim()
        if (clean.isEmpty()) return fail("open_map_navigation", "Open Map", "Place name is empty.")
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val uri = if (navigate) {
            Uri.parse("google.navigation:q=$encoded")
        } else {
            Uri.parse("geo:0,0?q=$encoded")
        }
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$encoded"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                true
            }.getOrDefault(false)
        }
        return if (launched) {
            ok(
                "open_map_navigation",
                if (navigate) "Navigating → $clean" else "Map: $clean",
                if (navigate) "Google Maps navigation start kar di: $clean." else "Google Maps par $clean khol diya."
            )
        } else {
            fail("open_map_navigation", "Map failed", "Google Maps open nahi ho paya.")
        }
    }

    private suspend fun lookAtScreen(): ToolExecutionResult {
        val svc = VaaniAccessibilityService.instance
            ?: return fail("look_at_screen", "Screen Control OFF", "Enable Bhumika AI Screen Control in Permissions first.")
        val (ok, b64, msg) = svc.captureScreenBase64()
        val payload = JSONObject().put("ok", ok).put("message", msg)
        return ToolExecutionResult(
            toolName = "look_at_screen",
            ok = ok,
            actionLabel = if (ok) "Looked at screen" else "Vision failed",
            message = msg,
            payload = payload,
            visionImageBase64 = if (ok) b64 else null
        )
    }

    private suspend fun tapAtPercent(xPct: Int, yPct: Int, label: String): ToolExecutionResult {
        val svc = VaaniAccessibilityService.instance
            ?: return fail("tap_at_percent", "Screen Control OFF", "Enable Bhumika AI Screen Control in Permissions first.")
        val payload = svc.tapAtPercent(xPct, yPct, label)
        val isOk = payload.optBoolean("ok", false)
        if (isOk) delay(260L)
        return ToolExecutionResult(
            toolName = "tap_at_percent",
            ok = isOk,
            actionLabel = label.ifBlank { "Tap ($xPct%, $yPct%)" },
            message = payload.optString("message"),
            payload = payload
        )
    }

    private suspend fun longPressAtPercent(xPct: Int, yPct: Int, durationMs: Long, label: String): ToolExecutionResult {
        val svc = VaaniAccessibilityService.instance
            ?: return fail("long_press_screen", "Screen Control OFF", "Enable Bhumika AI Screen Control in Permissions first.")
        val payload = svc.longPressAtPercent(xPct, yPct, durationMs, label)
        val isOk = payload.optBoolean("ok", false)
        if (isOk) delay(350L)
        return ToolExecutionResult(
            toolName = "long_press_screen",
            ok = isOk,
            actionLabel = label.ifBlank { "Held ($xPct%, $yPct%)" },
            message = payload.optString("message"),
            payload = payload
        )
    }

    private fun openWebsite(rawUrl: String): ToolExecutionResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return fail("open_website", "Open site", "Website URL is empty.")
        val normalized = when {
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
            else -> "https://$trimmed"
        }
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ok("open_website", "Opened $trimmed", "Website $trimmed browser me khol di hai.")
        }.getOrElse {
            fail("open_website", "Website failed", "Could not open '$trimmed': ${it.message}")
        }
    }

    // ─── Helpers ────────────────────────────────────────────────────────

    private fun isPackageInstalled(pkg: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    }.getOrDefault(false)

    private fun formatTime12h(hour24: Int, minute: Int): String {
        val amPm = if (hour24 < 12) "AM" else "PM"
        val h12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return "%d:%02d %s".format(h12, minute, amPm)
    }

    private fun ok(toolName: String, label: String, message: String): ToolExecutionResult {
        val payload = JSONObject().put("ok", true).put("message", message)
        return ToolExecutionResult(toolName, true, label, message, payload)
    }

    private fun fail(toolName: String, label: String, message: String): ToolExecutionResult {
        val payload = JSONObject().put("ok", false).put("message", message)
        return ToolExecutionResult(toolName, false, label, message, payload)
    }
}
