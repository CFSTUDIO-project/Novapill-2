package app.novapill.android.core

/**
 * Reads the GPU sysfs files that different chip makers use. There is no standard, so every candidate is tried and
 * the first one that gives a plausible number wins; when none does, the GPU meter says "not readable".
 */
object GpuReading {
    /** Files that hold the current GPU clock, in the order they are tried. */
    val CLOCK_FILES = listOf(
        "/sys/class/kgsl/kgsl-3d0/gpuclk",
        "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq",
        "/sys/kernel/gpu/gpu_clock",
        "/sys/kernel/ged/hal/current_freqency",
        "/sys/devices/platform/gpusysfs/gpu_clock",
        "/sys/class/misc/mali0/device/clock",
        "/sys/module/pvrsrvkm/parameters/sgx_gpu_clk",
    )

    /** Files that hold the highest clock the GPU may use. */
    val MAX_FILES = listOf(
        "/sys/class/kgsl/kgsl-3d0/max_gpuclk",
        "/sys/class/kgsl/kgsl-3d0/devfreq/max_freq",
        "/sys/kernel/gpu/gpu_max_clock",
        "/sys/class/misc/mali0/device/max_clock",
    )

    /** Files that hold how busy the GPU is. */
    val LOAD_FILES = listOf(
        "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage",
        "/sys/class/kgsl/kgsl-3d0/gpubusy",
        "/sys/kernel/gpu/gpu_busy",
        "/sys/class/misc/mali0/device/utilization",
    )

    private val GPU_DEVFREQ_NAME = Regex("(?i)(mali|gpu|kgsl|g3d|3d0|ge\\d+)")

    /** Bandwidth and bus governors that are named after the GPU but count megabytes, not megahertz. */
    private val NOT_A_CLOCK = Regex("(?i)(bw|bus|ddr|llcc|l3|mem)")

    /** Entries of /sys/class/devfreq that belong to a GPU. */
    fun gpuDevfreqDirs(entries: List<String>): List<String> =
        entries.filter { GPU_DEVFREQ_NAME.containsMatchIn(it) && !NOT_A_CLOCK.containsMatchIn(it) }

    /** Turns a raw clock number into MHz. GPUs run between about 50 MHz and 3 GHz, which tells Hz, kHz and MHz apart. */
    fun toMhz(raw: Long): Int? {
        if (raw <= 0L) return null
        val mhz = when {
            raw >= 10_000_000L -> raw / 1_000_000L
            raw >= 10_000L -> raw / 1_000L
            else -> raw
        }
        return if (mhz in 20L..4_000L) mhz.toInt() else null
    }

    /** First integer in a file such as "650000000", "650 MHz" or "650000000\n". */
    fun firstNumber(text: String): Long? = Regex("\\d+").find(text)?.value?.toLongOrNull()

    /** The highest value in "257000000 342000000 ..." (an `available_frequencies` file). */
    fun maxNumber(text: String): Long? = Regex("\\d+").findAll(text).mapNotNull { it.value.toLongOrNull() }.maxOrNull()

    /** Percent busy from "45 %", "45" or Adreno's "busy total" pair of counters. */
    fun loadPercent(text: String): Int? {
        val nums = Regex("\\d+").findAll(text).mapNotNull { it.value.toLongOrNull() }.toList()
        if (nums.isEmpty()) return null
        if (nums.size >= 2 && text.trim().matches(Regex("\\d+\\s+\\d+"))) {
            val total = nums[1]
            if (total <= 0L) return null
            return ((nums[0] * 100.0) / total).toInt().coerceIn(0, 100)
        }
        val v = nums[0]
        return if (v in 0L..100L) v.toInt() else null
    }
}
