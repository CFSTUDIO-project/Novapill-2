package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class BubblePhysicsTest {
    private val sw = 1080f
    private val sh = 2400f
    private val size = 157f
    private val margin = 8f

    @Test
    fun aBubbleDocksOnTheNearerSide() {
        val left = BubblePhysics.dock(100f, 600f, 0f, 0f, size, sw, sh, margin)
        assertTrue(left.onLeft)
        assertEquals(margin, left.x, 0f)

        val right = BubblePhysics.dock(800f, 600f, 0f, 0f, size, sw, sh, margin)
        assertFalse(right.onLeft)
        assertEquals(sw - margin - size, right.x, 0f)
    }

    @Test
    fun aFlingCarriesTheBubbleToTheFarSide() {
        // Let go on the left half, thrown hard to the right: it ends up on the right edge.
        val d = BubblePhysics.dock(300f, 900f, 3500f, 0f, size, sw, sh, margin)
        assertFalse(d.onLeft)
        // And the other way round.
        val e = BubblePhysics.dock(700f, 900f, -3500f, 0f, size, sw, sh, margin)
        assertTrue(e.onLeft)
        // A gentle push does not carry it across.
        val f = BubblePhysics.dock(300f, 900f, 300f, 0f, size, sw, sh, margin)
        assertTrue(f.onLeft)
    }

    @Test
    fun aFlungBubbleKeepsRisingOrFallingUntilTheEdge() {
        val up = BubblePhysics.dock(500f, 1200f, 0f, -2000f, size, sw, sh, margin)
        assertEquals(1200f - 2000f * BubblePhysics.COAST_S, up.y, 0.001f)
        val farUp = BubblePhysics.dock(500f, 200f, 0f, -9000f, size, sw, sh, margin)
        assertEquals(margin, farUp.y, 0f)
        val farDown = BubblePhysics.dock(500f, 2000f, 0f, 9000f, size, sw, sh, margin)
        assertEquals(sh - margin - size, farDown.y, 0f)
    }

    @Test
    fun aDockedBubbleAlwaysLiesInsideTheScreen() {
        for (x in listOf(-300f, 0f, 400f, 900f, 1500f)) {
            for (y in listOf(-300f, 0f, 1000f, 2300f, 3000f)) {
                for (vx in listOf(-8000f, -1500f, 0f, 1500f, 8000f)) {
                    for (vy in listOf(-8000f, 0f, 8000f)) {
                        val d = BubblePhysics.dock(x, y, vx, vy, size, sw, sh, margin)
                        assertTrue("x ${d.x} for $x $vx", d.x >= margin && d.x + size <= sw - margin)
                        assertTrue("y ${d.y} for $y $vy", d.y >= margin && d.y + size <= sh - margin)
                    }
                }
            }
        }
    }

    @Test
    fun aTinyScreenStillGivesAPlace() {
        val d = BubblePhysics.dock(0f, 0f, 0f, 0f, 200f, 150f, 150f, margin)
        assertEquals(margin, d.x, 0f)
        assertEquals(margin, d.y, 0f)
    }

    // ---- close target ----

    private val tx = 540f
    private val ty = 2200f
    private val range = 300f
    private val catchRadius = 120f

    private fun pullAt(cx: Float, cy: Float, was: Boolean = false) =
        BubblePhysics.pull(cx - size / 2f, cy - size / 2f, size, tx, ty, range, catchRadius, was)

    @Test
    fun farFromTheTargetTheFingerDecides() {
        val p = pullAt(540f, 1200f)
        assertEquals(540f - size / 2f, p.x, 0f)
        assertEquals(1200f - size / 2f, p.y, 0f)
        assertFalse(p.armed)
    }

    @Test
    fun theTargetCatchesABubbleThatComesCloseAndCentresIt() {
        val p = pullAt(560f, 2150f)
        assertTrue(p.armed)
        assertEquals(tx - size / 2f, p.x, 0.001f)
        assertEquals(ty - size / 2f, p.y, 0.001f)
    }

    @Test
    fun thePullGrowsAsTheBubbleApproaches() {
        var last = Float.MAX_VALUE
        // Coming straight down towards the target from outside the range to the catch radius.
        var cy = ty - range - 50f
        while (cy <= ty - catchRadius - 1f) {
            val p = pullAt(tx, cy)
            val gap = hypot(p.x + size / 2f - tx, p.y + size / 2f - ty)
            assertTrue("gap $gap should not grow (was $last) at $cy", gap <= last + 0.001f)
            last = gap
            cy += 5f
        }
    }

    @Test
    fun thePullIsContinuousAtTheEdgeOfItsRange() {
        val outside = pullAt(tx, ty - range - 0.01f)
        val inside = pullAt(tx, ty - range + 0.01f)
        assertEquals(outside.y, inside.y, 0.5f)
    }

    @Test
    fun aCaughtBubbleIsLetGoOfALittleLater() {
        val justOutside = catchRadius * 1.15f
        assertFalse(pullAt(tx, ty - justOutside, was = false).armed)
        assertTrue(pullAt(tx, ty - justOutside, was = true).armed)
        // Far outside it is let go either way.
        assertFalse(pullAt(tx, ty - catchRadius * 1.6f, was = true).armed)
    }

    // ---- jelly ----

    @Test
    fun aStillBubbleIsRound() {
        val j = BubblePhysics.jelly(0f, 0f)
        assertEquals(1f, j.scaleX, 0f)
        assertEquals(1f, j.scaleY, 0f)
        assertEquals(0f, j.tiltDeg, 0f)
    }

    @Test
    fun aMovingBubbleStretchesAlongItsTravelAndThinsAcrossIt() {
        val sideways = BubblePhysics.jelly(2500f, 0f)
        assertTrue(sideways.scaleX > 1f)
        assertTrue(sideways.scaleY < 1f)
        val down = BubblePhysics.jelly(0f, 2500f)
        assertTrue(down.scaleY > 1f)
        assertTrue(down.scaleX < 1f)
    }

    @Test
    fun theLeanFollowsTheSidewaysDirection() {
        assertTrue(BubblePhysics.jelly(1500f, 0f).tiltDeg > 0f)
        assertTrue(BubblePhysics.jelly(-1500f, 0f).tiltDeg < 0f)
        assertEquals(0f, BubblePhysics.jelly(0f, 2500f).tiltDeg, 0f)
    }

    @Test
    fun theJellyIsMirrorSymmetricAndBounded() {
        for (vx in listOf(-20000f, -3000f, -500f, 0f, 500f, 3000f, 20000f)) {
            for (vy in listOf(-20000f, -500f, 0f, 500f, 20000f)) {
                val a = BubblePhysics.jelly(vx, vy)
                val b = BubblePhysics.jelly(-vx, -vy)
                assertEquals(a.scaleX, b.scaleX, 0f)
                assertEquals(a.scaleY, b.scaleY, 0f)
                assertEquals(a.tiltDeg, -b.tiltDeg, 0f)
                assertTrue(a.scaleX in 0.9f..1.15f)
                assertTrue(a.scaleY in 0.9f..1.15f)
                assertTrue(a.tiltDeg in -12f..12f)
            }
        }
    }
}
