package com.vaani.assistant.accessibility

data class BoundsBox(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val isUsable: Boolean get() = width >= 160 && height >= 160
}

data class SwipeSegment(
    val x1: Int,
    val y1: Int,
    val x2: Int,
    val y2: Int
)

/**
 * Pure JVM-testable geometry for bounds-aware, gesture-nav-safe screen swipes.
 * Keeps horizontal drags clear of Android/Nothing OS side edge-back zones (15% inset)
 * and vertical drags clear of top status bars and bottom gesture pills.
 */
object ScrollGeometry {

    fun computeSwipeInside(
        container: BoundsBox?,
        screenW: Int,
        screenH: Int,
        direction: String
    ): SwipeSegment {
        val safeW = screenW.coerceAtLeast(100)
        val safeH = screenH.coerceAtLeast(100)

        // Safe inner screen zone avoiding edge-back, status bar & bottom navigation bar
        val edgeInsetX = (safeW * 0.15f).toInt()
        val topInsetY = (safeH * 0.14f).toInt()
        val botInsetY = (safeH * 0.14f).toInt()

        val raw = if (container != null && container.isUsable) container else BoundsBox(0, 0, safeW, safeH)
        val left = raw.left.coerceAtLeast(edgeInsetX)
        val right = raw.right.coerceAtMost(safeW - edgeInsetX)
        val top = raw.top.coerceAtLeast(topInsetY)
        val bottom = raw.bottom.coerceAtMost(safeH - botInsetY)

        val validBox = BoundsBox(left, top, right, bottom)
        val box = if (validBox.isUsable) validBox else BoundsBox(edgeInsetX, topInsetY, safeW - edgeInsetX, safeH - botInsetY)

        val padX = (box.width * 0.10f).toInt()
        val padY = (box.height * 0.12f).toInt()
        val cx = (box.left + box.right) / 2
        val cy = (box.top + box.bottom) / 2

        val xMin = (box.left + padX).coerceAtMost(cx)
        val xMax = (box.right - padX).coerceAtLeast(cx)
        val yMin = (box.top + padY).coerceAtMost(cy)
        val yMax = (box.bottom - padY).coerceAtLeast(cy)

        return when (direction.lowercase().trim()) {
            "up" -> SwipeSegment(cx, yMin, cx, yMax)
            "left" -> SwipeSegment(xMax, cy, xMin, cy)
            "right" -> SwipeSegment(xMin, cy, xMax, cy)
            else -> SwipeSegment(cx, yMax, cx, yMin) // "down"
        }
    }
}
