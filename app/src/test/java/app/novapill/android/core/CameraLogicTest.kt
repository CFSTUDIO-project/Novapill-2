package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CameraLogicTest {
    @Test
    fun recordingTimeShowsMinutesAndSeconds() {
        assertEquals("00:00", CameraLogic.elapsed(0L))
        assertEquals("00:07", CameraLogic.elapsed(7_000L))
        assertEquals("00:59", CameraLogic.elapsed(59_999L))
        assertEquals("01:00", CameraLogic.elapsed(60_000L))
        assertEquals("01:05", CameraLogic.elapsed(65_000L))
        assertEquals("59:59", CameraLogic.elapsed(3_599_000L))
    }

    @Test
    fun recordingTimeShowsHoursOnlyWhenThereAreSome() {
        assertEquals("1:00:00", CameraLogic.elapsed(3_600_000L))
        assertEquals("1:02:03", CameraLogic.elapsed(3_723_000L))
        assertEquals("10:00:00", CameraLogic.elapsed(36_000_000L))
    }

    @Test
    fun partOfASecondIsNotCountedYet() {
        assertEquals("00:00", CameraLogic.elapsed(999L))
        assertEquals("00:01", CameraLogic.elapsed(1_000L))
    }

    @Test
    fun recordingTimeIsNeverNegative() {
        assertEquals("00:00", CameraLogic.elapsed(-5_000L))
    }

    @Test
    fun theSelfTimerCyclesThroughItsChoicesAndWrapsRound() {
        val choices = listOf(0, 3, 10)
        assertEquals(3, CameraLogic.nextTimer(0, choices))
        assertEquals(10, CameraLogic.nextTimer(3, choices))
        assertEquals(0, CameraLogic.nextTimer(10, choices))
    }

    @Test
    fun anUnknownTimerValueStartsTheListAgain() {
        assertEquals(0, CameraLogic.nextTimer(7, listOf(0, 3, 10)))
    }

    @Test
    fun theSelfTimerHandlesTinyLists() {
        assertEquals(0, CameraLogic.nextTimer(5, emptyList()))
        assertEquals(5, CameraLogic.nextTimer(5, listOf(5)))
    }

    @Test
    fun timerLabelsAreShortAndPlain() {
        assertEquals("Off", CameraLogic.timerLabel(0))
        assertEquals("Off", CameraLogic.timerLabel(-1))
        assertEquals("3 s", CameraLogic.timerLabel(3))
        assertEquals("10 s", CameraLogic.timerLabel(10))
    }

    @Test
    fun theFlashButtonCyclesOffAutoOn() {
        assertEquals(CamFlash.AUTO, CamFlash.OFF.next())
        assertEquals(CamFlash.ON, CamFlash.AUTO.next())
        assertEquals(CamFlash.OFF, CamFlash.ON.next())
    }

    @Test
    fun threePressesOfTheFlashButtonComeBackToTheStart() {
        for (start in CamFlash.values()) {
            assertEquals(start, start.next().next().next())
        }
    }
}
