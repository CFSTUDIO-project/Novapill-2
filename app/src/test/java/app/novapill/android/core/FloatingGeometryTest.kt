package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingGeometryTest {
    private val sw = 1080
    private val sh = 2400
    private val m = FloatingGeometry.MARGIN_PX

    @Test
    fun initialWindowIsCentredAndInsideTheScreen() {
        val b = FloatingGeometry.initial(sw, sh, 70, 60, minW = 300, minH = 260)
        assertEquals(756, b.w)
        assertEquals(1440, b.h)
        assertEquals((sw - b.w) / 2, b.x)
        assertEquals((sh - b.h) / 2, b.y)
        assertTrue(FloatingGeometry.fitsInside(b, sw, sh))
    }

    @Test
    fun tinyScreensStillGetAWindowThatFits() {
        val b = FloatingGeometry.initial(200, 200, 95, 95, minW = 300, minH = 260)
        assertTrue(FloatingGeometry.fitsInside(b, 200, 200))
        assertTrue(b.w <= 200 - 2 * m)
    }

    @Test
    fun draggingPastAnEdgeStopsAtTheMargin() {
        val start = WindowBox(100, 100, 400, 300)
        val left = FloatingGeometry.move(start, -5_000, 0, sw, sh)
        assertEquals(m, left.x)
        val bottomRight = FloatingGeometry.move(start, 5_000, 5_000, sw, sh)
        assertEquals(sw - m - 400, bottomRight.x)
        assertEquals(sh - m - 300, bottomRight.y)
        assertTrue(FloatingGeometry.fitsInside(bottomRight, sw, sh))
    }

    @Test
    fun resizingNeverShrinksBelowTheMinimum() {
        val b = WindowBox(100, 100, 400, 300)
        val r = FloatingGeometry.resize(b, -10_000, -10_000, minW = 300, minH = 260, screenW = sw, screenH = sh)
        assertEquals(300, r.w)
        assertEquals(260, r.h)
        assertEquals(b.x, r.x)
        assertEquals(b.y, r.y)
    }

    @Test
    fun resizingStopsAtTheScreenEdge() {
        val b = WindowBox(100, 100, 400, 300)
        val r = FloatingGeometry.resize(b, 10_000, 10_000, minW = 300, minH = 260, screenW = sw, screenH = sh)
        assertEquals(sw - m, r.right)
        assertEquals(sh - m, r.bottom)
        assertTrue(FloatingGeometry.fitsInside(r, sw, sh))
    }

    @Test
    fun resizingNearTheEdgeKeepsTheWindowOnScreen() {
        val b = WindowBox(sw - 450, 100, 400, 300)
        val r = FloatingGeometry.resize(b, 200, 0, minW = 300, minH = 260, screenW = sw, screenH = sh)
        assertTrue(FloatingGeometry.fitsInside(r, sw, sh))
    }

    @Test
    fun clampPositionMovesAnOffscreenWindowBackIn() {
        val b = WindowBox(-50, 2500, 400, 300)
        val c = FloatingGeometry.clampPosition(b, sw, sh)
        assertTrue(FloatingGeometry.fitsInside(c, sw, sh))
    }

    @Test
    fun theBubbleSitsAtTheTopRightCornerOfItsWindow() {
        val bubble = FloatingGeometry.bubbleAtTopRight(WindowBox(100, 200, 400, 300), 60)
        assertEquals(WindowBox(440, 200, 60, 60), bubble)
    }

    @Test
    fun aWindowOpensRightAndDownFromItsBubbleWhenThereIsRoom() {
        val bubble = WindowBox(100, 200, 60, 60)
        val (full, anchor) = FloatingGeometry.expandFromBubble(bubble, 400, 300, sw, sh)
        assertEquals(WindowBox(100, 200, 400, 300), full)
        assertEquals(WindowPoint(0, 0), anchor)
    }

    @Test
    fun aBubbleAtTheRightEdgeOpensLeftSoItsWindowStaysOnScreen() {
        val bubble = WindowBox(1000, 200, 60, 60)
        val (full, anchor) = FloatingGeometry.expandFromBubble(bubble, 400, 300, sw, sh)
        assertEquals(WindowBox(660, 200, 400, 300), full)
        assertEquals(WindowPoint(340, 0), anchor)
    }

    @Test
    fun aBubbleAtTheBottomOpensUpward() {
        val bubble = WindowBox(100, 2300, 60, 60)
        val (full, anchor) = FloatingGeometry.expandFromBubble(bubble, 400, 300, sw, sh)
        assertEquals(WindowBox(100, 2060, 400, 300), full)
        assertEquals(WindowPoint(0, 240), anchor)
    }

    @Test
    fun aBubbleInTheBottomRightCornerOpensUpAndLeft() {
        val bubble = WindowBox(1000, 2300, 60, 60)
        val (full, anchor) = FloatingGeometry.expandFromBubble(bubble, 400, 300, sw, sh)
        assertEquals(WindowBox(660, 2060, 400, 300), full)
        assertEquals(WindowPoint(340, 240), anchor)
    }

    @Test
    fun aWindowLargerThanTheScreenIsShrunkToFit() {
        val bubble = WindowBox(500, 500, 60, 60)
        val (full, anchor) = FloatingGeometry.expandFromBubble(bubble, 5_000, 5_000, sw, sh)
        assertEquals(WindowBox(m, m, sw - 2 * m, sh - 2 * m), full)
        assertTrue(FloatingGeometry.fitsInside(full, sw, sh))
        assertEquals(WindowPoint(500 - m, 500 - m), anchor)
    }

    @Test
    fun theBubbleAlwaysLiesInsideTheWindowThatOpensAroundIt() {
        val size = 60
        for (x in m..(sw - m - size) step 101) {
            for (y in m..(sh - m - size) step 211) {
                val bubble = WindowBox(x, y, size, size)
                val (full, anchor) = FloatingGeometry.expandFromBubble(bubble, 700, 900, sw, sh)
                assertTrue("window off screen for bubble at $x,$y", FloatingGeometry.fitsInside(full, sw, sh))
                assertTrue("anchor x $anchor for bubble at $x,$y", anchor.x >= 0 && anchor.x + size <= full.w)
                assertTrue("anchor y $anchor for bubble at $x,$y", anchor.y >= 0 && anchor.y + size <= full.h)
                assertEquals(bubble.x, full.x + anchor.x)
                assertEquals(bubble.y, full.y + anchor.y)
            }
        }
    }

    @Test
    fun foldingAndOpeningAgainReturnsToTheSameWindowWhenThereIsRoom() {
        val original = WindowBox(120, 300, 600, 800)
        val bubble = FloatingGeometry.bubbleAtTopRight(original, 60)
        val (full, _) = FloatingGeometry.expandFromBubble(bubble, original.w, original.h, sw, sh)
        assertTrue(FloatingGeometry.fitsInside(full, sw, sh))
        assertEquals(original.w, full.w)
        assertEquals(original.h, full.h)
        assertEquals(bubble.right, full.right)
        assertEquals(bubble.y, full.y)
    }

    // ---- resizing that keeps the shape of the window ----

    private fun ratio(b: WindowBox): Float = b.w.toFloat() / b.h

    @Test
    fun shapeKeepingResizeKeepsTheRatio() {
        val b = WindowBox(50, 100, 300, 500)
        // The width asks for 1.5 times, the height for none: the window grows by the average, 1.25 times.
        val r = FloatingGeometry.resizeKeepingShape(b, 150, 0, minW = 200, minH = 200, screenW = sw, screenH = sh)
        assertEquals(375, r.w)
        assertEquals(625, r.h)
        assertEquals(ratio(b), ratio(r), 0.01f)
        assertEquals(50, r.x)
        assertEquals(100, r.y)
    }

    @Test
    fun shapeKeepingResizeFollowsADiagonalDrag() {
        val b = WindowBox(40, 40, 400, 600)
        val r = FloatingGeometry.resizeKeepingShape(b, 100, 150, minW = 200, minH = 200, screenW = sw, screenH = sh)
        assertEquals(500, r.w)
        assertEquals(750, r.h)
    }

    @Test
    fun shapeKeepingResizeStopsAtTheScreenEdgeWithoutChangingShape() {
        val b = WindowBox(100, 300, 400, 600)
        val r = FloatingGeometry.resizeKeepingShape(b, 10_000, 10_000, minW = 200, minH = 200, screenW = sw, screenH = sh)
        assertTrue(r.right <= sw - m)
        assertTrue(r.bottom <= sh - m)
        assertEquals(ratio(b), ratio(r), 0.01f)
        // It really went as far as the nearest edge allows: the right edge, which is closer in proportion.
        assertEquals(sw - m, r.right)
    }

    @Test
    fun shapeKeepingResizeStopsAtTheMinimumOfBothSides() {
        val b = WindowBox(60, 60, 400, 800)
        val r = FloatingGeometry.resizeKeepingShape(b, -10_000, -10_000, minW = 300, minH = 500, screenW = sw, screenH = sh)
        assertTrue(r.w >= 300)
        assertTrue(r.h >= 500)
        assertEquals(ratio(b), ratio(r), 0.01f)
        // The width is the side that reaches its minimum first (it must stay at 3/4 of its size, the height only at 5/8).
        assertEquals(300, r.w)
        assertEquals(600, r.h)
    }

    @Test
    fun shapeKeepingResizeDoesNotBreakWhenTheMinimumDoesNotFit() {
        val b = WindowBox(8, 8, 150, 150)
        val r = FloatingGeometry.resizeKeepingShape(b, 50, 50, minW = 400, minH = 400, screenW = 200, screenH = 200)
        assertTrue(FloatingGeometry.fitsInside(r, 200, 200))
        assertTrue(r.w >= 1 && r.h >= 1)
    }

    @Test
    fun fitShrinksAWindowEvenlyWhenTheScreenGetsSmaller() {
        // A tall window, and the phone turns: the new screen is only 700 px high.
        val b = WindowBox(100, 100, 600, 1000)
        val r = FloatingGeometry.fit(b, minW = 200, minH = 200, screenW = 2400, screenH = 700)
        assertTrue(FloatingGeometry.fitsInside(r, 2400, 700))
        assertEquals(ratio(b), ratio(r), 0.01f)
        assertTrue(r.h < b.h)
    }

    @Test
    fun fitLeavesAWindowThatAlreadyFitsAlone() {
        val b = WindowBox(100, 200, 500, 700)
        assertEquals(b, FloatingGeometry.fit(b, minW = 200, minH = 200, screenW = sw, screenH = sh))
    }
}
