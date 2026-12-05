package app.novapill.android.system

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import app.novapill.android.core.BoostOptions
import app.novapill.android.core.BoostRestore
import app.novapill.android.core.FreedMemory
import app.novapill.android.core.GameModeCmd
import app.novapill.android.core.ShellCommands
import app.novapill.android.shell.ShizukuShell
import app.novapill.android.util.Diagnostics
import kotlinx.coroutines.delay
import kotlin.math.abs

enum class BoostKey { GAME_MODE, REFRESH, RAM, FOCUS }

/** What one part of the boost did, in words the person can read. [ok] is only true when Android confirmed it. */
data class BoostStep(val key: BoostKey, val ok: Boolean, val text: String)

data class BoostReport(val steps: List<BoostStep>, val freedMb: Int?) {
    val allOk: Boolean get() = steps.isNotEmpty() && steps.all { it.ok }
    val anyOk: Boolean get() = steps.any { it.ok }

    /** One line for the island: what worked, or what did not. */
    fun summary(): String = when {
        steps.isEmpty() -> "Nothing to boost. Turn a boost option on first."
        allOk -> "Boost on. " + steps.joinToString(", ") { it.text }
        anyOk -> "Boost partly on. " + steps.filter { !it.ok }.joinToString(", ") { it.text }
        else -> steps.first().text
    }
}

/**
 * The changes Game Boost makes while a game runs, all through Shizuku: Android's Game Mode, the screen's refresh rate,
 * the background apps and Do Not Disturb. Whatever it changes is remembered on disk first, so a boost that is still
 * on when the app is closed can still be put back. Every step reports what Android answered, not what was hoped for.
 */
