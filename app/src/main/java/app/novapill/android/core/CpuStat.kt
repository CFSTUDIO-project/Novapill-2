package app.novapill.android.core

/** The aggregate "cpu" line of /proc/stat: busy and total jiffies at one moment. */
class CpuTimes(val busy: Long, val total: Long)

/**
 * CPU load from two readings of /proc/stat. Apps are not allowed to read that file on current Android, so the
 * reading comes through Shizuku; without it the load is simply unknown, never estimated.
 */
object CpuStat {
    fun parse(text: String): CpuTimes? {
        val line = text.lineSequence().firstOrNull { it.startsWith("cpu ") || it.startsWith("cpu\t") } ?: return null
        val nums = line.trim().split(Regex("\\s+")).drop(1).mapNotNull { it.toLongOrNull() }
        if (nums.size < 4) return null
        val user = nums[0]
        val nice = nums[1]
        val system = nums[2]
        val idle = nums[3]
        val iowait = nums.getOrElse(4) { 0L }
        val irq = nums.getOrElse(5) { 0L }
        val softirq = nums.getOrElse(6) { 0L }
        val steal = nums.getOrElse(7) { 0L }
        val idleAll = idle + iowait
        val busy = user + nice + system + irq + softirq + steal
        return CpuTimes(busy, busy + idleAll)
    }

    /** Load between two readings, 0..100, or null when time did not move. */
    fun loadPercent(a: CpuTimes, b: CpuTimes): Int? {
        val total = b.total - a.total
        val busy = b.busy - a.busy
        if (total <= 0L || busy < 0L) return null
        return ((busy * 100.0) / total).toInt().coerceIn(0, 100)
    }

    /** `scaling_cur_freq` and the like are in kHz. */
    fun khzToGhz(khz: Long): Float = khz / 1_000_000f
}
