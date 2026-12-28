package com.vaani.assistant

import com.vaani.assistant.accessibility.BoundsBox
import com.vaani.assistant.accessibility.ScrollGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollGeometryTest {

    @Test
    fun fullScreenDownSwipesBottomToTopAndRespectsSafeZones() {
        val seg = ScrollGeometry.computeSwipeInside(null, 1080, 2400, "down")
        assertEquals(540, seg.x1)
        assertEquals(540, seg.x2)
        assertTrue("down scroll should swipe finger upward (y1 > y2)", seg.y1 > seg.y2)
        assertTrue(seg.y2 >= (2400 * 0.14f).toInt())
        assertTrue(seg.y1 <= (2400 * 0.86f).toInt())
    }

    @Test
    fun horizontalSwipesStayClearOfEdgeBackZones() {
        val left = ScrollGeometry.computeSwipeInside(null, 1080, 2400, "left")
        assertTrue("left scroll drags finger right->left", left.x1 > left.x2)
        assertTrue(left.x1 <= 1080 - (1080 * 0.15f).toInt())
        assertTrue(left.x2 >= (1080 * 0.15f).toInt())

        val right = ScrollGeometry.computeSwipeInside(null, 1080, 2400, "right")
        assertTrue("right scroll drags finger left->right", right.x2 > right.x1)
        assertTrue(right.x1 >= (1080 * 0.15f).toInt())
        assertTrue(right.x2 <= 1080 - (1080 * 0.15f).toInt())
    }

    @Test
    fun subContainerScrollStaysInsideTargetBounds() {
        val cardBox = BoundsBox(left = 200, top = 800, right = 900, bottom = 1400)
        val seg = ScrollGeometry.computeSwipeInside(cardBox, 1080, 2400, "down")
        assertEquals(550, seg.x1)
        assertTrue(seg.y1 <= 1400 && seg.y2 >= 800)
        assertTrue(seg.y1 > seg.y2)
    }

    @Test
    fun tinyContainerFallsBackToSafeScreenBounds() {
        val tiny = BoundsBox(left = 10, top = 10, right = 80, bottom = 80)
        val seg = ScrollGeometry.computeSwipeInside(tiny, 1080, 2400, "up")
        assertEquals(540, seg.x1)
        assertTrue("up scroll should swipe finger downward (y2 > y1)", seg.y2 > seg.y1)
    }
}
