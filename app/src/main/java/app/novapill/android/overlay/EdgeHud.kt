package app.novapill.android.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.novapill.android.NovaGraph
import app.novapill.android.overlay.ui.EdgeHudContent
import app.novapill.android.overlay.ui.EdgeHudMetrics
import app.novapill.android.overlay.ui.EdgeHudState
import app.novapill.android.overlay.ui.HudKind
import app.novapill.android.perm.Permissions
import app.novapill.android.settings.EdgeSide
import app.novapill.android.settings.NovaSettings
import app.novapill.android.util.Diagnostics
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The slim volume and brightness bar on the edge of the screen. It watches the system for a change (the volume
 * broadcast Android sends for every stream, a content observer on the brightness setting), and while a change
 * is fresh it adds one small overlay window to the screen edge, then removes it again. Dragging the bar sets
 * the level: the volume through AudioManager, the brightness only when the user allowed "Modify system settings".
 *
 * Everything here runs on the main thread. The window exists only while the bar is visible.
 */
class EdgeHud(private val app: Context, private val diagnostics: Diagnostics) {
    private val handler = Handler(Looper.getMainLooper())
    private val audio: AudioManager? = app.getSystemService(AudioManager::class.java)
    private val power: PowerManager? = app.getSystemService(PowerManager::class.java)
    private val state = EdgeHudState()

    private var started = false
    private var receiver: BroadcastReceiver? = null
    private var observing = false
    private var flowJob: Job? = null

    private var manager: WindowManager? = null
    private var root: FrameLayout? = null
    private var compose: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var windowSide: EdgeSide? = null

    private var lastBrightness = -1
    private var lastOwnChange = 0L
    private var brightnessModeSet = false

    private val hideRunnable = Runnable {
        state.dragging = false
        state.visible = false
        handler.postDelayed(removeRunnable, EXIT_MS)
    }
    private val removeRunnable = Runnable { removeWindow() }

