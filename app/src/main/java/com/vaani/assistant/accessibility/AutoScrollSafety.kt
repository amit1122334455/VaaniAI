package com.vaani.assistant.accessibility

/**
 * Pure safety checks controlling when continuous auto-scroll must stop automatically.
 */
object AutoScrollSafety {
    const val MAX_AUTO_SCROLL_STEPS = 45
    const val OWN_PACKAGE = "com.vaani.assistant"

    fun stopReason(
        originPackage: String,
        currentPackage: String,
        isScreenInteractive: Boolean,
        isKeyguardLocked: Boolean,
        isBlockedApp: Boolean,
        stepCount: Int,
        maxSteps: Int = MAX_AUTO_SCROLL_STEPS
    ): String? = when {
        !isScreenInteractive || isKeyguardLocked -> "screen_off"
        isBlockedApp -> "blocked_app"
        stepCount >= maxSteps -> "max_steps"
        originPackage.isNotBlank() &&
            currentPackage.isNotBlank() &&
            currentPackage != OWN_PACKAGE &&
            currentPackage != originPackage -> "app_changed"
        else -> null
    }
}
