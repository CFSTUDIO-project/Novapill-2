package app.novapill.android.overlay

import android.view.Choreographer
import app.novapill.android.core.SpringSim

/**
 * Moves a bubble's window with springs once the finger has let go: it keeps the speed of the fling, glides to the side
 * edge and settles there with a small bounce. The frame callback only runs while a spring is still moving.
 *
 * [onMove] gets the new top-left corner of the window in pixels (not rounded), [onSpeed] the speed in px/s, which the
 * bubble's face turns into a squash and a lean. Both run on the main thread.
 */
internal class BubbleMotion(
    private val onMove: (Float, Float) -> Unit,
    private val onSpeed: (Float, Float) -> Unit,
) {
    private val choreographer = Choreographer.getInstance()
    private var springX: SpringSim? = null
    private var springY: SpringSim? = null
    private var lastNanos = 0L
    private var running = false

    /** True while a glide is still under way. */
    val isMoving: Boolean get() = running

    /** Glides from ([fromX], [fromY]) with the speed ([vx], [vy]) to ([toX], [toY]). */
    fun glide(fromX: Float, fromY: Float, vx: Float, vy: Float, toX: Float, toY: Float) {
        // Sideways it is lively and bounces off the edge; up and down it is softer.
        springX = SpringSim(fromX, toX, vx, stiffness = SIDE_STIFFNESS, dampingRatio = SIDE_DAMPING, restDistance = REST_PX, restSpeed = REST_SPEED)
        springY = SpringSim(fromY, toY, vy, stiffness = UPDOWN_STIFFNESS, dampingRatio = UPDOWN_DAMPING, restDistance = REST_PX, restSpeed = REST_SPEED)
        lastNanos = 0L
        if (!running) {
            running = true
            choreographer.postFrameCallback(frame)
        }
    }

    /** Stops where the bubble is: a finger that catches it, or a window that closes. */
    fun cancel() {
        if (running) {
            choreographer.removeFrameCallback(frame)
            running = false
        }
        springX = null
        springY = null
    }

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val sx = springX
            val sy = springY
            if (!running || sx == null || sy == null) {
                running = false
                return
            }
            val dt = if (lastNanos == 0L) FIRST_FRAME_S else (frameTimeNanos - lastNanos) / 1_000_000_000f
            lastNanos = frameTimeNanos
            val movingX = sx.step(dt)
            val movingY = sy.step(dt)
            onMove(sx.value, sy.value)
            if (movingX || movingY) {
                onSpeed(sx.velocity, sy.velocity)
                choreographer.postFrameCallback(this)
            } else {
                running = false
                springX = null
                springY = null
                onSpeed(0f, 0f)
            }
        }
    }

    private companion object {
        const val SIDE_STIFFNESS = 190f
        const val SIDE_DAMPING = 0.62f
        const val UPDOWN_STIFFNESS = 150f
        const val UPDOWN_DAMPING = 0.78f
        const val REST_PX = 0.6f
        const val REST_SPEED = 14f
        const val FIRST_FRAME_S = 1f / 60f
    }
}
