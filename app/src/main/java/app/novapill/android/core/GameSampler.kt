package app.novapill.android.core

/** Splits the output of a command that prints a `##name` line before each part. A part's text is trimmed. */
object ShellSections {
    private const val MARK = "##"

    fun split(text: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        var name: String? = null
        val body = StringBuilder()
        for (line in text.lineSequence()) {
            if (line.startsWith(MARK)) {
                val finished = name
                if (finished != null) result[finished] = body.toString().trim()
                body.setLength(0)
                name = line.removePrefix(MARK).trim()
            } else if (name != null) {
                body.append(line).append('\n')
            }
        }
        val last = name
        if (last != null) result[last] = body.toString().trim()
        return result
    }
}

/** What one Game Boost reading found. A null is "this phone does not let an app read that", never a guess. */
data class GameSample(
    /** 0..100, from two readings of /proc/stat. */
    val cpuLoad: Int? = null,
    /** The highest clock any core runs at right now. */
    val cpuMhz: Int? = null,
    val cpuMaxMhz: Int? = null,
    val gpuLoad: Int? = null,
    val gpuMhz: Int? = null,
    val gpuMaxMhz: Int? = null,
    /** The hottest CPU thermal zone. The battery temperature is read separately and needs no shell. */
    val cpuTempC: Float? = null,
    /** Frames per second counted from the frames SurfaceFlinger put on the screen. */
    val fps: Float? = null,
)

/** The files and layers that one reading looks at. Built once from [GameProbe.plan]. */
class SamplePlan(
    val cpuCurFiles: List<String>,
    val cpuMaxFiles: List<String>,
    val gpuClockFiles: List<String>,
    val gpuMaxFiles: List<String>,
    val gpuLoadFiles: List<String>,
    val thermalFiles: List<String>,
) {
    /** Read on every tick. */
    fun liveFiles(): List<String> = listOf(CPU_STAT) + cpuCurFiles + gpuClockFiles + gpuLoadFiles + thermalFiles

    /** The highest clocks never change while the phone runs, so they are read on the first tick only. */
    fun stillFiles(): List<String> = cpuMaxFiles + gpuMaxFiles

    companion object {
        const val CPU_STAT = "/proc/stat"
    }
}

/** Turns the answer of [ShellCommands.probeSensors] into the files worth reading on this phone. */
object GameProbe {
    private const val MAX_CORES = 16
    private const val MAX_ZONES = 8
    private val CORE = Regex("^cpu(\\d{1,2})$")
    private val SAFE_NAME = Regex("^[A-Za-z0-9_.:@,\\-]{1,80}$")
    private val ZONE_LINE = Regex("^(?:/sys/class/thermal/)?(thermal_zone\\d{1,3})\\s+(.+)$")
    private val CPU_ZONE = Regex("(?i)(cpu|soc|tsens|big|little|prime|mtk.*ts|cluster|ap_ntc)")
    private val OTHER_ZONE = Regex("(?i)(battery|charger|usb|modem|wifi|wlan|skin|quiet|pa_|xo_|gpu|npu|camera|flash|bms|pmic|display)")

    fun plan(output: String): SamplePlan {
        val parts = ShellSections.split(output)
        val cores = (parts["cpu"] ?: "").lineSequence()
            .map { it.trim() }
            .mapNotNull { name -> CORE.matchEntire(name)?.let { name to it.groupValues[1].toInt() } }
            .sortedBy { it.second }
            .map { it.first }
            .take(MAX_CORES)
            .toList()
        val devfreq = GpuReading.gpuDevfreqDirs(
            (parts["devfreq"] ?: "").lineSequence()
                .map { it.trim() }
                .filter { SAFE_NAME.matches(it) && ".." !in it }
                .toList(),
        )
        return SamplePlan(
            cpuCurFiles = cores.map { "/sys/devices/system/cpu/$it/cpufreq/scaling_cur_freq" },
            cpuMaxFiles = cores.map { "/sys/devices/system/cpu/$it/cpufreq/cpuinfo_max_freq" },
            gpuClockFiles = GpuReading.CLOCK_FILES + devfreq.map { "/sys/class/devfreq/$it/cur_freq" },
            gpuMaxFiles = GpuReading.MAX_FILES + devfreq.map { "/sys/class/devfreq/$it/max_freq" },
            gpuLoadFiles = GpuReading.LOAD_FILES,
            thermalFiles = cpuZones(parts["zones"] ?: "").map { "/sys/class/thermal/$it/temp" },
        )
    }

