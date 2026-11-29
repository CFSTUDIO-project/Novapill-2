package app.novapill.android.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.hypot

/**
 * A transparent touch catcher that sits exactly over the collapsed pill. While the pill is collapsed the visible
 * island window is "not touchable", so it can stay as wide as the open island without blocking the status bar;
 * this small window takes over the taps, long presses and swipes instead. It draws nothing, so resizing or moving
 * it can never show up as a glitch.
 */
@SuppressLint("ViewConstructor")
internal class PillTouchView(context: Context) : View(context) {
    interface Callbacks {
        fun onTap()
        fun onLongPress()

        /** Finger travel in dp when the finger lifts after a drag. */
        fun onSwipe(dxDp: Float, dyDp: Float)
    }

    var callbacks: Callbacks? = null

    private val density = context.resources.displayMetrics.density
    private val slopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val longPressMs = ViewConfiguration.getLongPressTimeout().toLong()

    private var downX = 0f
    private var downY = 0f
    private var tracking = false
    private var moved = false
    private var longFired = false

    private val longPress = Runnable {
        if (tracking && !moved) {
            longFired = true
            callbacks?.onLongPress()
        }
    }

    init {
        isClickable = true
        contentDescription = "NOVA PILL"
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tracking = true
                moved = false
                longFired = false
                downX = event.rawX
                downY = event.rawY
                postDelayed(longPress, longPressMs)
            }
            MotionEvent.ACTION_MOVE -> {
                if (tracking && !moved && hypot(event.rawX - downX, event.rawY - downY) > slopPx) {
                    moved = true
                    removeCallbacks(longPress)
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPress)
                if (tracking) {
                    tracking = false
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    when {
                        longFired -> Unit
                        !moved -> callbacks?.onTap()
                        else -> callbacks?.onSwipe(dx / density, dy / density)
                    }
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPress)
                tracking = false
            }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()
}
