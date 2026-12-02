package app.novapill.android.system

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.SystemClock
import android.view.Display
import app.novapill.android.core.CpuStat
import app.novapill.android.core.CpuTimes
import app.novapill.android.core.ForegroundParse
import app.novapill.android.core.FpsParser
import app.novapill.android.core.GameProbe
import app.novapill.android.core.GameSample
import app.novapill.android.core.GameSampleParser
import app.novapill.android.core.GameTick
import app.novapill.android.core.SamplePlan
import app.novapill.android.core.SeriesStats
import app.novapill.android.core.ShellCommands
import app.novapill.android.core.ShellSections
import app.novapill.android.shell.ShizukuShell
import app.novapill.android.util.Diagnostics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Everything the Game Boost meters show, read at one moment. A null is "not readable on this phone", never a guess. */
data class GameReading(
    /** The sampler is running. */
    val running: Boolean = false,
    /** CPU, GPU, temperature and frame rate need Shizuku; without it they stay null. */
    val shellReady: Boolean = false,
    val sample: GameSample = GameSample(),
    val ramPercent: Int? = null,
    val ramFreeMb: Int? = null,
    val batteryPercent: Int? = null,
    val charging: Boolean = false,
    val batteryTempC: Float? = null,
    val refreshHz: Float = 60f,
    /** The app whose frames are being counted. */
    val front: String? = null,
    val fpsReference: Float? = null,
    val fpsAverage: Float? = null,
    val fpsLow: Float? = null,
    val seconds: Long = 0L,
)

/**
 * Reads the phone once a second while something shows its meters (the HUD or the Game Boost page). Many users can
 * ask for it; the loop runs while at least one of them does and stops with the last. CPU load, clocks, GPU and the
 * frame counter come through Shizuku in one shell run per tick; memory, battery and screen rate need nothing.
 */
