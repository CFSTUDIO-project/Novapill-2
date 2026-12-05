package app.novapill.android.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KaraokeFillTest {
    private val tolerance = 0.001f

    private fun line(text: String, at: Long = 10_000L, words: List<LyricWord>? = null) = LyricLine(at, text, words)

    // ---- line-level files: the time to sing is estimated ----------------------------------------

    @Test
    fun aBlankLineNeverFills() {
        assertEquals(0f, KaraokeFill.filledChars(line("   "), 14_000L, 12_000L), tolerance)
        assertEquals(0f, KaraokeFill.filledChars(line(""), null, 12_000L), tolerance)
    }

    @Test
    fun aLineFillsAtAnEvenPaceThenWaitsForTheNextOne() {
        val l = line("Love me tender") // 14 characters, 1260 ms at the normal pace
        val next = 14_000L
        assertEquals(0f, KaraokeFill.filledChars(l, next, 10_000L), tolerance)
        assertEquals(7f, KaraokeFill.filledChars(l, next, 10_630L), tolerance)
        assertEquals(14f, KaraokeFill.filledChars(l, next, 11_260L), tolerance)
        assertEquals(14f, KaraokeFill.filledChars(l, next, 13_900L), tolerance)
    }

    @Test
    fun beforeTheLineStartsNothingIsFilled() {
        assertEquals(0f, KaraokeFill.filledChars(line("Love me tender"), 14_000L, 9_000L), tolerance)
    }

    @Test
    fun whenTheNextLineFollowsCloselyTheFillSpreadsOverTheWholeGap() {
        // 40 characters would take 3600 ms; a gap of 4000 ms is no longer than 1.5 times that, so no pause is assumed.
        val l = line("a".repeat(40))
        val sung = KaraokeFill.estimatedSungMs(40, 4_000L)
        assertEquals(3_760L, sung)
        assertEquals(20f, KaraokeFill.filledChars(l, 14_000L, 10_000L + sung / 2), 0.05f)
        assertEquals(40f, KaraokeFill.filledChars(l, 14_000L, 10_000L + sung), tolerance)
    }

    @Test
    fun aLongGapIsTreatedAsAPause() {
        assertEquals(1_260L, KaraokeFill.estimatedSungMs(14, 9_000L))
        assertEquals(KaraokeFill.MAX_SUNG_MS, KaraokeFill.estimatedSungMs(500, 60_000L))
        assertEquals(KaraokeFill.MIN_SUNG_MS, KaraokeFill.estimatedSungMs(2, 60_000L))
    }

    @Test
    fun aTinyGapNeverDividesByZero() {
        val l = line("Hello")
        assertTrue(KaraokeFill.filledChars(l, 10_000L, 10_000L).isFinite())
        assertTrue(KaraokeFill.filledChars(l, 9_000L, 10_500L).isFinite())
        assertEquals(1L, KaraokeFill.estimatedSungMs(5, 0L))
    }

    @Test
    fun theLastLineUsesAnOpenEndedGap() {
        val l = line("Love me tender")
        assertEquals(14f, KaraokeFill.filledChars(l, null, 11_300L), tolerance)
        assertEquals(0f, KaraokeFill.filledChars(l, null, 10_000L), tolerance)
    }

    @Test
    fun theFillNeverGoesBackwardsAndNeverPassesTheEndOfTheText() {
        val l = line("Is this the real life")
        var last = -1f
        var t = 9_000L
        while (t <= 20_000L) {
            val v = KaraokeFill.filledChars(l, 14_000L, t)
            assertTrue("went back at $t", v >= last)
            assertTrue(v in 0f..l.text.length.toFloat())
            last = v
            t += 37L
        }
    }

    // ---- files with real word timing ------------------------------------------------------------

    private val tender = line(
        "Love me tender",
        at = 1_000L,
        words = listOf(LyricWord(1_000L, "Love"), LyricWord(1_500L, "me"), LyricWord(2_000L, "tender")),
    )

    @Test
    fun realWordTimingIsFollowedExactly() {
        assertEquals(0f, KaraokeFill.filledChars(tender, 3_000L, 999L), tolerance)
        assertEquals(0f, KaraokeFill.filledChars(tender, 3_000L, 1_000L), tolerance)
        assertEquals(2f, KaraokeFill.filledChars(tender, 3_000L, 1_250L), tolerance)
        // "me" starts after "Love" and the space: 5 characters are done.
        assertEquals(5f, KaraokeFill.filledChars(tender, 3_000L, 1_500L), tolerance)
        assertEquals(8f, KaraokeFill.filledChars(tender, 3_000L, 2_000L), tolerance)
    }

    @Test
    fun aWordFillsAtANormalPaceEvenWhenThePauseAfterItIsLong() {
        val slow = line(
            "Hi there",
            at = 0L,
            words = listOf(LyricWord(0L, "Hi"), LyricWord(5_000L, "there")),
        )
        // "Hi" has a cap of 440 ms, so it is full long before "there" starts.
        assertEquals(2f, KaraokeFill.filledChars(slow, 9_000L, 1_000L), tolerance)
        assertEquals(2f, KaraokeFill.filledChars(slow, 9_000L, 4_900L), tolerance)
        assertEquals(3f, KaraokeFill.filledChars(slow, 9_000L, 5_000L), tolerance)
    }

    @Test
    fun theLastWordIsBoundedByTheNextLine() {
        // "tender" would take 900 ms but the next line starts 400 ms after it.
        assertEquals(14f, KaraokeFill.filledChars(tender, 2_400L, 2_400L), tolerance)
        assertEquals(14f, KaraokeFill.filledChars(tender, 2_400L, 5_000L), tolerance)
        assertEquals(8f + 3f, KaraokeFill.filledChars(tender, 2_400L, 2_200L), tolerance)
        // With no next line it takes its normal 900 ms.
        assertEquals(14f, KaraokeFill.filledChars(tender, null, 2_900L), tolerance)
    }

    @Test
    fun wordsThatDoNotMatchTheTextFallBackToTheEstimate() {
        val broken = line(
            "Love me tender",
            at = 1_000L,
            words = listOf(LyricWord(1_000L, "Love"), LyricWord(1_500L, "you")),
        )
        assertEquals(KaraokeFill.filledChars(line("Love me tender", 1_000L), 5_000L, 1_600L), KaraokeFill.filledChars(broken, 5_000L, 1_600L), tolerance)
    }

    @Test
    fun parsedWordLinesFitTheirOwnText() {
        val parsed = LrcParser.parse("[00:01.00]<00:01.00>Love <00:01.50>me <00:02.00>tender").lines.single()
        assertEquals("Love me tender", parsed.text)
        assertEquals(5f, KaraokeFill.filledChars(parsed, 3_000L, 1_500L), tolerance)
    }
}
