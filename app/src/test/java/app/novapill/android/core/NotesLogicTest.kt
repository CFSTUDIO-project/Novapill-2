package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesLogicTest {
    private fun note(id: Long, title: String = "", body: String = "", pinned: Boolean = false, updated: Long = 0L) =
        Note(id, title, body, pinned, created = 0L, updated = updated)

    @Test
    fun titleComesFromTheTitleFirst() {
        assertEquals("Shopping", NotesLogic.displayTitle("  Shopping ", "milk\neggs"))
    }

    @Test
    fun blankTitleTakesTheFirstNonBlankLine() {
        assertEquals("milk", NotesLogic.displayTitle("", "\n  \n milk \neggs"))
    }

    @Test
    fun longFirstLineIsCutWithAnEllipsis() {
        val title = NotesLogic.displayTitle("", "x".repeat(200))
        assertEquals(NotesLogic.TITLE_MAX + 1, title.length)
        assertTrue(title.endsWith("…"))
    }

    @Test
    fun emptyNoteIsUntitled() {
        assertEquals("Untitled", NotesLogic.displayTitle("", "  \n "))
    }

    @Test
    fun previewSkipsTheLineUsedAsTitle() {
        assertEquals("eggs bread", NotesLogic.preview("", "milk\neggs\n\nbread"))
        assertEquals("milk eggs bread", NotesLogic.preview("List", "milk\neggs\n\nbread"))
    }

    @Test
    fun previewIsCutAtTheLimit() {
        val preview = NotesLogic.preview("T", "word ".repeat(100))
        assertTrue(preview.length <= NotesLogic.PREVIEW_MAX + 1)
        assertTrue(preview.endsWith("…"))
    }

    @Test
    fun blankMeansNoTitleAndNoText() {
        assertTrue(NotesLogic.isBlank(" ", "\n"))
        assertFalse(NotesLogic.isBlank("", "a"))
        assertFalse(NotesLogic.isBlank("a", ""))
    }

    @Test
    fun searchLooksInTitleAndTextWithoutCase() {
        val n = note(1, "Trip", "Flight to JAKARTA at 9")
        assertTrue(NotesLogic.matches(n, "jakarta"))
        assertTrue(NotesLogic.matches(n, " trip "))
        assertFalse(NotesLogic.matches(n, "bali"))
        assertTrue(NotesLogic.matches(n, "   "))
    }

    @Test
    fun pinnedFirstThenNewest() {
        val sorted = NotesLogic.sorted(
            listOf(
                note(1, updated = 100),
                note(2, updated = 300),
                note(3, pinned = true, updated = 50),
                note(4, updated = 300),
            ),
        )
        assertEquals(listOf(3L, 4L, 2L, 1L), sorted.map { it.id })
    }

    @Test
    fun ageIsShortAndHonest() {
        val now = 1_000_000_000L
        assertEquals("Now", NotesLogic.age(now, now - 10_000))
        assertEquals("5 min", NotesLogic.age(now, now - 5 * 60_000L))
        assertEquals("3 h", NotesLogic.age(now, now - 3 * 3_600_000L))
        assertEquals("Yesterday", NotesLogic.age(now, now - 30 * 3_600_000L))
        assertEquals("4 d", NotesLogic.age(now, now - 4 * 86_400_000L))
        assertEquals("3 w", NotesLogic.age(now, now - 21 * 86_400_000L))
        assertEquals("5 mo", NotesLogic.age(now, now - 150 * 86_400_000L))
        assertEquals("Now", NotesLogic.age(now, now + 5_000))
    }

    @Test
    fun statsCountCharactersAndWords() {
        assertEquals("11 chars · 2 words", NotesLogic.stats("hello world"))
        assertEquals("0 chars · 0 words", NotesLogic.stats(""))
    }

    @Test
    fun insertReplacesTheSelectionAndMovesTheCursor() {
        assertEquals("abXYZef" to 5, NotesLogic.insertAt("abcdef", 2, 4, "XYZ"))
        assertEquals("abcXYdef" to 5, NotesLogic.insertAt("abcdef", 3, 3, "XY"))
        assertEquals("XYabcdef" to 2, NotesLogic.insertAt("abcdef", 0, 0, "XY"))
        // A reversed or out-of-range selection is clamped, never thrown.
        assertEquals("abcdefZ" to 7, NotesLogic.insertAt("abcdef", 99, 120, "Z"))
        assertEquals("aZef" to 2, NotesLogic.insertAt("abcdef", 4, 1, "Z"))
    }

    @Test
    fun shareTextHasNameThenBody() {
        assertEquals("List\n\nmilk", NotesLogic.exportText("List", "milk"))
        assertEquals("milk\n\nmilk\neggs", NotesLogic.exportText("", "milk\neggs"))
        assertEquals("List", NotesLogic.exportText("List", "  "))
    }
}
