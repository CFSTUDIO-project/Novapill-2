package app.novapill.android.core

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * The physics of a floating bubble as pure functions on pixels: where a flung bubble docks, how a close target pulls
 * on it, and how its face squashes and leans while it moves. No Android types.
 */
object BubblePhysics {
    /** How long, in seconds, the speed of the release keeps carrying the bubble before it docks. */
    const val COAST_S = 0.16f

    /** The speed (px/s) at which the face is squashed and leaned as far as it goes. */
    const val FULL_SPEED = 3000f
    private const val STRETCH = 0.14f
    private const val SQUASH = 0.08f
    private const val MAX_TILT_DEG = 12f

    /** The top-left corner of a docked bubble's window, and the side it docked on. */
    data class Dock(val x: Float, val y: Float, val onLeft: Boolean)

    /**
     * Where a bubble docks. ([x], [y]) is the top-left corner of its window when it is let go, ([vx], [vy]) its speed
     * then in px/s. It coasts a little the way it was flung and then rests against the nearer side edge.
     */
    fun dock(x: Float, y: Float, vx: Float, vy: Float, size: Float, screenW: Float, screenH: Float, margin: Float): Dock {
        val centreX = x + vx * COAST_S + size / 2f
        val onLeft = centreX < screenW / 2f
        val dockX = if (onLeft) margin else max(margin, screenW - margin - size)
        val maxY = max(margin, screenH - margin - size)
        val dockY = (y + vy * COAST_S).coerceIn(margin, maxY)
        return Dock(dockX, dockY, onLeft)
    }

    /** Where to draw the bubble (top-left corner of its window) while the finger holds it, and whether the target has caught it. */
    data class Pull(val x: Float, val y: Float, val armed: Boolean)

    /**
     * The pull of a close target centred at ([targetX], [targetY]) on a bubble whose window is at ([x], [y]). Outside
     * [range] the bubble follows the finger. Inside it, it is drawn more and more towards the target, and inside
     * [catchRadius] the target has it. A bubble that is already caught is let go of a little later ([wasArmed]), so it
     * does not flicker at the edge.
     */
    fun pull(
        x: Float,
        y: Float,
        size: Float,
        targetX: Float,
        targetY: Float,
        range: Float,
        catchRadius: Float,
        wasArmed: Boolean,
    ): Pull {
        val cx = x + size / 2f
        val cy = y + size / 2f
        val distance = hypot(cx - targetX, cy - targetY)
        val reach = if (wasArmed) catchRadius * RELEASE_FACTOR else catchRadius
        val armed = distance <= reach
        if (!armed && distance >= range) return Pull(x, y, false)
        val strength = if (armed) {
            1f
        } else {
            val t = ((range - distance) / max(1f, range - catchRadius)).coerceIn(0f, 1f)
            t * t * (3f - 2f * t)
        }
        return Pull(
            x = x + (targetX - size / 2f - x) * strength,
            y = y + (targetY - size / 2f - y) * strength,
            armed = armed,
        )
    }

    private const val RELEASE_FACTOR = 1.3f

    /** How the face of a bubble is squashed and leaned: scale across and along the screen, and a lean in degrees. */
    data class Jelly(val scaleX: Float, val scaleY: Float, val tiltDeg: Float)

    /**
     * The shape the face is pulled towards at the speed ([vx], [vy]) in px/s: stretched the way it travels, thinner
     * across it, and leaning into the move. It is the identity when the bubble is still.
     */
    fun jelly(vx: Float, vy: Float): Jelly {
        val nx = (vx / FULL_SPEED).coerceIn(-1f, 1f)
        val ny = (vy / FULL_SPEED).coerceIn(-1f, 1f)
        val ax = abs(nx)
        val ay = abs(ny)
        return Jelly(
            scaleX = 1f + STRETCH * ax - SQUASH * ay,
            scaleY = 1f + STRETCH * ay - SQUASH * ax,
            tiltDeg = nx * MAX_TILT_DEG,
        )
    }
}
