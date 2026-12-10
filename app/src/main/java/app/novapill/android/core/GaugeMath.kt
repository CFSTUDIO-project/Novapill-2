package app.novapill.android.core

/** The small maths the Game Boost meters use. A meter shows a real reading; an unknown reading draws no arc at all. */
object GaugeMath {
    /** Where [value] sits between [min] and [max], 0..1. Unknown (null) or an empty range gives null. */
    fun fraction(value: Float?, min: Float, max: Float): Float? {
        if (value == null || max <= min) return null
        return ((value - min) / (max - min)).coerceIn(0f, 1f)
    }

    /** Exponential smoothing so a meter does not jitter between samples. [alpha] near 1 follows the new value. */
    fun smooth(previous: Float?, next: Float, alpha: Float = 0.5f): Float =
        if (previous == null) next else previous + (next - previous) * alpha.coerceIn(0f, 1f)

    /** "3h 05m" / "12:34" style duration for a play session. */
    fun clock(totalSeconds: Long): String {
        val s = totalSeconds.coerceAtLeast(0L)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
    }
}
