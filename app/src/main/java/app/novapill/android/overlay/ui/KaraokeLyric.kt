package app.novapill.android.overlay.ui

import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.sp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/*
 * Karaoke fill (Beta) for the current lyric line.
 *
 * The line is drawn twice: first the normal, dimmed text, then the same text again in the bright colour with a soft
 * glow, clipped to the part that has been sung so far. The clip follows the song letter by letter ("L", "Lo", "Lov",
 * "Love") and its leading edge is feathered, so the colour runs in instead of switching on one letter at a time.
 *
 * Everything that changes from frame to frame is read in the draw phase only (the clock and the playback position),
 * so a row is never recomposed 60 times a second. The how-much-is-sung rule is KaraokeFill (pure, unit-tested).
 */

/** Holds the text layout of one lyric row so the fill can be drawn from it without recomposing the row. */
internal class KaraokeText {
    var layout: TextLayoutResult? = null
}

/** What a lyric row needs to draw the karaoke fill. One is shared by all rows of the lyrics view. */
internal class KaraokeFeed(
    /** Ticks about once per frame while the song plays. It is read in the draw phase only, to redraw. */
    val clock: State<Long>,
    /** The playback position the lyric lines are looked up with (timing offset included), read fresh on every frame. */
    val lookupPositionMs: () -> Long,
)

/** How far the soft front of the fill reaches back from its leading edge, in text sizes (about one and a half letters). */
private const val FEATHER_EM = 0.55f

/** The reach of the glow around the lit letters, in text sizes. */
private const val GLOW_EM = 0.34f

/**
 * Draws the lit part of the line on top of the normal text. [charsAt] turns a playback position into the number of
 * characters sung; [fill] is the colour of the lit letters, [glow] the colour of their glow; [strength] (0..1) fades
 * the whole effect in as the line becomes the current one and out again when it is done.
 */
internal fun Modifier.karaokeFill(
    text: KaraokeText,
    feed: KaraokeFeed,
    charsAt: (Long) -> Float,
    fontSp: Float,
    fill: Color,
    glow: Color,
    strength: Float,
): Modifier = drawWithContent {
    drawContent()
    // The clock is read here so that only this draw pass runs again on each tick; nothing is recomposed.
    if (feed.clock.value < 0L || strength <= 0.01f) return@drawWithContent
    val layout = text.layout ?: return@drawWithContent
    drawKaraoke(layout, charsAt(feed.lookupPositionMs()), fontSp, fill, glow, strength)
}

private fun DrawScope.drawKaraoke(
    layout: TextLayoutResult,
    filledChars: Float,
    fontSp: Float,
    fill: Color,
    glow: Color,
    strength: Float,
) {
    val length = layout.layoutInput.text.length
    val lineCount = layout.lineCount
    if (length == 0 || lineCount == 0 || !(filledChars > 0f)) return
    val sung = min(filledChars, length.toFloat())

    val em = fontSp.sp.toPx()
    val glowPx = em * GLOW_EM
    val featherPx = em * FEATHER_EM
    val color = fill.copy(alpha = fill.alpha * strength)
    val shadow = Shadow(color = glow.copy(alpha = glow.alpha * strength), offset = Offset.Zero, blurRadius = glowPx)

    // The glow may reach past the text box a little; the clip is wider than the box so it is not cut off.
    val clipLeft = -glowPx
    val clipRight = size.width + glowPx
    val clipTop = -glowPx
    val clipBottom = size.height + glowPx

    // Lines that are completely sung.
    var done = 0
    while (done < lineCount && sung >= layout.getLineEnd(done)) done++
    if (done > 0) {
        val bottom = if (done >= lineCount) clipBottom else layout.getLineBottom(done - 1)
        clipRect(clipLeft, clipTop, clipRight, bottom) {
            drawText(layout, color = color, shadow = shadow)
        }
    }
    if (done >= lineCount) return

    // The line being sung: bright up to the leading edge, which is soft.
    val line = done
    val start = layout.getLineStart(line)
    if (sung <= start) return
    val end = layout.getLineEnd(line)
    val letter = floor(sung).toInt().coerceIn(start, max(start, end - 1)).coerceIn(0, length - 1)
    val inLetter = (sung - letter).coerceIn(0f, 1f)
    val box = layout.getBoundingBox(letter)
    val rtl = layout.getParagraphDirection(start) == ResolvedTextDirection.Rtl
    val letterWidth = box.right - box.left
    val rawEdge = if (rtl) box.right - inLetter * letterWidth else box.left + inLetter * letterWidth
    val lineLeft = layout.getLineLeft(line)
    val lineRight = layout.getLineRight(line)
    val edge = if (lineRight >= lineLeft) rawEdge.coerceIn(lineLeft, lineRight) else rawEdge
    val top = if (line == 0) clipTop else layout.getLineTop(line)
    val bottom = if (line == lineCount - 1) clipBottom else layout.getLineBottom(line)

    if (rtl) {
        val brush = Brush.horizontalGradient(0f to color.copy(alpha = 0f), 1f to color, startX = edge, endX = edge + featherPx)
        clipRect(edge, top, clipRight, bottom) {
            drawText(layout, brush = brush, shadow = shadow)
        }
    } else {
        val brush = Brush.horizontalGradient(0f to color, 1f to color.copy(alpha = 0f), startX = edge - featherPx, endX = edge)
        clipRect(clipLeft, top, edge, bottom) {
            drawText(layout, brush = brush, shadow = shadow)
        }
    }
}
