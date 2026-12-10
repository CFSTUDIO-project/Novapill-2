package app.novapill.android.core

/** What the floating check could read from the phone. Plain values, so the rules below are unit tested. */
data class DeviceFacts(
    /** `Build.VERSION.SDK_INT`. */
    val sdk: Int,
    val manufacturer: String,
    val model: String,
    /** `Build.VERSION.INCREMENTAL`: "OS2.0.5.0..." on HyperOS, "V14.0.23..." on MIUI. */
    val romIncremental: String,
    val totalRamMb: Int,
    val availRamMb: Int,
    val lowMemory: Boolean,
    /** The system declares `android.software.freeform_window_management`. */
    val freeformFeature: Boolean,
    /** `enable_freeform_support` is 1; null when the setting cannot be read. */
    val freeformSwitch: Boolean?,
    /** `force_resizable_activities` is 1; null when the setting cannot be read. */
    val forceResizable: Boolean?,
    val shizukuReady: Boolean,
    /** The package of Xiaomi's own floating windows (`com.miui.freeform`) is on the phone. */
    val xiaomiFreeformInstalled: Boolean,
)

/** What the live test found out. */
enum class ProbeResult {
    /** The test has not been run. */
    NOT_RUN,

    /** The test window floated and moved when it was told to. */
    FLOATING_AND_MOVES,

    /** The test window floated, but the move or resize command had no effect. */
    FLOATING_ONLY,

    /** The system opened the test window full screen. */
    FULLSCREEN,

    /** The test could not even start (no shell, or Android refused). */
    FAILED,
}

enum class Level { GOOD, WARN, BAD, INFO }

enum class Verdict { COMPATIBLE, NOT_SURE, NOT_COMPATIBLE }

/** One line of the check: what was looked at, what was found, and what it means. */
data class CheckRow(val label: String, val value: String, val level: Level, val note: String? = null)

data class Assessment(val verdict: Verdict, val headline: String, val detail: String, val rows: List<CheckRow>)

enum class Rom(val label: String) { HYPEROS("HyperOS"), MIUI("MIUI"), OTHER("") }

/** How well an Android version is likely to carry floating windows. These are estimates, not promises. */
enum class Support(val label: String, val level: Level) {
    UNLIKELY("Unlikely", Level.BAD),
    POOR("Experimental", Level.WARN),
    FAIR("Often works", Level.WARN),
    GOOD("Works well", Level.GOOD),
}

/** A line of the table of Android versions. */
data class VersionLine(val versions: String, val support: Support, val note: String, val current: Boolean)

/**
 * The rules of the floating check: how to read the ROM from the build string, how much memory floating windows
 * need, how well an Android version carries them, and what to say about all of it. Everything is an estimate until
 * the live test has run, and the text says so.
 */
object FloatingCompat {
    /** Memory a floating app keeps for itself, and what the system and the apps below need, in MB. A rough rule of thumb. */
    const val PER_WINDOW_MB = 300
    const val RESERVE_MB = 500

    fun rom(facts: DeviceFacts): Rom {
        val inc = facts.romIncremental.trim()
        val xiaomi = facts.manufacturer.equals("Xiaomi", true) ||
            facts.manufacturer.equals("Redmi", true) ||
            facts.manufacturer.equals("POCO", true)
        if (!xiaomi && !facts.xiaomiFreeformInstalled) return Rom.OTHER
        return when {
            HYPEROS_BUILD.containsMatchIn(inc) -> Rom.HYPEROS
            MIUI_BUILD.containsMatchIn(inc) -> Rom.MIUI
            else -> Rom.OTHER
        }
    }

    /** The version of HyperOS ("OS2.0.5.0.VNCCNXM" gives "2.0"), or null when the build string says nothing. */
    fun hyperOsVersion(facts: DeviceFacts): String? =
        HYPEROS_BUILD.find(facts.romIncremental.trim())?.groupValues?.get(1)

    fun androidName(sdk: Int): String = when {
        sdk >= 37 -> "Android 17 or newer"
        sdk == 36 -> "Android 16"
        sdk == 35 -> "Android 15"
        sdk == 34 -> "Android 14"
        sdk == 33 -> "Android 13"
        sdk == 32 -> "Android 12L"
        sdk == 31 -> "Android 12"
        sdk == 30 -> "Android 11"
        sdk == 29 -> "Android 10"
        sdk == 28 -> "Android 9"
        sdk == 27 -> "Android 8.1"
        sdk == 26 -> "Android 8"
        else -> "Android (API $sdk)"
    }

