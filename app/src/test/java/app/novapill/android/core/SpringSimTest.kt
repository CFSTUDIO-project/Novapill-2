package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

class SpringSimTest {
    private fun run(spring: SpringSim, seconds: Float, frame: Float = 1f / 60f): Float {
        var peak = spring.value
        var t = 0f
        while (t < seconds) {
            spring.step(frame)
            peak = max(peak, spring.value)
            t += frame
        }
        return peak
    }

    private fun timeToRest(spring: SpringSim): Float {
        var t = 0f
        while (t < 10f) {
            if (!spring.step(1f / 60f)) return t
            t += 1f / 60f
        }
        return t
    }

    @Test
    fun everySpringComesToRestOnItsTarget() {
        for (stiffness in listOf(80f, 190f, 380f, 900f)) {
            for (damping in listOf(0.2f, 0.45f, 0.7f, 1f, 1.6f)) {
                for (start in listOf(-400f, 0f, 250f)) {
                    for (speed in listOf(-3000f, 0f, 2500f)) {
                        val s = SpringSim(start, 120f, speed, stiffness, damping)
                        run(s, 12f)
                        assertTrue("stiffness $stiffness damping $damping from $start at $speed", s.atRest)
                        assertEquals(120f, s.value, 0.0001f)
                        assertEquals(0f, s.velocity, 0f)
                    }
                }
            }
        }
    }

    @Test
    fun aLooseSpringOvershootsAndACriticalOneDoesNot() {
        val loose = SpringSim(0f, 100f, 0f, stiffness = 300f, dampingRatio = 0.4f)
        assertTrue("a damping ratio of 0.4 should wobble past the target", run(loose, 4f) > 110f)

        val critical = SpringSim(0f, 100f, 0f, stiffness = 300f, dampingRatio = 1f)
        assertTrue("a damping ratio of 1 must not pass the target", run(critical, 4f) <= 100.001f)
    }

    @Test
    fun aStifferSpringSettlesSooner() {
        val soft = timeToRest(SpringSim(0f, 100f, 0f, stiffness = 120f, dampingRatio = 0.8f))
        val firm = timeToRest(SpringSim(0f, 100f, 0f, stiffness = 600f, dampingRatio = 0.8f))
        assertTrue("firm $firm should settle before soft $soft", firm < soft)
    }

    @Test
    fun itFollowsTheAnalyticCriticallyDampedCurve() {
        // From 1 to 0 with no speed, damping ratio 1: x(t) = (1 + w t) e^(-w t).
        val k = 300f
        val w = sqrt(k)
        val s = SpringSim(1f, 0f, 0f, stiffness = k, dampingRatio = 1f, restDistance = 0.00001f, restSpeed = 0.00001f)
        var t = 0f
        while (t < 0.2f - 1e-4f) {
            s.step(1f / 240f)
            t += 1f / 240f
        }
        val expected = (1f + w * t) * exp(-w * t)
        assertEquals(expected, s.value, 0.02f)
    }

    @Test
    fun aLongFrameCannotBlowItUp() {
        val s = SpringSim(0f, 100f, 0f, stiffness = 900f, dampingRatio = 0.3f)
        repeat(400) {
            s.step(0.5f)
            assertFalse(s.value.isNaN())
            assertTrue("value ${s.value} ran away", abs(s.value) < 1000f)
        }
        assertTrue(s.atRest)
    }

    @Test
    fun aZeroOrNegativeFrameChangesNothing() {
        val s = SpringSim(10f, 100f, 5f)
        s.step(0f)
        assertEquals(10f, s.value, 0f)
        s.step(-1f)
        assertEquals(10f, s.value, 0f)
        assertEquals(5f, s.velocity, 0f)
    }

    @Test
    fun snapToStandsStill() {
        val s = SpringSim(10f, 100f, 50f)
        s.snapTo(7f)
        assertEquals(7f, s.value, 0f)
        assertEquals(7f, s.target, 0f)
        assertEquals(0f, s.velocity, 0f)
        assertTrue(s.atRest)
        assertFalse(s.step(1f / 60f))
    }

    @Test
    fun aSpringAlreadyAtItsTargetReportsRest() {
        val s = SpringSim(5f, 5f, 0f)
        assertFalse(s.step(1f / 60f))
    }

    @Test(expected = IllegalArgumentException::class)
    fun aSpringNeedsPositiveStiffness() {
        SpringSim(stiffness = 0f)
    }
}
