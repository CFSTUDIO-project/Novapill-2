package app.novapill.android.overlay

import kotlin.math.min

/**
 * How the island morphs, in one place: the spring of a growing pill and of a shrinking one, how long the window
 * has to stay big after a shrink, and the rule that lets a panel's content appear only once the pill is big enough
 * to show it. Plain numbers with no Android or Compose types, so the physics is unit-tested; the Compose side builds
 * its springs from these values.
 */
object IslandMotion {
    /**
     * Opening: a soft spring. It takes about 0.35 s to reach the new size and overshoots by well under 1 %, which is
     * what makes the pill look like it settles instead of stopping.
     */
    const val OPEN_STIFFNESS = 230f
    const val OPEN_DAMPING = 0.88f

    /**
     * Closing: critically damped and a little quicker. The pill never dips below its final size and bounces back,
     * which would show as a pulse at the end of every collapse.
     */
    const val CLOSE_STIFFNESS = 420f
    const val CLOSE_DAMPING = 1f

    /** Both springs are visually still (within half a dp of a 240 dp move) by this time. */
    const val SETTLE_MS = 640L
    const val SETTLE_REDUCED_MS = 240L

    /** The panel's content is invisible while the pill shows less than [REVEAL_FROM] of it, and fully there from [REVEAL_TO]. */
    const val REVEAL_FROM = 0.5f
    const val REVEAL_TO = 0.86f

    /** The content grows from this scale to full size while it is being revealed. */
    const val CONTENT_MIN_SCALE = 0.94f
    private const val SCALE_FROM = 0.35f

    /** How long the overlay window keeps its size after the pill has been told to shrink. */
    fun windowShrinkDelayMs(reduced: Boolean): Long = if (reduced) SETTLE_REDUCED_MS else SETTLE_MS

    /** A pill that takes at least as much room as before is opening; the rest is closing. */
    fun isOpening(fromWidth: Float, fromHeight: Float, toWidth: Float, toHeight: Float): Boolean =
        toWidth * toHeight >= fromWidth * fromHeight

    /**
     * How much of a panel that is [naturalWidth] by [naturalHeight] the pill currently shows: 0 is nothing, 1 is all
     * of it. The tighter of width and height counts, so a pill that is wide enough but not tall enough is not "open".
     */
    fun reveal(pillWidth: Float, pillHeight: Float, naturalWidth: Float, naturalHeight: Float): Float {
        if (naturalWidth <= 0f || naturalHeight <= 0f) return 1f
        return min(pillWidth / naturalWidth, pillHeight / naturalHeight).coerceIn(0f, 1f)
    }

    /** Opacity of a panel's content for a given [reveal]: it fades in as the pill opens and out as it closes. */
    fun contentAlpha(reveal: Float): Float = smoothStep(REVEAL_FROM, REVEAL_TO, reveal)

    /** Scale of a panel's content for a given [reveal]: it grows slightly into place while it fades in. */
    fun contentScale(reveal: Float): Float = CONTENT_MIN_SCALE + (1f - CONTENT_MIN_SCALE) * smoothStep(SCALE_FROM, 1f, reveal)

    /** 0 below [edge0], 1 above [edge1], and an S-shaped ramp (zero slope at both ends) in between. */
    fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
