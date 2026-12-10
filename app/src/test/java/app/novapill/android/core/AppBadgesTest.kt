package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppBadgesTest {
    private fun n(
        pkg: String,
        ongoing: Boolean = false,
        service: Boolean = false,
        summary: Boolean = false,
    ) = BadgeSource(pkg, ongoing, service, summary)

    @Test
    fun countsNotificationsPerApp() {
        val counts = AppBadges.counts(listOf(n("chat"), n("chat"), n("mail"), n("chat")), "own")
        assertEquals(3, counts["chat"])
        assertEquals(1, counts["mail"])
        assertEquals(2, counts.size)
    }

    @Test
    fun ongoingServiceAndSummaryNotificationsAreNotNew() {
        val counts = AppBadges.counts(
            listOf(
                n("player", ongoing = true),
                n("download", service = true),
                n("chat", summary = true),
                n("chat"),
            ),
            "own",
        )
        assertNull(counts["player"])
        assertNull(counts["download"])
        // The summary repeats what is in the group, so only the one real notification counts.
        assertEquals(1, counts["chat"])
    }

    @Test
    fun ownNotificationsAreLeftOut() {
        val counts = AppBadges.counts(listOf(n("own"), n("own"), n("mail")), "own")
        assertNull(counts["own"])
        assertEquals(1, counts["mail"])
    }

    @Test
    fun nothingWaitingMeansAnEmptyMap() {
        assertTrue(AppBadges.counts(emptyList(), "own").isEmpty())
    }

    @Test
    fun theBadgeReadsOneToNineThenNinePlus() {
        assertNull(AppBadges.label(0))
        assertNull(AppBadges.label(-3))
        assertEquals("1", AppBadges.label(1))
        assertEquals("9", AppBadges.label(9))
        assertEquals("9+", AppBadges.label(10))
        assertEquals("9+", AppBadges.label(250))
    }
}
