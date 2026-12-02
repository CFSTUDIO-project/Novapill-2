package app.novapill.android.core

/** How a meter reads: calm, getting warm, or in trouble. The colour of its ring follows this and nothing else. */
enum class MeterLevel { GOOD, WARM, HOT }

/** The thresholds behind the Game Boost meters. Pure, so they are tested and the HUD and the page agree. */
object GameMeters {
    fun loadLevel(percent: Int): MeterLevel = when {
        percent >= 90 -> MeterLevel.HOT
        percent >= 70 -> MeterLevel.WARM
        else -> MeterLevel.GOOD
    }

    fun ramLevel(usedPercent: Int): MeterLevel = when {
        usedPercent >= 92 -> MeterLevel.HOT
        usedPercent >= 80 -> MeterLevel.WARM
        else -> MeterLevel.GOOD
    }

    fun tempLevel(celsius: Float): MeterLevel = when {
        celsius >= 43f -> MeterLevel.HOT
        celsius >= 38f -> MeterLevel.WARM
        else -> MeterLevel.GOOD
    }

    fun batteryLevel(percent: Int, charging: Boolean): MeterLevel = when {
        charging -> MeterLevel.GOOD
        percent <= 15 -> MeterLevel.HOT
        percent <= 30 -> MeterLevel.WARM
        else -> MeterLevel.GOOD
    }

    /**
     * A frame rate is judged against what the game itself has been doing lately, because a game locked at 60 on a
     * 120 Hz screen is not slow. [reference] is the best rate seen in the recent window (never less than 24).
     */
    fun fpsLevel(fps: Float, reference: Float): MeterLevel {
        val ratio = fps / reference.coerceAtLeast(24f)
        return when {
            ratio >= 0.85f -> MeterLevel.GOOD
            ratio >= 0.55f -> MeterLevel.WARM
            else -> MeterLevel.HOT
        }
    }

    /** The ring scale for frames is the screen's own refresh rate. */
    fun fpsFraction(fps: Float?, refreshHz: Float): Float? = GaugeMath.fraction(fps, 0f, refreshHz.coerceAtLeast(30f))

    /** 25 degrees is cool for a phone, 50 is where most of them slow themselves down. */
    fun tempFraction(celsius: Float?): Float? = GaugeMath.fraction(celsius, 25f, 50f)

    fun percentFraction(percent: Int?): Float? = GaugeMath.fraction(percent?.toFloat(), 0f, 100f)

    fun clockFraction(current: Int?, max: Int?): Float? = GaugeMath.fraction(current?.toFloat(), 0f, max?.toFloat() ?: 0f)

    fun ghz(mhz: Int): String = String.format(java.util.Locale.US, "%.1f GHz", mhz / 1000f)

    fun fpsText(fps: Float?): String = if (fps == null) "–" else Math.round(fps).toString()
}

/** The last [capacity] frame-rate readings: the best, the worst and the average of a play session so far. */
class SeriesStats(private val capacity: Int = 60) {
    private val values = ArrayDeque<Float>()

    fun add(value: Float) {
        values.addLast(value)
        while (values.size > capacity) values.removeFirst()
    }

    fun clear() = values.clear()

    val count: Int get() = values.size
    val peak: Float? get() = values.maxOrNull()
    val low: Float? get() = values.minOrNull()
    val average: Float? get() = if (values.isEmpty()) null else values.sum() / values.size

    /** The best rate of the most recent readings, which a drop is measured against. */
    fun reference(recent: Int = 20): Float? = values.toList().takeLast(recent).maxOrNull()
}

/** What should happen to the Game Boost session when the app in front changes. */
sealed interface SessionMove {
    data object Stay : SessionMove
    data object Wait : SessionMove
    data class Enter(val packageName: String) : SessionMove
    data object Leave : SessionMove
}

/** Where the Game Boost session stands: the game it is running for and when that game left the screen. */
data class SessionState(val active: String? = null, val leftAtMs: Long = 0L)

/**
 * Decides when a game session starts and ends from nothing but which app is in front. A game that is covered for
 * a few seconds (the pill, a notification shade, the app switcher) does not end the session.
 */
object GameSessionLogic {
    const val GRACE_MS = 4_000L

    fun next(
        state: SessionState,
        foreground: String?,
        games: Set<String>,
        auto: Boolean,
        ownPackage: String,
        nowMs: Long,
    ): Pair<SessionState, SessionMove> {
        if (!auto || games.isEmpty()) {
            return if (state.active != null) SessionState() to SessionMove.Leave else state to SessionMove.Stay
        }
        if (foreground == null || foreground == ownPackage) return state to SessionMove.Stay
        if (foreground in games) {
            return if (state.active == foreground) {
                (if (state.leftAtMs != 0L) state.copy(leftAtMs = 0L) else state) to SessionMove.Stay
            } else {
                SessionState(active = foreground) to SessionMove.Enter(foreground)
            }
        }
        if (state.active == null) return state to SessionMove.Stay
        if (state.leftAtMs == 0L) return state.copy(leftAtMs = nowMs) to SessionMove.Wait
        return if (nowMs - state.leftAtMs >= GRACE_MS) SessionState() to SessionMove.Leave else state to SessionMove.Wait
    }
}

/** The four things Game Boost can change on the phone. */
data class BoostOptions(
    val gameMode: Boolean = true,
    val highRefresh: Boolean = true,
    val clearRam: Boolean = true,
    val focus: Boolean = false,
) {
    val any: Boolean get() = gameMode || highRefresh || clearRam || focus
}

/** How the settings of a setting before the boost are written back. */
object BoostRestore {
    /** `settings get` prints "null" for a key that was never set. */
    fun isUnset(text: String): Boolean = text.isBlank() || text.trim() == "null"

    /** zen_mode: 0 off, 1 important interruptions only, 2 total silence, 3 alarms only. */
    fun dndFilterFor(zenMode: Int?): String? = when (zenMode) {
        0 -> "all"
        1 -> "priority"
        2 -> "none"
        3 -> "alarms"
        else -> null
    }

    /** A refresh-rate setting is a decimal such as "90.0" or "120". */
    fun parseRate(text: String): Float? = text.trim().toFloatOrNull()?.takeIf { it in 30f..240f }
}

/** The 'freed' figure of a clean-up: only what was measured, and only when it is worth saying. */
object FreedMemory {
    fun megabytes(beforeFreeBytes: Long, afterFreeBytes: Long): Int? {
        val gained = afterFreeBytes - beforeFreeBytes
        if (gained < 20L * 1024L * 1024L) return null
        return (gained / (1024L * 1024L)).toInt()
    }
}
