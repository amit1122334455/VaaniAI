package com.vaani.assistant.data.storage

import android.content.Context
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.model.ChatMessage
import com.vaani.assistant.data.model.MessageRole
import com.vaani.assistant.data.model.ToolActionRecord
import org.json.JSONArray
import org.json.JSONObject

class ChatStore(context: Context) {

    private val prefs = context.getSharedPreferences("vaani_chat", Context.MODE_PRIVATE)

    fun loadMessages(): List<ChatMessage> {
        val raw = prefs.getString(KEY_MESSAGES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val actionsArr = obj.optJSONArray("actions") ?: JSONArray()
                    val actions = buildList {
                        for (j in 0 until actionsArr.length()) {
                            val a = actionsArr.getJSONObject(j)
                            add(
                                ToolActionRecord(
                                    toolName = a.optString("toolName"),
                                    label = a.optString("label"),
                                    success = a.optBoolean("success", true),
                                    detail = a.optString("detail")
                                )
                            )
                        }
                    }
                    val roleName = obj.optString("role", MessageRole.USER.name)
                    val emotionName = obj.optString("emotion", AvatarEmotion.IDLE.name)
                    add(
                        ChatMessage(
                            id = obj.optString("id"),
                            role = runCatching { MessageRole.valueOf(roleName) }.getOrDefault(MessageRole.USER),
                            text = obj.optString("text"),
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                            actions = actions,
                            emotion = runCatching { AvatarEmotion.valueOf(emotionName) }.getOrDefault(AvatarEmotion.IDLE),
                            isOffline = obj.optBoolean("isOffline", false),
                            isError = obj.optBoolean("isError", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveMessages(messages: List<ChatMessage>) {
        // Keep last 80 messages to stay compact
        val trimmed = messages.takeLast(80)
        val arr = JSONArray()
        for (msg in trimmed) {
            val obj = JSONObject().apply {
                put("id", msg.id)
                put("role", msg.role.name)
                put("text", msg.text)
                put("timestamp", msg.timestamp)
                put("emotion", msg.emotion.name)
                put("isOffline", msg.isOffline)
                put("isError", msg.isError)
                val actionsArr = JSONArray()
                for (a in msg.actions) {
                    actionsArr.put(
                        JSONObject().apply {
                            put("toolName", a.toolName)
                            put("label", a.label)
                            put("success", a.success)
                            put("detail", a.detail)
                        }
                    )
                }
                put("actions", actionsArr)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_MESSAGES, arr.toString()).apply()
    }

    fun clear() {
        prefs.edit().remove(KEY_MESSAGES).apply()
    }

    companion object {
        private const val KEY_MESSAGES = "messages"
    }
}
