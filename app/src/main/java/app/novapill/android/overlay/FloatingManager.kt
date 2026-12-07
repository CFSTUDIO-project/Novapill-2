package app.novapill.android.overlay

import android.content.Context
import androidx.compose.runtime.Composable
import app.novapill.android.core.WindowBox
import app.novapill.android.overlay.ui.FloatingBrowserWindow
import app.novapill.android.overlay.ui.FloatingCalculatorWindow
import app.novapill.android.overlay.ui.FloatingCameraWindow
import app.novapill.android.overlay.ui.FloatingLauncherWindow
import app.novapill.android.overlay.ui.FloatingNotesWindow
import app.novapill.android.overlay.ui.GameHudWindow
import app.novapill.android.overlay.ui.MicTestWindow
import app.novapill.android.sensor.SensorGate
import app.novapill.android.settings.NovaSettings
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.util.Diagnostics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Floating tool windows that live inside NOVA PILL's own overlay permission (no system freeform needed): the
 * calculator, notes, a small browser, an app launcher, the game HUD, the camera and the microphone test. At most one
 * window of each kind is open, and a window that is closed and opened again comes back where it was. A window can
 * fold into a bubble and still counts as open. Everything runs on the main thread.
 */
class FloatingManager(private val app: Context, private val diagnostics: Diagnostics) {
    private val windows = HashMap<FloatingKind, FloatingWindow>()
    private val lastBoxes = HashMap<FloatingKind, WindowBox>()

    private val _open = MutableStateFlow<Set<FloatingKind>>(emptySet())
    val open: StateFlow<Set<FloatingKind>> = _open.asStateFlow()

    private val _calculatorOpen = MutableStateFlow(false)
    val calculatorOpen: StateFlow<Boolean> = _calculatorOpen.asStateFlow()

    fun isOpen(kind: FloatingKind): Boolean = windows.containsKey(kind)

    /** True while the window is a bubble (or folding into one). */
    fun isMinimized(kind: FloatingKind): Boolean = windows[kind]?.isMinimized() == true

    /**
     * Opens the window, brings it back from its bubble, or closes it when it is open on screen. Returns false when
     * Android refuses the window.
     */
    fun toggle(kind: FloatingKind, settings: NovaSettings): Boolean {
        val existing = windows[kind]
        if (existing != null) {
            if (existing.isMinimized()) existing.restore() else existing.close()
            return true
        }
        return open(kind, settings)
    }

    fun toggleCalculator(settings: NovaSettings): Boolean = toggle(FloatingKind.CALCULATOR, settings)

    fun open(kind: FloatingKind, settings: NovaSettings): Boolean {
        val existing = windows[kind]
        if (existing != null) {
            if (existing.isMinimized()) existing.restore()
            return true
        }
        val window = FloatingWindow(app, diagnostics, specFor(kind, settings), lastBoxes[kind], ::gone, contentFor(kind))
        if (!window.open()) return false
        windows[kind] = window
        // The camera and the microphone service stays up for as long as one of these windows is open.
        if (kind.usesSensors) SensorGate.acquire(kind)
        publish()
        return true
    }

    fun minimize(kind: FloatingKind) {
        windows[kind]?.minimize()
    }

    fun restore(kind: FloatingKind) {
        windows[kind]?.restore()
    }

    fun close(kind: FloatingKind) {
        windows[kind]?.close()
    }

    fun closeAll() {
        for (window in windows.values.toList()) window.closeNow()
    }

    /** A rotation or fold changed the screen: pull every window back inside. */
    fun onConfigurationChanged() {
        for (window in windows.values) window.reclamp()
    }

    private fun gone(kind: FloatingKind, box: WindowBox) {
        windows.remove(kind)
        lastBoxes[kind] = box
        if (kind.usesSensors) SensorGate.release(app, kind)
        publish()
    }

    private fun publish() {
        _open.value = windows.keys.toSet()
        _calculatorOpen.value = windows.containsKey(FloatingKind.CALCULATOR)
    }

    private fun specFor(kind: FloatingKind, s: NovaSettings): FloatingSpec = when (kind) {
        FloatingKind.CALCULATOR ->
            FloatingSpec(kind, "Calculator", false, 232, 330, s.floatingWidthPct, s.floatingHeightPct, icon = NovaIcon.CALCULATOR)
        FloatingKind.NOTES ->
            FloatingSpec(kind, "Notes", true, 260, 320, 86, 66, dragStripDp = 48, buttonsZoneDp = 150, icon = NovaIcon.NOTE)
        FloatingKind.BROWSER ->
            FloatingSpec(kind, "Browser", true, 280, 380, 94, 76, dragStripDp = 44, buttonsZoneDp = 56, icon = NovaIcon.GLOBE)
        FloatingKind.LAUNCHER ->
            FloatingSpec(kind, "Apps", false, 260, 340, 80, 64, dragStripDp = 44, buttonsZoneDp = 56, icon = NovaIcon.APPS)
        FloatingKind.GAME_HUD ->
            FloatingSpec(
                kind, "Game HUD", false, 164, 92, 1, 1, dragStripDp = 44, buttonsZoneDp = 40, resizable = false,
                startAtDp = 12 to 96, icon = NovaIcon.GAMEPAD, minimizable = false,
            )
        FloatingKind.CAMERA ->
            FloatingSpec(kind, "Camera", false, 260, 400, 84, 62, dragStripDp = 48, buttonsZoneDp = 96, icon = NovaIcon.CAMERA)
        FloatingKind.MIC_TEST ->
            FloatingSpec(kind, "Microphone test", false, 252, 176, 80, 22, dragStripDp = 48, buttonsZoneDp = 56, icon = NovaIcon.MIC)
    }

    private fun contentFor(kind: FloatingKind): @Composable (FloatingHandle) -> Unit = when (kind) {
        FloatingKind.CALCULATOR -> { h -> FloatingCalculatorWindow(h) }
        FloatingKind.NOTES -> { h -> FloatingNotesWindow(h) }
        FloatingKind.BROWSER -> { h -> FloatingBrowserWindow(h) }
        FloatingKind.LAUNCHER -> { h -> FloatingLauncherWindow(h) }
        FloatingKind.GAME_HUD -> { h -> GameHudWindow(h) }
        FloatingKind.CAMERA -> { h -> FloatingCameraWindow(h) }
        FloatingKind.MIC_TEST -> { h -> MicTestWindow(h) }
    }
}
