package app.novapill.android.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import app.novapill.android.core.SpringSim
import kotlin.math.min

/**
 * The round target that appears at the bottom of the screen while a bubble is dragged: let go of the bubble on it
 * and the window closes. It pops in with a wobble, swells and lights up when the bubble is close enough to be
 * caught, and pulses when the bubble is dropped on it.
 *
 * It is drawn by hand and moved by its own springs, so it needs no Compose and cannot hitch the drag. It asks to be
 * drawn again only while a spring is still moving.
 */
internal class DismissTargetView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val appear = SpringSim(stiffness = 380f, dampingRatio = 0.46f, restDistance = 0.003f, restSpeed = 0.05f)
    private val grab = SpringSim(stiffness = 520f, dampingRatio = 0.5f, restDistance = 0.003f, restSpeed = 0.05f)
    private val pulse = SpringSim(stiffness = 300f, dampingRatio = 0.6f, restDistance = 0.003f, restSpeed = 0.05f)
    private var lastNanos = 0L

    private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = DISC
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = CRIMSON
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }
    private val cross = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        strokeCap = Paint.Cap.ROUND
        color = WHITE
    }

    init {
        contentDescription = "Drop here to close"
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Pops the target in, or lets it shrink away. */
    fun reveal(on: Boolean) {
        appear.stiffness = if (on) 380f else 600f
        appear.dampingRatio = if (on) 0.46f else 1f
        appear.target = if (on) 1f else 0f
        if (!on) grab.target = 0f
        invalidate()
    }

    /** Lights the target up (the bubble is within reach) or lets it calm down again. */
    fun arm(on: Boolean) {
        grab.target = if (on) 1f else 0f
        invalidate()
    }

    /** The bubble was dropped on the target: it swells once. */
    fun capture() {
        pulse.velocity = 5f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.nanoTime()
        val dt = if (lastNanos == 0L) 0f else (now - lastNanos) / 1_000_000_000f
        lastNanos = now
        val moving = appear.step(dt) or grab.step(dt) or pulse.step(dt)

        val a = appear.value
        if (a > 0.01f) {
            val g = grab.value.coerceIn(0f, 1f)
            val cx = width / 2f
            val cy = height / 2f
            val scale = a * (1f + 0.2f * grab.value) + pulse.value
            val r = BASE_RADIUS_DP * density * scale
            val fade = min(1f, a)

            if (g > 0.01f) {
                glow.alpha = (GLOW_ALPHA * g * fade).toInt().coerceIn(0, 255)
                canvas.drawCircle(cx, cy, r + 7f * density * g, glow)
            }
            disc.alpha = (DISC_ALPHA * fade).toInt().coerceIn(0, 255)
            canvas.drawCircle(cx, cy, r, disc)
            ring.color = mix(RING_IDLE, CRIMSON, g)
            ring.alpha = (255 * fade).toInt().coerceIn(0, 255)
            canvas.drawCircle(cx, cy, r - ring.strokeWidth / 2f, ring)

            // The cross steps aside once the bubble is on the target, so the bubble itself shows.
            val crossAlpha = (255 * (1f - g) * fade).toInt().coerceIn(0, 255)
            if (crossAlpha > 0) {
                cross.alpha = crossAlpha
                val s = CROSS_DP * density * scale
                canvas.drawLine(cx - s, cy - s, cx + s, cy + s, cross)
                canvas.drawLine(cx - s, cy + s, cx + s, cy - s, cross)
            }
        }
        if (moving) postInvalidateOnAnimation() else lastNanos = 0L
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        fun channel(shift: Int): Int = ((((a shr shift) and 0xFF) * (1f - k)) + (((b shr shift) and 0xFF) * k)).toInt()
        return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private companion object {
        const val BASE_RADIUS_DP = 30f
        const val CROSS_DP = 8.5f
        const val DISC_ALPHA = 215
        const val GLOW_ALPHA = 110
        val DISC: Int = 0xFF000000.toInt()
        val WHITE: Int = 0xFFFFFFFF.toInt()
        val CRIMSON: Int = 0xFFE5173F.toInt()
        val RING_IDLE: Int = 0xFF8E8E98.toInt()
    }
}
