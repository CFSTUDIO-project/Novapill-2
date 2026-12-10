package app.novapill.android.lyrics

/**
 * The karaoke fill (Beta): how much of a lyric line has been sung, counted in characters, so the line can fill
 * "L", "Lo", "Lov", "Love" ... in step with the song. The answer is fractional so the fill also moves smoothly
 * inside a letter.
 *
 * Real word timing (enhanced LRC) is followed exactly. Most lyric files only time whole lines; for those, the time
 * a line takes to sing is estimated from its length and from the gap to the next line. The estimate can run a
 * little ahead of or behind the singer, which is why the feature is labelled Beta. Nothing here is invented as
 * "word sync": the caller still shows "Line sync" for such files.
 */
object KaraokeFill {
    /** About 11 characters a second: a typical pace for sung text. */
    const val MS_PER_CHAR = 90L
    const val MIN_SUNG_MS = 900L
    const val MAX_SUNG_MS = 7_000L

    /** The time a line is assumed to have when no line follows it. */
    const val OPEN_ENDED_GAP_MS = 8_000L

    private const val LAST_WORD_MIN_MS = 350L
    private const val LAST_WORD_PER_CHAR_MS = 150L
    private const val LAST_WORD_MAX_MS = 1_600L

    /** A word is never stretched over a long pause: it fills at a normal pace and then waits for the next one. */
    private const val WORD_MIN_CAP_MS = 300L
    private const val WORD_PER_CHAR_CAP_MS = 220L

    /**
     * Characters of [line] sung at [positionMs], from 0 to the length of the text. [nextStartMs] is when the next
     * line starts, or null for the last line.
     */
    fun filledChars(line: LyricLine, nextStartMs: Long?, positionMs: Long): Float {
        val text = line.text
        if (text.isBlank()) return 0f
        val words = line.words
        if (words != null && words.isNotEmpty() && wordsFit(words, text.length)) {
            return byWords(words, nextStartMs, positionMs)
        }
        return byLine(line, nextStartMs, positionMs)
    }

    /**
     * How long a line of [chars] characters takes to sing when the next line starts [gapMs] after it. When the gap
     * is not much longer than the line itself, the singer is assumed to carry on without a pause, so the fill
     * spreads over nearly the whole gap. A longer gap is assumed to hold a pause: the fill takes the normal pace
     * and the finished line waits.
     */
    fun estimatedSungMs(chars: Int, gapMs: Long): Long {
        val expected = (chars * MS_PER_CHAR).coerceIn(MIN_SUNG_MS, MAX_SUNG_MS)
        val gap = gapMs.coerceAtLeast(1L)
        return if (gap <= expected * 3 / 2) (gap * 94 / 100).coerceAtLeast(1L) else expected
    }

    private fun byLine(line: LyricLine, nextStartMs: Long?, positionMs: Long): Float {
        val chars = line.text.length
        val gap = if (nextStartMs != null) nextStartMs - line.timeMs else OPEN_ENDED_GAP_MS
        val sung = estimatedSungMs(chars, gap)
        val t = ((positionMs - line.timeMs).toFloat() / sung.toFloat()).coerceIn(0f, 1f)
        return t * chars
    }

    private fun byWords(words: List<LyricWord>, nextStartMs: Long?, positionMs: Long): Float {
        var k = -1
        for (i in words.indices) {
            if (words[i].startMs <= positionMs) k = i else break
        }
        if (k < 0) return 0f

        var offset = 0
        for (j in 0 until k) offset += words[j].text.length + 1

        val word = words[k]
        val len = word.text.length
        val natural = if (k + 1 < words.size) {
            words[k + 1].startMs - word.startMs
        } else {
            val lastWord = (len * LAST_WORD_PER_CHAR_MS).coerceIn(LAST_WORD_MIN_MS, LAST_WORD_MAX_MS)
            if (nextStartMs != null) minOf(lastWord, nextStartMs - word.startMs) else lastWord
        }
        val cap = maxOf(WORD_MIN_CAP_MS, len * WORD_PER_CHAR_CAP_MS)
        val duration = minOf(natural, cap).coerceAtLeast(1L)
        val t = ((positionMs - word.startMs).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        return offset + t * len
    }

    /** True when the words, joined by single spaces, are as long as the line text (so their offsets are valid). */
    private fun wordsFit(words: List<LyricWord>, textLength: Int): Boolean {
        var total = words.size - 1
        for (w in words) total += w.text.length
        return total == textLength
    }
}
