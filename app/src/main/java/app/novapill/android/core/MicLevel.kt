package app.novapill.android.core

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/** Colour band of the microphone bar: green while it is calm, red at the very top. */
enum class MicBand { GREEN, YELLOW, ORANGE, RED }

/** What the microphone test tells the person right now. */
enum class MicStatus { LISTENING, WORKS, LOUD, SILENT }

/** One measured block of microphone audio in dB relative to full scale (0 dB is the loudest a 16-bit sample can be). */
data class MicSample(val rmsDb: Float, val peakDb: Float)

/**
 * The maths behind the Microphone test window. No Android types, so every rule is unit tested.
 * The bar runs from [FLOOR_DB] (nothing) to [CEIL_DB] (a loud voice close to the phone), split into four colour bands.
 * It is tuned for a lively test, not for mastering: ordinary speech lands in yellow, shouting reaches red.
 */
object MicLevel {
    const val FLOOR_DB = -60f
    const val CEIL_DB = -12f

    private const val ORANGE_FROM = 0.78f
    private const val RED_FROM = 0.9f
    private const val YELLOW_FROM = 0.6f
    private const val ATTACK = 0.65f
    private const val RELEASE = 0.14f

    /** A bar that has risen above this at least once means the microphone really picked something up. */
    const val HEARD_FRACTION = 0.2f
    const val SILENT_WARNING_MS = 4_000L

    /** Loudness of the first [count] samples: root mean square and the highest single sample. */
    fun analyse(samples: ShortArray, count: Int): MicSample {
        val n = count.coerceIn(0, samples.size)
        if (n == 0) return MicSample(FLOOR_DB, FLOOR_DB)
        var sum = 0.0
        var peak = 0
        for (i in 0 until n) {
            val v = samples[i].toInt()
            sum += v.toDouble() * v.toDouble()
            val a = abs(v)
            if (a > peak) peak = a
        }
        return MicSample(toDb(sqrt(sum / n)), toDb(peak.toDouble()))
    }

    fun toDb(amplitude: Double): Float {
        if (amplitude <= 0.0) return FLOOR_DB
        val db = (20.0 * log10(amplitude / 32768.0)).toFloat()
        return db.coerceIn(FLOOR_DB, 0f)
    }

    /** 0 = silent, 1 = at the top of the bar. */
    fun fraction(db: Float): Float = ((db - FLOOR_DB) / (CEIL_DB - FLOOR_DB)).coerceIn(0f, 1f)

    fun band(fraction: Float): MicBand = when {
        fraction >= RED_FROM -> MicBand.RED
        fraction >= ORANGE_FROM -> MicBand.ORANGE
        fraction >= YELLOW_FROM -> MicBand.YELLOW
        else -> MicBand.GREEN
    }

    /** The bar is drawn as segments; segment [index] of [count] keeps its own colour whether it is lit or not. */
    fun segmentBand(index: Int, count: Int): MicBand = band((index + 0.5f) / max(1, count))

    /** How many of [count] segments are lit for [fraction]. Any sound at all lights the first one. */
    fun litSegments(fraction: Float, count: Int): Int {
        if (fraction <= 0.01f) return 0
        return (fraction * count).toInt().coerceIn(1, count)
    }

    /** Quick to rise, slow to fall, like the meter of a recording desk. */
    fun smooth(previous: Float, target: Float): Float {
        val rate = if (target > previous) ATTACK else RELEASE
        return previous + (target - previous) * rate
    }

    fun status(heard: Boolean, fraction: Float, silentMs: Long): MicStatus = when {
        fraction >= RED_FROM -> MicStatus.LOUD
        heard -> MicStatus.WORKS
        silentMs >= SILENT_WARNING_MS -> MicStatus.SILENT
        else -> MicStatus.LISTENING
    }

    /** A thin marker that stays at the highest recent level for a moment, then falls. */
    class PeakHold(private val holdMs: Long = 900L, private val fallPerSec: Float = 0.8f) {
        var value: Float = 0f
            private set
        private var risenAtMs = 0L
        private var lastMs = 0L

        fun update(level: Float, nowMs: Long): Float {
            if (level >= value) {
                value = level
                risenAtMs = nowMs
            } else if (nowMs - risenAtMs > holdMs) {
                val seconds = (nowMs - lastMs).coerceAtLeast(0L) / 1000f
                value = max(level, value - fallPerSec * seconds)
            }
            lastMs = nowMs
            return value
        }
    }
}
