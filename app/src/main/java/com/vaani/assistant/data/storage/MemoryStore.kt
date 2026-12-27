package com.vaani.assistant.data.storage

import android.content.Context
import com.vaani.assistant.data.model.MemoryFact
import org.json.JSONArray
import org.json.JSONObject

class MemoryStore(context: Context) {

    private val prefs = context.getSharedPreferences("vaani_memory", Context.MODE_PRIVATE)

    @Synchronized
    fun loadFacts(): List<MemoryFact> {
        val raw = prefs.getString(KEY_FACTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        MemoryFact(
                            id = obj.optString("id"),
                            fact = obj.optString("fact"),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }.sortedByDescending { it.createdAt }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun addFact(fact: String): MemoryFact {
        val clean = fact.trim()
        val current = loadFacts()
        val existing = current.firstOrNull { it.fact.equals(clean, ignoreCase = true) }
        if (existing != null) return existing
        val item = MemoryFact(fact = clean)
        saveFacts((listOf(item) + current).take(50))
        return item
    }

    @Synchronized
    fun deleteFact(id: String): List<MemoryFact> {
        val updated = loadFacts().filterNot { it.id == id }
        saveFacts(updated)
        return updated
    }

    @Synchronized
    fun clear() {
        prefs.edit().remove(KEY_FACTS).apply()
    }

    private fun saveFacts(facts: List<MemoryFact>) {
        val arr = JSONArray()
        for (f in facts) {
            arr.put(
                JSONObject().apply {
                    put("id", f.id)
                    put("fact", f.fact)
                    put("createdAt", f.createdAt)
                }
            )
        }
        prefs.edit().putString(KEY_FACTS, arr.toString()).apply()
    }

    companion object {
        private const val KEY_FACTS = "facts"
    }
}
