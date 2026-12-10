package app.novapill.android.system

import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import app.novapill.android.core.FreeformLogic
import app.novapill.android.core.PxRect
import app.novapill.android.core.ShellCommands
import app.novapill.android.core.TaskDump
import app.novapill.android.core.TaskInfo
import app.novapill.android.core.WindowSlot
import app.novapill.android.shell.ShizukuShell
import app.novapill.android.util.AppInfoCache
import app.novapill.android.util.Diagnostics
import app.novapill.android.util.Freeform
import app.novapill.android.util.FreeformOutcome
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** What really happened to an app that was asked to open in a floating window. */
enum class FreeformResult {
    /** The system lists the app's task in freeform mode: it is a floating window. */
    FLOATING,

    /** The system lists the app's task as full screen: this phone did not honour the request. */
    FULLSCREEN,

    /** Android was asked but the answer could not be read back. */
    REQUESTED,
    FAILED,
}

data class FreeformReport(val result: FreeformResult, val message: String)

/** A floating window of another app, as the system lists it. */
data class FreeformWindowInfo(val taskId: Int, val packageName: String)

/**
 * Opens other apps in real floating windows. With Shizuku it starts the app in freeform windowing mode, makes sure
 * Android keeps freeform windows, then asks the system what it actually did, so "opened in a floating window" is only
 * said when the system says so. Without Shizuku it falls back to the one public request Android allows, and says that
 * most phones answer it with a full-screen app.
 */
class FreeformEngine(
    private val context: Context,
    private val shell: ShizukuShell,
    private val appInfo: AppInfoCache,
    private val diagnostics: Diagnostics,
) {
    private val userId = Process.myUid() / PER_USER_RANGE
    private val density = context.resources.displayMetrics.density
    private var cascadeIndex = 0

    fun shellReady(): Boolean = shell.ready()

    /** The two developer switches that let Android keep a freeform window are on. */
    fun switchesOn(): Boolean = try {
        val resolver = context.contentResolver
        Settings.Global.getInt(resolver, "enable_freeform_support", 0) == 1 &&
            Settings.Global.getInt(resolver, "force_resizable_activities", 0) == 1
    } catch (_: Throwable) {
        false
    }

    /** The window for the next app, shifted from the last one so the title strips stay reachable. */
    fun nextBounds(widthPct: Int, heightPct: Int): PxRect {
        val m = context.resources.displayMetrics
        return FreeformLogic.cascade(m.widthPixels, m.heightPixels, widthPct, heightPct, cascadeIndex, px(28), px(TOP_INSET_DP))
    }

    fun slotBounds(slot: WindowSlot): PxRect {
        val m = context.resources.displayMetrics
        return FreeformLogic.slot(m.widthPixels, m.heightPixels, slot, px(10), px(TOP_INSET_DP))
    }

    suspend fun open(packageName: String, bounds: PxRect): FreeformReport {
        val intent = appInfo.launchIntent(packageName)
            ?: return FreeformReport(FreeformResult.FAILED, "This app has no screen to open")
        if (!shell.ready()) return viaAndroid(intent, bounds, null)
        val component = intent.component?.flattenToShortString()
        val start = component?.let { ShellCommands.startInWindowingMode(it, userId, ShellCommands.WINDOWING_MODE_FREEFORM) }
            ?: return viaAndroid(intent, bounds, "Shizuku could not read how to start this app")
        if (!switchesOn()) {
            for (command in ShellCommands.enableFreeformSettings()) shell.exec(command)
        }
        val started = shell.exec(start)
        if (!started.ok) return viaAndroid(intent, bounds, started.reason ?: "Shizuku could not start it")
        delay(SETTLE_MS)
        val task = TaskDump.newestFor(readTasks(), packageName)
            ?: return FreeformReport(FreeformResult.REQUESTED, "Asked Android for a floating window. It could not be confirmed")
        return when (task.windowingMode) {
            "freeform" -> {
                cascadeIndex += 1
                ShellCommands.resizeTask(task.id, bounds.left, bounds.top, bounds.right, bounds.bottom)?.let { shell.exec(it) }
                FreeformReport(FreeformResult.FLOATING, "Opened in a floating window")
            }
            "fullscreen" -> FreeformReport(
                FreeformResult.FULLSCREEN,
                "Android opened it full screen. Restart the phone once so it keeps floating windows, then try again",
            )
            else -> FreeformReport(FreeformResult.REQUESTED, "Asked Android for a floating window. It could not be confirmed")
        }
    }

    /** The floating windows of other apps that are open now, newest first. Empty when Shizuku is not ready. */
    suspend fun windows(): List<FreeformWindowInfo> {
        if (!shell.ready()) return emptyList()
        return readTasks()
            .filter { it.windowingMode == "freeform" && it.packageName != context.packageName }
            .groupBy { it.packageName }
            .map { (pkg, tasks) -> FreeformWindowInfo(tasks.maxOf { it.id }, pkg) }
            .sortedByDescending { it.taskId }
            .also { if (it.isEmpty()) cascadeIndex = 0 }
    }

    /** Moves and resizes a floating window to a preset place. */
    suspend fun place(window: FreeformWindowInfo, slot: WindowSlot): Boolean {
        val b = slotBounds(slot)
        val command = ShellCommands.resizeTask(window.taskId, b.left, b.top, b.right, b.bottom) ?: return false
        return shell.exec(command).ok
    }

    /** Brings a floating window to the front. A phone without the shell command gets the app started again instead. */
    suspend fun bringToFront(window: FreeformWindowInfo): Boolean {
        val focus = ShellCommands.focusTask(window.taskId)
        if (focus != null && shell.exec(focus).ok) return true
        val component = appInfo.launchIntent(window.packageName)?.component?.flattenToShortString() ?: return false
        val start = ShellCommands.startInWindowingMode(component, userId, ShellCommands.WINDOWING_MODE_FREEFORM) ?: return false
        return shell.exec(start).ok
    }

    /** Closing a floating window stops its app, because Android has no shell command that closes only the window. */
    suspend fun close(window: FreeformWindowInfo): Boolean {
        val command = ShellCommands.forceStop(window.packageName) ?: return false
        return shell.exec(command).ok
    }

    private suspend fun readTasks(): List<TaskInfo> {
        val r = shell.exec(ShellCommands.listTasks())
        if (r.timedOut || r.unavailable) return emptyList()
        return TaskDump.parse(r.out)
    }

    private fun viaAndroid(intent: Intent, bounds: PxRect, why: String?): FreeformReport {
        val note = if (why == null) "" else "$why. "
        return when (Freeform.launchInBounds(context, intent, bounds)) {
            FreeformOutcome.FREEFORM_REQUESTED ->
                FreeformReport(FreeformResult.REQUESTED, note + "Asked Android for a floating window. Without Shizuku most phones ignore it")
            FreeformOutcome.OPENED_NORMALLY ->
                FreeformReport(FreeformResult.FULLSCREEN, note + "Opened full screen. Shizuku lets this phone keep floating windows")
            FreeformOutcome.FAILED ->
                FreeformReport(FreeformResult.FAILED, "Android would not open this app")
        }
    }

    private fun px(dp: Int): Int = (dp * density).roundToInt()

    private companion object {
        const val PER_USER_RANGE = 100_000
        const val SETTLE_MS = 700L
        const val TOP_INSET_DP = 28
    }
}