class GameMonitor(
    private val context: Context,
    private val shell: ShizukuShell,
    private val scope: CoroutineScope,
    private val diagnostics: Diagnostics,
) {
    private val _reading = MutableStateFlow(GameReading())
    val reading: StateFlow<GameReading> = _reading.asStateFlow()

    private val lock = Any()
    private var users = 0
    private var job: Job? = null

    @Volatile
    private var target: String? = null

    /** The game whose frames are counted. Null follows whichever app is in front. */
    fun setTarget(packageName: String?) {
        target = packageName
    }

    fun acquire() {
        synchronized(lock) {
            users++
            if (job == null) job = scope.launch { Run().loop() }
        }
    }

    fun release() {
        var stopped = false
        synchronized(lock) {
            users = (users - 1).coerceAtLeast(0)
            if (users == 0) {
                job?.cancel()
                job = null
                stopped = true
            }
        }
        if (stopped) _reading.value = GameReading()
    }

    private inner class Run {
        private var plan: SamplePlan? = null
        private var probed = false
        private var previousCpu: CpuTimes? = null
        private var cpuMaxMhz: Int? = null
        private var gpuMaxMhz: Int? = null
        private var stillRead = false
        private var layers: List<String> = emptyList()
        private var layersFor: String? = null
        private var layerTicks = 0
        private var noFpsTicks = 0
        private var front: String? = null
        private var frontTicks = 0
        private val fpsSeries = SeriesStats(60)
        private val startedAt = SystemClock.elapsedRealtime()

        suspend fun loop() {
            while (true) {
                val begun = SystemClock.elapsedRealtime()
                try {
                    tick()
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    diagnostics.error("game", t)
                }
                val spent = SystemClock.elapsedRealtime() - begun
                delay((PERIOD_MS - spent).coerceAtLeast(MIN_GAP_MS))
            }
        }

        private suspend fun tick() {
            val ready = shell.ready()
            val memory = readMemory()
            val power = readPower()
            var sample = GameSample()
            var measured: String? = null
            if (ready) {
                val answer = readShell()
                sample = answer.first
                measured = answer.second
            }
            _reading.value = GameReading(
                running = true,
                shellReady = ready,
                sample = sample,
                ramPercent = memory.first,
                ramFreeMb = memory.second,
                batteryPercent = power.percent,
                charging = power.charging,
                batteryTempC = power.tempC,
                refreshHz = readRefreshRate(),
                front = measured,
                fpsReference = fpsSeries.reference(),
                fpsAverage = fpsSeries.average,
                fpsLow = fpsSeries.low,
                seconds = (SystemClock.elapsedRealtime() - startedAt) / 1000L,
            )
        }

        /** The sample and the package whose frames were counted. */
        private suspend fun readShell(): Pair<GameSample, String?> {
            val p = plan ?: probe() ?: return GameSample() to null
            val pkg = resolveFront()?.takeIf { it != context.packageName }
            refreshLayers(pkg)
            val withStill = !stillRead
            val command = GameTick.command(p, withStill, layers) ?: return GameSample() to pkg
            val result = shell.exec(command, TICK_TIMEOUT_MS)
            val nowNs = System.nanoTime()
            if (result.unavailable || result.timedOut) return GameSample() to pkg

            val (sysText, framesText) = GameTick.split(result.out)
            val sections = ShellSections.split(sysText)
            val live = GameSampleParser.readLive(sections, p)
            if (withStill) {
                val still = GameSampleParser.readStill(sections, p)
                cpuMaxMhz = still.cpuMaxMhz
                gpuMaxMhz = still.gpuMaxMhz
                stillRead = true
            }
            val previous = previousCpu
            val load = if (previous != null && live.cpuTimes != null) CpuStat.loadPercent(previous, live.cpuTimes) else null
            previousCpu = live.cpuTimes

            val fps = GameTick.fps(framesText, nowNs)
            if (fps != null) {
                fpsSeries.add(fps)
                noFpsTicks = 0
            } else if (pkg != null) {
                noFpsTicks++
            }
            val sample = GameSample(
                cpuLoad = load,
                cpuMhz = live.cpuMhz,
                cpuMaxMhz = cpuMaxMhz,
                gpuLoad = live.gpuLoad,
                gpuMhz = live.gpuMhz,
                gpuMaxMhz = gpuMaxMhz,
                cpuTempC = live.cpuTempC,
                fps = fps,
            )
            return sample to pkg
        }

        private suspend fun probe(): SamplePlan? {
            if (probed) return plan
            val result = shell.exec(ShellCommands.probeSensors(), PROBE_TIMEOUT_MS)
            if (result.unavailable || result.timedOut) return null
            probed = true
            val built = GameProbe.plan(result.out)
            plan = built
            return built
        }

        private suspend fun resolveFront(): String? {
            val chosen = target
            if (chosen != null) return chosen
            if (frontTicks > 0) {
                frontTicks--
                return front
            }
            val result = shell.exec(ShellCommands.topActivity(), 4_000L)
            if (!result.unavailable && !result.timedOut) front = ForegroundParse.packageOf(result.out)
            frontTicks = FRONT_EVERY_TICKS
            return front
        }

        private suspend fun refreshLayers(pkg: String?) {
            if (pkg == null) {
                layers = emptyList()
                layersFor = null
                return
            }
            if (pkg == layersFor && layerTicks > 0 && noFpsTicks < NO_FPS_RELIST_TICKS) {
                layerTicks--
                return
            }
            val result = shell.exec(ShellCommands.listLayers(), 5_000L)
            if (!result.unavailable && !result.timedOut) {
                layers = FpsParser.candidateLayers(result.out.lines(), pkg)
            }
            layersFor = pkg
            layerTicks = LAYER_EVERY_TICKS
            noFpsTicks = 0
        }
    }

    /** Used share of memory and what is free, from the system's own counters. */
    private fun readMemory(): Pair<Int?, Int?> {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return null to null
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        if (info.totalMem <= 0L) return null to null
        val used = (((info.totalMem - info.availMem) * 100L) / info.totalMem).toInt().coerceIn(0, 100)
        return used to (info.availMem / (1024L * 1024L)).toInt()
    }

    private class Power(val percent: Int?, val charging: Boolean, val tempC: Float?)

    /** The battery broadcast is sticky, so a plain read needs no receiver. */
    private fun readPower(): Power {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return Power(null, false, null)
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val tenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val percent = if (level >= 0 && scale > 0) (level * 100) / scale else null
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val temp = if (tenths != Int.MIN_VALUE && tenths in 50..900) tenths / 10f else null
        return Power(percent, charging, temp)
    }

    private fun readRefreshRate(): Float {
        val displays = context.getSystemService(DisplayManager::class.java) ?: return 60f
        val rate = displays.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate ?: return 60f
        return if (rate in 30f..240f) rate else 60f
    }

    private companion object {
        const val PERIOD_MS = 1_000L
        const val MIN_GAP_MS = 250L
        const val TICK_TIMEOUT_MS = 4_000L
        const val PROBE_TIMEOUT_MS = 6_000L
        const val FRONT_EVERY_TICKS = 2
        const val LAYER_EVERY_TICKS = 6
        const val NO_FPS_RELIST_TICKS = 3
    }
}