    fun support(sdk: Int): Support = when {
        sdk >= 33 -> Support.GOOD
        sdk >= 30 -> Support.FAIR
        sdk >= 29 -> Support.POOR
        else -> Support.UNLIKELY
    }

    /** The table shown on the check screen, with the version of this phone marked. */
    fun versionTable(sdk: Int): List<VersionLine> = listOf(
        VersionLine("Android 8 to 9", Support.UNLIKELY, "Freeform was a hidden experiment.", sdk in 26..28),
        VersionLine("Android 10", Support.POOR, "A developer switch exists, but windows are buggy.", sdk == 29),
        VersionLine("Android 11 to 12L", Support.FAIR, "Works on many phones once the developer switches are on.", sdk in 30..32),
        VersionLine("Android 13 and newer", Support.GOOD, "Windows resize and move properly; the best bet.", sdk >= 33),
    )

    fun memoryRating(totalRamMb: Int): Level = when {
        totalRamMb >= 6000 -> Level.GOOD
        totalRamMb >= 4000 -> Level.WARN
        else -> Level.BAD
    }

    /** How many floating apps fit beside the one below, going by the free memory right now. */
    fun windowsThatFit(availRamMb: Int): Int = ((availRamMb - RESERVE_MB) / PER_WINDOW_MB).coerceAtLeast(0)

    fun gigabytes(mb: Int): String {
        val tenths = (mb * 10 + 512) / 1024
        return "${tenths / 10}.${tenths % 10} GB"
    }

    private val PER_WINDOW_NOTE =
        "A floating app keeps running next to the app below it and uses its own memory, roughly $PER_WINDOW_MB MB each."

    /** What this phone's memory can carry, in a sentence or two. */
    private fun phoneMemory(facts: DeviceFacts): String {
        val fit = windowsThatFit(facts.availRamMb)
        val phone = "This phone has ${gigabytes(facts.totalRamMb)} in all and ${gigabytes(facts.availRamMb)} free right now"
        return when {
            facts.lowMemory || fit == 0 -> "$phone. It is short of memory: another window may make apps close or the phone stutter."
            fit == 1 -> "$phone. One window is about what it carries comfortably."
            else -> "$phone. About $fit windows at once is what it carries comfortably (a rough estimate)."
        }
    }

    /** The warning shown before a floating app is opened, or null when the phone has memory to spare. */
    fun ramWarning(facts: DeviceFacts): String? {
        val tight = facts.lowMemory || memoryRating(facts.totalRamMb) != Level.GOOD || windowsThatFit(facts.availRamMb) < 2
        return if (tight) "$PER_WINDOW_NOTE ${phoneMemory(facts)}" else null
    }

    /** The notice shown once, before the first floating app: what it costs, and which Android versions carry it. */
    fun notice(facts: DeviceFacts): List<String> = listOf(
        PER_WINDOW_NOTE,
        phoneMemory(facts),
        "Floating windows work best on Android 13 and newer, often work on Android 11 to 12L, are experimental on Android 10 and are unlikely before that. " +
            "This phone has ${androidName(facts.sdk)}: ${support(facts.sdk).label.lowercase()} (an estimate).",
        "The test in Settings, Floating windows, tells for sure.",
    )

    /** The check as plain text, to paste into a message. */
    fun reportText(a: Assessment, appVersion: String): String = buildString {
        appendLine("NOVA PILL $appVersion floating check")
        appendLine("${a.headline} (${a.verdict.name.lowercase().replace('_', ' ')})")
        appendLine(a.detail)
        appendLine()
        for (row in a.rows) appendLine("${row.label}: ${row.value}")
    }.trimEnd()

