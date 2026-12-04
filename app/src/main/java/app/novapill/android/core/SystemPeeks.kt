package app.novapill.android.core

/**
 * Things the phone itself can announce through the pill, next to app notifications: a charger being connected, a
 * full or low battery, the sound mode and Do Not Disturb. Everything here is plain logic (no Android classes) so it
 * can be tested without a phone. The Android side only feeds readings in and draws what comes out.
 */

/** A group of announcements that the person can switch off as one. */
enum class SystemPeekGroup(val key: String, val title: String, val hint: String) {
    CHARGING("charging", "Charging", "When a charger is connected, and when the battery is full"),
    LOW_BATTERY("low_battery", "Low battery", "At 20%, 10% and 5% while the phone is not charging"),
    RINGER("ringer", "Sound mode", "When you switch between ring, vibrate and silent"),
    FOCUS("focus", "Do Not Disturb", "When Do Not Disturb turns on or off");

    companion object {
        fun fromKey(key: String): SystemPeekGroup? = entries.firstOrNull { it.key == key }
    }
}

enum class SystemPeekKind(val group: SystemPeekGroup, val urgent: Boolean = false) {
    CHARGING(SystemPeekGroup.CHARGING),
    BATTERY_FULL(SystemPeekGroup.CHARGING),
    BATTERY_LOW(SystemPeekGroup.LOW_BATTERY, urgent = true),
    RINGER_NORMAL(SystemPeekGroup.RINGER),
    RINGER_VIBRATE(SystemPeekGroup.RINGER),
    RINGER_SILENT(SystemPeekGroup.RINGER),
    FOCUS_ON(SystemPeekGroup.FOCUS),
    FOCUS_OFF(SystemPeekGroup.FOCUS),
}

/**
 * One announcement. [level] is the battery percent for the three battery kinds and -1 otherwise. [filter] is
 * Android's interruption filter for Do Not Disturb (1 all, 2 priority, 3 none, 4 alarms) and 0 otherwise.
 */
data class SystemPeekEvent(val kind: SystemPeekKind, val level: Int = -1, val filter: Int = 0) {
    /** One key per group: a newer sound-mode change replaces an older one that is still waiting in the queue. */
    val key: String get() = KEY_PREFIX + kind.group.key

    /** 0 to 1 for the ring around the icon, or null when this kind has no meter. */
    val meter: Float?
        get() = if (kind.group == SystemPeekGroup.CHARGING || kind.group == SystemPeekGroup.LOW_BATTERY) {
            if (level in 0..100) level / 100f else null
        } else {
            null
        }

    companion object {
        const val KEY_PREFIX = "nova:system:"
        fun isSystemKey(key: String): Boolean = key.startsWith(KEY_PREFIX)
    }
}

/** The two short lines of a system peek. */
object SystemPeekText {
    fun title(event: SystemPeekEvent): String = when (event.kind) {
        SystemPeekKind.CHARGING -> "Charging"
        SystemPeekKind.BATTERY_FULL -> "Fully charged"
        SystemPeekKind.BATTERY_LOW -> "Low battery"
        SystemPeekKind.RINGER_NORMAL -> "Ring"
        SystemPeekKind.RINGER_VIBRATE -> "Vibrate"
        SystemPeekKind.RINGER_SILENT -> "Silent"
        SystemPeekKind.FOCUS_ON -> "Do Not Disturb on"
        SystemPeekKind.FOCUS_OFF -> "Do Not Disturb off"
    }

    fun detail(event: SystemPeekEvent): String = when (event.kind) {
        SystemPeekKind.CHARGING -> "Battery at ${event.level}%"
        SystemPeekKind.BATTERY_FULL -> if (event.level >= 100) "You can unplug it" else "Battery at ${event.level}%"
        SystemPeekKind.BATTERY_LOW -> if (event.level <= 5) "${event.level}% left. Plug in now" else "${event.level}% left. Plug in soon"
        SystemPeekKind.RINGER_NORMAL -> "Calls and alerts will ring"
        SystemPeekKind.RINGER_VIBRATE -> "Calls and alerts will vibrate"
        SystemPeekKind.RINGER_SILENT -> "No sound and no vibration"
        SystemPeekKind.FOCUS_ON -> when (event.filter) {
            INTERRUPTION_PRIORITY -> "Only priority alerts get through"
            INTERRUPTION_NONE -> "Nothing gets through"
            INTERRUPTION_ALARMS -> "Only alarms get through"
            else -> "Alerts are paused"
        }
        SystemPeekKind.FOCUS_OFF -> "Alerts are back"
    }

