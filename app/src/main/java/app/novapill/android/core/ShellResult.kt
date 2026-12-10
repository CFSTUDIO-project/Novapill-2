package app.novapill.android.core

/** What one shell command printed and how it ended. */
data class ShellResult(
    val exitCode: Int,
    val out: String,
    val err: String,
    val timedOut: Boolean = false,
    /** The command never started: Shizuku is missing or not allowed, or its entry point was not found. */
    val unavailable: Boolean = false,
) {
    val ok: Boolean get() = !timedOut && !unavailable && exitCode == 0 && !ShellJudge.looksFailed(out, err)

    /** One short line saying why it did not work, or null when it did. */
    val reason: String? get() = if (ok) null else ShellJudge.reason(this)

    companion object {
        fun unavailable(why: String): ShellResult = ShellResult(-1, "", why, unavailable = true)
    }
}

/**
 * Decides whether a command really worked. Android's shell tools often exit with 0 while printing an error, and a
 * few print nothing at all when they succeed, so the exit code alone is not enough.
 */
object ShellJudge {
    private val STDERR_MARKERS = listOf("Exception", "Permission Denial", "Permission denied", "Operation not permitted")
    private val STDOUT_PREFIXES = listOf("Unknown command", "Can't find service", "Error", "Failure", "Usage:")

    fun looksFailed(out: String, err: String): Boolean {
        if (STDERR_MARKERS.any { err.contains(it) }) return true
        val head = out.trimStart()
        return STDOUT_PREFIXES.any { head.startsWith(it) }
    }

    fun reason(result: ShellResult): String {
        if (result.unavailable) return result.err.ifBlank { "Shizuku is not ready" }
        if (result.timedOut) return "Android did not answer in time"
        val source = if (result.err.isNotBlank()) result.err else result.out
        val line = source.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
        val clean = line
            .removePrefix("java.lang.")
            .removePrefix("Exception occurred while executing")
            .trim(' ', ':')
        return if (clean.isEmpty()) "Android refused it (code ${result.exitCode})" else clean.take(90)
    }
}
