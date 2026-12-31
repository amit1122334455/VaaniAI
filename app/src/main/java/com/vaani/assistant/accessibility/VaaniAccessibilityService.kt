package com.vaani.assistant.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.vaani.assistant.overlay.FloatingBubbleService
import com.vaani.assistant.overlay.LiveAgentOverlayController
import com.vaani.assistant.shizuku.VaaniShizukuBridge
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Hands-free screen control service (Phase 2).
 * Reads the active screen UI hierarchy and executes tap, double-tap, scroll,
 * typing, and global navigation actions when explicitly commanded by the user.
 *
 * Security boundaries: automatically refuses to inspect or interact with
 * banking/UPI/wallet apps, password fields, or the lock screen.
 */
class VaaniAccessibilityService : AccessibilityService() {

    private data class TargetRef(
        val text: String,
        val desc: String,
        val hint: String,
        val cxPct: Int,
        val cyPct: Int,
        val resourceId: String = "",
        val bounds: ActionSafetyNet.Bounds? = null
    )

    @Volatile
    var lastScreenshotBase64: String? = null
        private set

    private val nodeCache = ConcurrentHashMap<Int, AccessibilityNodeInfo>()
    private val targetRefs = ConcurrentHashMap<Int, TargetRef>()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var autoScrollJob: Job? = null

    // v19.0 Live event-driven timestamps (0ms notificationTimeout in XML!)
    private val lastEventAtMs = AtomicLong(0L)
    private val lastWindowChangeAtMs = AtomicLong(0L)
    private val lastClickAtMs = AtomicLong(0L)
    private val lastScrollAtMs = AtomicLong(0L)
    private val supplementalDescMethod by lazy {
        runCatching { AccessibilityNodeInfo::class.java.getMethod("getSupplementalDescription") }.getOrNull()
    }

    fun isAutoScrolling(): Boolean = autoScrollJob?.isActive == true

    fun stopAutoScroll(): Boolean {
        val wasRunning = autoScrollJob?.isActive == true
        autoScrollJob?.cancel()
        autoScrollJob = null
        return wasRunning
    }