    private val brightnessObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            val value = readBrightness()
            if (value < 0) return
            val before = lastBrightness
            lastBrightness = value
            if (before < 0 || abs(value - before) < 2) return
            if (SystemClock.uptimeMillis() - lastOwnChange < OWN_CHANGE_QUIET_MS) return
            show(HudKind.BRIGHTNESS, value / 255f)
        }
    }

    /** Starts watching. Called when the island starts; the receivers are removed again by [stop]. */
    fun start() {
        if (started) return
        started = true
        try {
            val r = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    if (intent?.action != VOLUME_CHANGED_ACTION) return
                    onStream(intent.getIntExtra(EXTRA_STREAM_TYPE, -1))
                }
            }
            ContextCompat.registerReceiver(app, r, IntentFilter(VOLUME_CHANGED_ACTION), ContextCompat.RECEIVER_EXPORTED)
            receiver = r
        } catch (e: RuntimeException) {
            diagnostics.error("edge-hud", e)
        }
        try {
            app.contentResolver.registerContentObserver(Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS), false, brightnessObserver)
            observing = true
            lastBrightness = readBrightness()
        } catch (e: RuntimeException) {
            diagnostics.error("edge-hud", e)
        }
        // Some phones do not send the broadcast for the media volume; the volume controller sees it either way.
        flowJob = NovaGraph.mainScope.launch {
            NovaGraph.volume.level.drop(1).collect { onStream(AudioManager.STREAM_MUSIC) }
        }
    }

    fun stop() {
        started = false
        handler.removeCallbacksAndMessages(null)
        receiver?.let {
            try {
                app.unregisterReceiver(it)
            } catch (_: IllegalArgumentException) {
                // already gone
            }
        }
        receiver = null
        if (observing) {
            try {
                app.contentResolver.unregisterContentObserver(brightnessObserver)
            } catch (_: RuntimeException) {
                // already gone
            }
            observing = false
        }
        flowJob?.cancel()
        flowJob = null
        removeWindow()
    }

    /** A rotation or fold changed the screen: drop the window, the next change adds it again in the right place. */
    fun onConfigurationChanged() {
        if (root != null) removeWindow()
    }

    /** Shows the bar once, for the "try it" button in the settings. Works without the island running. */
    fun preview(brightness: Boolean) {
        val s = NovaGraph.settings.settings.value
        if (brightness) {
            val value = readBrightness()
            display(HudKind.BRIGHTNESS, if (value < 0) 0.5f else value / 255f, s)
        } else {
            display(HudKind.MEDIA, readStream(AudioManager.STREAM_MUSIC), s)
        }
    }

    // ------------------------------------------------------------------------------------------------
    // Reading the system
    // ------------------------------------------------------------------------------------------------

    private fun onStream(stream: Int) {
        if (SystemClock.uptimeMillis() - lastOwnChange < OWN_CHANGE_QUIET_MS) return
        val kind = when (stream) {
            AudioManager.STREAM_MUSIC -> HudKind.MEDIA
            AudioManager.STREAM_RING -> HudKind.RING
            AudioManager.STREAM_ALARM -> HudKind.ALARM
            AudioManager.STREAM_NOTIFICATION -> HudKind.NOTIFICATION
            AudioManager.STREAM_VOICE_CALL -> HudKind.CALL
            else -> return
        }
        show(kind, readStream(stream))
    }

    private fun readStream(stream: Int): Float {
        val am = audio ?: return 0f
        val max = am.getStreamMaxVolume(stream)
        val min = if (Build.VERSION.SDK_INT >= 28) am.getStreamMinVolume(stream) else 0
        if (max <= min) return 0f
        return ((am.getStreamVolume(stream) - min).toFloat() / (max - min).toFloat()).coerceIn(0f, 1f)
    }

    private fun readBrightness(): Int = try {
        Settings.System.getInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
    } catch (_: Settings.SettingNotFoundException) {
        -1
    }

    private fun canWriteSettings(): Boolean = try {
        Settings.System.canWrite(app)
    } catch (_: RuntimeException) {
        false
    }

    // ------------------------------------------------------------------------------------------------
    // Showing and hiding
    // ------------------------------------------------------------------------------------------------

    private fun show(kind: HudKind, fraction: Float) {
        val s = NovaGraph.settings.settings.value
        if (!s.edgeHud) return
        val wanted = if (kind == HudKind.BRIGHTNESS) s.edgeHudBrightness else s.edgeHudVolume
        if (!wanted) return
        if (power?.isInteractive == false) return
        display(kind, fraction, s)
    }

    private fun display(kind: HudKind, fraction: Float, s: NovaSettings) {
        if (!Permissions.canDrawOverlays(app)) return
        handler.removeCallbacks(removeRunnable)
        if (windowSide != null && windowSide != s.edgeHudSide) removeWindow()
        if (!state.dragging) {
            state.kind = kind
            state.fraction = fraction.coerceIn(0f, 1f)
        }
        state.side = s.edgeHudSide
        state.interactive = kind != HudKind.BRIGHTNESS || canWriteSettings()
        state.vibrate = kind == HudKind.RING && audio?.ringerMode == AudioManager.RINGER_MODE_VIBRATE
        if (!ensureWindow(s)) return
        state.visible = true
        if (!state.dragging) scheduleHide(s.edgeHudTimeoutMs)
    }

    private fun scheduleHide(afterMs: Int) {
        handler.removeCallbacks(hideRunnable)
        handler.postDelayed(hideRunnable, afterMs.toLong())
    }

    /** The finger is on the bar: it stays. When the finger lifts, the usual timer starts again. */
    private fun onTouch(down: Boolean) {
        state.dragging = down
        handler.removeCallbacks(hideRunnable)
        if (!down) scheduleHide(NovaGraph.settings.settings.value.edgeHudTimeoutMs)
    }

    private fun onUserFraction(f: Float) {
        val level = f.coerceIn(0f, 1f)
        state.fraction = level
        lastOwnChange = SystemClock.uptimeMillis()
        if (state.kind == HudKind.BRIGHTNESS) setBrightness(level) else setVolume(state.kind, level)
    }

    private fun setVolume(kind: HudKind, level: Float) {
        val am = audio ?: return
        val stream = when (kind) {
            HudKind.MEDIA -> AudioManager.STREAM_MUSIC
            HudKind.RING -> AudioManager.STREAM_RING
            HudKind.ALARM -> AudioManager.STREAM_ALARM
            HudKind.NOTIFICATION -> AudioManager.STREAM_NOTIFICATION
            HudKind.CALL -> AudioManager.STREAM_VOICE_CALL
            HudKind.BRIGHTNESS -> return
        }
        val max = am.getStreamMaxVolume(stream)
        val min = if (Build.VERSION.SDK_INT >= 28) am.getStreamMinVolume(stream) else 0
        val target = (min + level * (max - min)).roundToInt().coerceIn(min, max)
        try {
            am.setStreamVolume(stream, target, 0)
        } catch (_: SecurityException) {
            // Do Not Disturb or a policy refuses the change: the bar simply snaps back on the next reading.
        }
    }

    private fun setBrightness(level: Float) {
        if (!canWriteSettings()) return
        val value = (level * 255f).roundToInt().coerceIn(1, 255)
        try {
            if (!brightnessModeSet) {
                Settings.System.putInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                brightnessModeSet = true
            }
            Settings.System.putInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)
            lastBrightness = value
        } catch (e: RuntimeException) {
            diagnostics.error("edge-hud", e)
        }
    }

    // ------------------------------------------------------------------------------------------------
    // The window
    // ------------------------------------------------------------------------------------------------

    private fun ensureWindow(s: NovaSettings): Boolean {
        if (root != null) return true
        val ctx = windowContext()
        val wm = ctx.getSystemService(WindowManager::class.java)
        val density = ctx.resources.displayMetrics.density
        val o = OverlayOwner()

        val frame = FrameLayout(ctx)
        // The lifecycle owners go on the view that is added to the window, which is where Compose looks for them.
        frame.setViewTreeLifecycleOwner(o)
        frame.setViewTreeSavedStateRegistryOwner(o)
        val cv = ComposeView(ctx)
        cv.setViewTreeLifecycleOwner(o)
        cv.setViewTreeSavedStateRegistryOwner(o)
        cv.setContent { EdgeHudContent(state, ::onUserFraction, ::onTouch) }
        frame.addView(cv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        val w = (EdgeHudMetrics.WIDTH_DP * density).roundToInt()
        val h = (EdgeHudMetrics.HEIGHT_DP * density).roundToInt()
        val screenH = screenHeightPx(wm)
        val margin = (MARGIN_DP * density).roundToInt()
        val top = (s.edgeHudTopDp * density).roundToInt().coerceIn(margin, (screenH - h - margin).coerceAtLeast(margin))
        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        val lp = WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or (if (s.edgeHudSide == EdgeSide.RIGHT) Gravity.RIGHT else Gravity.LEFT)
        lp.x = 0
        lp.y = top
        lp.title = "NOVA PILL edge bar"

        return try {
            o.resume()
            wm.addView(frame, lp)
            manager = wm
            root = frame
            compose = cv
            owner = o
            windowSide = s.edgeHudSide
            true
        } catch (e: RuntimeException) {
            diagnostics.error("edge-hud", e)
            o.destroy()
            false
        }
    }

    private fun removeWindow() {
        handler.removeCallbacks(removeRunnable)
        handler.removeCallbacks(hideRunnable)
        state.visible = false
        state.dragging = false
        val frame = root ?: return
        root = null
        windowSide = null
        try {
            compose?.disposeComposition()
        } catch (e: RuntimeException) {
            diagnostics.error("edge-hud", e)
        }
        compose = null
        try {
            manager?.removeViewImmediate(frame)
        } catch (e: IllegalArgumentException) {
            diagnostics.error("edge-hud", e)
        }
        manager = null
        owner?.destroy()
        owner = null
    }

    private fun screenHeightPx(wm: WindowManager): Int {
        if (Build.VERSION.SDK_INT >= 30) return wm.maximumWindowMetrics.bounds.height()
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(metrics)
        return metrics.heightPixels
    }

    private fun windowContext(): Context {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                val display = app.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
                if (display != null) {
                    return app.createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
                }
            } catch (e: RuntimeException) {
                diagnostics.error("edge-hud", e)
            }
        }
        return app
    }

    private companion object {
        /** Sent by the audio service for every stream whose volume changes (not part of the public SDK, stable for years). */
        const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
        const val EXTRA_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        const val EXIT_MS = 320L
        const val OWN_CHANGE_QUIET_MS = 450L
        const val MARGIN_DP = 24
    }
}
