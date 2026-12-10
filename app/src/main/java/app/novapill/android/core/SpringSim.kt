package app.novapill.android.core

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A damped spring that pulls [value] towards [target]. It follows the same law as Compose's `spring()` (mass 1):
 * acceleration = -stiffness * (value - target) - 2 * dampingRatio * sqrt(stiffness) * velocity.
 *
 * A damping ratio below 1 overshoots and wobbles before it settles, 1 settles without overshoot. The owner steps it
 * once per frame with the frame time. Long frames are cut into small steps, so a hitch cannot make it blow up.
 * Used for what Compose cannot animate: the position of a bubble's window. No Android types.
 */
class SpringSim(
    var value: Float = 0f,
    var target: Float = 0f,
    var velocity: Float = 0f,
    var stiffness: Float = 300f,
    var dampingRatio: Float = 0.7f,
    /** The spring counts as settled once it is this close to the target and slower than [restSpeed]. */
    val restDistance: Float = 0.5f,
    val restSpeed: Float = 10f,
) {
    init {
        require(stiffness > 0f) { "stiffness must be positive" }
        require(dampingRatio >= 0f) { "dampingRatio must not be negative" }
    }

    val atRest: Boolean get() = abs(value - target) <= restDistance && abs(velocity) <= restSpeed

    /** Moves the spring on by [dtSeconds]. Returns true while it is still moving. */
    fun step(dtSeconds: Float): Boolean {
        if (atRest) {
            land()
            return false
        }
        val damping = 2f * dampingRatio * sqrt(stiffness)
        var left = dtSeconds.coerceIn(0f, MAX_FRAME_S)
        while (left > 0f) {
            val h = min(left, SUBSTEP_S)
            // Semi-implicit Euler: the new speed moves the value. A stiff spring does not gain energy this way.
            velocity += (-stiffness * (value - target) - damping * velocity) * h
            value += velocity * h
            left -= h
        }
        if (atRest) {
            land()
            return false
        }
        return true
    }

    /** Puts the spring at [v], standing still. */
    fun snapTo(v: Float) {
        value = v
        target = v
        velocity = 0f
    }

    private fun land() {
        value = target
        velocity = 0f
    }

    companion object {
        const val SUBSTEP_S = 1f / 240f

        /** A frame longer than this counts as this long. */
        const val MAX_FRAME_S = 1f / 20f
    }
}
