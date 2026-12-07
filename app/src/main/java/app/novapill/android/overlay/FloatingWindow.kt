package app.novapill.android.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.novapill.android.core.FloatingGeometry
import app.novapill.android.core.WindowBox
import app.novapill.android.overlay.ui.BubbleHost
import app.novapill.android.overlay.ui.FloatingShell
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.util.Diagnostics
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The kinds of floating tool windows NOVA PILL can show. At most one window of each kind is open.
 * [usesSensors] marks the windows that need the camera or the microphone, which Android only allows
 * while a foreground service of the right type is running (see SensorService).
 */
enum class FloatingKind(val usesSensors: Boolean = false) {
    CALCULATOR, NOTES, BROWSER, LAUNCHER, GAME_HUD, CAMERA(true), MIC_TEST(true)
}

/** A small marker drawn on a bubble: red and pulsing while recording, green while something is live. */
enum class BubbleBadge { NONE, RECORDING, ACTIVE }

/** Size of the window a bubble lives in, and of the round face inside it (the rest is room for glow and scale effects). */
internal const val BUBBLE_WINDOW_DP = 60
internal const val BUBBLE_FACE_DP = 48

/** Width the minimise button takes at the right end of a window's header, buttons included. */
internal const val MINIMIZE_ZONE_DP = 40

/** Static description of one kind of window. Sizes are dp; the percentages give the size of the first opening. */
internal data class FloatingSpec(
    val kind: FloatingKind,
    val title: String,
    /** A focusable window can take keyboard input (notes, browser); the others never steal focus from the app below. */
    val focusable: Boolean,
    val minWidthDp: Int,
    val minHeightDp: Int,
    val widthPct: Int,
    val heightPct: Int,
    /** Height of the strip that drags the window. Negative means the whole window drags, zero means it cannot be dragged. */
    val dragStripDp: Int = 44,
    /** Width at the right end of the drag strip that is left to the content (its buttons). */
    val buttonsZoneDp: Int = 56,
    val resizable: Boolean = true,
    /** Where the window first appears (dp from the top-left corner) instead of the screen centre. */
    val startAtDp: Pair<Int, Int>? = null,
    /** The picture on the bubble this window turns into. */
    val icon: NovaIcon = NovaIcon.WINDOW,
    /** Whether the window has a minimise button and can become a bubble. */
    val minimizable: Boolean = true,
)

/** What a window's content may ask of the window around it. */
interface FloatingHandle {
    /** A context that belongs to this window. Views that must live in it (a WebView) are built from it. */
    val context: Context

    /** The lifecycle of the window: resumed while it is open, destroyed when it closes. The camera binds to it. */
    val lifecycleOwner: LifecycleOwner

    /** True while the window is a bubble, or on its way to becoming one. Windows that hold the camera or the microphone let go. */
    val minimized: Boolean

    /** The marker drawn on the bubble. */
    var bubbleBadge: BubbleBadge

    /** Closes the window with a short exit animation. */
    fun close()

    /** Turns the window into a bubble. */
    fun minimize()

    /** Opens the window again from its bubble. */
    fun restore()
}

/**
 * What the shell around a window's content shows and reacts to. Written by the window (touch, mode) and read by the
 * Compose shells that draw the window and its bubble. All of it lives on the main thread.
 */
internal class ShellState {
    /** The wanted mode: false = window, true = bubble. The shell animates towards it. */
    var minimized by mutableStateOf(false)

    /** How far the window has folded into the bubble: 0 = window, 1 = bubble. Written by the window's shell, read by the bubble's. */
    var fold by mutableFloatStateOf(0f)

    /** The window is leaving: it plays its exit and then asks to be removed. */
    var closing by mutableStateOf(false)
    var pressed by mutableStateOf(false)
    var dragging by mutableStateOf(false)

    /** Counts touches, so the bubble can fade out again some time after the last one. */
    var touchTick by mutableIntStateOf(0)
    var badge by mutableStateOf(BubbleBadge.NONE)

    /** Where the bubble sits inside the window, in pixels (it collapses to the top-right corner). */
    var anchorX by mutableIntStateOf(0)
    var anchorY by mutableIntStateOf(0)
}

