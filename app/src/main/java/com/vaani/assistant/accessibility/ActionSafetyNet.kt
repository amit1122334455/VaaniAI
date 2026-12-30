package com.vaani.assistant.accessibility

import org.json.JSONArray
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure JVM pre-execution XML Safety Net modeled on Google ARTEMIS's precondition_xml.py (Apache-2.0).
 *
 * Scores live UI candidates against the previously observed target using weighted signals:
 * resource-id (0.5), normalized text similarity (0.4), bounds IoU (0.3), and coordinate containment (0.3),
 * with size-mismatch guard, resolution-scaled distance decay, conservative coordinate self-healing,
 * and structured failure classification (shifted / occupied / disappeared).
 */
object ActionSafetyNet {

    private const val W_ID = 0.5
    private const val W_TEXT = 0.4
    private const val W_BOUNDS = 0.3
    private const val W_COORD = 0.3

    private val REF_DIAGONAL = sqrt(1080.0 * 1080.0 + 2400.0 * 2400.0)
    private val BADGE_PARENS_REGEX = Regex("""\(\d+\+?\)""")
    private val BADGE_BRACKETS_REGEX = Regex("""\[\d+\+?]""")
    private val PUNCT_REGEX = Regex("""[^\p{L}\p{N}\s]""")

    enum class SafetyCategory(val code: String) {
        NONE("none"),
        TARGET_DISAPPEARED("target_disappeared"),
        TARGET_SHIFTED("target_shifted"),
        TARGET_OCCUPIED("target_occupied"),
        BYPASSED("xml_bypassed")
    }

    data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = (right - left).coerceAtLeast(0)
        val height: Int get() = (bottom - top).coerceAtLeast(0)
        val centerX: Int get() = left + width / 2
        val centerY: Int get() = top + height / 2
        val area: Long get() = width.toLong() * height.toLong()

        fun isValid(): Boolean = width > 0 && height > 0

        fun contains(x: Int, y: Int): Boolean = x in left..right && y in top..bottom

        fun iou(other: Bounds): Double {
            if (!isValid() || !other.isValid()) return 0.0
            val li = max(left, other.left)
            val ti = max(top, other.top)
            val ri = min(right, other.right)
            val bi = min(bottom, other.bottom)
            if (ri <= li || bi <= ti) return 0.0
            val inter = (ri - li).toDouble() * (bi - ti).toDouble()
            val union = area.toDouble() + other.area.toDouble() - inter
            return if (union > 0.0) inter / union else 0.0
        }

        fun sizeMismatchWith(other: Bounds): Boolean {
            if (!isValid() || !other.isValid()) return false
            val rw = max(width, other.width).toDouble() / min(width, other.width).toDouble()
            val rh = max(height, other.height).toDouble() / min(height, other.height).toDouble()
            return rw > 2.5 || rh > 2.5
        }

        fun isStrictlyInside(outer: Bounds, tolerancePx: Int = 4): Boolean =
            left >= outer.left - tolerancePx &&
                top >= outer.top - tolerancePx &&
                right <= outer.right + tolerancePx &&
                bottom <= outer.bottom + tolerancePx

