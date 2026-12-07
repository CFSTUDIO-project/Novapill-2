package app.novapill.android.core

import java.util.Locale

/** Flash choice of the photo mode. The button cycles off, auto, on. */
enum class CamFlash {
    OFF,
    AUTO,
    ON;

    fun next(): CamFlash = when (this) {
        OFF -> AUTO
        AUTO -> ON
        ON -> OFF
    }
}

/** Small rules of the floating camera that need no Android types, so they are unit tested. */
object CameraLogic {
    /** Recording time as 00:07, 01:05 or 1:02:03. Never negative. */
    fun elapsed(ms: Long): String {
        val total = ms.coerceAtLeast(0L) / 1000L
        val hours = total / 3600L
        val minutes = (total % 3600L) / 60L
        val seconds = total % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    /** The self-timer value after [current] in [choices], wrapping round. An unknown value starts the list again. */
    fun nextTimer(current: Int, choices: List<Int>): Int {
        if (choices.isEmpty()) return 0
        val index = choices.indexOf(current)
        return choices[(index + 1).mod(choices.size)]
    }

    fun timerLabel(seconds: Int): String = if (seconds <= 0) "Off" else "$seconds s"
}