    /** The whole check: a verdict, one line saying why, and a row per thing that was looked at. */
    fun assess(facts: DeviceFacts, probe: ProbeResult): Assessment {
        val rom = rom(facts)
        val sup = support(facts.sdk)
        val rows = mutableListOf<CheckRow>()

        rows += CheckRow(
            "Android",
            androidName(facts.sdk),
            sup.level,
            "${sup.label}. An estimate from how Android is built; only the test below can say for sure.",
        )
        rows += CheckRow("Phone", listOf(facts.manufacturer, facts.model).filter { it.isNotBlank() }.joinToString(" "), Level.INFO)
        if (rom != Rom.OTHER) {
            val version = if (rom == Rom.HYPEROS) hyperOsVersion(facts)?.let { " $it" }.orEmpty() else ""
            rows += CheckRow(
                "System",
                rom.label + version,
                Level.INFO,
                "It has floating windows of its own, which only Xiaomi's apps can start. NOVA PILL asks for Android's standard ones, and this system may or may not accept that.",
            )
        }
        rows += CheckRow(
            "Memory",
            "${gigabytes(facts.totalRamMb)} in all, ${gigabytes(facts.availRamMb)} free",
            if (facts.lowMemory) Level.BAD else memoryRating(facts.totalRamMb),
            "Room for about ${windowsThatFit(facts.availRamMb)} floating app(s) at once (a rough estimate).",
        )
        rows += if (facts.shizukuReady) {
            CheckRow("Shizuku", "Running and allowed", Level.GOOD)
        } else {
            CheckRow("Shizuku", "Not ready", Level.BAD, "Opening another app in a floating window needs Shizuku.")
        }
        rows += CheckRow(
            "System support",
            if (facts.freeformFeature) "Declared" else "Not declared",
            if (facts.freeformFeature) Level.GOOD else Level.WARN,
            if (facts.freeformFeature) null else "Many phones do not declare it and still float apps once the developer switches are on.",
        )
        val switchesOn = facts.freeformSwitch == true && facts.forceResizable == true
        rows += CheckRow(
            "Developer switches",
            when {
                facts.freeformSwitch == null || facts.forceResizable == null -> "Cannot be read"
                switchesOn -> "On"
                else -> "Off"
            },
            if (switchesOn) Level.GOOD else Level.INFO,
            if (switchesOn) null else "NOVA PILL turns them on when it opens a floating app (through Shizuku).",
        )
        rows += probeRow(probe)

        val (verdict, headline, detail) = when (probe) {
            ProbeResult.FLOATING_AND_MOVES -> Triple(
                Verdict.COMPATIBLE,
                "Floating windows work on this phone",
                "The test window floated and followed the move command.",
            )
            ProbeResult.FLOATING_ONLY -> Triple(
                Verdict.NOT_SURE,
                "Windows float, but cannot be moved by NOVA PILL",
                "The test window floated, but the move command had no effect. You can still move them with the system's own title strip, if it has one.",
            )
            ProbeResult.FULLSCREEN -> Triple(
                Verdict.NOT_COMPATIBLE,
                "This phone opened the test window full screen",
                "Android did not honour the request, so apps will not float from NOVA PILL on this phone.",
            )
            ProbeResult.FAILED -> Triple(
                Verdict.NOT_COMPATIBLE,
                "The test could not start",
                if (facts.shizukuReady) "Android refused to start the test window." else "Shizuku is not ready, and it is needed to start a floating window.",
            )
            ProbeResult.NOT_RUN -> when {
                sup == Support.UNLIKELY -> Triple(
                    Verdict.NOT_COMPATIBLE,
                    "Unlikely on ${androidName(facts.sdk)}",
                    "Floating windows need Android 10 or newer, and work best from Android 13.",
                )
                !facts.shizukuReady -> Triple(
                    Verdict.NOT_SURE,
                    "Not sure yet",
                    "Start Shizuku and run the test. It opens a small window of NOVA PILL and checks that it floats and moves.",
                )
                else -> Triple(
                    Verdict.NOT_SURE,
                    "Not sure yet",
                    "Run the test. It opens a small window of NOVA PILL and checks that it floats and moves.",
                )
            }
        }
        return Assessment(verdict, headline, detail, rows)
    }

    private fun probeRow(probe: ProbeResult): CheckRow = when (probe) {
        ProbeResult.NOT_RUN -> CheckRow("Test", "Not run yet", Level.INFO)
        ProbeResult.FLOATING_AND_MOVES -> CheckRow("Test", "Floats and moves", Level.GOOD)
        ProbeResult.FLOATING_ONLY -> CheckRow("Test", "Floats, move had no effect", Level.WARN)
        ProbeResult.FULLSCREEN -> CheckRow("Test", "Opened full screen", Level.BAD)
        ProbeResult.FAILED -> CheckRow("Test", "Could not start", Level.BAD)
    }

    private val HYPEROS_BUILD = Regex("""^OS(\d+\.\d+)""")
    private val MIUI_BUILD = Regex("""^V\d{1,2}\.\d""")
}
