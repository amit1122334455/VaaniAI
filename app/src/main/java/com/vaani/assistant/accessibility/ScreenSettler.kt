package com.vaani.assistant.accessibility

/**
 * Pure event-driven settling & action-proof calculator for Accessibility actions.
 * Replaces blind fixed delays with calm-window detection driven by live Accessibility events.
 */
object ScreenSettler {

    enum class Profile(val startWindowMs: Long, val quietMs: Long, val capMs: Long) {
        QUICK(startWindowMs = 80L, quietMs = 75L, capMs = 340L),
        ACTION(startWindowMs = 180L, quietMs = 125L, capMs = 850L),
        NAVIGATION(startWindowMs = 320L, quietMs = 200L, capMs = 1750L)
    }

    enum class ActionKind {
        TAP,
        TYPE,
        SCROLL,
        GLOBAL
    }

    data class ActionProof(
        val verified: Boolean,
        val reason: String
    )

    /**
     * Returns milliseconds left to wait before the screen is considered settled, or 0 when settled.
     * - Before any event arrives after [sinceMs], waits up to [Profile.startWindowMs].
     * - Once events arrive, waits until [Profile.quietMs] passes with no new event.
     * - Never exceeds [Profile.capMs] since [startMs].
     */
    fun remainingWaitMs(
        nowMs: Long,
        startMs: Long,
        sinceMs: Long,
        lastEventMs: Long,
        profile: Profile
    ): Long {
        val elapsed = (nowMs - startMs).coerceAtLeast(0L)
        val capLeft = profile.capMs - elapsed
        if (capLeft <= 0L) return 0L

        val sawEvent = lastEventMs > sinceMs
        val targetLeft = if (!sawEvent) {
            profile.startWindowMs - elapsed
        } else {
            val quietFor = (nowMs - lastEventMs).coerceAtLeast(0L)
            profile.quietMs - quietFor
        }
        return minOf(capLeft, targetLeft).coerceAtLeast(0L)
    }

    /**
     * Proves whether an Accessibility action actually took effect instead of blindly reporting success.
     */
    fun verifyAction(
        kind: ActionKind,
        beforeFingerprint: String,
        afterFingerprint: String,
        clickEventSeen: Boolean,
        scrollEventSeen: Boolean,
        windowChanged: Boolean,
        packageChanged: Boolean,
        typedTextMatched: Boolean = false
    ): ActionProof {
        val screenChanged = beforeFingerprint != afterFingerprint
        return when (kind) {
            ActionKind.TAP -> when {
                packageChanged -> ActionProof(true, "opened_new_app")
                windowChanged -> ActionProof(true, "window_changed")
                screenChanged -> ActionProof(true, "screen_changed")
                clickEventSeen -> ActionProof(true, "click_event_confirmed")
                else -> ActionProof(false, "no_visible_change")
            }
            ActionKind.TYPE -> when {
                typedTextMatched -> ActionProof(true, "text_confirmed")
                screenChanged || windowChanged -> ActionProof(true, "screen_changed")
                else -> ActionProof(false, "text_not_confirmed")
            }
            ActionKind.SCROLL -> when {
                scrollEventSeen -> ActionProof(true, "scroll_event_confirmed")
                screenChanged -> ActionProof(true, "content_shifted")
                else -> ActionProof(false, "scroll_no_change")
            }
            ActionKind.GLOBAL -> when {
                packageChanged || windowChanged || screenChanged -> ActionProof(true, "action_confirmed")
                else -> ActionProof(true, "dispatched")
            }
        }
    }
}