    /**
     * Smooth continuous auto-scroll (slow 680ms swipe every ~1.8s) until the user says
     * "ruko" / "stop" / "bas" or opens a banking/UPI app.
     */
    fun startAutoScroll(direction: String = "down"): JSONObject {
        val dir = direction.lowercase().trim().let { if (it == "up") "up" else "down" }
        val originPkg = rootInActiveWindow?.packageName?.toString().orEmpty()
        if (isBlockedPackage(originPkg)) {
            return failJson("Blocked on banking/UPI/wallet app for your safety.")
        }
        stopAutoScroll()
        LiveAgentOverlayController.updateStep(this, "Auto-scrolling $dir • say 'ruko'")
        val pm = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        autoScrollJob = serviceScope.launch {
            var steps = 0
            while (isActive) {
                val curPkg = rootInActiveWindow?.packageName?.toString().orEmpty()
                val stopWhy = AutoScrollSafety.stopReason(
                    originPackage = originPkg,
                    currentPackage = curPkg,
                    isScreenInteractive = pm?.isInteractive ?: true,
                    isKeyguardLocked = km?.isKeyguardLocked ?: false,
                    isBlockedApp = isBlockedPackage(curPkg),
                    stepCount = steps
                )
                if (stopWhy != null) {
                    autoScrollJob = null
                    break
                }
                scrollScreen(dir, smoothSlow = true)
                steps++
                delay(1650L)
            }
        }
        return okJson("Smooth auto-scroll ($dir) started. Say 'ruko' or 'stop' anytime.")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val now = SystemClock.uptimeMillis()
        lastEventAtMs.set(now)
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> lastWindowChangeAtMs.set(now)
            AccessibilityEvent.TYPE_VIEW_CLICKED,
            AccessibilityEvent.TYPE_VIEW_LONG_CLICKED -> lastClickAtMs.set(now)
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> lastScrollAtMs.set(now)
            else -> Unit
        }
    }

    suspend fun awaitSettled(sinceMs: Long, profile: ScreenSettler.Profile = ScreenSettler.Profile.ACTION) {
        val start = SystemClock.uptimeMillis()
        while (true) {
            val left = ScreenSettler.remainingWaitMs(
                nowMs = SystemClock.uptimeMillis(),
                startMs = start,
                sinceMs = sinceMs,
                lastEventMs = lastEventAtMs.get(),
                profile = profile
            )
            if (left <= 0L) return
            delay(left.coerceIn(16L, 90L))
        }
    }

    fun readScreenCompact(previous: JSONObject?, maxElements: Int = 48): JSONObject =
        ScreenDelta.compact(readScreenJson(), previous, maxElements)

    fun readNodeText(nodeId: Int?, targetText: String): String? {
        val root = rootInActiveWindow ?: return null
        if (isBlockedPackage(root.packageName?.toString())) return null
        val node = when {
            nodeId != null && nodeCache.containsKey(nodeId) -> nodeCache[nodeId]
            targetText.isNotBlank() -> findNodeByText(root, targetText.trim())
            else -> null
        } ?: return null
        if (node.isPassword) return null
        return node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }

    suspend fun waitForElement(targetText: String, timeoutMs: Long = 1500L): Boolean {
        val needle = targetText.trim()
        if (needle.isEmpty()) return false
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            val root = rootInActiveWindow
            if (root != null && !isBlockedPackage(root.packageName?.toString()) && findNodeByText(root, needle) != null) {
                return true
            }
            delay(90L)
        }
        return false
    }

    suspend fun scrollUntilText(targetText: String, direction: String = "down", maxScrolls: Int = 5): JSONObject {
        val needle = targetText.trim()
        if (needle.isEmpty()) return failJson("scroll_until target text is empty.")
        val capped = maxScrolls.coerceIn(1, 5)
        repeat(capped + 1) { attempt ->
            val root = rootInActiveWindow ?: return failJson("No active screen found.")
            if (isBlockedPackage(root.packageName?.toString())) {
                return failJson("Blocked on banking/UPI/wallet app for your safety.")
            }
            if (findNodeByText(root, needle) != null) {
                return okJson("Found '$needle' after $attempt scroll(s).")
                    .put("found", true)
                    .put("scrolls_done", attempt)
            }
            if (attempt < capped) {
                val sc = scrollScreen(direction)
                if (!sc.optBoolean("ok", false)) {
                    return failJson("Stopped scrolling before finding '$needle': ${sc.optString("message")}")
                        .put("found", false)
                        .put("scrolls_done", attempt)
                }
            }
        }
        return failJson("Could not find '$needle' after $capped scroll(s).")
            .put("found", false)
            .put("scrolls_done", capped)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        stopAutoScroll()
        serviceScope.cancel()
        clearNodeCache()
        if (instance === this) instance = null
    }

    private fun clearNodeCache() {
        nodeCache.clear()
        targetRefs.clear()
    }

    /**
     * Adaptive target resolution: refreshes cached node, and if detached/stale after an animation,
     * re-finds the live node matching saved (text/desc/hint) inside [root].
     */
    private fun resolveLiveNode(
        root: AccessibilityNodeInfo,
        nodeId: Int?,
        targetText: String,
        editableOnly: Boolean = false
    ): AccessibilityNodeInfo? {
        if (nodeId != null) {
            val cached = nodeCache[nodeId]
            if (cached != null) {
                val refreshed = runCatching { cached.refresh() }.getOrDefault(false)
                val rect = Rect()
                if (refreshed) cached.getBoundsInScreen(rect)
                if (refreshed && rect.width() > 0 && rect.height() > 0 && (!editableOnly || cached.isEditable)) {
                    return cached
                }
            }
            val ref = targetRefs[nodeId]
            if (ref != null) {
                val query = ref.text.ifBlank { ref.desc }.ifBlank { ref.hint }
                if (query.isNotBlank()) {
                    val found = if (editableOnly) findEditableByHint(root, query) else findNodeByText(root, query)
                    if (found != null) return found
                }
            }
        }
        return if (targetText.isNotBlank()) {
            if (editableOnly) findEditableByHint(root, targetText.trim()) else findNodeByText(root, targetText.trim())
        } else null
    }

    private fun isBlockedPackage(pkg: String?): Boolean {
        if (pkg.isNullOrBlank()) return false
        val low = pkg.lowercase()
        return blockedPackages.any { low == it || low.contains(it) }
    }

    // ─── Screen Reading ─────────────────────────────────────────────────

    fun readScreenJson(): JSONObject {
        val root = rootInActiveWindow
            ?: return JSONObject()
                .put("ok", false)
                .put("message", "No active screen content available right now.")

        val pkg = root.packageName?.toString().orEmpty()
        if (isBlockedPackage(pkg)) {
            return JSONObject()
                .put("ok", false)
                .put("package", pkg)
                .put("message", "For your safety, Bhumika does not read or control banking, UPI, or wallet apps.")
        }

        clearNodeCache()
        val items = JSONArray()
        val metrics = resources.displayMetrics
        val sw = metrics.widthPixels.coerceAtLeast(1)
        val sh = metrics.heightPixels.coerceAtLeast(1)

        var nextId = 1
        val collectedCandidates = mutableListOf<ActionSafetyNet.UiCandidate>()
        val itemObjs = mutableListOf<JSONObject>()
        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 22 || itemObjs.size >= 85) return
            if (!node.isVisibleToUser) return
            // Skip password fields completely for security
            if (node.isPassword) return

            val text = node.text?.toString()?.trim().orEmpty()
            val rawDesc = node.contentDescription?.toString()?.trim().orEmpty()
            val suppDesc = if (rawDesc.isEmpty()) {
                runCatching { (supplementalDescMethod?.invoke(node) as? CharSequence)?.toString()?.trim().orEmpty() }.getOrDefault("")
            } else ""
            val desc = rawDesc.ifEmpty { suppDesc }
            val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                node.hintText?.toString()?.trim().orEmpty()
            } else ""
            val stateDesc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                node.stateDescription?.toString()?.trim().orEmpty()
            } else ""
            val resIdFull = node.viewIdResourceName?.toString()?.trim().orEmpty()
            val clickable = node.isClickable
            val editable = node.isEditable
            val scrollable = node.isScrollable
            val checkable = node.isCheckable

            val isInteresting = text.isNotEmpty() || desc.isNotEmpty() || hint.isNotEmpty() || editable || clickable || checkable
            if (isInteresting && !(text.isEmpty() && desc.isEmpty() && hint.isEmpty() && !editable && !checkable)) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.width() > 4 && rect.height() > 4) {
                    val id = nextId++
                    val boundsObj = ActionSafetyNet.Bounds(rect.left, rect.top, rect.right, rect.bottom)
                    nodeCache[id] = node
                    val cxPct = ((rect.centerX().toFloat() / sw) * 100).toInt().coerceIn(0, 100)
                    val cyPct = ((rect.centerY().toFloat() / sh) * 100).toInt().coerceIn(0, 100)
                    targetRefs[id] = TargetRef(text, desc, hint, cxPct, cyPct, resIdFull, boundsObj)
                    collectedCandidates.add(
                        ActionSafetyNet.UiCandidate(
                            resourceId = resIdFull,
                            text = text,
                            desc = desc,
                            hint = hint,
                            bounds = boundsObj,
                            clickable = clickable,
                            editable = editable,
                            focusable = node.isFocusable,
                            enabled = node.isEnabled
                        )
                    )
                    val obj = JSONObject()
                        .put("id", id)
                        .put("cx_pct", cxPct)
                        .put("cy_pct", cyPct)
                        .put("bounds", boundsObj.toJsonArray())
                    if (resIdFull.isNotEmpty()) obj.put("res_id", ActionSafetyNet.shortResourceId(resIdFull))
                    if (text.isNotEmpty()) obj.put("text", text.take(120))
                    if (desc.isNotEmpty() && desc != text) obj.put("desc", desc.take(120))
                    if (hint.isNotEmpty() && hint != text) obj.put("hint", hint.take(80))
                    if (stateDesc.isNotEmpty()) obj.put("state", stateDesc.take(40))
                    if (checkable) obj.put("checked", node.isChecked)
                    if (editable) obj.put("editable", true)
                    if (clickable) obj.put("clickable", true)
                    if (scrollable) obj.put("scrollable", true)
                    itemObjs.add(obj)
                }
            }

            for (i in 0 until node.childCount) {
                traverse(node.getChild(i), depth + 1)
            }
        }

        traverse(root, 0)
        // ARTEMIS-style overlap detection: warn when a sibling/overlay covers a clickable node's center
        val overlappedSet = ActionSafetyNet.computeOverlappedIndices(collectedCandidates, sw, sh)
        for (idx in itemObjs.indices) {
            if (idx in overlappedSet) itemObjs[idx].put("overlapped", true)
            items.put(itemObjs[idx])
        }
        val shortApp = pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }.ifBlank { "screen" }
        LiveAgentOverlayController.updateStep(this, "Reading $shortApp (${items.length()} items)…")
        return JSONObject()
            .put("ok", true)
            .put("package", pkg)
            .put("element_count", items.length())
            .put("overlapped_count", overlappedSet.size)
            .put("elements", items)
            .put("screen_fp", computeScreenFingerprint(root).take(120))
            .put("message", "Read ${items.length()} screen element(s) from $pkg${if (overlappedSet.isNotEmpty()) " (${overlappedSet.size} overlapped)" else ""}.")
    }

    /**
     * Reads the live Accessibility tree, and when sparse (<= 3 items on Canvas/Compose/Flutter/WebView),
     * automatically enriches it with offline ML Kit Devanagari+Latin OCR elements on Android 11+.
     */
    suspend fun readScreenWithOcrFallback(): JSONObject {
        val base = readScreenJson()
        if (!base.optBoolean("ok", false)) return base
        val count = base.optInt("element_count", 0)
        if (count > 3 || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return base
        val bmp = captureRawBitmap(targetWidth = 720) ?: return base
        val m = resources.displayMetrics
        val ocrItems = try {
            OnDeviceOcrHelper.recognizeElements(bmp, m.widthPixels, m.heightPixels)
        } finally {
            runCatching { bmp.recycle() }
        }
        if (ocrItems.isEmpty()) return base
        val ocrArr = OnDeviceOcrHelper.toJsonArray(ocrItems)
        base.put("ocr_used", true)
        base.put("ocr_elements", ocrArr)
        base.put(
            "message",
            "${base.optString("message")} Accessibility tree was sparse — added ${ocrItems.size} on-device OCR text target(s) (use tap_at_percent)."
        )
        return base
    }

    private fun collectLiveCandidates(root: AccessibilityNodeInfo, maxNodes: Int = 120): List<ActionSafetyNet.UiCandidate> {
        val out = mutableListOf<ActionSafetyNet.UiCandidate>()
        val r = Rect()
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 22 || out.size >= maxNodes) return
            if (!node.isVisibleToUser || node.isPassword) return
            node.getBoundsInScreen(r)
            if (r.width() > 4 && r.height() > 4) {
                val text = node.text?.toString()?.trim().orEmpty()
                val desc = node.contentDescription?.toString()?.trim().orEmpty()
                val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString()?.trim().orEmpty() else ""
                val resId = node.viewIdResourceName?.toString()?.trim().orEmpty()
                if (text.isNotEmpty() || desc.isNotEmpty() || hint.isNotEmpty() || resId.isNotEmpty() || node.isClickable || node.isEditable) {
                    out.add(
                        ActionSafetyNet.UiCandidate(
                            resourceId = resId,
                            text = text,
                            desc = desc,
                            hint = hint,
                            bounds = ActionSafetyNet.Bounds(r.left, r.top, r.right, r.bottom),
                            clickable = node.isClickable,
                            editable = node.isEditable,
                            focusable = node.isFocusable,
                            enabled = node.isEnabled
                        )
                    )
                }
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)
                if (out.size >= maxNodes) return
            }
        }
        walk(root, 0)
        return out
    }

    // ─── Tap Element (ARTEMIS Pre-Execution Safety Net + Self-Heal!) ─────

    suspend fun tapElement(nodeId: Int?, targetText: String): JSONObject {
        val root = rootInActiveWindow
            ?: return failJson("No active screen found.")
        val pkg = root.packageName?.toString().orEmpty()
        if (isBlockedPackage(pkg)) {
            return failJson("Blocked on banking/UPI/wallet app for your safety.")
        }

        // Pre-execution XML Safety Net when referencing a saved nodeId from a prior read_screen/look_at_screen
        val savedRef = if (nodeId != null) targetRefs[nodeId] else null
        var healedPoint: Pair<Int, Int>? = null
        var safetyNote = ""
        if (savedRef != null && (savedRef.resourceId.isNotBlank() || savedRef.text.isNotBlank() || savedRef.desc.isNotBlank() || savedRef.bounds != null)) {
            val metrics = resources.displayMetrics
            val safetyTarget = ActionSafetyNet.SafetyTarget(
                resourceId = savedRef.resourceId,
                text = savedRef.text.ifBlank { savedRef.desc }.ifBlank { savedRef.hint },
                bounds = savedRef.bounds,
                origCenterX = savedRef.bounds?.centerX,
                origCenterY = savedRef.bounds?.centerY
            )
            var verdict: ActionSafetyNet.SafetyVerdict? = null
            for (attempt in 1..2) {
                val liveRoot = rootInActiveWindow ?: root
                val liveCandidates = collectLiveCandidates(liveRoot)
                val v = ActionSafetyNet.validate(safetyTarget, liveCandidates, metrics.widthPixels, metrics.heightPixels)
                verdict = v
                if (v.passed || v.category == ActionSafetyNet.SafetyCategory.BYPASSED) break
                if (attempt < 2) delay(220L)
            }
            if (verdict != null && !verdict.passed && verdict.category != ActionSafetyNet.SafetyCategory.BYPASSED) {
                val errJson = failJson(verdict.reason)
                    .put("error_category", verdict.category.code)
                    .put("verified", false)
                verdict.occupantDesc?.let { errJson.put("occupant", it) }
                if (verdict.healedCenterX != null && verdict.healedCenterY != null) {
                    val hxPct = ((verdict.healedCenterX.toFloat() / metrics.widthPixels.coerceAtLeast(1)) * 100f).toInt().coerceIn(1, 99)
                    val hyPct = ((verdict.healedCenterY.toFloat() / metrics.heightPixels.coerceAtLeast(1)) * 100f).toInt().coerceIn(1, 99)
                    errJson.put("healed_cx_pct", hxPct).put("healed_cy_pct", hyPct)
                }
                return errJson
            }
            if (verdict != null && verdict.passed && verdict.healedCenterX != null && verdict.healedCenterY != null) {
                healedPoint = verdict.healedCenterX to verdict.healedCenterY
                safetyNote = "self_healed"
            }
        }

        val liveRootNow = rootInActiveWindow ?: root
        val node: AccessibilityNodeInfo? = resolveLiveNode(liveRootNow, nodeId, targetText, editableOnly = false)

        if (node == null && healedPoint == null) {
            return failJson(
                if (targetText.isNotBlank()) "Could not find element matching '$targetText'. Call read_screen first."
                else "Provide node_id or target_text."
            ).put("error_category", ActionSafetyNet.SafetyCategory.TARGET_DISAPPEARED.code)
        }

        if (node?.isPassword == true) return failJson("Cannot interact with password fields.")

        val label = node?.text?.toString()
            ?: node?.contentDescription?.toString()
            ?: savedRef?.text?.ifBlank { savedRef.desc }
            ?: targetText.ifBlank { "element" }
        val targetRect = Rect()
        if (healedPoint != null) {
            targetRect.set(healedPoint.first - 8, healedPoint.second - 8, healedPoint.first + 8, healedPoint.second + 8)
        } else {
            node?.getBoundsInScreen(targetRect)
        }
        if (targetRect.width() > 0 && targetRect.height() > 0) {
            LiveAgentOverlayController.showTapRipple(
                this,
                targetRect.centerX().toFloat(),
                targetRect.centerY().toFloat(),
                "Tap: ${label.take(18)}"
            )
            LiveAgentOverlayController.updateStep(this, "Tap: ${label.take(18)}")
            delay(130L)
        }

        // On Instagram (Stories tray, Reel overlays, custom views), ACTION_CLICK often returns true without opening anything!
        // Use real touch gesture directly there, and verify outcome via live Accessibility events.
        val hasValidBounds = targetRect.width() > 0 && targetRect.height() > 0
        val beforeMs = SystemClock.uptimeMillis()
        val beforeFp = computeScreenFingerprint(liveRootNow)
        val preferGesture = healedPoint != null || (hasValidBounds && (
            pkg.contains("instagram", ignoreCase = true) ||
                label.contains("story", ignoreCase = true)
            ))
        var dispatched = false
        if (preferGesture && hasValidBounds) {
            dispatched = performTapGesture(targetRect.centerX().toFloat(), targetRect.centerY().toFloat())
        }

        if (!dispatched && node != null) {
            var current: AccessibilityNodeInfo? = node
            var hops = 0
            while (current != null && hops < 5) {
                if (current.isClickable) {
                    if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        dispatched = true
                    }
                    break
                }
                current = current.parent
                hops++
            }
        }

        if (!dispatched) {
            if (!hasValidBounds) return failJson("Element bounds are empty.")
            dispatched = performTapGesture(targetRect.centerX().toFloat(), targetRect.centerY().toFloat())
        }
        if (!dispatched && hasValidBounds && VaaniShizukuBridge.isReady()) {
            dispatched = FloatingBubbleService.withTouchPassthrough {
                VaaniShizukuBridge.tap(targetRect.centerX(), targetRect.centerY())
            }
        }
        if (!dispatched) return failJson("Tap gesture failed.")

        // Event-driven settle & action verification (proves tap actually landed!)
        awaitSettled(beforeMs, ScreenSettler.Profile.ACTION)
        val afterRoot = rootInActiveWindow
        val afterPkg = afterRoot?.packageName?.toString().orEmpty()
        val afterFp = computeScreenFingerprint(afterRoot)
        val proof = ScreenSettler.verifyAction(
            kind = ScreenSettler.ActionKind.TAP,
            beforeFingerprint = beforeFp,
            afterFingerprint = afterFp,
            clickEventSeen = lastClickAtMs.get() >= beforeMs,
            scrollEventSeen = lastScrollAtMs.get() >= beforeMs,
            windowChanged = lastWindowChangeAtMs.get() >= beforeMs,
            packageChanged = afterPkg.isNotBlank() && afterPkg != pkg
        )
        return okJson(
            if (proof.verified) "Tapped '${label.take(40)}' (${proof.reason}${if (safetyNote.isNotEmpty()) ", $safetyNote" else ""})."
            else "Tap sent to '${label.take(40)}', no visible change detected yet."
        )
            .put("verified", proof.verified)
            .put("proof", proof.reason)
            .put("error_category", ActionSafetyNet.SafetyCategory.NONE.code)
            .put("healed", safetyNote.isNotEmpty())
            .put("screen_fp", afterFp.take(120))
    }

    // ─── Type Text into Editable Field (WhatsApp / Insta comments / search) ─

    suspend fun typeText(
        text: String,
        nodeId: Int?,
        fieldHint: String,
        pressSend: Boolean
    ): JSONObject {
        val root = rootInActiveWindow ?: return failJson("No active screen found.")
        val pkg = root.packageName?.toString().orEmpty()
        if (isBlockedPackage(pkg)) {
            return failJson("Blocked on banking/UPI/wallet app for your safety.")
        }

        val target: AccessibilityNodeInfo? = resolveLiveNode(root, nodeId, fieldHint, editableOnly = true)
            ?: if (nodeId == null && fieldHint.isBlank()) {
                root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
                    ?: findFirstEditable(root)
            } else null

        if (target == null) {
            return failJson("No text input box found on screen. Tap the input/comment field first.")
        }
        if (target.isPassword) {
            return failJson("For your safety, Bhumika never types into password fields.")
        }

        // Ensure focus before setting text
        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val rect = Rect()
        target.getBoundsInScreen(rect)
        if (rect.width() > 0 && rect.height() > 0) {
            LiveAgentOverlayController.showCursorTyping(
                this,
                rect.centerX().toFloat(),
                rect.centerY().toFloat(),
                "Type: ${text.take(16)}"
            )
            LiveAgentOverlayController.updateStep(this, "Typing \"${text.take(22)}\"…")
            delay(145L)
            performTapGesture(rect.centerX().toFloat(), rect.centerY().toFloat())
        }

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        var typed = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        var usedShizukuInput = false
        if (!typed && VaaniShizukuBridge.isReady()) {
            // Stubborn Compose/WebView fallback via Shizuku (ASCII input text or Unicode clipboard+KEYCODE_PASTE!)
            typed = VaaniShizukuBridge.inputText(this, text)
            usedShizukuInput = typed
        }
        if (!typed) {
            return failJson("Could not type into the selected input field.")
        }

        var sendNote = ""
        if (pressSend) {
            // WhatsApp / Instagram DM / Telegram: wait for mic icon to morph into Send button,
            // then click the REAL Send button FIRST (ACTION_IME_ENTER inserts a newline in WhatsApp!).
            delay(180L)
            val freshRoot = rootInActiveWindow
            val pkg = freshRoot?.packageName?.toString().orEmpty().lowercase()
            val isChatApp = pkg.contains("whatsapp") || pkg.contains("telegram") ||
                pkg.contains("instagram") || pkg.contains("messaging") || pkg.contains("sms")
            val sendLabels = listOf("Send", "Send message", "Post", "Reply", "भेजें", "Send now")

            var clickedSend = false
            if (isChatApp && freshRoot != null) {
                val sendBtn = sendLabels.firstNotNullOfOrNull { label -> findNodeByText(freshRoot, label) }
                if (sendBtn != null) {
                    var cur: AccessibilityNodeInfo? = sendBtn
                    var hops = 0
                    while (cur != null && hops < 4) {
                        if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                            clickedSend = true
                            break
                        }
                        cur = cur.parent
                        hops++
                    }
                    if (!clickedSend) {
                        val r = Rect()
                        sendBtn.getBoundsInScreen(r)
                        if (r.width() > 0 && r.height() > 0) {
                            clickedSend = performTapGesture(r.centerX().toFloat(), r.centerY().toFloat())
                        }
                    }
                }
            }

            if (clickedSend) {
                sendNote = " and sent"
            } else {
                val imeAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                } else false

                if (imeAction && !isChatApp) {
                    sendNote = " and submitted"
                } else {
                    val fallbackBtn = freshRoot?.let {
                        (sendLabels + listOf("Search", "Done", "Go"))
                            .firstNotNullOfOrNull { label -> findNodeByText(it, label) }
                    }
                    if (fallbackBtn != null) {
                        val r = Rect()
                        fallbackBtn.getBoundsInScreen(r)
                        val clicked = fallbackBtn.performAction(AccessibilityNodeInfo.ACTION_CLICK) ||
                            (r.width() > 0 && r.height() > 0 && performTapGesture(r.centerX().toFloat(), r.centerY().toFloat()))
                        sendNote = if (clicked) " and tapped send" else ""
                    } else if (imeAction) {
                        sendNote = " and submitted"
                    }
                }
            }
        }
        return okJson("Typed \"${text.take(60)}\"$sendNote${if (usedShizukuInput) " (Shizuku)" else ""}.")
            .put("verified", typed)
            .put("via_shizuku", usedShizukuInput)
    }

    /**
     * Fast zero-API in-app Search: types query into the currently visible search bar,
     * OR taps the Search icon first, waits briefly, types query, and submits Enter!
     * Works across YouTube, Flipkart, Instagram, Amazon, Chrome, WhatsApp & Settings.
     */
    suspend fun inAppSearch(query: String): JSONObject {
        val clean = query.trim()
        if (clean.isEmpty()) return failJson("Search query is empty.")
        val root = rootInActiveWindow ?: return failJson("No active screen found.")
        val pkg = root.packageName?.toString().orEmpty()
        if (isBlockedPackage(pkg)) return failJson("Blocked on banking/UPI/wallet app for your safety.")

        LiveAgentOverlayController.updateStep(this, "Searching \"$clean\"…")

        // Step 1: Try already-visible editable field first
        var editNode = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
            ?: findEditableByHint(root, "search")
            ?: findFirstEditable(root)

        // Step 2: If no search input is open yet, tap the Search icon/bar
        if (editNode == null) {
            val searchTriggers = listOf(
                "Search YouTube", "Search for products", "Search Flipkart", "Search Amazon",
                "Search or type", "Search", "Ask Meta AI or Search", "खोजें"
            )
            val trigger = searchTriggers.firstNotNullOfOrNull { findNodeByText(root, it) }
            if (trigger != null) {
                val r = Rect()
                trigger.getBoundsInScreen(r)
                var clicked = false
                var cur: AccessibilityNodeInfo? = trigger
                var hops = 0
                while (cur != null && hops < 5) {
                    if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        clicked = true
                        break
                    }
                    cur = cur.parent
                    hops++
                }
                if (!clicked && r.width() > 0 && r.height() > 0) {
                    clicked = performTapGesture(r.centerX().toFloat(), r.centerY().toFloat())
                }
                if (clicked) {
                    delay(420L)
                    val fresh = rootInActiveWindow
                    editNode = fresh?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
                        ?: fresh?.let { findEditableByHint(it, "search") ?: findFirstEditable(it) }
                }
            }
        }

        val target = editNode ?: return failJson("No search bar found on this screen.")
        if (target.isPassword) return failJson("Cannot type into password fields.")

        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, clean)
        }
        val typed = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!typed) return failJson("Could not type search query.")

        delay(180L)
        var submitted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        } else false

        if (!submitted && VaaniShizukuBridge.isReady()) {
            submitted = VaaniShizukuBridge.pressEnter()
        }
        if (!submitted) {
            val freshRoot = rootInActiveWindow
            val submitBtn = freshRoot?.let {
                listOf("Search", "Go", "Submit", "खोजें").firstNotNullOfOrNull { lbl -> findNodeByText(it, lbl) }
            }
            submitBtn?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        return okJson("Searched '$clean'.")
    }

    // ─── Vision Screenshot Capture (Android 11+ Real Eyes!) ──────────────

    private suspend fun captureRawBitmap(targetWidth: Int = 720): Bitmap? {
        val pkg = rootInActiveWindow?.packageName?.toString().orEmpty()
        if (isBlockedPackage(pkg) || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val deferred = CompletableDeferred<Bitmap?>()
        val started = runCatching {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val bmp = runCatching {
                            val hw = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                            val soft = hw?.copy(Bitmap.Config.ARGB_8888, false)
                            hw?.recycle()
                            screenshot.hardwareBuffer.close()
                            soft
                        }.getOrNull()
                        deferred.complete(bmp)
                    }

                    override fun onFailure(errorCode: Int) {
                        deferred.complete(null)
                    }
                }
            )
            true
        }.getOrDefault(false)
        if (!started) return null
        val rawBmp = withTimeoutOrNull(3500L) { deferred.await() } ?: return null
        return if (rawBmp.width > targetWidth) {
            val ratio = targetWidth.toFloat() / rawBmp.width.toFloat()
            val targetH = (rawBmp.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(rawBmp, targetWidth, targetH, true).also {
                if (it !== rawBmp) rawBmp.recycle()
            }
        } else rawBmp
    }

    /** Lightweight raw screenshot (no Set-of-Marks badges) for Pro Mode Pixel Safety Net comparison. */
    suspend fun captureFreshRawScreenshotBase64(targetWidth: Int = 540, quality: Int = 60): String? {
        val bmp = captureRawBitmap(targetWidth) ?: return null
        return runCatching {
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }.also { runCatching { bmp.recycle() } }.getOrNull()
    }

    /** Atomic rapid coordinate tap burst (ARTEMIS click_sequence) for auto-fading menus/video controls. */
    suspend fun clickSequence(points: List<Triple<Int, Int, String>>, gapMs: Long = 65L): JSONObject {
        val pkg = rootInActiveWindow?.packageName?.toString().orEmpty()
        if (isBlockedPackage(pkg)) {
            return failJson("Blocked on banking/UPI/wallet app for your safety.")
        }
        val clamped = points.take(4)
        if (clamped.isEmpty()) return failJson("click_sequence needs at least 1 point.")
        val m = resources.displayMetrics
        val beforeMs = SystemClock.uptimeMillis()
        val beforeFp = computeScreenFingerprint(rootInActiveWindow)
        val safeGap = gapMs.coerceIn(30L, 250L)
        var succeeded = 0
        val completed = FloatingBubbleService.withTouchPassthrough {
            for ((idx, pt) in clamped.withIndex()) {
                val (xPct, yPct, lbl) = pt
                val x = m.widthPixels * (xPct.coerceIn(1, 99) / 100f)
                val y = m.heightPixels * (yPct.coerceIn(1, 99) / 100f)
                val tag = lbl.ifBlank { "Burst ${idx + 1}" }.take(20)
                LiveAgentOverlayController.showTapRipple(this, x, y, tag)
                LiveAgentOverlayController.updateStep(this, "Burst ${idx + 1}/${clamped.size}: $tag")
                val path = Path().apply { moveTo(x, y) }
                val gesture = GestureDescription.Builder()
                    .addStroke(GestureDescription.StrokeDescription(path, 0L, 45L))
                    .build()
                val ok = dispatchGestureAwait(gesture) || (VaaniShizukuBridge.isReady() && VaaniShizukuBridge.tap(x.toInt(), y.toInt()))
                if (ok) succeeded++
                if (idx < clamped.lastIndex) delay(safeGap)
            }
            succeeded == clamped.size
        }
        awaitSettled(beforeMs, ScreenSettler.Profile.ACTION)
        val afterFp = computeScreenFingerprint(rootInActiveWindow)
        val proof = ScreenSettler.verifyAction(
            kind = ScreenSettler.ActionKind.TAP,
            beforeFingerprint = beforeFp,
            afterFingerprint = afterFp,
            clickEventSeen = lastClickAtMs.get() >= beforeMs,
            scrollEventSeen = lastScrollAtMs.get() >= beforeMs,
            windowChanged = lastWindowChangeAtMs.get() >= beforeMs,
            packageChanged = false
        )
        return if (completed) {
            okJson("Executed $succeeded/${clamped.size} rapid tap(s) (${proof.reason}).")
                .put("verified", proof.verified)
                .put("proof", proof.reason)
                .put("screen_fp", afterFp.take(120))
        } else {
            failJson("Only $succeeded/${clamped.size} burst tap(s) succeeded.")
                .put("error_category", "exec_error")
                .put("verified", false)
        }
    }

    suspend fun captureScreenBase64(): Triple<Boolean, String?, String> {
        val pkg = rootInActiveWindow?.packageName?.toString().orEmpty()
        if (isBlockedPackage(pkg)) {
            return Triple(false, null, "Blocked on banking/UPI/wallet app for your safety.")
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Triple(false, null, "Vision screenshot requires Android 11+. Use read_screen instead.")
        }
        LiveAgentOverlayController.updateStep(this, "Looking at screen…")
        val deferred = CompletableDeferred<Pair<Bitmap?, Int>>()
        val started = runCatching {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val bmp = runCatching {
                            val hw = Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                            val soft = hw?.copy(Bitmap.Config.ARGB_8888, false)
                            hw?.recycle()
                            screenshot.hardwareBuffer.close()
                            soft
                        }.getOrNull()
                        deferred.complete(bmp to 0)
                    }

                    override fun onFailure(errorCode: Int) {
                        deferred.complete(null to errorCode)
                    }
                }
            )
            true
        }.getOrDefault(false)

        if (!started) {
            return Triple(false, null, "Screenshot request failed. Make sure Screen Control is enabled.")
        }
        val (rawBmp, errCode) = withTimeoutOrNull(3500L) { deferred.await() }
            ?: return Triple(false, null, "Screenshot timed out.")
        if (rawBmp == null) {
            return Triple(false, null, "Could not capture screen (error $errCode). DRM/secure screens block screenshots.")
        }

        return runCatching {
            val targetW = 720
            val origW = rawBmp.width.coerceAtLeast(1)
            val origH = rawBmp.height.coerceAtLeast(1)
            val scaledBase = if (rawBmp.width > targetW) {
                val ratio = targetW.toFloat() / rawBmp.width.toFloat()
                val targetH = (rawBmp.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(rawBmp, targetW, targetH, true).also {
                    if (it !== rawBmp) rawBmp.recycle()
                }
            } else {
                rawBmp
            }
            val scaled = scaledBase.copy(Bitmap.Config.ARGB_8888, true)
            if (scaled !== scaledBase) scaledBase.recycle()

            // Set-of-Marks (SoM): draw numbered [1], [2], [3]... badges onto clickable/editable icons
            // so the AI vision model can tap ANY unlabeled icon precisely using tap_element(node_id=N)!
            val marksNote = drawSetOfMarks(scaled, origW, origH)

            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 70, baos)
            val w = scaled.width
            val h = scaled.height
            scaled.recycle()
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            lastScreenshotBase64 = b64
            Triple(
                true,
                b64,
                "Captured live Set-of-Marks screen ($w×$h, package=$pkg). Prefer tap_element(node_id=N) using visible numbered badges, or tap_at_percent(x_pct,y_pct).$marksNote"
            )
        }.getOrElse { ex ->
            runCatching { rawBmp.recycle() }
            Triple(false, null, "Screenshot encode failed: ${ex.message}")
        }
    }

    private fun drawSetOfMarks(bmp: Bitmap, origW: Int, origH: Int): String {
        val root = rootInActiveWindow ?: return ""
        val scaleX = bmp.width.toFloat() / origW.toFloat()
        val scaleY = bmp.height.toFloat() / origH.toFloat()
        val canvas = android.graphics.Canvas(bmp)
        val badgePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(225, 6, 9, 19)
            style = android.graphics.Paint.Style.FILL
        }
        val ringPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#22D3EE")
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 2f
        }
        val txtPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#22D3EE")
            textSize = 18f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            textAlign = android.graphics.Paint.Align.CENTER
        }

        clearNodeCache()
        val rect = Rect()
        val marks = StringBuilder()
        var nextId = 1

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 18 || nextId > 36) return
            if (!node.isVisibleToUser || node.isPassword) return
            if (node.isClickable || node.isEditable) {
                node.getBoundsInScreen(rect)
                if (rect.width() >= 28 && rect.height() >= 28 && rect.right > 0 && rect.bottom > 0 && rect.left < origW && rect.top < origH) {
                    val id = nextId++
                    nodeCache[id] = node
                    val cx = (rect.centerX() * scaleX).coerceIn(16f, bmp.width - 16f)
                    val cy = (rect.centerY() * scaleY).coerceIn(16f, bmp.height - 16f)
                    canvas.drawCircle(cx, cy, 13f, badgePaint)
                    canvas.drawCircle(cx, cy, 13f, ringPaint)
                    canvas.drawText(id.toString(), cx, cy + 6f, txtPaint)
                    val lbl = (node.text?.toString()?.take(18) ?: node.contentDescription?.toString()?.take(18) ?: "").trim()
                    if (lbl.isNotEmpty() && marks.length < 700) {
                        marks.append(" [$id]=$lbl")
                    }
                }
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)
                if (nextId > 36) return
            }
        }
        walk(root, 0)
        return if (marks.isNotEmpty()) "\nMarks:$marks" else ""
    }

    // ─── Exact Percentage Coordinate Tap (Works on ANY Icon / Website Dot) ─

    suspend fun tapAtPercent(xPct: Int, yPct: Int, label: String = ""): JSONObject {
        val pkg = rootInActiveWindow?.packageName?.toString().orEmpty()
        if (isBlockedPackage(pkg)) {
            return failJson("Blocked on banking/UPI/wallet app for your safety.")
        }
        val m = resources.displayMetrics
        val x = m.widthPixels * (xPct.coerceIn(1, 99) / 100f)
        val y = m.heightPixels * (yPct.coerceIn(1, 99) / 100f)
        val tag = label.ifBlank { "Tap ($xPct%, $yPct%)" }.take(22)
        LiveAgentOverlayController.showTapRipple(this, x, y, tag)
        LiveAgentOverlayController.updateStep(this, tag)
        delay(60L)
        val ok = performTapGesture(x, y, durationMs = 55L)
        return if (ok) okJson("Tapped at ($xPct%, $yPct%): $tag.") else failJson("Tap gesture failed.")
    }

    // ─── Press & Hold / Long-Press Gesture (WhatsApp Voice Note, Menus) ──

    suspend fun longPressAtPercent(xPct: Int, yPct: Int, durationMs: Long, label: String = ""): JSONObject {
        val pkg = rootInActiveWindow?.packageName?.toString().orEmpty()
        if (isBlockedPackage(pkg)) {
            return failJson("Blocked on banking/UPI/wallet app for your safety.")
        }
        val clamped = durationMs.coerceIn(600L, 12000L)
        val m = resources.displayMetrics
        val x = m.widthPixels * (xPct.coerceIn(1, 99) / 100f)
        val y = m.heightPixels * (yPct.coerceIn(1, 99) / 100f)
        val secs = "%.1fs".format(clamped / 1000f)
        val tag = label.ifBlank { "Hold $secs" }.take(22)
        LiveAgentOverlayController.showTapRipple(this, x, y, tag, doubleTap = true)
        LiveAgentOverlayController.updateStep(this, "Holding $tag…")
        delay(100L)
        val ok = performTapGesture(x, y, durationMs = clamped)
        return if (ok) okJson("Held ($xPct%, $yPct%) for $secs.") else failJson("Long-press gesture failed.")
    }

    // ─── Double-Tap Gesture (Instagram Posts, Reels, Shorts Like!) ──────

    suspend fun doubleTapAtPercent(xPct: Int, yPct: Int): JSONObject {
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString().orEmpty()
        if (isBlockedPackage(pkg)) {
            return failJson("Blocked on banking/UPI/wallet app for your safety.")
        }
        val metrics = resources.displayMetrics
        val x = (metrics.widthPixels * (xPct.coerceIn(5, 95) / 100f))
        val y = (metrics.heightPixels * (yPct.coerceIn(5, 95) / 100f))

        LiveAgentOverlayController.showTapRipple(this, x, y, "Double Tap", doubleTap = true)
        LiveAgentOverlayController.updateStep(this, "Double Tap")
        delay(55L)
        val ok1 = performTapGesture(x, y, durationMs = 45L)
        kotlinx.coroutines.delay(95L)
        val ok2 = performTapGesture(x, y, durationMs = 45L)
        return if (ok1 && ok2) {
            okJson("Double-tapped at ($xPct%, $yPct%).")
        } else {
            failJson("Double-tap gesture failed.")
        }
    }

    // ─── Hybrid Scroll / Swipe Engine (Reels, YouTube, WhatsApp, Chrome, Home!) ─

    private fun computeScreenFingerprint(root: AccessibilityNodeInfo?): String {
        if (root == null) return "none"
        val sb = StringBuilder(root.packageName?.toString().orEmpty()).append('|')
        val r = Rect()
        var samples = 0
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 14 || samples >= 18) return
            if (!node.isVisibleToUser) return
            val t = node.text?.toString()?.trim().orEmpty()
            val d = node.contentDescription?.toString()?.trim().orEmpty()
            if (t.isNotEmpty() || d.isNotEmpty()) {
                node.getBoundsInScreen(r)
                sb.append(t.take(16)).append(d.take(10)).append('@').append(r.top / 20).append(',').append(r.left / 20).append(';')
                samples++
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)
                if (samples >= 18) return
            }
        }
        walk(root, 0)
        return sb.toString()
    }

    suspend fun scrollScreen(direction: String, smoothSlow: Boolean = false): JSONObject {
        val dir = direction.lowercase().trim()
        val initialRoot = rootInActiveWindow
        val pkg = initialRoot?.packageName?.toString().orEmpty()
        if (isBlockedPackage(pkg)) {
            return failJson("Blocked on banking/UPI/wallet app for your safety.")
        }

        // Brief settle if our own transparent overlay/trigger activity momentarily grabbed focus
        var root = initialRoot
        if (pkg == packageName) {
            delay(120L)
            root = rootInActiveWindow
        }
        val activePkg = root?.packageName?.toString().orEmpty()
        if (isBlockedPackage(activePkg)) {
            return failJson("Blocked on banking/UPI/wallet app for your safety.")
        }

        val m = resources.displayMetrics
        val w = m.widthPixels
        val h = m.heightPixels
        val isHorizontal = dir == "left" || dir == "right"
        val isReelsLike = activePkg.contains("instagram", true) ||
            activePkg.contains("tiktok", true) ||
            activePkg.contains("musically", true)

        // Compute bounds-aware swipe INSIDE the actual scrollable container (safe margins for Nothing OS edge-back!)
        val targetNode = if (!isReelsLike || isHorizontal) {
            findLargestScrollable(root ?: initialRoot ?: return failJson("No active screen."), preferHorizontal = isHorizontal)
        } else null
        val targetBox = targetNode?.let {
            val r = Rect()
            it.getBoundsInScreen(r)
            BoundsBox(r.left, r.top, r.right, r.bottom)
        }
        val seg = ScrollGeometry.computeSwipeInside(targetBox, w, h, dir)
        val sx = seg.x1.toFloat()
        val sy = seg.y1.toFloat()
        val ex = seg.x2.toFloat()
        val ey = seg.y2.toFloat()

        val beforeMs = SystemClock.uptimeMillis()
        val beforeHash = computeScreenFingerprint(root)
        val durationMs = when {
            smoothSlow -> 680L
            isReelsLike || isHorizontal -> 240L
            else -> 520L
        }

        LiveAgentOverlayController.showSwipeTrail(this, sx, sy, ex, ey, "Scroll $dir")
        LiveAgentOverlayController.updateStep(this, "Scrolling $dir…")

        // Strategy 1: Crisp touch gesture with Floating Bubble touch-passthrough!
        val gestured = FloatingBubbleService.withTouchPassthrough {
            dispatchLinearSwipe(sx, sy, ex, ey, durationMs)
        }
        if (gestured) {
            awaitSettled(beforeMs, ScreenSettler.Profile.QUICK)
            val afterRoot = rootInActiveWindow
            val afterHash = computeScreenFingerprint(afterRoot)
            val proof = ScreenSettler.verifyAction(
                kind = ScreenSettler.ActionKind.SCROLL,
                beforeFingerprint = beforeHash,
                afterFingerprint = afterHash,
                clickEventSeen = false,
                scrollEventSeen = lastScrollAtMs.get() >= beforeMs,
                windowChanged = lastWindowChangeAtMs.get() >= beforeMs,
                packageChanged = false
            )
            if (proof.verified || isReelsLike) {
                return okJson("Scrolled $dir.").put("verified", proof.verified).put("proof", proof.reason)
            }
            // Gesture completed but screen didn't move → try Strategy 2 exact directional ACTION_SCROLL!
            if (tryAccessibilityScroll(afterRoot ?: root, dir, isHorizontal)) {
                return okJson("Scrolled $dir.").put("verified", true).put("proof", "action_scroll")
            }
            // Strategy 3: Shizuku elevated input swipe when Shizuku is running & authorized
            if (VaaniShizukuBridge.isReady() &&
                FloatingBubbleService.withTouchPassthrough {
                    VaaniShizukuBridge.swipe(seg.x1, seg.y1, seg.x2, seg.y2, 300L)
                }
            ) {
                awaitSettled(beforeMs, ScreenSettler.Profile.QUICK)
                return okJson("Scrolled $dir (Shizuku).").put("verified", true).put("proof", "shizuku_swipe")
            }
            // Final retry with stronger fling for stubborn WebViews/RecyclerViews
            val retryOk = FloatingBubbleService.withTouchPassthrough {
                dispatchLinearSwipe(sx, sy, ex, ey, 360L)
            }
            return if (retryOk) okJson("Scrolled $dir.").put("verified", false).put("proof", "retry_dispatched")
            else failJson("Screen did not scroll $dir.")
        }

        // Strategy 2: Exact directional ACTION_SCROLL fallback when gesture was cancelled by system
        if (tryAccessibilityScroll(root, dir, isHorizontal) && !(isReelsLike && !isHorizontal)) {
            return okJson("Scrolled $dir.")
        }
        // Strategy 3: Shizuku elevated input swipe fallback
        if (VaaniShizukuBridge.isReady() &&
            FloatingBubbleService.withTouchPassthrough {
                VaaniShizukuBridge.swipe(seg.x1, seg.y1, seg.x2, seg.y2, 260L)
            }
        ) {
            return okJson("Scrolled $dir (Shizuku).")
        }
        return failJson("Scroll gesture failed ($dir). Enable Screen Control or Shizuku in Studio → Access.")
    }

    private suspend fun dispatchLinearSwipe(sx: Float, sy: Float, ex: Float, ey: Float, durationMs: Long): Boolean {
        val path = Path().apply {
            moveTo(sx, sy)
            lineTo(ex, ey)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(140L, 650L)))
            .build()
        return dispatchGestureAwait(gesture)
    }

    private fun tryAccessibilityScroll(root: AccessibilityNodeInfo?, dir: String, horizontal: Boolean): Boolean {
        if (root == null) return false
        val pkg = root.packageName?.toString().orEmpty()
        // Never use ACTION_SCROLL_FORWARD on Instagram vertical Reels (slides sideways into DMs!)
        if (!horizontal && pkg.contains("instagram", true)) return false
        val scrollable = findLargestScrollable(root, preferHorizontal = horizontal) ?: return false
        val exactAction = when (dir) {
            "up" -> AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_UP
            "down" -> AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_DOWN
            "left" -> AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_LEFT
            "right" -> AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_RIGHT
            else -> AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_DOWN
        }
        if (runCatching { scrollable.actionList.any { it.id == exactAction.id } && scrollable.performAction(exactAction.id) }.getOrDefault(false)) {
            return true
        }
        val along = when (dir) {
            "up", "right" -> AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            else -> AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        }
        return runCatching { scrollable.performAction(along) }.getOrDefault(false)
    }

    /** Direct raw swipe gesture (exact fling for swipe up/down/left/right on Home/Reels/apps!). */
    suspend fun swipeGesture(direction: String): JSONObject {
        val dir = direction.lowercase().trim()
        val pkg = rootInActiveWindow?.packageName?.toString().orEmpty()
        if (isBlockedPackage(pkg)) return failJson("Blocked on banking/UPI/wallet app for your safety.")
        val m = resources.displayMetrics
        val w = m.widthPixels
        val h = m.heightPixels
        // For explicit "swipe up" = finger moves bottom→top (same geometry as scroll down); "swipe down" = top→bottom
        val geomDir = when (dir) {
            "up" -> "down"
            "down" -> "up"
            else -> dir
        }
        val seg = ScrollGeometry.computeSwipeInside(null, w, h, geomDir)
        LiveAgentOverlayController.showSwipeTrail(this, seg.x1.toFloat(), seg.y1.toFloat(), seg.x2.toFloat(), seg.y2.toFloat(), "Swipe $dir")
        val ok = FloatingBubbleService.withTouchPassthrough {
            dispatchLinearSwipe(seg.x1.toFloat(), seg.y1.toFloat(), seg.x2.toFloat(), seg.y2.toFloat(), 220L) ||
                (VaaniShizukuBridge.isReady() && VaaniShizukuBridge.swipe(seg.x1, seg.y1, seg.x2, seg.y2, 220L))
        }
        return if (ok) okJson("Swiped $dir.") else failJson("Swipe failed.")
    }

    /**
     * Swipe-handle fallback for Nothing OS / Google Dialer incoming call screens
     * where Answer/Decline is a draggable handle rather than a clickable button.
     */
    suspend fun swipeHandleForCall(answer: Boolean): Boolean {
        val m = resources.displayMetrics
        val w = m.widthPixels.toFloat()
        val h = m.heightPixels.toFloat()
        val (sx, sy, ex, ey) = if (answer) {
            // Classic vertical swipe UP from bottom-center handle to accept incoming call
            listOf(w * 0.50f, h * 0.76f, w * 0.50f, h * 0.36f)
        } else {
            // Classic vertical swipe DOWN from call handle to reject incoming call
            listOf(w * 0.50f, h * 0.70f, w * 0.50f, h * 0.90f)
        }
        LiveAgentOverlayController.showSwipeTrail(this, sx, sy, ex, ey, if (answer) "Answer swipe" else "Decline swipe")
        return dispatchLinearSwipe(sx, sy, ex, ey, 340L)
    }

    /**
     * Finds and taps the first real (non-Sponsored / non-Ad) video result currently visible on YouTube!
     * Lets "YouTube pe Teri Aadat chalao" & "isko play karo" actually PLAY the video automatically!
     */
    suspend fun tapFirstYouTubeVideo(): JSONObject {
        val root = rootInActiveWindow ?: return failJson("No active YouTube screen.")
        val pkg = root.packageName?.toString().orEmpty()
        if (!pkg.contains("youtube", true)) {
            return failJson("YouTube is not on screen.")
        }
        val m = resources.displayMetrics
        val sh = m.heightPixels
        val sw = m.widthPixels
        val r = Rect()

        // Find top-most real video card between 16% and 78% screen height (skips search bar, Sponsored ads & bottom nav!)
        var bestNode: AccessibilityNodeInfo? = null
        var bestTop = Int.MAX_VALUE
        var bestRect = Rect()

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 18 || !node.isVisibleToUser) return
            val label = buildString {
                node.text?.let { append(it).append(' ') }
                node.contentDescription?.let { append(it) }
            }.lowercase()

            if (node.isClickable && label.length >= 12) {
                val isAdOrChrome = label.contains("sponsored") ||
                    label.contains("ad ") ||
                    label.contains("install") ||
                    label.contains("shop now") ||
                    label.contains("search youtube") ||
                    label.contains("navigate up") ||
                    label.contains("more options") ||
                    label.contains("subscribe") ||
                    label.contains("play video") || // skip tiny mini-player controls
                    label.contains("pause video") ||
                    label.contains("close mini") ||
                    label.contains("dismiss")
                if (!isAdOrChrome) {
                    node.getBoundsInScreen(r)
                    val wideEnough = r.width() >= (sw * 0.65f)
                    val tallEnough = r.height() >= (sh * 0.14f)
                    val inFeedBand = r.top >= (sh * 0.11f) && r.centerY() <= (sh * 0.78f)
                    if (wideEnough && tallEnough && inFeedBand && r.top < bestTop) {
                        bestTop = r.top
                        bestNode = node
                        bestRect = Rect(r)
                    }
                }
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)
            }
        }
        walk(root, 0)

        val target = bestNode
        if (target != null) {
            val cx = bestRect.centerX().toFloat()
            val cy = (bestRect.top + bestRect.height() * 0.40f)
            LiveAgentOverlayController.showTapRipple(this, cx, cy, "Playing video…")
            if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return okJson("Playing YouTube video.")
            }
            if (performTapGesture(cx, cy)) {
                return okJson("Playing YouTube video.")
            }
        }

        // Smart visual fallback: tap the upper-middle first result thumbnail directly (50%, 30%)!
        val fx = sw * 0.50f
        val fy = sh * 0.30f
        LiveAgentOverlayController.showTapRipple(this, fx, fy, "Playing first result…")
        return if (performTapGesture(fx, fy)) {
            okJson("Tapped first YouTube result.")
        } else {
            failJson("Could not tap YouTube video.")
        }
    }

    fun isYouTubeForeground(): Boolean =
        rootInActiveWindow?.packageName?.toString()?.contains("youtube", true) == true

    private fun findLargestScrollable(root: AccessibilityNodeInfo, preferHorizontal: Boolean = false): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0L
        val r = Rect()
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 20 || !node.isVisibleToUser) return
            if (node.isScrollable) {
                val cls = node.className?.toString().orEmpty().lowercase()
                val looksHorizontal = cls.contains("horizontal") || cls.contains("viewpager") || cls.contains("gallery")
                val scoreMultiplier = when {
                    preferHorizontal && looksHorizontal -> 3L
                    !preferHorizontal && !looksHorizontal -> 3L
                    else -> 1L
                }
                node.getBoundsInScreen(r)
                val area = r.width().toLong() * r.height().toLong() * scoreMultiplier
                if (area > bestArea && r.height() > 100 && r.width() > 100) {
                    best = node
                    bestArea = area
                }
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)
            }
        }
        walk(root, 0)
        return best
    }

    /** Fast synchronous click helper for incoming call Answer/Decline or panel toggles. */
    fun tapFirstMatchingSync(keywords: List<String>): Boolean {
        val root = rootInActiveWindow ?: return false
        for (kw in keywords) {
            val node = findNodeByText(root, kw) ?: continue
            var cur: AccessibilityNodeInfo? = node
            var hops = 0
            while (cur != null && hops < 5) {
                if (cur.isClickable && cur.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                    return true
                }
                cur = cur.parent
                hops++
            }
        }
        return false
    }

    // ─── Global Android Navigation Actions ──────────────────────────────

    fun doGlobalAction(action: String): JSONObject {
        val code = when (action.lowercase()) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            "screenshot" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) GLOBAL_ACTION_TAKE_SCREENSHOT else return failJson("Screenshot requires Android 9+.")
            else -> return failJson("Unknown global action '$action'.")
        }
        val ok = performGlobalAction(code) || (action.lowercase() == "notifications" && performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS))
        return if (ok) okJson("Performed $action.") else failJson("Could not perform $action.")
    }

    // ─── Helpers ────────────────────────────────────────────────────────

    private suspend fun performTapGesture(x: Float, y: Float, durationMs: Long = 55L): Boolean =
        FloatingBubbleService.withTouchPassthrough {
            val path = Path().apply { moveTo(x, y) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs))
                .build()
            dispatchGestureAwait(gesture) || (
                VaaniShizukuBridge.isReady() &&
                    if (durationMs >= 450L) VaaniShizukuBridge.longPress(x.toInt(), y.toInt(), durationMs)
                    else VaaniShizukuBridge.tap(x.toInt(), y.toInt())
                )
        }

    private suspend fun dispatchGestureAwait(gesture: GestureDescription): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        val started = dispatchGesture(
            gesture,
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    deferred.complete(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    deferred.complete(false)
                }
            },
            null
        )
        if (!started) return false
        return withTimeoutOrNull(1800L) { deferred.await() } ?: false
    }

    private fun findNodeByText(root: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        val q = query.lowercase()
        var partialMatch: AccessibilityNodeInfo? = null
        fun walk(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
            if (node == null || depth > 22 || !node.isVisibleToUser || node.isPassword) return null
            val t = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val d = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            if (t == q || d == q) return node
            if (partialMatch == null && ((t.isNotEmpty() && t.contains(q)) || (d.isNotEmpty() && d.contains(q)))) {
                partialMatch = node
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)?.let { return it }
            }
            return null
        }
        return walk(root, 0) ?: partialMatch
    }

    private fun findEditableByHint(root: AccessibilityNodeInfo, hintQuery: String): AccessibilityNodeInfo? {
        val q = hintQuery.lowercase()
        fun walk(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
            if (node == null || depth > 22 || !node.isVisibleToUser || node.isPassword) return null
            if (node.isEditable) {
                val t = node.text?.toString()?.lowercase().orEmpty()
                val d = node.contentDescription?.toString()?.lowercase().orEmpty()
                val h = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString()?.lowercase().orEmpty() else ""
                if (t.contains(q) || d.contains(q) || h.contains(q)) return node
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)?.let { return it }
            }
            return null
        }
        return walk(root, 0) ?: findFirstEditable(root)
    }

    private fun findFirstEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        fun walk(node: AccessibilityNodeInfo?, depth: Int): AccessibilityNodeInfo? {
            if (node == null || depth > 22 || !node.isVisibleToUser || node.isPassword) return null
            if (node.isEditable) return node
            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)?.let { return it }
            }
            return null
        }
        return walk(root, 0)
    }

    private fun okJson(msg: String) = JSONObject().put("ok", true).put("message", msg)
    private fun failJson(msg: String) = JSONObject().put("ok", false).put("message", msg)

    companion object {
        @Volatile
        var instance: VaaniAccessibilityService? = null
            private set

        fun isEnabled(context: Context): Boolean {
            if (instance != null) return true
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabledServices.contains(context.packageName) &&
                enabledServices.contains(VaaniAccessibilityService::class.java.simpleName)
        }

        // Security guardrail: never inspect or automate banking, UPI, or wallet apps.
        private val blockedPackages = listOf(
            "com.google.android.apps.nbu.paisa.user", // Google Pay
            "com.phonepe.app",
            "net.one97.paytm",
            "in.org.npci.upiapp", // BHIM
            "in.amazon.mShop.android.shopping.pay",
            "com.cred.club",
            "com.mobikwik",
            "com.freecharge",
            "com.sbi.",
            "com.csam.icici.",
            "com.snapwork.hdfc",
            "com.axis.mobile",
            "com.kotak.",
            "com.msf.kbank",
            "com.android.systemui.keyguard"
        )
    }
}
