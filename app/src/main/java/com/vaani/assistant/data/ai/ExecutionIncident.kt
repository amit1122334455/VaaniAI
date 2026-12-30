package com.vaani.assistant.data.ai

import org.json.JSONObject

/**
 * Structured execution failure report & loop-stagnation guard modeled on Google ARTEMIS's
 * incidents.py + Flash stagnation protocol (Apache-2.0).
 */
data class ExecutionIncident(
    val kind: String, // "safety_net" or "exec_error"
    val category: String,
    val reason: String,
    val toolName: String,
    val stepNumber: Int,
    val consecutiveFailures: Int,
    val evidence: Map<String, String> = emptyMap()
) {
    fun toPromptNote(): String = buildString {
        append("[INCIDENT #").append(consecutiveFailures)
        append(" | ").append(kind).append('/').append(category).append("] ")
        append(toolName).append(" at step ").append(stepNumber).append(": ").append(reason.take(180))
        if (evidence.isNotEmpty()) {
            append(" | evidence=").append(evidence.entries.joinToString(", ") { "${it.key}:${it.value}" }.take(140))
        }
        append(". ")
        append(
            when (category) {
                "target_occupied" -> "Something overlaps that target — dismiss the popup/banner or call look_at_screen."
                "target_shifted" -> "The element moved — re-read screen or use the updated bounds."
                "target_disappeared" -> "The element vanished — wait briefly, scroll, or call read_screen / look_at_screen."
                else -> "Diagnose the screen state before retrying."
            }
        )
    }

    fun toJson(): JSONObject = JSONObject()
        .put("kind", kind)
        .put("category", category)
        .put("reason", reason)
        .put("tool", toolName)
        .put("step", stepNumber)
        .put("consecutive_failures", consecutiveFailures)
        .apply {
            if (evidence.isNotEmpty()) {
                val ev = JSONObject()
                evidence.forEach { (k, v) -> ev.put(k, v) }
                put("evidence", ev)
            }
        }

    companion object {
        const val KIND_SAFETY_NET = "safety_net"
        const val KIND_EXEC_ERROR = "exec_error"
    }
}

class StagnationTracker(private val repeatLimit: Int = 2) {
    var consecutiveFailures: Int = 0
        private set
    private var lastActionKey: String = ""
    private var lastScreenSig: String = ""
    private var sameNoOpCount: Int = 0
    var openIncident: ExecutionIncident? = null
        private set

    fun buildActionKey(toolName: String, args: JSONObject): String {
        val compact = args.toString().take(120)
        return "$toolName:$compact"
    }

    /**
     * Records a tool turn and returns an optional recovery directive if a failure incident
     * occurred or if the exact same action failed to change the screen [repeatLimit] times.
     */
    fun record(
        stepNumber: Int,
        toolName: String,
        args: JSONObject,
        ok: Boolean,
        verified: Boolean,
        category: String,
        reason: String,
        screenSig: String,
        evidence: Map<String, String> = emptyMap()
    ): String? {
        val actionKey = buildActionKey(toolName, args)
        val isSafetyBlock = category == "target_occupied" || category == "target_shifted" || category == "target_disappeared"
        val notes = mutableListOf<String>()

        if (!ok || isSafetyBlock) {
            consecutiveFailures++
            val inc = ExecutionIncident(
                kind = if (isSafetyBlock) ExecutionIncident.KIND_SAFETY_NET else ExecutionIncident.KIND_EXEC_ERROR,
                category = category.ifBlank { "general" },
                reason = reason,
                toolName = toolName,
                stepNumber = stepNumber,
                consecutiveFailures = consecutiveFailures,
                evidence = evidence
            )
            openIncident = inc
            notes.add(inc.toPromptNote())
        } else {
            consecutiveFailures = 0
            openIncident = null
        }

        // Ignore pure read/wait actions for stagnation detection
        val isReadOnly = toolName in setOf("read_screen", "look_at_screen", "read_notifications", "get_device_status", "lookup_contact")
        val noVisibleChange = !verified || (screenSig.isNotBlank() && screenSig == lastScreenSig)
        if (!isReadOnly && actionKey == lastActionKey && noVisibleChange) {
            sameNoOpCount++
        } else if (!isReadOnly) {
            sameNoOpCount = if (!verified) 1 else 0
            lastActionKey = actionKey
        }
        if (screenSig.isNotBlank()) lastScreenSig = screenSig

        if (sameNoOpCount >= repeatLimit) {
            notes.add(
                "[STAGNATION GUARD] You repeated '$toolName' $sameNoOpCount times with no screen change. " +
                    "STOP repeating the exact same target — call look_at_screen, scroll_screen, press back to clear overlays, or try click_sequence / another path."
            )
        }

        return notes.takeIf { it.isNotEmpty() }?.joinToString("\n")
    }
}
