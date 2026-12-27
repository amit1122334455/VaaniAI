package com.vaani.assistant.data.storage

import android.content.Context
import com.vaani.assistant.data.model.NoteItem
import org.json.JSONArray
import org.json.JSONObject

class NotesStore(context: Context) {

    private val prefs = context.getSharedPreferences("vaani_notes", Context.MODE_PRIVATE)

    @Synchronized
    fun loadNotes(): List<NoteItem> {
        val raw = prefs.getString(KEY_NOTES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        NoteItem(
                            id = obj.optString("id"),
                            text = obj.optString("text"),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            reminderAt = if (obj.has("reminderAt") && !obj.isNull("reminderAt")) {
                                obj.optLong("reminderAt")
                            } else {
                                null
                            },
                            isDone = obj.optBoolean("isDone", false)
                        )
                    )
                }
            }.sortedByDescending { it.createdAt }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun saveNotes(notes: List<NoteItem>) {
        val arr = JSONArray()
        for (note in notes) {
            arr.put(
                JSONObject().apply {
                    put("id", note.id)
                    put("text", note.text)
                    put("createdAt", note.createdAt)
                    if (note.reminderAt != null) put("reminderAt", note.reminderAt) else put("reminderAt", JSONObject.NULL)
                    put("isDone", note.isDone)
                }
            )
        }
        prefs.edit().putString(KEY_NOTES, arr.toString()).apply()
    }

    @Synchronized
    fun addNote(text: String, reminderAt: Long? = null): NoteItem {
        val item = NoteItem(text = text.trim(), reminderAt = reminderAt)
        saveNotes(listOf(item) + loadNotes())
        return item
    }

    @Synchronized
    fun toggleDone(id: String): List<NoteItem> {
        val updated = loadNotes().map { if (it.id == id) it.copy(isDone = !it.isDone) else it }
        saveNotes(updated)
        return updated
    }

    @Synchronized
    fun deleteById(id: String): Boolean {
        val current = loadNotes()
        val updated = current.filterNot { it.id == id }
        if (updated.size == current.size) return false
        saveNotes(updated)
        return true
    }

    @Synchronized
    fun deleteByQuery(query: String): NoteItem? {
        val q = query.trim().lowercase()
        val current = loadNotes()
        val match = current.firstOrNull { it.id == query || it.text.lowercase().contains(q) } ?: return null
        saveNotes(current.filterNot { it.id == match.id })
        return match
    }

    companion object {
        private const val KEY_NOTES = "notes"
    }
}