/**
 * One floating tool window: a WindowManager overlay that hosts Compose. The Compose lifecycle owners are set on
 * the root view that is added to the window (the one Compose looks at), which is what a window without an
 * Activity needs. Dragging and resizing use raw screen coordinates so the window does not shake under the
 * finger. A focusable window is lifted above the keyboard when it opens.
 *
 * Every window can fold into a round bubble that shows the window's icon. The bubble is a small window of its own and
 * the big window stays where it is, see-through and out of reach: the content keeps running (a page keeps loading, a
 * recording keeps going) and comes back as it was. Nothing is ever resized while it can be seen, because a resized
 * Android window shows a stale picture for a frame or two.
 */
internal class FloatingWindow(
    private val app: Context,
    private val diagnostics: Diagnostics,
    private val spec: FloatingSpec,
    private val startBox: WindowBox?,
    private val onGone: (FloatingKind, WindowBox) -> Unit,
    private val content: @Composable (FloatingHandle) -> Unit,
) : FloatingHandle {
    private val ctx: Context = windowContext()
    private val wm: WindowManager = ctx.getSystemService(WindowManager::class.java)
    private val density = ctx.resources.displayMetrics.density
    private val minW = (spec.minWidthDp * density).roundToInt()
    private val minH = (spec.minHeightDp * density).roundToInt()
    private val bubblePx = (BUBBLE_WINDOW_DP * density).roundToInt()
    private val owner = OverlayOwner()
    private val shell = ShellState()

    private val handler = Handler(Looper.getMainLooper())

    private var box = WindowBox(0, 0, 1, 1)
    private var bubbleBox = WindowBox(0, 0, bubblePx, bubblePx)

    /** The fold has finished: the window is see-through and only the bubble is on screen. */
    private var foldSettled = false
    private var imeBottom = 0
    private var root: FrameLayout? = null
    private var compose: ComposeView? = null
    private var params: WindowManager.LayoutParams? = null
    private var bubbleRoot: FrameLayout? = null
    private var bubbleCompose: ComposeView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var bubbleOwner: OverlayOwner? = null
    private var closeFallback: Runnable? = null
    private var dragStart = box
    private var resizeStart = box

    override val context: Context get() = ctx
    override val lifecycleOwner: LifecycleOwner get() = owner
    override val minimized: Boolean get() = shell.minimized
    override var bubbleBadge: BubbleBadge
        get() = shell.badge
        set(value) {
            shell.badge = value
        }

    fun isMinimized(): Boolean = shell.minimized

    fun open(): Boolean {
        val (sw, sh) = screenPx()
        var initial = startBox?.let { FloatingGeometry.resize(it, 0, 0, minW, minH, sw, sh) }
            ?: FloatingGeometry.initial(sw, sh, spec.widthPct, spec.heightPct, minW, minH)
        val at = spec.startAtDp
        if (startBox == null && at != null) {
            initial = FloatingGeometry.clampPosition(initial.copy(x = (at.first * density).roundToInt(), y = (at.second * density).roundToInt()), sw, sh)
        }
        box = initial

        val frame = FrameLayout(ctx)
        // The owners go on the view that is added to the window. Compose finds them from the root view, so a
        // ComposeView nested inside a plain layout would crash on attach when only the child had them.
        frame.setViewTreeLifecycleOwner(owner)
        frame.setViewTreeSavedStateRegistryOwner(owner)

        val cv = ComposeView(ctx)
        cv.setViewTreeLifecycleOwner(owner)
        cv.setViewTreeSavedStateRegistryOwner(owner)
        cv.setContent {
            FloatingShell(
                state = shell,
                canMinimize = spec.minimizable,
                onMinimize = ::minimize,
                onSettled = ::onShellSettled,
                onClosed = ::onShellClosed,
            ) { content(this@FloatingWindow) }
        }
        frame.addView(cv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        if (spec.dragStripDp != 0) {
            val stripPx = if (spec.dragStripDp > 0) (spec.dragStripDp * density).roundToInt() else ViewGroup.LayoutParams.MATCH_PARENT
            val zonePx = ((spec.buttonsZoneDp + if (spec.minimizable) MINIMIZE_ZONE_DP else 0) * density).roundToInt()
            val drag = HandleView(
                ctx,
                description = "Move the ${spec.title.lowercase()} window",
                onDown = { dragStart = box },
                onDelta = { dx, dy -> moveFrom(dragStart, dx, dy) },
            )
            frame.addView(
                drag,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, stripPx, Gravity.TOP or Gravity.START).apply {
                    rightMargin = zonePx
                },
            )
        }
        if (spec.resizable) {
            val gripPx = (GRIP_DP * density).roundToInt()
            val grip = HandleView(
                ctx,
                description = "Resize the ${spec.title.lowercase()} window",
                onDown = { resizeStart = box },
                onDelta = { dx, dy -> resizeFrom(resizeStart, dx, dy) },
            )
            frame.addView(grip, FrameLayout.LayoutParams(gripPx, gripPx, Gravity.BOTTOM or Gravity.END))
        }
        if (spec.focusable && Build.VERSION.SDK_INT >= 30) {
            frame.setOnApplyWindowInsetsListener { v, insets ->
                val bottom = if (insets.isVisible(WindowInsets.Type.ime())) insets.getInsets(WindowInsets.Type.ime()).bottom else 0
                if (bottom != imeBottom) {
                    imeBottom = bottom
                    v.post { applyBox(shownBox()) }
                }
                insets
            }
        }

        val lp = WindowManager.LayoutParams(box.w, box.h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, windowFlags(), PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = box.x
        lp.y = box.y
        lp.title = "NOVA PILL ${spec.title.lowercase()}"
        if (spec.focusable) lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE

        return try {
            owner.resume()
            wm.addView(frame, lp)
            root = frame
            compose = cv
            params = lp
            true
        } catch (e: RuntimeException) {
            diagnostics.error("floating", e)
            owner.destroy()
            false
        }
    }

    /**
     * Closes the window: it shrinks away and fades, then goes. A bubble (or a window that cannot fold) has nothing to
     * play and goes at once.
     */
    override fun close() {
        if (root == null || shell.closing) return
        if (shell.minimized || !spec.minimizable) {
            closeNow()
            return
        }
        shell.closing = true
        applyBox(shownBox())
        // The exit is Compose's to play; if it never reports back, the window must still go.
        val fallback = Runnable { closeNow() }
        closeFallback = fallback
        handler.postDelayed(fallback, CLOSE_FALLBACK_MS)
    }

    /** The exit has played. Posted, so the window is not torn down from inside its own frame. */
    private fun onShellClosed() {
        handler.post { closeNow() }
    }

    /** Removes the window and its bubble at once, with no animation. */
    fun closeNow() {
        val frame = root ?: return
        closeFallback?.let { handler.removeCallbacks(it) }
        closeFallback = null
        root = null
        params = null
        if (shell.minimized) {
            // Remember the window, not the bubble: it opens around the place where the bubble was.
            val (sw, sh) = screenPx()
            box = FloatingGeometry.expandFromBubble(bubbleBox, box.w, box.h, sw, sh).first
        }
        removeBubbleWindow()
        try {
            compose?.disposeComposition()
        } catch (e: RuntimeException) {
            diagnostics.error("floating", e)
        }
        compose = null
        try {
            wm.removeViewImmediate(frame)
        } catch (e: IllegalArgumentException) {
            diagnostics.error("floating", e)
        }
        owner.destroy()
        onGone(spec.kind, box)
    }

    // ---- bubble ----

    override fun minimize() {
        val frame = root ?: return
        if (!spec.minimizable || shell.minimized || shell.closing) return
        // The keyboard and the focus stay behind with the window that is going away.
        frame.clearFocus()
        ctx.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(frame.windowToken, 0)
        if (imeBottom != 0) {
            imeBottom = 0
            applyBox(box)
        }
        val target = FloatingGeometry.bubbleAtTopRight(box, bubblePx)
        val at = WindowBox(target.x, target.y, bubblePx, bubblePx)
        // The bubble has a window of its own, in place before the window starts to fold. If Android refuses it, nothing folds.
        if (!showBubbleWindow(at)) return
        bubbleBox = at
        shell.anchorX = target.x - box.x
        shell.anchorY = target.y - box.y
        foldSettled = false
        shell.minimized = true
        // The bubble speaks for the window now: the folded-up content takes no touch and is not read out.
        frame.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        applyBox(shownBox())
        applyBubble()
    }

    override fun restore() {
        val frame = root ?: return
        if (!shell.minimized || shell.closing) return
        if (foldSettled) {
            val (sw, sh) = screenPx()
            // The screen may have turned while the window was a bubble: the window must still fit when it opens.
            val fitted = FloatingGeometry.resize(box.copy(x = FloatingGeometry.MARGIN_PX, y = FloatingGeometry.MARGIN_PX), 0, 0, minW, minH, sw, sh)
            val (full, anchor) = FloatingGeometry.expandFromBubble(bubbleBox, fitted.w, fitted.h, sw, sh)
            box = full
            shell.anchorX = anchor.x
            shell.anchorY = anchor.y
        }
        foldSettled = false
        shell.minimized = false
        frame.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        // Up to now the window was fully see-through, so it may move and grow before the unfolding makes it visible.
        applyBox(shownBox())
        applyBubble()
    }

    /** The shell finished an animation. A folded window turns fully transparent; an unfolded one lets its bubble go. */
    private fun onShellSettled(toMinimized: Boolean) {
        if (root == null) return
        if (toMinimized) {
            if (!shell.minimized) return
            foldSettled = true
            applyBox(shownBox())
        } else {
            if (shell.minimized) return
            // Posted: the bubble is another window, and this runs inside the frame of the first.
            handler.post { if (root != null && !shell.minimized) removeBubbleWindow() }
        }
    }

    private fun showBubbleWindow(at: WindowBox): Boolean {
        if (bubbleRoot != null) return true
        val bubbleOwnerNew = OverlayOwner()
        val frame = FrameLayout(ctx)
        frame.setViewTreeLifecycleOwner(bubbleOwnerNew)
        frame.setViewTreeSavedStateRegistryOwner(bubbleOwnerNew)
        val cv = ComposeView(ctx)
        cv.setViewTreeLifecycleOwner(bubbleOwnerNew)
        cv.setViewTreeSavedStateRegistryOwner(bubbleOwnerNew)
        cv.setContent { BubbleHost(shell, spec.icon) }
        frame.addView(cv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // Lies over the face: a tap opens the window, a drag moves the bubble.
        frame.addView(BubbleTouchView(ctx), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val lp = WindowManager.LayoutParams(bubblePx, bubblePx, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, bubbleFlags(), PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = at.x
        lp.y = at.y
        lp.title = "NOVA PILL ${spec.title.lowercase()} bubble"
        return try {
            bubbleOwnerNew.resume()
            wm.addView(frame, lp)
            bubbleRoot = frame
            bubbleCompose = cv
            bubbleParams = lp
            bubbleOwner = bubbleOwnerNew
            true
        } catch (e: RuntimeException) {
            diagnostics.error("floating", e)
            bubbleOwnerNew.destroy()
            false
        }
    }

    private fun removeBubbleWindow() {
        val frame = bubbleRoot ?: return
        bubbleRoot = null
        bubbleParams = null
        try {
            bubbleCompose?.disposeComposition()
        } catch (e: RuntimeException) {
            diagnostics.error("floating", e)
        }
        bubbleCompose = null
        try {
            wm.removeViewImmediate(frame)
        } catch (e: IllegalArgumentException) {
            diagnostics.error("floating", e)
        }
        bubbleOwner?.destroy()
        bubbleOwner = null
    }

    /** Pushes the bubble's place and touch rule to its window. */
    private fun applyBubble() {
        val frame = bubbleRoot ?: return
        val lp = bubbleParams ?: return
        lp.x = bubbleBox.x
        lp.y = bubbleBox.y
        lp.flags = bubbleFlags()
        try {
            wm.updateViewLayout(frame, lp)
        } catch (e: IllegalArgumentException) {
            diagnostics.error("floating", e)
        }
    }

    private fun moveBubble(start: WindowBox, dx: Int, dy: Int) {
        val (sw, sh) = screenPx()
        bubbleBox = FloatingGeometry.move(start, dx, dy, sw, sh)
        applyBubble()
    }

    private fun windowFlags(): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        // Folded, folding or leaving, the window takes neither the touches nor the keyboard from the app below.
        val away = shell.minimized || shell.closing
        if (!spec.focusable || away) flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        if (away) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        return flags
    }

    private fun bubbleFlags(): Int {
        // A bubble never takes the keyboard or the back key from the app below.
        var flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        // While the window opens again the bubble only fades away; it must not take the touches meant for the window.
        if (!shell.minimized) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        return flags
    }

    // ---- geometry ----

    /** A rotation or fold changed the screen: pull the window (and the bubble) back inside. */
    fun reclamp() {
        val (sw, sh) = screenPx()
        if (bubbleRoot != null) {
            bubbleBox = FloatingGeometry.clampPosition(bubbleBox, sw, sh)
            applyBubble()
        }
        // A folded window is see-through; it is fitted to the screen when it opens again.
        if (foldSettled) return
        box = FloatingGeometry.resize(box, 0, 0, minW, minH, sw, sh)
        applyBox(shownBox())
    }

    /** The box the user chose, lifted (and shrunk if it must) so the keyboard does not cover it. */
    private fun shownBox(): WindowBox {
        if (imeBottom <= 0) return box
        val (_, sh) = screenPx()
        val room = sh - imeBottom - FloatingGeometry.MARGIN_PX
        val h = min(box.h, max(minH, room - FloatingGeometry.MARGIN_PX))
        val y = if (box.y + h > room) max(FloatingGeometry.MARGIN_PX, room - h) else box.y
        return box.copy(y = y, h = h)
    }

    private fun moveFrom(start: WindowBox, dx: Int, dy: Int) {
        val (sw, sh) = screenPx()
        box = FloatingGeometry.move(start, dx, dy, sw, sh)
        applyBox(shownBox())
    }

    private fun resizeFrom(start: WindowBox, dx: Int, dy: Int) {
        val (sw, sh) = screenPx()
        box = FloatingGeometry.resize(start, dx, dy, minW, minH, sw, sh)
        applyBox(shownBox())
    }

    private fun applyBox(next: WindowBox) {
        val frame = root ?: return
        val lp = params ?: return
        lp.x = next.x
        lp.y = next.y
        lp.width = next.w
        lp.height = next.h
        lp.flags = windowFlags()
        // A folded window is not drawn at all: Android skips a layer with no opacity.
        lp.alpha = if (foldSettled) 0f else 1f
        try {
            wm.updateViewLayout(frame, lp)
        } catch (e: IllegalArgumentException) {
            diagnostics.error("floating", e)
        }
    }

    private fun screenPx(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= 30) {
            val bounds = wm.maximumWindowMetrics.bounds
            return bounds.width() to bounds.height()
        }
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        return metrics.widthPixels to metrics.heightPixels
    }

    private fun windowContext(): Context {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                val display = app.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
                if (display != null) {
                    return app.createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
                }
            } catch (e: RuntimeException) {
                diagnostics.error("floating", e)
            }
        }
        return app
    }

    /** A transparent touch area that reports how far the finger moved on the screen since it went down. */
    private class HandleView(
        context: Context,
        description: String,
        private val onDown: () -> Unit,
        private val onDelta: (Int, Int) -> Unit,
    ) : View(context) {
        private var downX = 0f
        private var downY = 0f

        init {
            contentDescription = description
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    onDown()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    onDelta((event.rawX - downX).roundToInt(), (event.rawY - downY).roundToInt())
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
            }
            return super.onTouchEvent(event)
        }
    }

    /**
     * The face of the bubble's window. A tap (the finger barely moves) opens the window again, a drag moves
     * the bubble. It also reports the finger to the shell, which lights the bubble up while it is touched.
     */
    private inner class BubbleTouchView(context: Context) : View(context) {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var start = bubbleBox
        private var moved = false

        init {
            contentDescription = "${spec.title} bubble. Tap to open, drag to move."
            isClickable = true
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    start = bubbleBox
                    moved = false
                    shell.pressed = true
                    shell.touchTick += 1
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!shell.minimized) return true
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!moved && hypot(dx, dy) > slop) {
                        moved = true
                        shell.dragging = true
                    }
                    if (moved) moveBubble(start, dx.roundToInt(), dy.roundToInt())
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    val tap = !moved && shell.minimized
                    shell.pressed = false
                    shell.dragging = false
                    shell.touchTick += 1
                    if (tap) performClick()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    shell.pressed = false
                    shell.dragging = false
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun performClick(): Boolean {
            super.performClick()
            restore()
            return true
        }
    }

    private companion object {
        const val GRIP_DP = 36
        const val CLOSE_FALLBACK_MS = 450L
    }
}
