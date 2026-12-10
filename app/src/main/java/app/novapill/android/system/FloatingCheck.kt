package app.novapill.android.system

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import app.novapill.android.core.DeviceFacts
import app.novapill.android.core.ProbeResult
import app.novapill.android.core.ShellCommands
import app.novapill.android.shell.ShizukuShell
import app.novapill.android.util.Diagnostics
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * Finds out whether this phone really floats apps. It reads what the system says about itself (version, memory,
 * the developer switches, Shizuku) and, when asked, runs a live test: it opens a small window of NOVA PILL the way
 * a floating app is opened, lets the window say whether Android made it a floating window, tells Android to move and
 * resize it and watches whether the window followed. The rules that turn all of this into words live in
 * [app.novapill.android.core.FloatingCompat].
 */
class FloatingCheck(
    private val context: Context,
    private val shell: ShizukuShell,
    private val diagnostics: Diagnostics,
) {
    private val userId = Process.myUid() / PER_USER_RANGE
    private val lastResult = MutableStateFlow(ProbeResult.NOT_RUN)
    private val isRunning = MutableStateFlow(false)

    /** What the last test found; NOT_RUN until a test has run in this session. */
    val last: StateFlow<ProbeResult> = lastResult

    val running: StateFlow<Boolean> = isRunning

    fun facts(): DeviceFacts {
        val memory = ActivityManager.MemoryInfo()
        try {
            context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(memory)
        } catch (e: RuntimeException) {
            diagnostics.error("floating-check", e)
        }
        return DeviceFacts(
            sdk = Build.VERSION.SDK_INT,
            manufacturer = Build.MANUFACTURER.orEmpty(),
            model = Build.MODEL.orEmpty(),
            romIncremental = Build.VERSION.INCREMENTAL.orEmpty(),
            totalRamMb = (memory.totalMem / MB).toInt(),
            availRamMb = (memory.availMem / MB).toInt(),
            lowMemory = memory.lowMemory,
            freeformFeature = context.packageManager.hasSystemFeature(FEATURE_FREEFORM),
            freeformSwitch = globalSwitch("enable_freeform_support"),
            forceResizable = globalSwitch("force_resizable_activities"),
            shizukuReady = shell.ready(),
            xiaomiFreeformInstalled = installed(XIAOMI_FREEFORM),
        )
    }

    /** Runs the live test. Returns what it found, and keeps it in [last]. */
    suspend fun runProbe(): ProbeResult {
        if (!isRunning.compareAndSet(expect = false, update = true)) return lastResult.value
        try {
            val result = probe()
            lastResult.value = result
            return result
        } finally {
            ProbeBridge.finish()
            isRunning.value = false
        }
    }

    private suspend fun probe(): ProbeResult {
        if (!shell.ready()) return ProbeResult.FAILED
        val component = "${context.packageName}/${FreeformProbeActivity::class.java.name}"
        val start = ShellCommands.startInWindowingMode(component, userId, ShellCommands.WINDOWING_MODE_FREEFORM)
            ?: return ProbeResult.FAILED
        if (!switchesOn()) {
            for (command in ShellCommands.enableFreeformSettings()) shell.exec(command)
        }
        ProbeBridge.reset()
        val started = shell.exec(start)
        if (!started.ok) {
            diagnostics.note("floating-check", "start failed: ${started.reason}")
            return ProbeResult.FAILED
        }
        val first = withTimeoutOrNull(START_WAIT_MS) { ProbeBridge.report.filterNotNull().first() }
            ?: return ProbeResult.FAILED
        if (!first.multiWindow) return ProbeResult.FULLSCREEN

        // Let the window settle, so what is measured next is the window and not its first layout pass.
        delay(SETTLE_MS)
        val before = ProbeBridge.report.value ?: first
        val m = context.resources.displayMetrics
        val left = (m.widthPixels * 0.12f).toInt()
        val top = (m.heightPixels * 0.18f).toInt()
        val right = left + (m.widthPixels * 0.62f).toInt()
        val bottom = top + (m.heightPixels * 0.40f).toInt()
        val resize = ShellCommands.resizeTask(before.taskId, left, top, right, bottom) ?: return ProbeResult.FLOATING_ONLY
        shell.exec(resize)
        val moved = withTimeoutOrNull(MOVE_WAIT_MS) {
            ProbeBridge.report.filterNotNull().first { differs(before, it) }
        }
        return if (moved != null) ProbeResult.FLOATING_AND_MOVES else ProbeResult.FLOATING_ONLY
    }

    /** The window has a clearly different size or place than before. */
    private fun differs(a: ProbeReport, b: ProbeReport): Boolean =
        abs(a.widthPx - b.widthPx) > a.widthPx * SIZE_CHANGE ||
            abs(a.heightPx - b.heightPx) > a.heightPx * SIZE_CHANGE ||
            abs(a.left - b.left) > MOVE_PX ||
            abs(a.top - b.top) > MOVE_PX

    private fun switchesOn(): Boolean = globalSwitch("enable_freeform_support") == true && globalSwitch("force_resizable_activities") == true

    private fun globalSwitch(name: String): Boolean? = try {
        Settings.Global.getInt(context.contentResolver, name, 0) == 1
    } catch (_: Throwable) {
        null
    }

    @Suppress("DEPRECATION")
    private fun installed(packageName: String): Boolean = try {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (_: RuntimeException) {
        false
    }

    private companion object {
        const val PER_USER_RANGE = 100_000
        const val MB = 1024L * 1024L
        const val FEATURE_FREEFORM = "android.software.freeform_window_management"
        const val XIAOMI_FREEFORM = "com.miui.freeform"
        const val START_WAIT_MS = 4_000L
        const val SETTLE_MS = 700L
        const val MOVE_WAIT_MS = 2_200L
        const val SIZE_CHANGE = 0.06f
        const val MOVE_PX = 12
    }
}
