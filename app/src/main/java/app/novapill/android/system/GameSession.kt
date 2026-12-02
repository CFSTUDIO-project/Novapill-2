package app.novapill.android.system

import android.content.Context
import app.novapill.android.core.BoostOptions
import app.novapill.android.core.GameSessionLogic
import app.novapill.android.core.SessionMove
import app.novapill.android.core.SessionState
import app.novapill.android.data.SettingsRepository
import app.novapill.android.overlay.FloatingKind
import app.novapill.android.overlay.FloatingManager
import app.novapill.android.settings.NovaSettings
import app.novapill.android.shell.ShizukuShell
import app.novapill.android.util.Diagnostics
import app.novapill.android.util.ForegroundAppMonitor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Starts Game Boost by itself when one of the chosen games comes to the front, and ends it a few seconds after the
 * game has gone. It opens the HUD, applies the boost and, at the end, puts back what the boost changed. Which app is
 * in front comes from Android's usage events, so Usage access must be on; without it nothing starts by itself and the
 * Game Boost page says so. Runs on the main thread, because it opens a window.
 */
class GameSession(
    private val context: Context,
    private val settings: SettingsRepository,
    private val foreground: ForegroundAppMonitor,
    private val floating: FloatingManager,
    private val monitor: GameMonitor,
    private val boost: GameBoostEngine,
    private val shell: ShizukuShell,
    private val scope: CoroutineScope,
    private val diagnostics: Diagnostics,
) {
    private val _active = MutableStateFlow<String?>(null)

    /** The game a session is running for, or null. */
    val active: StateFlow<String?> = _active.asStateFlow()

    /** The island shows these as short notices. */
    var onNotice: ((String) -> Unit)? = null

    private var job: Job? = null
    private var state = SessionState()
    private var hudOpenedBySession = false

    fun start() {
        if (job != null) return
        job = scope.launch {
            while (true) {
                try {
                    step()
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    diagnostics.error("game", t)
                }
                val s = settings.settings.value
                delay(if (state.active != null || (s.gameAuto && s.gameApps.isNotEmpty())) POLL_MS else IDLE_MS)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        if (state.active != null) finish()
    }

    /** The "Boost now" button: the same boost, for the chosen games, without waiting for one to open. */
    suspend fun boostNow(): BoostReport {
        val s = settings.settings.value
        return boost.boost(s.gameApps, optionsOf(s))
    }

    /** Puts back what a boost changed, for the "Undo boost" button. */
    suspend fun undoBoost(): String? = boost.restore()

    val canUndo: Boolean get() = boost.hasRestore

    private fun step() {
        val s = settings.settings.value
        val (next, move) = GameSessionLogic.next(
            state = state,
            foreground = foreground.foreground.value,
            games = s.gameApps.toSet(),
            auto = s.gameAuto,
            ownPackage = context.packageName,
            nowMs = System.currentTimeMillis(),
        )
        state = next
        when (move) {
            is SessionMove.Enter -> enter(move.packageName, s)
            SessionMove.Leave -> finish()
            SessionMove.Stay, SessionMove.Wait -> Unit
        }
    }

    private fun enter(packageName: String, s: NovaSettings) {
        _active.value = packageName
        monitor.setTarget(packageName)
        if (s.gameHud && s.floatingTools && !floating.isOpen(FloatingKind.GAME_HUD)) {
            hudOpenedBySession = floating.open(FloatingKind.GAME_HUD, s)
        }
        val options = optionsOf(s)
        if (!options.any) return
        if (!shell.ready()) {
            onNotice?.invoke("Game Boost needs Shizuku to change the phone. The meters still work.")
            return
        }
        scope.launch {
            val report = boost.boost(listOf(packageName), options)
            onNotice?.invoke(report.summary())
        }
    }

    private fun finish() {
        _active.value = null
        state = SessionState()
        monitor.setTarget(null)
        if (hudOpenedBySession) {
            floating.close(FloatingKind.GAME_HUD)
            hudOpenedBySession = false
        }
        if (boost.hasRestore) {
            scope.launch {
                val problem = boost.restore()
                if (problem != null) onNotice?.invoke(problem)
            }
        }
    }

    private fun optionsOf(s: NovaSettings) = BoostOptions(
        gameMode = s.gameModePerformance,
        highRefresh = s.gameHighRefresh,
        clearRam = s.gameClearRam,
        focus = s.gameFocus,
    )

    private companion object {
        const val POLL_MS = 1_000L
        const val IDLE_MS = 3_000L
    }
}
