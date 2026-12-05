package app.novapill.android.core

/** The frame times SurfaceFlinger keeps for one layer: the refresh period and when frames reached the screen. */
class LatencyDump(val refreshPeriodNs: Long, val presentedNs: LongArray)

/**
 * Real frame rate from `dumpsys SurfaceFlinger --latency <layer>`. The first line is the display's refresh period in
 * nanoseconds; every following line has three timestamps, the second being when that frame was actually shown.
 * A 0 means "not shown", Long.MAX_VALUE means "still pending"; both are ignored. The frame rate is the number of
 * frames shown in the last second, counted by their own timestamps, so it cannot be invented: a frozen game
 * reads 0, a static screen reads 0, and a dump with nothing in it reads as "no data".
 */
object FpsParser {
    const val PENDING = Long.MAX_VALUE
    private const val ONE_SECOND_NS = 1_000_000_000L
    const val STALE_AFTER_NS = 1_500_000_000L

    fun parseLatency(text: String): LatencyDump? {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return null
        val period = lines[0].toLongOrNull() ?: return null
        val times = ArrayList<Long>(lines.size)
        for (i in 1 until lines.size) {
            val parts = lines[i].split(Regex("\\s+"))
            if (parts.size < 3) continue
            val shown = parts[1].toLongOrNull() ?: continue
            if (shown <= 0L || shown == PENDING) continue
            times.add(shown)
        }
        if (times.isEmpty()) return LatencyDump(period, LongArray(0))
        times.sort()
        return LatencyDump(period, times.toLongArray())
    }

    /** Splits the output of [ShellCommands.frameTimes] into one dump per layer. */
    fun parseMany(text: String): Map<String, LatencyDump> {
        val result = LinkedHashMap<String, LatencyDump>()
        var name: String? = null
        val body = StringBuilder()
        fun flush() {
            val n = name ?: return
            parseLatency(body.toString())?.let { result[n] = it }
            body.setLength(0)
        }
        for (line in text.lineSequence()) {
            if (line.startsWith("##")) {
                flush()
                name = line.removePrefix("##").trim()
            } else {
                body.append(line).append('\n')
            }
        }
        flush()
        return result
    }

    /**
     * Frames per second at [nowNs] (same clock as the dump: CLOCK_MONOTONIC, that is System.nanoTime()). Null when the
     * dump has no usable frame at all. Zero when the newest frame is older than [STALE_AFTER_NS].
     */
    fun fps(dump: LatencyDump, nowNs: Long): Float? {
        val t = dump.presentedNs
        if (t.isEmpty()) return null
        val newest = t[t.size - 1]
        if (nowNs - newest > STALE_AFTER_NS) return 0f
        var first = t.size - 1
        while (first > 0 && newest - t[first - 1] <= ONE_SECOND_NS) first--
        val count = t.size - first
        if (count < 2) return 0f
        val span = newest - t[first]
        if (span <= 0L) return null
        return (count - 1) * ONE_SECOND_NS.toFloat() / span
    }

    /**
     * Which layers of [packageName] are worth measuring. A game draws into a SurfaceView layer; the activity's own
     * window layer is listed too. Layers that only group other layers ("Bounds for", "Background for") carry no frames.
     */
    fun candidateLayers(layers: List<String>, packageName: String): List<String> {
        val own = layers.filter {
            val n = it.trim()
            n.isNotEmpty() &&
                !n.startsWith("Bounds for") && !n.startsWith("Background for") && !n.startsWith("Task=") && !n.startsWith("ActivityRecord{") &&
                (n.contains("$packageName/") || n.contains("[$packageName"))
        }.map { it.trim() }.distinct()
        val surfaces = own.filter { it.startsWith("SurfaceView") }
        val rest = own.filter { !it.startsWith("SurfaceView") }
        return (surfaces + rest).take(4)
    }

    /** The busiest layer wins: a game's SurfaceView, not the quiet window around it. */
    fun best(fpsByLayer: Map<String, Float?>): Float? {
        var best: Float? = null
        for (v in fpsByLayer.values) {
            if (v == null) continue
            if (best == null || v > best) best = v
        }
        return best
    }
}