    /** The thermal zones that sit on the processor, by name: "thermal_zone3". */
    fun cpuZones(text: String): List<String> =
        text.lineSequence()
            .map { it.trim() }
            .mapNotNull { ZONE_LINE.matchEntire(it) }
            .filter { m ->
                val type = m.groupValues[2]
                CPU_ZONE.containsMatchIn(type) && !OTHER_ZONE.containsMatchIn(type)
            }
            .map { it.groupValues[1] }
            .distinct()
            .take(MAX_ZONES)
            .toList()
}

/** The three plausible units of a thermal zone: degrees, tenths of a degree and thousandths of a degree. */
object ThermalReading {
    fun celsius(raw: Long): Float? {
        val value = when {
            raw >= 1_000L -> raw / 1_000f
            raw >= 150L -> raw / 10f
            else -> raw.toFloat()
        }
        return if (value in 10f..120f) value else null
    }
}

/** What the live files said on one tick. */
class LiveReading(
    val cpuTimes: CpuTimes?,
    val cpuMhz: Int?,
    val gpuMhz: Int?,
    val gpuLoad: Int?,
    val cpuTempC: Float?,
)

/** The clocks that do not change. */
class StillReading(val cpuMaxMhz: Int?, val gpuMaxMhz: Int?)

object GameSampleParser {
    fun readLive(sections: Map<String, String>, plan: SamplePlan): LiveReading {
        val cpuTimes = sections[SamplePlan.CPU_STAT]?.let { CpuStat.parse(it) }
        val cpuMhz = plan.cpuCurFiles.mapNotNull { khzFile(sections[it]) }.maxOrNull()
        val gpuMhz = plan.gpuClockFiles.firstNotNullOfOrNull { path -> sections[path]?.let { clockMhz(it) } }
        val gpuLoad = plan.gpuLoadFiles.firstNotNullOfOrNull { path -> sections[path]?.let { GpuReading.loadPercent(it) } }
        val temp = plan.thermalFiles.mapNotNull { path -> sections[path]?.let { GpuReading.firstNumber(it) }?.let { ThermalReading.celsius(it) } }.maxOrNull()
        return LiveReading(cpuTimes, cpuMhz, gpuMhz, gpuLoad, temp)
    }

    fun readStill(sections: Map<String, String>, plan: SamplePlan): StillReading {
        val cpuMax = plan.cpuMaxFiles.mapNotNull { khzFile(sections[it]) }.maxOrNull()
        val gpuMax = plan.gpuMaxFiles.firstNotNullOfOrNull { path -> sections[path]?.let { clockMhz(it) } }
        return StillReading(cpuMax, gpuMax)
    }

    /** `scaling_cur_freq` and `cpuinfo_max_freq` are in kilohertz; an offline core has an empty file. */
    private fun khzFile(text: String?): Int? {
        val khz = text?.let { GpuReading.firstNumber(it) } ?: return null
        if (khz <= 0L) return null
        val mhz = khz / 1_000L
        return if (mhz in 50L..6_000L) mhz.toInt() else null
    }

    private fun clockMhz(text: String): Int? = GpuReading.firstNumber(text)?.let { GpuReading.toMhz(it) }
}

/** The one shell run that fetches everything a tick needs. */
object GameTick {
    const val FRAMES_MARK = "##@@frames"

    /** Null when nothing can be asked (no readable file path, no layer). */
    fun command(plan: SamplePlan, withStill: Boolean, layers: List<String>): String? {
        val files = if (withStill) plan.stillFiles() + plan.liveFiles() else plan.liveFiles()
        val sysfs = ShellCommands.catAll(files)
        val frames = ShellCommands.frameTimes(layers)
        return when {
            sysfs != null && frames != null -> "$sysfs; echo '$FRAMES_MARK'; $frames"
            sysfs != null -> sysfs
            frames != null -> "echo '$FRAMES_MARK'; $frames"
            else -> null
        }
    }

    /** The part before the frames mark and the part after it. */
    fun split(output: String): Pair<String, String> {
        val lines = output.lines()
        val at = lines.indexOfFirst { it.trim() == FRAMES_MARK }
        if (at < 0) return output to ""
        return lines.subList(0, at).joinToString("\n") to lines.subList(at + 1, lines.size).joinToString("\n")
    }

    /** Frames per second from the frames part, or null when no layer gave a usable dump. */
    fun fps(framesText: String, nowNs: Long): Float? {
        if (framesText.isBlank()) return null
        val perLayer = FpsParser.parseMany(framesText).mapValues { FpsParser.fps(it.value, nowNs) }
        return FpsParser.best(perLayer)
    }
}

/** Finds the package of the app in front in the answer of [ShellCommands.topActivity]. */
object ForegroundParse {
    private val RECORD = Regex("\\bu\\d+\\s+([A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]+)+)/")

    fun packageOf(text: String): String? {
        for (line in text.lineSequence()) {
            val hit = RECORD.find(line) ?: continue
            return hit.groupValues[1]
        }
        return null
    }
}