    // Android's NotificationManager.INTERRUPTION_FILTER_* values, written out so this file needs no Android classes.
    const val INTERRUPTION_UNKNOWN = 0
    const val INTERRUPTION_ALL = 1
    const val INTERRUPTION_PRIORITY = 2
    const val INTERRUPTION_NONE = 3
    const val INTERRUPTION_ALARMS = 4
}

/**
 * Turns a stream of battery readings into announcements. It announces a change, never a state: the first reading
 * only sets the starting point, so starting the island does not raise a peek by itself.
 *
 *  - A charger being connected is announced once (as "fully charged" instead when the battery is already full).
 *  - "Fully charged" is announced once per charge. It can only come back after the level has dropped five points.
 *  - A low-battery warning comes once for each step (20, 10, 5) the level falls to while not charging. Steps the
 *    battery was already below when the charger was removed, or when the island started, are not announced.
 */
class BatteryWatch(private val steps: List<Int> = DEFAULT_STEPS) {
    private var started = false
    private var plugged = false
    private var fullShown = false
    private var fullAt = 100
    private val armed = LinkedHashSet<Int>()

    fun onReading(level: Int, plugged: Boolean, full: Boolean): List<SystemPeekEvent> {
        val l = level.coerceIn(0, 100)
        val out = ArrayList<SystemPeekEvent>(1)
        val isFull = full || l >= 100

        if (!started) {
            started = true
            this.plugged = plugged
            fullShown = plugged && isFull
            fullAt = l
            arm(l)
            return out
        }

        if (plugged && !this.plugged) {
            this.plugged = true
            armed.clear()
            if (isFull) {
                fullShown = true
                fullAt = l
                out.add(SystemPeekEvent(SystemPeekKind.BATTERY_FULL, l))
            } else {
                fullShown = false
                out.add(SystemPeekEvent(SystemPeekKind.CHARGING, l))
            }
            return out
        }

        if (!plugged && this.plugged) {
            this.plugged = false
            fullShown = false
            arm(l)
            return out
        }

        if (plugged) {
            if (fullShown) {
                if (!isFull && l <= fullAt - FULL_REARM_DROP) fullShown = false
            } else if (isFull) {
                fullShown = true
                fullAt = l
                out.add(SystemPeekEvent(SystemPeekKind.BATTERY_FULL, l))
            }
            return out
        }

        val crossed = armed.filter { l <= it }
        if (crossed.isNotEmpty()) {
            armed.removeAll(crossed.toSet())
            out.add(SystemPeekEvent(SystemPeekKind.BATTERY_LOW, l))
        }
        return out
    }

    private fun arm(level: Int) {
        armed.clear()
        for (s in steps) if (s < level) armed.add(s)
    }

    companion object {
        val DEFAULT_STEPS: List<Int> = listOf(20, 10, 5)
        const val FULL_REARM_DROP = 5
    }
}

/** The battery, the sound mode and Do Not Disturb in one place. Each value's first reading is only the starting point. */
class SystemEventWatch {
    private val battery = BatteryWatch()
    private var ringer: Int? = null
    private var focusOn: Boolean? = null

    fun onBattery(level: Int, plugged: Boolean, full: Boolean): List<SystemPeekEvent> = battery.onReading(level, plugged, full)

    /** [mode] is AudioManager's ringer mode: 0 silent, 1 vibrate, 2 normal. Anything else is ignored. */
    fun onRinger(mode: Int): SystemPeekEvent? {
        val kind = when (mode) {
            RINGER_NORMAL -> SystemPeekKind.RINGER_NORMAL
            RINGER_VIBRATE -> SystemPeekKind.RINGER_VIBRATE
            RINGER_SILENT -> SystemPeekKind.RINGER_SILENT
            else -> return null
        }
        val before = ringer
        ringer = mode
        return if (before == null || before == mode) null else SystemPeekEvent(kind)
    }

    /** [filter] is Android's interruption filter. Moving between two "on" filters is not announced again. */
    fun onFocus(filter: Int): SystemPeekEvent? {
        if (filter == SystemPeekText.INTERRUPTION_UNKNOWN) return null
        val on = filter == SystemPeekText.INTERRUPTION_PRIORITY ||
            filter == SystemPeekText.INTERRUPTION_NONE ||
            filter == SystemPeekText.INTERRUPTION_ALARMS
        val before = focusOn
        focusOn = on
        if (before == null || before == on) return null
        return SystemPeekEvent(if (on) SystemPeekKind.FOCUS_ON else SystemPeekKind.FOCUS_OFF, filter = filter)
    }

    private companion object {
        // AudioManager.RINGER_MODE_* values.
        const val RINGER_SILENT = 0
        const val RINGER_VIBRATE = 1
        const val RINGER_NORMAL = 2
    }
}
