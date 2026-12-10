package app.novapill.android.core

/** A rectangle in screen pixels. */
data class PxRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/** Where a floating app window can be put with one tap. */
enum class WindowSlot(val label: String) {
    CENTER("Center"),
    LEFT("Left half"),
    RIGHT("Right half"),
    LARGE("Large"),
}

/**
 * Where windows of other apps go. Pure arithmetic with no Android types, so the placement rules are tested:
 * a window always stays fully on the screen, and a second window never hides the first one completely.
 */
object FreeformLogic {
    /** Smallest window an app is asked to take; below this most apps break their layout. */
    const val MIN_SIDE_PX = 360

    /**
     * The window for the [index]-th app opened from the launcher. Each further window is shifted down and to the
     * right by [stepPx] (five steps, then it starts again), so the title strips stay reachable.
     */
    fun cascade(screenW: Int, screenH: Int, widthPct: Int, heightPct: Int, index: Int, stepPx: Int, topInsetPx: Int): PxRect {
        val w = (screenW * widthPct.coerceIn(30, 100) / 100).coerceIn(minOf(MIN_SIDE_PX, screenW), screenW)
        val availableH = (screenH - topInsetPx).coerceAtLeast(MIN_SIDE_PX)
        val h = (screenH * heightPct.coerceIn(30, 100) / 100).coerceIn(minOf(MIN_SIDE_PX, availableH), availableH)
        val shift = (index.coerceAtLeast(0) % 5) * stepPx.coerceAtLeast(0)
        val left = ((screenW - w) / 2 + shift).coerceIn(0, (screenW - w).coerceAtLeast(0))
        val top = (topInsetPx + (availableH - h) / 2 + shift).coerceIn(topInsetPx, (screenH - h).coerceAtLeast(topInsetPx))
        return PxRect(left, top, left + w, top + h)
    }

    /** One of the preset places. [marginPx] keeps a gap to the screen edge and between two half windows. */
    fun slot(screenW: Int, screenH: Int, slot: WindowSlot, marginPx: Int, topInsetPx: Int): PxRect {
        val m = marginPx.coerceAtLeast(0)
        val top = topInsetPx + m
        val bottom = (screenH - m).coerceAtLeast(top + MIN_SIDE_PX)
        return when (slot) {
            WindowSlot.LEFT -> PxRect(m, top, (screenW / 2 - m / 2).coerceAtLeast(m + MIN_SIDE_PX / 2), bottom)
            WindowSlot.RIGHT -> PxRect((screenW / 2 + m / 2).coerceAtMost(screenW - m - MIN_SIDE_PX / 2), top, screenW - m, bottom)
            WindowSlot.LARGE -> PxRect(m, top, screenW - m, bottom)
            WindowSlot.CENTER -> cascade(screenW, screenH, 70, 60, 0, 0, topInsetPx)
        }
    }
}
