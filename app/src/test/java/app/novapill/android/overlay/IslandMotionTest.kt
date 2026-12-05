package app.novapill.android.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class IslandMotionTest {
    /** Step response of a unit-mass spring pulled from 0 to 1, the same model Compose's spring() uses. */
    private fun simulate(stiffness: Float, damping: Float, untilMs: Int, onStep: (tMs: Double, x: Double) -> Unit) {
        val k = stiffness.toDouble()
        val c = 2.0 * damping * sqrt(k)
        val dt = 0.00025
        var x = 0.0
        var v = 0.0
        var t = 0.0
        while (t * 1000.0 <= untilMs) {
            val a = -k * (x - 1.0) - c * v
            v += a * dt
            x += v * dt
            t += dt
            onStep(t * 1000.0, x)
        }
    }

    /** The biggest move the island makes is about 240 dp wide; half a dp of that is invisible. */
    private val invisible = 0.5 / 240.0

    @Test
    fun theOpeningSpringIsStillBeforeTheWindowIsAllowedToShrink() {
        var worst = 0.0
        simulate(IslandMotion.OPEN_STIFFNESS, IslandMotion.OPEN_DAMPING, 2_500) { t, x ->
            if (t >= IslandMotion.SETTLE_MS) worst = maxOf(worst, abs(x - 1.0))
        }
        assertTrue("still moving at the settle time: $worst", worst < invisible)
    }

    @Test
    fun theOpeningSpringOvershootsOnlyAHair() {
        var peak = 0.0
        simulate(IslandMotion.OPEN_STIFFNESS, IslandMotion.OPEN_DAMPING, 2_500) { _, x -> peak = maxOf(peak, x) }
        assertTrue("overshoot was $peak", peak > 1.0 && peak < 1.01)
    }

    @Test
    fun theOpeningSpringTakesAboutAThirdOfASecondToArrive() {
        var firstReached = -1.0
        simulate(IslandMotion.OPEN_STIFFNESS, IslandMotion.OPEN_DAMPING, 1_500) { t, x ->
            if (firstReached < 0.0 && x >= 1.0) firstReached = t
        }
        assertTrue("arrived after $firstReached ms", firstReached in 300.0..450.0)
    }

    @Test
    fun theClosingSpringNeverDipsBelowItsFinalSize() {
        var peak = 0.0
        var worst = 0.0
        simulate(IslandMotion.CLOSE_STIFFNESS, IslandMotion.CLOSE_DAMPING, 2_500) { t, x ->
            peak = maxOf(peak, x)
            if (t >= IslandMotion.SETTLE_MS) worst = maxOf(worst, abs(x - 1.0))
        }
        assertTrue("overshoot was $peak", peak <= 1.0005)
        assertTrue("still moving at the settle time: $worst", worst < invisible)
    }

    @Test
    fun closingIsNotSlowerThanOpening() {
        assertTrue(IslandMotion.CLOSE_STIFFNESS > IslandMotion.OPEN_STIFFNESS)
        assertTrue(IslandMotion.CLOSE_DAMPING >= 1f)
        assertTrue(IslandMotion.OPEN_DAMPING in 0.8f..0.95f)
    }

    @Test
    fun theWindowWaitsLongEnoughAfterAShrinkAndLessWithReducedMotion() {
        assertEquals(IslandMotion.SETTLE_MS, IslandMotion.windowShrinkDelayMs(false))
        assertEquals(IslandMotion.SETTLE_REDUCED_MS, IslandMotion.windowShrinkDelayMs(true))
        assertTrue(IslandMotion.windowShrinkDelayMs(true) < IslandMotion.windowShrinkDelayMs(false))
    }

    @Test
    fun aPillThatTakesMoreRoomOpensAndOneThatTakesLessCloses() {
        assertTrue(IslandMotion.isOpening(126f, 36f, 360f, 190f))
        assertFalse(IslandMotion.isOpening(360f, 190f, 126f, 36f))
        // Same room: treated as opening, so a pill that is only re-centred keeps the soft spring.
        assertTrue(IslandMotion.isOpening(200f, 60f, 200f, 60f))
        // Wider but shorter, with more area overall: still an opening.
        assertTrue(IslandMotion.isOpening(200f, 60f, 300f, 50f))
        assertFalse(IslandMotion.isOpening(300f, 50f, 200f, 60f))
    }

    @Test
    fun revealIsTheTighterOfWidthAndHeightAndStaysBetweenZeroAndOne() {
        assertEquals(1f, IslandMotion.reveal(360f, 190f, 360f, 190f), 1e-6f)
        assertEquals(0.5f, IslandMotion.reveal(180f, 190f, 360f, 190f), 1e-6f)
        assertEquals(0.25f, IslandMotion.reveal(360f, 47.5f, 360f, 190f), 1e-6f)
        assertEquals(1f, IslandMotion.reveal(400f, 400f, 360f, 190f), 1e-6f)
        assertEquals(0f, IslandMotion.reveal(0f, 0f, 360f, 190f), 1e-6f)
        // A panel with no size cannot be "hidden".
        assertEquals(1f, IslandMotion.reveal(10f, 10f, 0f, 0f), 1e-6f)
    }

    @Test
    fun contentAppearsOnlyOnceThePillIsBigEnoughToShowIt() {
        assertEquals(0f, IslandMotion.contentAlpha(0f), 1e-6f)
        assertEquals(0f, IslandMotion.contentAlpha(IslandMotion.REVEAL_FROM), 1e-6f)
        assertEquals(1f, IslandMotion.contentAlpha(IslandMotion.REVEAL_TO), 1e-6f)
        assertEquals(1f, IslandMotion.contentAlpha(1f), 1e-6f)
        var last = -1f
        var r = 0f
        while (r <= 1f) {
            val a = IslandMotion.contentAlpha(r)
            assertTrue("alpha went back at $r", a >= last)
            assertTrue(a in 0f..1f)
            last = a
            r += 0.01f
        }
    }

    @Test
    fun contentGrowsIntoPlaceWithoutEverPassingItsFullSize() {
        assertEquals(IslandMotion.CONTENT_MIN_SCALE, IslandMotion.contentScale(0f), 1e-6f)
        assertEquals(1f, IslandMotion.contentScale(1f), 1e-6f)
        var last = 0f
        var r = 0f
        while (r <= 1f) {
            val k = IslandMotion.contentScale(r)
            assertTrue("scale went back at $r", k >= last)
            assertTrue(k >= IslandMotion.CONTENT_MIN_SCALE && k <= 1f)
            last = k
            r += 0.01f
        }
    }

    @Test
    fun theRampHasNoJumpAndIsSafeForDegenerateEdges() {
        assertEquals(0.5f, IslandMotion.smoothStep(0f, 1f, 0.5f), 1e-6f)
        assertEquals(0f, IslandMotion.smoothStep(0.5f, 0.5f, 0.4f), 1e-6f)
        assertEquals(1f, IslandMotion.smoothStep(0.5f, 0.5f, 0.6f), 1e-6f)
        assertEquals(0f, IslandMotion.smoothStep(0f, 1f, -3f), 1e-6f)
        assertEquals(1f, IslandMotion.smoothStep(0f, 1f, 7f), 1e-6f)
    }
}
