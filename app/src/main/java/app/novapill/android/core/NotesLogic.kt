package app.novapill.android.core

/** One saved note. Times are epoch milliseconds. */
data class Note(
    val id: Long,
    val title: String,
    val body: String,
    val pinned: Boolean,
    val created: Long,
    val updated: Long,
)

/** The small, pure rules behind the notes window: names, previews, ordering, search and pasting. */
object NotesLogic {
    const val TITLE_MAX = 60
    const val PREVIEW_MAX = 140
    const val UNTITLED = "Untitled"

    /** The name shown for a note: its title, else the first line of the text, else "Untitled". */
    fun displayTitle(title: String, body: String): String {
        val own = title.trim()
        if (own.isNotEmpty()) return own
        val first = firstLine(body) ?: return UNTITLED
        return if (first.length <= TITLE_MAX) first else first.take(TITLE_MAX).trimEnd() + "…"
    }

    /** One tidy line of the text for the list. When the title was taken from the first line, that line is skipped. */
    fun preview(title: String, body: String): String {
        val lines = body.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val rest = if (title.isBlank() && lines.isNotEmpty()) lines.drop(1) else lines
        val joined = rest.joinToString(" ").replace(Regex("\\s+"), " ")
        return if (joined.length <= PREVIEW_MAX) joined else joined.take(PREVIEW_MAX).trimEnd() + "…"
    }

    fun isBlank(title: String, body: String): Boolean = title.isBlank() && body.isBlank()

    fun matches(note: Note, query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        return note.title.contains(q, ignoreCase = true) || note.body.contains(q, ignoreCase = true)
    }

    /** Pinned notes first, then the most recently changed. */
    fun sorted(notes: List<Note>): List<Note> =
        notes.sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updated }.thenByDescending { it.id })

    /** "Now", "5 min", "3 h", "Yesterday", "4 d", "2 w", "5 mo": short, no locale, no clock reading. */
    fun age(now: Long, then: Long): String {
        val seconds = ((now - then) / 1000L).coerceAtLeast(0L)
        val minutes = seconds / 60L
        val hours = minutes / 60L
        val days = hours / 24L
        return when {
            seconds < 45L -> "Now"
            minutes < 60L -> "${maxOf(1L, minutes)} min"
            hours < 24L -> "$hours h"
            days < 2L -> "Yesterday"
            days < 14L -> "$days d"
            days < 60L -> "${days / 7L} w"
            else -> "${days / 30L} mo"
        }
    }

    fun stats(text: String): String {
        val words = text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
        return "${text.length} chars · $words words"
    }

    /** Puts [insert] where the selection is (replacing it) and returns the new text and the cursor after the insert. */
    fun insertAt(text: String, selStart: Int, selEnd: Int, insert: String): Pair<String, Int> {
        val a = minOf(selStart, selEnd).coerceIn(0, text.length)
        val b = maxOf(selStart, selEnd).coerceIn(0, text.length)
        return (text.substring(0, a) + insert + text.substring(b)) to (a + insert.length)
    }

    /** What "Share" sends: the name, a blank line, the text. */
    fun exportText(title: String, body: String): String {
        val name = displayTitle(title, body)
        return if (body.isBlank()) name else "$name\n\n$body"
    }

    private fun firstLine(body: String): String? =
        body.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
}
