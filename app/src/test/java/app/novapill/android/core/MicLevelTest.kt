package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MicLevelTest {
    private val floor = MicLevel.FLOOR_DB

    @Test
    fun noSamplesMeansSilence() {
        val s = MicLevel.analyse(ShortArray(0), 0)
        assertEquals(floor, s.rmsDb, 0f)
        assertEquals(floor, s.peakDb, 0f)
    }

    @Test
    fun aBlockOfZerosIsSilence() {
        val s = MicLevel.analyse(ShortArray(256), 256)
        assertEquals(floor, s.rmsDb, 0f)
        assertEquals(floor, s.peakDb, 0f)
    }

    @Test
    fun aNegativeCountIsTreatedAsNothing() {
        val s = MicLevel.analyse(shortArrayOf(16_384, 16_384), -3)
        assertEquals(floor, s.rmsDb, 0f)
    }

    @Test
    fun aCountBeyondTheArrayOnlyReadsWhatIsThere() {
        val s = MicLevel.analyse(ShortArray(4) { 16_384 }, 100)
        assertEquals(-6.02f, s.rmsDb, 0.01f)
    }

    @Test
    fun onlyTheFirstCountSamplesAreMeasured() {
        val s = MicLevel.analyse(shortArrayOf(16_384, 16_384, 0, 0), 2)
        assertEquals(-6.02f, s.rmsDb, 0.01f)
        assertEquals(-6.02f, s.peakDb, 0.01f)
    }

    @Test
    fun halfOfFullScaleIsAboutMinusSixDecibels() {
        val s = MicLevel.analyse(ShortArray(64) { 16_384 }, 64)
        assertEquals(-6.02f, s.rmsDb, 0.01f)
        assertEquals(-6.02f, s.peakDb, 0.01f)
    }

    @Test
    fun theMostNegativeSampleCountsAsFullScale() {
        val s = MicLevel.analyse(shortArrayOf(Short.MIN_VALUE), 1)
        assertEquals(0f, s.peakDb, 0.001f)
        assertEquals(0f, s.rmsDb, 0.001f)
    }

    @Test
    fun aSingleLoudClickShowsInThePeakMuchMoreThanInTheAverage() {
        val s = MicLevel.analyse(shortArrayOf(32_767, 0, 0, 0), 4)
        assertTrue(s.peakDb > s.rmsDb)
        assertEquals(0f, s.peakDb, 0.01f)
        assertEquals(-6.02f, s.rmsDb, 0.01f)
    }

    @Test
    fun theSignOfASampleDoesNotMatter() {
        val up = MicLevel.analyse(ShortArray(32) { 8_000 }, 32)
        val down = MicLevel.analyse(ShortArray(32) { -8_000 }, 32)
        assertEquals(up.rmsDb, down.rmsDb, 0f)
        assertEquals(up.peakDb, down.peakDb, 0f)
    }

    @Test
    fun decibelsAreClampedToTheFloorAndToZero() {
        assertEquals(floor, MicLevel.toDb(0.0), 0f)
        assertEquals(floor, MicLevel.toDb(-5.0), 0f)
        assertEquals(floor, MicLevel.toDb(1.0), 0f)
        assertEquals(0f, MicLevel.toDb(32_768.0), 0.0001f)
        assertEquals(0f, MicLevel.toDb(1_000_000.0), 0f)
    }

    @Test
    fun fractionRunsFromTheFloorToTheCeiling() {
        assertEquals(0f, MicLevel.fraction(MicLevel.FLOOR_DB), 0f)
        assertEquals(1f, MicLevel.fraction(MicLevel.CEIL_DB), 0f)
        assertEquals(0.5f, MicLevel.fraction(-36f), 0.0001f)
        assertEquals(0f, MicLevel.fraction(-90f), 0f)
        assertEquals(1f, MicLevel.fraction(0f), 0f)
    }

    @Test
    fun bandsChangeExactlyAtTheirThresholds() {
        assertEquals(MicBand.GREEN, MicLevel.band(0f))
        assertEquals(MicBand.GREEN, MicLevel.band(0.59f))
        assertEquals(MicBand.YELLOW, MicLevel.band(0.6f))
        assertEquals(MicBand.YELLOW, MicLevel.band(0.77f))
        assertEquals(MicBand.ORANGE, MicLevel.band(0.78f))
        assertEquals(MicBand.ORANGE, MicLevel.band(0.89f))
        assertEquals(MicBand.RED, MicLevel.band(0.9f))
        assertEquals(MicBand.RED, MicLevel.band(1f))
    }

    @Test
    fun segmentsKeepTheirOwnColourFromGreenAtTheBottomToRedAtTheTop() {
        val count = 12
        val bands = (0 until count).map { MicLevel.segmentBand(it, count) }
        assertEquals(MicBand.GREEN, bands.first())
        assertEquals(MicBand.RED, bands.last())
        assertEquals(MicBand.values().toSet(), bands.toSet())
        for (i in 1 until count) assertTrue(bands[i].ordinal >= bands[i - 1].ordinal)
    }

    @Test
    fun segmentColoursOfAFineBarMatchTheBandMaths() {
        assertEquals(MicBand.GREEN, MicLevel.segmentBand(11, 20))
        assertEquals(MicBand.YELLOW, MicLevel.segmentBand(12, 20))
        assertEquals(MicBand.YELLOW, MicLevel.segmentBand(15, 20))
        assertEquals(MicBand.ORANGE, MicLevel.segmentBand(16, 20))
        assertEquals(MicBand.ORANGE, MicLevel.segmentBand(17, 20))
        assertEquals(MicBand.RED, MicLevel.segmentBand(18, 20))
    }

    @Test
    fun aBarWithNoSegmentsDoesNotCrash() {
        assertEquals(MicBand.GREEN, MicLevel.segmentBand(0, 0))
    }

    @Test
    fun silenceLightsNothingAndAnySoundLightsTheFirstSegment() {
        assertEquals(0, MicLevel.litSegments(0f, 10))
        assertEquals(0, MicLevel.litSegments(0.01f, 10))
        assertEquals(1, MicLevel.litSegments(0.011f, 10))
        assertEquals(5, MicLevel.litSegments(0.5f, 10))
        assertEquals(9, MicLevel.litSegments(0.99f, 10))
        assertEquals(10, MicLevel.litSegments(1f, 10))
        assertEquals(10, MicLevel.litSegments(2f, 10))
    }

    @Test
    fun theBarRisesFasterThanItFalls() {
        assertEquals(0.65f, MicLevel.smooth(0f, 1f), 0.001f)
        assertEquals(0.86f, MicLevel.smooth(1f, 0f), 0.001f)
        assertEquals(0.4f, MicLevel.smooth(0.4f, 0.4f), 0.0001f)
    }

    @Test
    fun smoothingConvergesWithoutOvershooting() {
        var v = 0f
        repeat(40) {
            v = MicLevel.smooth(v, 1f)
            assertTrue(v <= 1f)
        }
        assertTrue(v > 0.99f)
        repeat(60) {
            v = MicLevel.smooth(v, 0f)
            assertTrue(v >= 0f)
        }
        assertTrue(v < 0.01f)
    }

    @Test
    fun statusFollowsWhatTheMicrophoneHasDone() {
        assertEquals(MicStatus.LISTENING, MicLevel.status(heard = false, fraction = 0f, silentMs = 0L))
        assertEquals(MicStatus.LISTENING, MicLevel.status(heard = false, fraction = 0f, silentMs = 3_999L))
        assertEquals(MicStatus.SILENT, MicLevel.status(heard = false, fraction = 0f, silentMs = 4_000L))
        assertEquals(MicStatus.WORKS, MicLevel.status(heard = true, fraction = 0.3f, silentMs = 10_000L))
        assertEquals(MicStatus.WORKS, MicLevel.status(heard = true, fraction = 0.89f, silentMs = 0L))
        assertEquals(MicStatus.LOUD, MicLevel.status(heard = true, fraction = 0.95f, silentMs = 0L))
        assertEquals(MicStatus.LOUD, MicLevel.status(heard = false, fraction = 0.9f, silentMs = 0L))
    }

    @Test
    fun theHeardLevelIsWellBelowTheTopOfTheBar() {
        assertTrue(MicLevel.HEARD_FRACTION > 0f)
        assertTrue(MicLevel.HEARD_FRACTION < 0.6f)
        assertFalse(MicLevel.band(MicLevel.HEARD_FRACTION) == MicBand.RED)
    }

    @Test
    fun peakMarkerStaysForAMomentThenFalls() {
        val p = MicLevel.PeakHold()
        assertEquals(0.8f, p.update(0.8f, 0L), 0.0001f)
        assertEquals(0.8f, p.update(0.1f, 800L), 0.0001f)
        assertEquals(0.64f, p.update(0.1f, 1_000L), 0.0001f)
        assertEquals(0.64f, p.value, 0.0001f)
    }

    @Test
    fun peakMarkerJumpsUpAtOnceForALouderSound() {
        val p = MicLevel.PeakHold()
        p.update(0.8f, 0L)
        p.update(0.1f, 1_000L)
        assertEquals(0.9f, p.update(0.9f, 1_100L), 0.0001f)
    }

    @Test
    fun peakMarkerNeverFallsBelowTheLiveLevel() {
        val p = MicLevel.PeakHold()
        p.update(0.5f, 0L)
        assertEquals(0.45f, p.update(0.45f, 5_000L), 0.0001f)
    }

    @Test
    fun peakMarkerUsesItsOwnHoldAndFallSpeed() {
        val p = MicLevel.PeakHold(holdMs = 100L, fallPerSec = 1f)
        p.update(1f, 0L)
        assertEquals(1f, p.update(0f, 100L), 0.0001f)
        assertEquals(0.5f, p.update(0f, 600L), 0.0001f)
    }
}
