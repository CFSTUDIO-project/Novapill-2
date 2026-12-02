package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeformLogicTest {
    private val w = 1080
    private val h = 2400
    private val inset = 72

    @Test
    fun firstWindowIsCentred() {
        val r = FreeformLogic.cascade(w, h, 70, 60, 0, 48, inset)
        assertEquals(756, r.width)
        assertEquals(1440, r.height)
        assertEquals((w - r.width) / 2, r.left)
        assertTrue(r.top >= inset)
    }

    @Test
    fun furtherWindowsShiftButStayOnScreen() {
        val a = FreeformLogic.cascade(w, h, 70, 60, 0, 48, inset)
        val b = FreeformLogic.cascade(w, h, 70, 60, 1, 48, inset)
        assertEquals(a.left + 48, b.left)
        assertEquals(a.top + 48, b.top)
        for (i in 0..12) {
            val r = FreeformLogic.cascade(w, h, 95, 90, i, 120, inset)
            assertTrue("left $i", r.left >= 0)
            assertTrue("right $i", r.right <= w)
            assertTrue("top $i", r.top >= inset)
            assertTrue("bottom $i", r.bottom <= h)
        }
    }

    @Test
    fun cascadeStartsAgainAfterFiveWindows() {
        assertEquals(FreeformLogic.cascade(w, h, 70, 60, 0, 48, inset), FreeformLogic.cascade(w, h, 70, 60, 5, 48, inset))
        assertNotEquals(FreeformLogic.cascade(w, h, 70, 60, 0, 48, inset), FreeformLogic.cascade(w, h, 70, 60, 4, 48, inset))
    }

    @Test
    fun smallScreenNeverGetsAWindowBiggerThanItself() {
        val r = FreeformLogic.cascade(480, 640, 30, 30, 0, 24, 24)
        assertTrue(r.width <= 480)
        assertTrue(r.height <= 640 - 24)
        assertTrue(r.right <= 480)
        assertTrue(r.bottom <= 640)
    }

    @Test
    fun halvesDoNotOverlapAndFillTheirSide() {
        val left = FreeformLogic.slot(w, h, WindowSlot.LEFT, 24, inset)
        val right = FreeformLogic.slot(w, h, WindowSlot.RIGHT, 24, inset)
        assertTrue(left.right <= right.left)
        assertEquals(24, left.left)
        assertEquals(w - 24, right.right)
        assertEquals(left.top, right.top)
        assertEquals(left.bottom, right.bottom)
        assertTrue(left.width > 400)
    }

    @Test
    fun largeSlotCoversTheScreenWithMargins() {
        val r = FreeformLogic.slot(w, h, WindowSlot.LARGE, 16, inset)
        assertEquals(PxRect(16, inset + 16, w - 16, h - 16), r)
    }

    @Test
    fun centreSlotMatchesAFirstCascadeWindow() {
        val r = FreeformLogic.slot(w, h, WindowSlot.CENTER, 24, inset)
        assertEquals((w - r.width) / 2, r.left)
    }
}
