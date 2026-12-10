package app.novapill.android.core

/** One task from `dumpsys activity activities`: its id, the app it belongs to and its windowing mode when printed. */
data class TaskInfo(val id: Int, val packageName: String, val windowingMode: String?)

/**
 * Reads the task lines of `dumpsys activity activities`. The format differs between Android versions
 * ("TaskRecord{..} #12 A=pkg" on 10, "Task{.. #12 type=standard A=10171:pkg U=0 .. mode=freeform" on 11 and later),
 * so the parser looks for the three facts it needs instead of one fixed layout.
 */
object TaskDump {
    private val ID = Regex("""Task(?:Record)?\{[0-9a-fA-F]+ #(\d+)""")
    private val PKG = Regex("""\bA=(?:\d+:)?([A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+)+)""")
    private val MODE = Regex("""\bmode=([A-Za-z\-]+)""")

    fun parse(text: String): List<TaskInfo> {
        val out = ArrayList<TaskInfo>()
        for (line in text.lineSequence()) {
            val id = ID.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            val pkg = PKG.find(line)?.groupValues?.get(1) ?: continue
            val mode = MODE.find(line)?.groupValues?.get(1)?.lowercase()
            out.add(TaskInfo(id, pkg, mode))
        }
        return out
    }

    /** The newest task of [packageName] (the one with the highest id), or null when there is none. */
    fun newestFor(tasks: List<TaskInfo>, packageName: String): TaskInfo? =
        tasks.filter { it.packageName == packageName }.maxByOrNull { it.id }
}
