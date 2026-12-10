package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DockTrackerTest {
    private fun item(pkg: String, id: Int) = DockItem(pkg, id)

    @Test
    fun newAppsJoinAtTheEndAndKeepTheirPlace() {
        val t = DockTracker()
        assertEquals(listOf(item("a", 1)), t.update(listOf(item("a", 1))))
        // The system lists the newest first, but the bubbles must not jump about.
        val next = t.update(listOf(item("b", 2), item("a", 1)))
        assertEquals(listOf("a", "b"), next.map { it.packageName })
    }

    @Test
    fun aBubbleSurvivesOneMissedReading() {
        val t = DockTracker(patience = 2)
        t.update(listOf(item("a", 1), item("b", 2)))
        val missed = t.update(listOf(item("b", 2)))
        assertEquals(listOf("a", "b"), missed.map { it.packageName })
    }

    @Test
    fun aBubbleGoesAfterTwoMissedReadingsInARow() {
        val t = DockTracker(patience = 2)
        t.update(listOf(item("a", 1), item("b", 2)))
        t.update(listOf(item("b", 2)))
        val gone = t.update(listOf(item("b", 2)))
        assertEquals(listOf("b"), gone.map { it.packageName })
    }

    @Test
    fun aMissIsForgottenWhenTheAppComesBack() {
        val t = DockTracker(patience = 2)
        t.update(listOf(item("a", 1)))
        t.update(emptyList())
        t.update(listOf(item("a", 1)))
        // Missed once, back, missed once again: still only one miss in a row.
        val again = t.update(emptyList())
        assertEquals(listOf("a"), again.map { it.packageName })
    }

    @Test
    fun theBubbleFollowsTheNewestWindowOfItsApp() {
        val t = DockTracker()
        t.update(listOf(item("a", 1), item("b", 2)))
        val next = t.update(listOf(item("a", 7), item("b", 2)))
        assertEquals(7, next.first { it.packageName == "a" }.taskId)
        assertEquals(listOf("a", "b"), next.map { it.packageName })
    }

    @Test
    fun anEmptyDockStaysEmpty() {
        val t = DockTracker()
        assertTrue(t.update(emptyList()).isEmpty())
        t.update(listOf(item("a", 1)))
        t.reset()
        assertTrue(t.update(emptyList()).isEmpty())
    }

    @Test
    fun aClosedAppLosesItsBubbleAtOnce() {
        val t = DockTracker(patience = 2)
        t.update(listOf(item("a", 1), item("b", 2)))
        assertEquals(listOf("b"), t.forget("a").map { it.packageName })
        // It does not come back from the missed-readings grace either.
        assertEquals(listOf("b"), t.update(listOf(item("b", 2))).map { it.packageName })
    }
}
