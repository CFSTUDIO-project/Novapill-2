package app.novapill.android.core

/** How a game is asked to run (Android's own Game Mode, which the game and the phone maker may or may not honour). */
enum class GameModeCmd(val arg: String) { STANDARD("standard"), PERFORMANCE("performance"), BATTERY("battery") }

/** Radios that `svc` can switch. */
enum class SvcTarget(val arg: String) { WIFI("wifi"), BLUETOOTH("bluetooth"), DATA("data") }

/**
 * Builders for the few shell commands NOVA PILL runs through Shizuku. No Android types, so the quoting and the
 * validation are unit tested. Every value that comes from outside (a package name, a Wi-Fi name) is either
 * validated against a strict pattern or single-quoted, and a builder returns null instead of a risky command.
 */
object ShellCommands {
    private val PACKAGE = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    private val COMPONENT = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+/[A-Za-z0-9_.$]+$")
    private val PERMISSION = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")
    private val APPOP = Regex("^[A-Z][A-Z0-9_]{2,40}$")
    private val SETTING_KEY = Regex("^[a-z][a-z0-9_]*$")
    private val SETTING_VALUE = Regex("^[A-Za-z0-9_.\\-]{1,32}$")

    const val WINDOWING_MODE_FREEFORM = 5

    /** Wraps a value in single quotes for `sh -c`; a quote inside the value is closed, escaped and reopened. */
    fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    fun isPackage(value: String): Boolean = value.length <= 220 && PACKAGE.matches(value)

    fun isComponent(value: String): Boolean = value.length <= 400 && COMPONENT.matches(value)

    /** `am start` of [component] ("pkg/.Activity") in the given windowing mode, for one Android user. */
    fun startInWindowingMode(component: String, userId: Int, windowingMode: Int): String? {
        if (!isComponent(component) || userId < 0 || windowingMode < 0) return null
        return "am start --user $userId --windowingMode $windowingMode -n ${quote(component)}"
    }

    fun resizeTask(taskId: Int, left: Int, top: Int, right: Int, bottom: Int): String? {
        if (taskId < 0 || right <= left || bottom <= top) return null
        return "am task resize $taskId $left,$top,$right,$bottom"
    }

    /** Brings a task's window to the front. Some phones have no such command; the caller then starts the app again. */
    fun focusTask(taskId: Int): String? = if (taskId >= 0) "am task focus $taskId" else null

    /** Lists the tasks the system knows about; [TaskDump] reads the answer. Only the useful lines come back. */
    fun listTasks(): String = "dumpsys activity activities | grep -E 'Task(Record)?\\{' | head -n 120"

    fun forceStop(packageName: String): String? = if (isPackage(packageName)) "am force-stop ${quote(packageName)}" else null

    fun gameMode(packageName: String, mode: GameModeCmd): String? =
        if (isPackage(packageName)) "cmd game mode ${mode.arg} ${quote(packageName)}" else null

    fun settingsPut(namespace: String, key: String, value: String): String? {
        if (namespace != "global" && namespace != "system" && namespace != "secure") return null
        if (!SETTING_KEY.matches(key) || !SETTING_VALUE.matches(value)) return null
        return "settings put $namespace $key $value"
    }

    /** The two developer switches that let Android keep a freeform window. Some phones need a restart for them. */
    fun enableFreeformSettings(): List<String> = listOf(
        "settings put global enable_freeform_support 1",
        "settings put global force_resizable_activities 1",
    )

    fun svc(target: SvcTarget, on: Boolean): String = "svc ${target.arg} ${if (on) "enable" else "disable"}"

    /** Radios the `cmd` front end switches. */
    fun airplane(on: Boolean): String = "cmd connectivity airplane-mode ${if (on) "enable" else "disable"}"

    /** For phones whose `cmd connectivity` has no airplane-mode command: the setting, then the broadcast that applies it. */
    fun airplaneLegacy(on: Boolean): List<String> = listOf(
        "settings put global airplane_mode_on ${if (on) 1 else 0}",
        "am broadcast -a android.intent.action.AIRPLANE_MODE --ez state ${if (on) "true" else "false"}",
    )

    /** Second way to switch Wi-Fi and Bluetooth, for phones where `svc` has no such target. */
    fun wifiEnabled(on: Boolean): String = "cmd wifi set-wifi-enabled ${if (on) "enabled" else "disabled"}"

    fun bluetoothManager(on: Boolean): String = "cmd bluetooth_manager ${if (on) "enable" else "disable"}"

    fun wifiConnect(ssid: String, password: String?, wpa3: Boolean = false): String? {
        if (ssid.isEmpty() || ssid.length > 32 || '\u0000' in ssid) return null
        if (password == null) return "cmd -w wifi connect-network ${quote(ssid)} open"
        if (password.length < 8 || password.length > 63 || '\u0000' in password) return null
        return "cmd -w wifi connect-network ${quote(ssid)} ${if (wpa3) "wpa3" else "wpa2"} ${quote(password)}"
    }

