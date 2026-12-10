package app.novapill.android.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.novapill.android.core.DockItem
import app.novapill.android.core.DockTracker
import app.novapill.android.data.SettingsRepository
import app.novapill.android.notif.AppBadgeTracker
import app.novapill.android.overlay.ui.AppDockContent
import app.novapill.android.overlay.ui.DOCK_CELL_DP
import app.novapill.android.system.FreeformEngine
import app.novapill.android.system.FreeformWindowInfo
import app.novapill.android.system.SystemFlags
import app.novapill.android.util.Diagnostics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * A column of round bubbles at the edge of the screen, one for each app that is open in a floating window. A bubble
 * carries the icon of its app and a red count of the notifications the app has waiting; it disappears with the window.
 * A tap brings the window forward, a long press opens a tray that can also close the app, and a drag moves the whole
 * column, which settles on the nearest side edge.
 *
 * It needs Shizuku, because the windows are found by asking the system, and it only reads the list while the screen is
 * on. The list is read again every few seconds while a window is open, at once after an app was opened from NOVA PILL,
 * and rarely while there is none.
 */
internal class AppDock(
    private val app: Context,
    private val engine: FreeformEngine,
    private val settings: SettingsRepository,
    private val badges: AppBadgeTracker,
    private val system: SystemFlags,
    private val diagnostics: Diagnostics,
) {
    private val tracker = DockTracker()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var job: Job? = null
    private var scope: CoroutineScope? = null

    /** What the bubbles show. Compose reads it, so a change redraws the column without touching the window. */
    private val items = mutableStateOf<List<DockItem>>(emptyList())

    private var wm: WindowManager? = null
    private var owner: OverlayOwner? = null
    private var layer: DockLayer? = null
    private var compose: ComposeView? = null
    private var params: WindowManager.LayoutParams? = null
    private var density = 1f

    private var x = 0
    private var y = 0
    private var onRight = true
    private var placed = false
    private var dragFromX = 0
    private var dragFromY = 0
    private var dragging = false
    private val motion = BubbleMotion(
        onMove = { nx, ny -> moveTo(nx.roundToInt(), ny.roundToInt()) },
        onSpeed = { _, _ -> },
    )

    fun start(scope: CoroutineScope) {
        if (job != null) return
        this.scope = scope
        job = scope.launch { loop() }
    }

    fun stop() {
        job?.cancel()
        job = null
        scope = null
        tracker.reset()
        items.value = emptyList()
        hide()
    }

    /** An app was just opened or closed from NOVA PILL: read the list now, not at the next round. */
    fun refreshSoon() {
        wake.trySend(Unit)
    }

    private suspend fun loop() {
        while (true) {
            val enabled = settings.settings.value.floatingDock && system.screenOn.value && engine.shellReady()
            val list = if (enabled) {
                tracker.update(engine.windows().map { DockItem(it.packageName, it.taskId) })
            } else {
                tracker.reset()
                emptyList()
            }
            withContext(Dispatchers.Main.immediate) { render(list) }
            withTimeoutOrNull(if (list.isEmpty()) IDLE_POLL_MS else BUSY_POLL_MS) { wake.receive() }
        }
    }

    private fun render(list: List<DockItem>) {
        items.value = list
        if (list.isEmpty()) {
            hide()
            return
        }
        if (layer == null && !create()) return
        if (!dragging) reposition()
    }

    private fun front(item: DockItem) {
        scope?.launch { engine.bringToFront(FreeformWindowInfo(item.taskId, item.packageName)) }
    }

    private fun closeApp(item: DockItem) {
        // The bubble goes at once; the app takes a moment to stop and the next reading confirms it.
        items.value = tracker.forget(item.packageName)
        scope?.launch {
            engine.close(FreeformWindowInfo(item.taskId, item.packageName))
            delay(CLOSE_SETTLE_MS)
            wake.trySend(Unit)
        }
    }

    // ---- the window ----

    private fun create(): Boolean {
        val context = windowContext()
        val manager = context.getSystemService(WindowManager::class.java) ?: return false
        density = context.resources.displayMetrics.density
        val o = OverlayOwner()
        val l = DockLayer(
            context,
            onStart = {
                dragging = true
                motion.cancel()
                dragFromX = x
                dragFromY = y
            },
            onDrag = { dx, dy -> moveTo(dragFromX + dx, dragFromY + dy) },
            onEnd = { vx, vy ->
                dragging = false
                settle(vx, vy)
            },
            onResized = { keepInside() },
        )
        // The owners go on the view that is added to the window, as for the floating windows.
        l.setViewTreeLifecycleOwner(o)
        l.setViewTreeSavedStateRegistryOwner(o)
        val cv = ComposeView(context)
        cv.setViewTreeLifecycleOwner(o)
        cv.setViewTreeSavedStateRegistryOwner(o)
        cv.setContent {
            val list by items
            val counts by badges.counts.collectAsState()
            AppDockContent(list, counts, onFront = ::front, onClose = ::closeApp)
        }
        l.addView(cv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.title = "NOVA PILL app bubbles"
        wm = manager
        if (!placed) {
            val (sw, sh) = screenPx()
            onRight = true
            x = sw - widthPx() - edgePx()
            y = (sh * START_Y_FRACTION).roundToInt()
            placed = true
        }
        lp.x = x
        lp.y = y

        return try {
            o.resume()
            manager.addView(l, lp)
            owner = o
            layer = l
            compose = cv
            params = lp
            true
        } catch (e: RuntimeException) {
            diagnostics.error("dock", e)
            o.destroy()
            false
        }
    }

    private fun hide() {
        motion.cancel()
        dragging = false
        val l = layer ?: return
        layer = null
        params = null
        try {
            compose?.disposeComposition()
        } catch (e: RuntimeException) {
            diagnostics.error("dock", e)
        }
        compose = null
        try {
            wm?.removeViewImmediate(l)
        } catch (e: RuntimeException) {
            diagnostics.error("dock", e)
        }
        owner?.destroy()
        owner = null
    }

    private fun moveTo(nx: Int, ny: Int) {
        val l = layer ?: return
        val lp = params ?: return
        if (nx == lp.x && ny == lp.y) return
        x = nx
        y = ny
        lp.x = nx
        lp.y = ny
        try {
            wm?.updateViewLayout(l, lp)
        } catch (e: RuntimeException) {
            diagnostics.error("dock", e)
        }
    }

    /** After a drag: on to the nearest side edge, with the speed of the throw, and settle there. */
    private fun settle(vx: Float, vy: Float) {
        val (sw, sh) = screenPx()
        val w = layer?.width?.takeIf { it > 0 } ?: widthPx()
        val h = layer?.height ?: 0
        onRight = x + w / 2f + vx * COAST_S >= sw / 2f
        val toX = if (onRight) sw - w - edgePx() else edgePx()
        val toY = (y + vy * COAST_S).coerceIn(topPx().toFloat(), maxOf(topPx(), sh - h - edgePx()).toFloat())
        motion.glide(x.toFloat(), y.toFloat(), vx, vy, toX.toFloat(), toY)
    }

    /** The screen turned or the column grew (a tray opened): keep it on its side and on the screen. */
    private fun reposition() {
        if (motion.isMoving) return
        val (sw, sh) = screenPx()
        val w = layer?.width?.takeIf { it > 0 } ?: widthPx()
        val h = layer?.height ?: 0
        val nx = if (onRight) sw - w - edgePx() else edgePx()
        val ny = y.coerceIn(topPx(), maxOf(topPx(), sh - h - edgePx()))
        moveTo(nx, ny)
    }

    private fun keepInside() {
        if (dragging || motion.isMoving) return
        val (_, sh) = screenPx()
        val h = layer?.height ?: return
        val ny = y.coerceIn(topPx(), maxOf(topPx(), sh - h - edgePx()))
        if (ny != y) moveTo(x, ny)
    }

    private fun widthPx(): Int = ((DOCK_CELL_DP + DOCK_PADDING_DP) * density).roundToInt()
    private fun edgePx(): Int = (EDGE_DP * density).roundToInt()
    private fun topPx(): Int = (TOP_DP * density).roundToInt()

    private fun screenPx(): Pair<Int, Int> {
        val manager = wm ?: app.getSystemService(WindowManager::class.java)
        if (Build.VERSION.SDK_INT >= 30) {
            val bounds = manager.maximumWindowMetrics.bounds
            return bounds.width() to bounds.height()
        }
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        manager.defaultDisplay.getRealMetrics(metrics)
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
                diagnostics.error("dock", e)
            }
        }
        return app
    }

    /**
     * Holds the bubbles. A tap goes to the bubble under the finger; once the finger has moved far enough to be a drag it
     * is taken over here and moves the whole column, using the position on the screen, because the window itself moves
     * under the finger and the position inside it would say little.
     */
    private class DockLayer(
        context: Context,
        private val onStart: () -> Unit,
        private val onDrag: (Int, Int) -> Unit,
        private val onEnd: (Float, Float) -> Unit,
        private val onResized: () -> Unit,
    ) : FrameLayout(context) {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private val maxFling = ViewConfiguration.get(context).scaledMaximumFlingVelocity.toFloat()
        private var tracker: VelocityTracker? = null
        private var downX = 0f
        private var downY = 0f
        private var drag = false

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> begin(ev)
                MotionEvent.ACTION_MOVE -> {
                    track(ev)
                    startIfMoved(ev)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> finish()
            }
            return drag
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> begin(ev)
                MotionEvent.ACTION_MOVE -> {
                    track(ev)
                    startIfMoved(ev)
                    if (drag) onDrag((ev.rawX - downX).roundToInt(), (ev.rawY - downY).roundToInt())
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> finish()
            }
            return true
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (h != oldh) onResized()
        }

        private fun begin(ev: MotionEvent) {
            downX = ev.rawX
            downY = ev.rawY
            drag = false
            tracker?.recycle()
            tracker = VelocityTracker.obtain()
            track(ev)
        }

        private fun startIfMoved(ev: MotionEvent) {
            if (!drag && hypot(ev.rawX - downX, ev.rawY - downY) > slop) {
                drag = true
                onStart()
            }
        }

        private fun track(ev: MotionEvent) {
            val t = tracker ?: return
            val copy = MotionEvent.obtain(ev)
            copy.setLocation(ev.rawX, ev.rawY)
            t.addMovement(copy)
            copy.recycle()
        }

        private fun finish() {
            val t = tracker
            tracker = null
            if (drag) {
                t?.computeCurrentVelocity(1000, maxFling)
                onEnd(t?.xVelocity ?: 0f, t?.yVelocity ?: 0f)
            }
            t?.recycle()
            drag = false
        }
    }

    private companion object {
        const val IDLE_POLL_MS = 6_000L
        const val BUSY_POLL_MS = 2_500L
        const val CLOSE_SETTLE_MS = 500L
        const val EDGE_DP = 2
        const val TOP_DP = 24
        const val DOCK_PADDING_DP = 12
        const val START_Y_FRACTION = 0.28f
        const val COAST_S = 0.12f
    }
}