        fun toJsonArray(): JSONArray = JSONArray().put(left).put(top).put(right).put(bottom)
    }

    data class UiCandidate(
        val resourceId: String = "",
        val text: String = "",
        val desc: String = "",
        val hint: String = "",
        val bounds: Bounds,
        val clickable: Boolean = false,
        val editable: Boolean = false,
        val focusable: Boolean = false,
        val enabled: Boolean = true,
        val windowLayer: Int = 0
    ) {
        val combinedLabel: String
            get() = buildString {
                if (text.isNotBlank()) append(text)
                if (desc.isNotBlank() && desc != text) {
                    if (isNotEmpty()) append(' ')
                    append(desc)
                }
                if (hint.isNotBlank() && hint != text && hint != desc) {
                    if (isNotEmpty()) append(' ')
                    append(hint)
                }
            }.trim()

        val isInteractive: Boolean
            get() = clickable || editable || focusable
    }

    data class SafetyTarget(
        val resourceId: String = "",
        val text: String = "",
        val bounds: Bounds? = null,
        val origCenterX: Int? = null,
        val origCenterY: Int? = null
    )

    data class SafetyVerdict(
        val passed: Boolean,
        val category: SafetyCategory,
        val reason: String,
        val score: Double = 0.0,
        val matchedCandidate: UiCandidate? = null,
        val healedCenterX: Int? = null,
        val healedCenterY: Int? = null,
        val occupantDesc: String? = null,
        val occupantBounds: Bounds? = null,
        val shiftedDistancePx: Double = 0.0
    )

    private data class ScoredCandidate(
        val candidate: UiCandidate,
        val score: Double,
        val identityScore: Double,
        val distance: Double,
        val idMatch: Boolean
    )

    fun normalizeText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw.lowercase()
            .replace(BADGE_PARENS_REGEX, "")
            .replace(BADGE_BRACKETS_REGEX, "")
            .replace(PUNCT_REGEX, "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    fun textSimilarity(normTarget: String, normCandidate: String): Double {
        if (normTarget.isEmpty() || normCandidate.isEmpty()) return 0.0
        if (normTarget == normCandidate) return 1.0
        if (normCandidate.contains(normTarget) || normTarget.contains(normCandidate)) return 0.8
        return similarityRatio(normTarget.take(96), normCandidate.take(96))
    }

    private fun similarityRatio(a: String, b: String): Double {
        val m = a.length
        val n = b.length
        if (m == 0 && n == 0) return 1.0
        if (m == 0 || n == 0) return 0.0
        val prev = IntArray(n + 1) { it }
        val curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..n) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            System.arraycopy(curr, 0, prev, 0, n + 1)
        }
        val maxLen = max(m, n).toDouble()
        return (1.0 - prev[n].toDouble() / maxLen).coerceIn(0.0, 1.0)
    }

    fun shortResourceId(fullId: String): String {
        if (fullId.isBlank()) return ""
        return fullId.substringAfter(":id/", fullId.substringAfterLast('/')).take(48)
    }

    fun validate(
        target: SafetyTarget,
        candidates: List<UiCandidate>,
        screenWidth: Int,
        screenHeight: Int
    ): SafetyVerdict {
        val hasTargetMeta = target.resourceId.isNotBlank() ||
            target.text.isNotBlank() ||
            (target.bounds != null && target.bounds.isValid())
        if (!hasTargetMeta) {
            return SafetyVerdict(passed = true, category = SafetyCategory.NONE, reason = "no_metadata")
        }

        val usable = candidates.filter { it.bounds.isValid() }
        if (usable.isEmpty()) {
            return SafetyVerdict(
                passed = false,
                category = SafetyCategory.BYPASSED,
                reason = "Live hierarchy empty or invalid."
            )
        }

        val w = screenWidth.coerceAtLeast(1)
        val h = screenHeight.coerceAtLeast(1)
        val scaleFactor = sqrt(w.toDouble() * w + h.toDouble() * h) / REF_DIAGONAL
        val normTarget = normalizeText(target.text)
        val origX = target.origCenterX ?: target.bounds?.centerX
        val origY = target.origCenterY ?: target.bounds?.centerY

        val scored = usable.map { cand ->
            val elemNorm = normalizeText(cand.combinedLabel)
            val idMatch = target.resourceId.isNotBlank() &&
                cand.resourceId.isNotBlank() &&
                (cand.resourceId == target.resourceId ||
                    shortResourceId(cand.resourceId) == shortResourceId(target.resourceId))

            var textScore = textSimilarity(normTarget, elemNorm)
            var boundsScore = target.bounds?.iou(cand.bounds) ?: 0.0
            var containsCoord = origX != null && origY != null && cand.bounds.contains(origX, origY)
            val sizeMismatch = target.bounds?.sizeMismatchWith(cand.bounds) ?: false

            if (sizeMismatch && !idMatch) {
                textScore = 0.0
                boundsScore = 0.0
                containsCoord = false
            }

            var sigSum = 0.0
            var wSum = 0.0
            var idSum = 0.0
            var idWSum = 0.0

            if (target.resourceId.isNotBlank()) {
                wSum += W_ID
                idWSum += W_ID
                val v = when {
                    idMatch -> 1.0
                    cand.resourceId.isBlank() -> 0.3
                    else -> -0.5
                }
                sigSum += W_ID * v
                idSum += W_ID * v
            }
            if (target.text.isNotBlank()) {
                wSum += W_TEXT
                idWSum += W_TEXT
                val v = if (normTarget.isNotEmpty() && elemNorm.isNotEmpty()) textScore else 0.0
                sigSum += W_TEXT * v
                idSum += W_TEXT * v
            }
            if (target.bounds != null && target.bounds.isValid()) {
                wSum += W_BOUNDS
                sigSum += W_BOUNDS * boundsScore
            }
            if (origX != null && origY != null) {
                wSum += W_COORD
                sigSum += W_COORD * (if (containsCoord) 1.0 else 0.0)
            }

            val baseScore = if (wSum > 0.0) sigSum / wSum else 1.0
            val identityScore = if (idWSum > 0.0) idSum / idWSum else 1.0
            val dist = if (origX != null && origY != null) {
                val dx = (cand.bounds.centerX - origX).toDouble()
                val dy = (cand.bounds.centerY - origY).toDouble()
                sqrt(dx * dx + dy * dy)
            } else 0.0
            val decay = max(0.5, 1.0 - dist / 800.0)

            ScoredCandidate(
                candidate = cand,
                score = baseScore * decay,
                identityScore = identityScore,
                distance = dist,
                idMatch = idMatch
            )
        }.sortedByDescending { it.score }

        val best = scored.first()
        val threshold = if (best.distance <= 150.0 * scaleFactor) 0.55 else 0.75

        if (best.score >= threshold) {
            val healLimit = 200.0 * scaleFactor
            val moved = origX != null && origY != null &&
                (abs(best.candidate.bounds.centerX - origX) > 3 || abs(best.candidate.bounds.centerY - origY) > 3)
            val heal = moved && best.distance <= healLimit
            val reason = if (heal) {
                "Target '${target.text.ifBlank { shortResourceId(target.resourceId) }}' shifted ${best.distance.toInt()}px — self-healed."
            } else {
                "verified"
            }
            return SafetyVerdict(
                passed = true,
                category = SafetyCategory.NONE,
                reason = reason,
                score = best.score,
                matchedCandidate = best.candidate,
                healedCenterX = if (heal) best.candidate.bounds.centerX else null,
                healedCenterY = if (heal) best.candidate.bounds.centerY else null,
                shiftedDistancePx = best.distance
            )
        }

        // Conservative failure classification (prefer disappeared over false shift!)
        val maxShiftDist = if (best.idMatch) 300.0 * scaleFactor else 100.0 * scaleFactor
        val isValidShift = best.distance <= maxShiftDist &&
            (best.identityScore >= 0.85 || (best.idMatch && best.identityScore >= 0.5))

        if (isValidShift) {
            return SafetyVerdict(
                passed = false,
                category = SafetyCategory.TARGET_SHIFTED,
                reason = "Target '${target.text.ifBlank { shortResourceId(target.resourceId) }}' shifted by ${best.distance.toInt()}px to (${best.candidate.bounds.centerX}, ${best.candidate.bounds.centerY}).",
                score = best.score,
                matchedCandidate = best.candidate,
                healedCenterX = best.candidate.bounds.centerX,
                healedCenterY = best.candidate.bounds.centerY,
                shiftedDistancePx = best.distance
            )
        }

        // Check whether a different non-fullscreen element occupies/blocks the expected spot
        if (origX != null && origY != null) {
            val occupant = usable
                .filter { it.bounds.contains(origX, origY) }
                .minByOrNull { it.bounds.area }
            if (occupant != null) {
                val isFullScreen = occupant.bounds.width >= w - 10 && occupant.bounds.height >= h - 10
                val isGiantFeedCard = occupant.bounds.width >= w - 10 && occupant.bounds.height >= (h * 0.45).toInt()
                val hasContent = occupant.combinedLabel.isNotBlank() || occupant.resourceId.isNotBlank()
                val giantUnlabeledContainer = !hasContent && !occupant.isInteractive &&
                    target.bounds != null &&
                    target.bounds.area > 0L &&
                    occupant.bounds.area > target.bounds.area * 3L
                val anyInteractiveAtPoint = usable.any {
                    it.bounds.contains(origX, origY) &&
                        it.isInteractive &&
                        !(it.bounds.width >= w - 10 && it.bounds.height >= h - 10)
                }
                if (!isFullScreen && !isGiantFeedCard && !giantUnlabeledContainer && (hasContent || anyInteractiveAtPoint)) {
                    val label = occupant.combinedLabel.ifBlank { shortResourceId(occupant.resourceId) }.ifBlank { "interactive element" }
                    return SafetyVerdict(
                        passed = false,
                        category = SafetyCategory.TARGET_OCCUPIED,
                        reason = "Position blocked/occupied by '$label'. Dismiss popup or re-read screen.",
                        score = best.score,
                        occupantDesc = label,
                        occupantBounds = occupant.bounds
                    )
                }
            }
        }

        return SafetyVerdict(
            passed = false,
            category = SafetyCategory.TARGET_DISAPPEARED,
            reason = "Target '${target.text.ifBlank { shortResourceId(target.resourceId) }}' was not found on the live screen.",
            score = best.score
        )
    }

    /**
     * Identifies indices of clickable/editable candidates whose center point is visually covered
     * by a sibling/overlay element drawn after them (or in a higher window layer).
     * Ignores strict parent/child nesting so buttons containing labels are not falsely flagged.
     */
    fun computeOverlappedIndices(
        candidates: List<UiCandidate>,
        screenWidth: Int,
        screenHeight: Int
    ): Set<Int> {
        val overlapped = mutableSetOf<Int>()
        val w = screenWidth.coerceAtLeast(1)
        val h = screenHeight.coerceAtLeast(1)
        for (i in candidates.indices) {
            val c = candidates[i]
            if (!c.isInteractive || !c.bounds.isValid()) continue
            val cx = c.bounds.centerX
            val cy = c.bounds.centerY
            for (j in candidates.indices) {
                if (j == i) continue
                val other = candidates[j]
                if (!other.bounds.isValid()) continue
                val drawnAbove = other.windowLayer > c.windowLayer ||
                    (other.windowLayer == c.windowLayer && j > i)
                if (!drawnAbove) continue
                val otherFullScreen = other.bounds.width >= w - 10 && other.bounds.height >= h - 10
                if (otherFullScreen) continue
                if (!other.isInteractive && other.combinedLabel.isBlank()) continue
                // Skip when `c` is a smaller child inside an outer container, or when a non-interactive label sits inside `c`
                if (c.bounds.isStrictlyInside(other.bounds)) continue
                if (other.bounds.isStrictlyInside(c.bounds) && !other.isInteractive && other.windowLayer == c.windowLayer) continue
                if (other.bounds.contains(cx, cy)) {
                    overlapped.add(i)
                    break
                }
            }
        }
        return overlapped
    }
}
