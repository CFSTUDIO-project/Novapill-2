package app.novapill.android.system

import kotlin.math.roundToInt

/**
 * The arithmetic and the wording behind the control sheets, with no Android types so it can be unit tested. The
 * numbers that look odd (1, 2, 3, 4 for Do Not Disturb) are the constants Android itself uses.
 */
object ControlLogic {
    const val BRIGHTNESS_MIN = 1
    const val BRIGHTNESS_MAX = 255

    /** Android's brightness setting is 0..255, and 0 can turn some screens fully off, so the slider starts at 1. */
    fun brightnessLevel(fraction: Float): Int =
        (fraction.coerceIn(0f, 1f) * BRIGHTNESS_MAX).roundToInt().coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX)

    fun brightnessFraction(level: Int): Float =
        level.coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX) / BRIGHTNESS_MAX.toFloat()

    fun volumeIndex(fraction: Float, min: Int, max: Int): Int {
        if (max <= min) return min
        return (min + fraction.coerceIn(0f, 1f) * (max - min)).roundToInt().coerceIn(min, max)
    }

    fun percent(fraction: Float): Int = (fraction.coerceIn(0f, 1f) * 100f).roundToInt()

    // ---- screen timeout ----

    /** The delays offered as chips. Any other value Android holds is shown as it is, never snapped. */
    val TIMEOUTS_MS: List<Int> = listOf(15_000, 30_000, 60_000, 120_000, 300_000, 600_000)

    fun timeoutShort(ms: Int): String = when {
        ms < 60_000 -> "${ms / 1000}s"
        else -> "${ms / 60_000}m"
    }

    fun timeoutLong(ms: Int): String = when {
        ms < 0 || ms >= 2_000_000_000 -> "Never"
        ms < 60_000 -> "${ms / 1000} seconds"
        ms == 60_000 -> "1 minute"
        ms % 60_000 == 0 -> "${ms / 60_000} minutes"
        else -> "${ms / 1000} seconds"
    }

    /** Which chip matches [ms], or -1 when Android holds a delay the chips do not offer. */
    fun timeoutIndex(ms: Int): Int = TIMEOUTS_MS.indexOf(ms)

    // ---- Do Not Disturb ----

    private const val FILTER_ALL = 1
    private const val FILTER_PRIORITY = 2
    private const val FILTER_NONE = 3
    private const val FILTER_ALARMS = 4

    fun focusFromFilter(filter: Int): FocusMode = when (filter) {
        FILTER_PRIORITY -> FocusMode.PRIORITY
        FILTER_ALARMS -> FocusMode.ALARMS
        FILTER_NONE -> FocusMode.TOTAL
        else -> FocusMode.OFF
    }

    fun filterOf(mode: FocusMode): Int = when (mode) {
        FocusMode.OFF -> FILTER_ALL
        FocusMode.PRIORITY -> FILTER_PRIORITY
        FocusMode.ALARMS -> FILTER_ALARMS
        FocusMode.TOTAL -> FILTER_NONE
    }

    /** The word `cmd notification set_dnd` expects. */
    fun dndArg(mode: FocusMode): String = when (mode) {
        FocusMode.OFF -> "all"
        FocusMode.PRIORITY -> "priority"
        FocusMode.ALARMS -> "alarms"
        FocusMode.TOTAL -> "none"
    }

    // ---- dark mode ----

    private const val UI_NIGHT_AUTO = 0
    private const val UI_NIGHT_NO = 1
    private const val UI_NIGHT_YES = 2

    /** UiModeManager.getNightMode(); the custom schedule (3) has no switch here, so it reads as unknown. */
    fun nightFromUiMode(mode: Int): NightMode? = when (mode) {
        UI_NIGHT_AUTO -> NightMode.AUTO
        UI_NIGHT_NO -> NightMode.LIGHT
        UI_NIGHT_YES -> NightMode.DARK
        else -> null
    }

    /** The word `cmd uimode night` expects. */
    fun nightArg(mode: NightMode): String = when (mode) {
        NightMode.LIGHT -> "no"
        NightMode.DARK -> "yes"
        NightMode.AUTO -> "auto"
    }

    // ---- ringer ----

    private const val AUDIO_SILENT = 0
    private const val AUDIO_VIBRATE = 1
    private const val AUDIO_NORMAL = 2

    fun ringerFromAudio(mode: Int): RingerMode = when (mode) {
        AUDIO_SILENT -> RingerMode.SILENT
        AUDIO_VIBRATE -> RingerMode.VIBRATE
        else -> RingerMode.NORMAL
    }

    fun audioRinger(mode: RingerMode): Int = when (mode) {
        RingerMode.SILENT -> AUDIO_SILENT
        RingerMode.VIBRATE -> AUDIO_VIBRATE
        RingerMode.NORMAL -> AUDIO_NORMAL
    }

    // ---- wording ----

    /** What the Wi-Fi card says under its title, from what Android reported. */
    fun wifiCaption(enabled: Boolean, busy: Boolean, connected: Boolean, ssid: String?): String = when {
        busy -> "Switching"
        !enabled -> "Off"
        connected && !ssid.isNullOrEmpty() -> ssid
        connected -> "Connected"
        else -> "On, not connected"
    }

    fun mobileDataCaption(on: Boolean?): String = when (on) {
        true -> "On"
        false -> "Off"
        null -> "Android does not say"
    }

    fun bluetoothCaption(enabled: Boolean, busy: Boolean): String = when {
        busy -> "Switching"
        enabled -> "On"
        else -> "Off"
    }

    /** "5 GHz · 433 Mbps" from whatever parts are known, or null. */
    fun linkCaption(frequencyMhz: Int?, mbps: Int?): String? {
        val band = when {
            frequencyMhz == null -> null
            frequencyMhz >= 5925 -> "6 GHz"
            frequencyMhz >= 4900 -> "5 GHz"
            frequencyMhz >= 2400 -> "2.4 GHz"
            else -> null
        }
        val speed = mbps?.takeIf { it > 0 }?.let { "$it Mbps" }
        val parts = listOfNotNull(band, speed)
        return if (parts.isEmpty()) null else parts.joinToString(" · ")
    }
}