class GameBoostEngine(
    private val context: Context,
    private val shell: ShizukuShell,
    private val diagnostics: Diagnostics,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** True while something changed by a boost has not been put back. */
    val hasRestore: Boolean get() = prefs.getBoolean(KEY_HAS, false)

    suspend fun boost(packages: List<String>, options: BoostOptions): BoostReport {
        if (!options.any) return BoostReport(emptyList(), null)
        if (!shell.ready()) {
            return BoostReport(listOf(BoostStep(BoostKey.GAME_MODE, false, "Shizuku is not ready")), null)
        }
        val steps = ArrayList<BoostStep>()
        var freed: Int? = null
        if (options.gameMode) steps.add(gameMode(packages))
        if (options.highRefresh) steps.add(refreshRate())
        if (options.focus) steps.add(focus())
        if (options.clearRam) {
            val ram = clearRam()
            steps.add(ram.first)
            freed = ram.second
        }
        return BoostReport(steps, freed)
    }

    /** Puts back the refresh rate and Do Not Disturb. Returns a short line, or null when there was nothing to put back. */
    suspend fun restore(): String? {
        if (!hasRestore) return null
        if (!shell.ready()) return "Shizuku is not ready, so the screen and Do Not Disturb stay as the boost left them"
        var failed: String? = null
        if (prefs.contains(KEY_MIN)) {
            val min = prefs.getString(KEY_MIN, "") ?: ""
            val peak = prefs.getString(KEY_PEAK, "") ?: ""
            for ((key, value) in listOf("min_refresh_rate" to min, "peak_refresh_rate" to peak)) {
                val command = if (value.isEmpty()) {
                    ShellCommands.settingsDelete("system", key)
                } else {
                    ShellCommands.settingsPut("system", key, value)
                }
                if (command != null) {
                    val r = shell.exec(command)
                    if (!r.ok && failed == null) failed = r.reason
                }
            }
        }
        val zen = prefs.getInt(KEY_ZEN, -1)
        if (zen >= 0) {
            val filter = BoostRestore.dndFilterFor(zen)
            val command = if (filter != null) ShellCommands.setDnd(filter) else null
            if (command != null) {
                val r = shell.exec(command)
                if (!r.ok && failed == null) failed = r.reason
            }
        }
        prefs.edit().clear().apply()
        return failed?.let { "Could not put everything back: $it" }
    }

    // ---- steps ----

    private suspend fun gameMode(packages: List<String>): BoostStep {
        val games = packages.filter { ShellCommands.isPackage(it) }
        if (games.isEmpty()) return BoostStep(BoostKey.GAME_MODE, false, "No game chosen for Game Mode")
        var done = 0
        var firstFailure: String? = null
        for (game in games) {
            val command = ShellCommands.gameMode(game, GameModeCmd.PERFORMANCE) ?: continue
            val r = shell.exec(command)
            if (r.ok) done++ else if (firstFailure == null) firstFailure = r.reason
        }
        return when {
            done == games.size -> BoostStep(BoostKey.GAME_MODE, true, "Game Mode: performance")
            done > 0 -> BoostStep(BoostKey.GAME_MODE, true, "Game Mode: performance for $done of ${games.size}")
            else -> BoostStep(BoostKey.GAME_MODE, false, "Game Mode: ${firstFailure ?: "not available"}")
        }
    }

    private suspend fun refreshRate(): BoostStep {
        val top = topRefreshRate()
        if (top <= 61f) return BoostStep(BoostKey.REFRESH, true, "Screen tops out at 60 Hz")
        remember(KEY_MIN, "min_refresh_rate")
        remember(KEY_PEAK, "peak_refresh_rate")
        val commands = ShellCommands.refreshRate(top, top)
        var failure: String? = null
        for (command in commands) {
            val r = shell.exec(command)
            if (!r.ok && failure == null) failure = r.reason
        }
        if (failure != null) return BoostStep(BoostKey.REFRESH, false, "Refresh rate: $failure")
        delay(READBACK_MS)
        val now = currentRefreshRate()
        val label = Math.round(top).toString()
        return if (abs(now - top) < 1.5f) {
            BoostStep(BoostKey.REFRESH, true, "Screen at $label Hz")
        } else {
            BoostStep(BoostKey.REFRESH, false, "Asked for $label Hz, the phone runs ${Math.round(now)} Hz")
        }
    }

    private suspend fun focus(): BoostStep {
        if (!prefs.contains(KEY_ZEN)) {
            val read = shell.exec(ShellCommands.settingsGet("global", "zen_mode") ?: "")
            val zen = read.out.trim().toIntOrNull()
            if (zen != null) prefs.edit().putInt(KEY_ZEN, zen).putBoolean(KEY_HAS, true).apply()
        }
        val command = ShellCommands.setDnd("priority") ?: return BoostStep(BoostKey.FOCUS, false, "Do Not Disturb: not available")
        val r = shell.exec(command)
        return if (r.ok) BoostStep(BoostKey.FOCUS, true, "Do Not Disturb on") else BoostStep(BoostKey.FOCUS, false, "Do Not Disturb: ${r.reason}")
    }

    private suspend fun clearRam(): Pair<BoostStep, Int?> {
        val before = freeBytes()
        val r = shell.exec(ShellCommands.killAllBackground())
        if (!r.ok) return BoostStep(BoostKey.RAM, false, "Background apps: ${r.reason}") to null
        delay(READBACK_MS)
        val freed = FreedMemory.megabytes(before, freeBytes())
        val text = if (freed != null) "Freed $freed MB" else "Background apps closed"
        return BoostStep(BoostKey.RAM, true, text) to freed
    }

    // ---- helpers ----

    /** Keeps the value a setting had before the boost, once, so a second boost never saves the boosted value. */
    private suspend fun remember(prefKey: String, setting: String) {
        if (prefs.contains(prefKey)) return
        val command = ShellCommands.settingsGet("system", setting) ?: return
        val r = shell.exec(command)
        if (r.unavailable || r.timedOut) return
        val value = if (BoostRestore.isUnset(r.out)) "" else r.out.trim()
        prefs.edit().putString(prefKey, value).putBoolean(KEY_HAS, true).apply()
    }

    private fun freeBytes(): Long {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return 0L
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        return info.availMem
    }

    private fun currentRefreshRate(): Float {
        val displays = context.getSystemService(DisplayManager::class.java) ?: return 60f
        return displays.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate ?: 60f
    }

    /** The highest rate the screen offers, from its list of modes. */
    private fun topRefreshRate(): Float {
        val displays = context.getSystemService(DisplayManager::class.java) ?: return 60f
        val display = displays.getDisplay(Display.DEFAULT_DISPLAY) ?: return 60f
        return try {
            display.supportedModes.maxOfOrNull { it.refreshRate } ?: display.refreshRate
        } catch (t: RuntimeException) {
            diagnostics.error("game", t)
            display.refreshRate
        }
    }

    private companion object {
        const val PREFS = "game_boost_restore"
        const val KEY_HAS = "has"
        const val KEY_MIN = "min"
        const val KEY_PEAK = "peak"
        const val KEY_ZEN = "zen"
        const val READBACK_MS = 900L
    }
}
