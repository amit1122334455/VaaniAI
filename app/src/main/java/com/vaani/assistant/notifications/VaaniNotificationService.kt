package com.vaani.assistant.notifications

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Reads active notifications and sends direct inline replies (WhatsApp, SMS, Telegram, etc.)
 * via Android's documented NotificationListenerService + RemoteInput APIs.
 */
class VaaniNotificationService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance === this) instance = null
    }

    fun getActiveNotificationsJson(filterApp: String = ""): JSONObject {
        val list = runCatching { activeNotifications }.getOrNull() ?: emptyArray()
        val f = filterApp.trim().lowercase()
        val arr = JSONArray()
        val pm = packageManager
        val timeFmt = SimpleDateFormat("hh:mm a", Locale.getDefault())

        for (sbn in list.sortedByDescending { it.postTime }) {
            if (arr.length() >= 15) break
            if (sbn.packageName == packageName) continue
            if (sbn.isOngoing) continue

            val extras = sbn.notification.extras ?: continue
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
            if (title.isEmpty() && text.isEmpty()) continue

            val appName = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString()
            }.getOrDefault(sbn.packageName)

            if (f.isNotEmpty() && !appName.lowercase().contains(f) && !sbn.packageName.lowercase().contains(f) && !title.lowercase().contains(f)) {
                continue
            }

            val canReply = findReplyAction(sbn) != null
            arr.put(
                JSONObject()
                    .put("key", sbn.key)
                    .put("app", appName)
                    .put("title", title.take(80))
                    .put("text", text.take(180))
                    .put("time", timeFmt.format(Date(sbn.postTime)))
                    .put("can_reply", canReply)
            )
        }

        return JSONObject()
            .put("ok", true)
            .put("count", arr.length())
            .put("notifications", arr)
            .put(
                "message",
                if (arr.length() == 0) "No active notifications found."
                else "Found ${arr.length()} notification(s)."
            )
    }

    fun replyToNotification(keyOrSender: String, message: String): JSONObject {
        val list = runCatching { activeNotifications }.getOrNull() ?: emptyArray()
        val q = keyOrSender.trim().lowercase()
        val target = list.firstOrNull { it.key == keyOrSender }
            ?: list.firstOrNull { sbn ->
                val title = sbn.notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.lowercase().orEmpty()
                title.contains(q) && findReplyAction(sbn) != null
            }
            ?: return JSONObject().put("ok", false).put("message", "No replyable notification found for '$keyOrSender'.")

        val action = findReplyAction(target)
            ?: return JSONObject().put("ok", false).put("message", "This notification does not support quick reply.")

        val remoteInputs = action.remoteInputs ?: return JSONObject().put("ok", false).put("message", "No reply input available.")
        val intent = Intent()
        val bundle = Bundle()
        for (ri in remoteInputs) {
            bundle.putCharSequence(ri.resultKey, message)
        }
        RemoteInput.addResultsToIntent(remoteInputs, intent, bundle)

        return try {
            action.actionIntent.send(this, 0, intent)
            val sender = target.notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "notification"
            JSONObject().put("ok", true).put("message", "Replied to $sender: \"$message\".")
        } catch (e: PendingIntent.CanceledException) {
            JSONObject().put("ok", false).put("message", "Reply intent expired: ${e.message}")
        }
    }

    private fun findReplyAction(sbn: StatusBarNotification): Notification.Action? {
        val actions = sbn.notification.actions ?: return null
        return actions.firstOrNull { !it.remoteInputs.isNullOrEmpty() }
    }

    companion object {
        @Volatile
        var instance: VaaniNotificationService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            if (instance != null) return true
            val listeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            return listeners.contains(context.packageName)
        }
    }
}