    fun wifiStatus(): String = "cmd wifi status"

    fun wifiScan(): String = "cmd wifi start-scan; sleep 1; cmd wifi list-scan-results"

    fun nightMode(mode: String): String? = if (mode == "yes" || mode == "no" || mode == "auto") "cmd uimode night $mode" else null

    /** Do Not Disturb through the notification service: all (off), priority, alarms or none. */
    fun setDnd(filter: String): String? =
        if (filter == "all" || filter == "priority" || filter == "alarms" || filter == "none") "cmd notification set_dnd $filter" else null

    fun grantPermission(packageName: String, permission: String): String? =
        if (isPackage(packageName) && PERMISSION.matches(permission)) "pm grant ${quote(packageName)} ${quote(permission)}" else null

    /** `appops set <pkg> <OP> allow|ignore` for the special accesses (modify system settings, all files, usage access). */
    fun appOps(packageName: String, op: String, allow: Boolean): String? =
        if (isPackage(packageName) && APPOP.matches(op)) "appops set ${quote(packageName)} $op ${if (allow) "allow" else "ignore"}" else null

    fun allowDndAccess(packageName: String): String? =
        if (isPackage(packageName)) "cmd notification allow_dnd ${quote(packageName)}" else null

    fun allowListener(component: String): String? =
        if (isComponent(component)) "cmd notification allow_listener ${quote(component)}" else null

    fun batteryWhitelist(packageName: String): String? =
        if (isPackage(packageName)) "dumpsys deviceidle whitelist +${packageName}" else null

    fun refreshRate(min: Float?, peak: Float?): List<String> {
        val out = ArrayList<String>()
        if (min != null && min in 30f..240f) out.add("settings put system min_refresh_rate $min")
        if (peak != null && peak in 30f..240f) out.add("settings put system peak_refresh_rate $peak")
        return out
    }

    fun expandNotifications(): String = "cmd statusbar expand-notifications"

    fun expandQuickSettings(): String = "cmd statusbar expand-settings"

    fun trimCaches(bytes: Long): String = "pm trim-caches ${bytes.coerceAtLeast(1L)}"

    fun killBackground(packageName: String): String? =
        if (isPackage(packageName)) "am kill ${quote(packageName)}" else null

    /**
     * One shell run that reads the frame times of several layers. Each answer starts with a line `##<layer>` so the
     * parser can tell them apart. At most four layers are asked for.
     */
    fun frameTimes(layers: List<String>): String? {
        val picked = layers.filter { it.isNotEmpty() && it.length <= 300 && '\n' !in it && '\u0000' !in it }.take(4)
        if (picked.isEmpty()) return null
        return picked.joinToString("; ") { layer ->
            "echo ${quote("##$layer")}; dumpsys SurfaceFlinger --latency ${quote(layer)}"
        }
    }

    fun listLayers(): String = "dumpsys SurfaceFlinger --list"

    /** The activity that is on top right now; [ForegroundParse] reads the package out of the answer. */
    fun topActivity(): String = "dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity|ResumedActivity:' | head -n 4"

    /** Kills every cached background process Android considers safe to kill. Running services and the app in front stay. */
    fun killAllBackground(): String = "am kill-all"

    fun settingsGet(namespace: String, key: String): String? {
        if (namespace != "global" && namespace != "system" && namespace != "secure") return null
        if (!SETTING_KEY.matches(key)) return null
        return "settings get $namespace $key"
    }

    fun settingsDelete(namespace: String, key: String): String? {
        if (namespace != "global" && namespace != "system" && namespace != "secure") return null
        if (!SETTING_KEY.matches(key)) return null
        return "settings delete $namespace $key"
    }

    /**
     * One look at what this phone has for a Game Boost reading: the CPU cores, the devfreq entries (the GPU is one of
     * them on most chips) and the thermal zones with their names. The text has no outside values in it.
     */
    fun probeSensors(): String =
        "echo '##cpu'; ls /sys/devices/system/cpu 2>/dev/null; " +
            "echo '##devfreq'; ls /sys/class/devfreq 2>/dev/null; " +
            "echo '##zones'; for z in /sys/class/thermal/thermal_zone*; do echo \"\$z \$(cat \$z/type 2>/dev/null)\"; done"

    /** `cat` of files for readings that apps cannot always read directly. Paths are checked to stay under /proc or /sys. */
    fun catAll(paths: List<String>): String? {
        val ok = paths.filter { (it.startsWith("/sys/") || it.startsWith("/proc/")) && ".." !in it && it.length <= 200 && it.none { c -> c.isWhitespace() || c == '\'' || c == '"' || c == '`' || c == '$' || c == ';' } }
        if (ok.isEmpty()) return null
        return ok.joinToString("; ") { "echo ${quote("##$it")}; cat ${quote(it)} 2>/dev/null" }
    }
}
