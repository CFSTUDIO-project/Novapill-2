package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameSamplerTest {
    private val probeOutput = """
        ##cpu
        cpu0
        cpu1
        cpu10
        cpu2
        cpufreq
        cpuidle
        ##devfreq
        1c500000.mali
        soc:qcom,gpubw
        ddr_devfreq
        ##zones
        /sys/class/thermal/thermal_zone0 battery
        /sys/class/thermal/thermal_zone1 cpu-1-0-usr
        /sys/class/thermal/thermal_zone2 cpuss-0
        /sys/class/thermal/thermal_zone3 gpu-usr
        /sys/class/thermal/thermal_zone4 skin-therm
        /sys/class/thermal/thermal_zone* 
    """.trimIndent()

    @Test
    fun sectionsAreSplitByTheirMark() {
        val parts = ShellSections.split("##a\none\ntwo\n##b\n\n##c\nthree")
        assertEquals("one\ntwo", parts["a"])
        assertEquals("", parts["b"])
        assertEquals("three", parts["c"])
        assertEquals(3, parts.size)
    }

    @Test
    fun textBeforeTheFirstMarkIsIgnored() {
        assertTrue(ShellSections.split("noise\nmore noise").isEmpty())
        assertEquals("x", ShellSections.split("junk\n##k\nx")["k"])
    }

    @Test
    fun probeBuildsThePlanFromWhatThePhoneHas() {
        val plan = GameProbe.plan(probeOutput)
        assertEquals(
            listOf(
                "/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq",
                "/sys/devices/system/cpu/cpu1/cpufreq/scaling_cur_freq",
                "/sys/devices/system/cpu/cpu2/cpufreq/scaling_cur_freq",
                "/sys/devices/system/cpu/cpu10/cpufreq/scaling_cur_freq",
            ),
            plan.cpuCurFiles,
        )
        assertTrue("/sys/class/devfreq/1c500000.mali/cur_freq" in plan.gpuClockFiles)
        assertTrue("/sys/class/devfreq/1c500000.mali/max_freq" in plan.gpuMaxFiles)
        assertFalse(plan.gpuClockFiles.any { "gpubw" in it || "ddr" in it })
        assertEquals(
            listOf("/sys/class/thermal/thermal_zone1/temp", "/sys/class/thermal/thermal_zone2/temp"),
            plan.thermalFiles,
        )
        assertEquals("/proc/stat", plan.liveFiles().first())
    }

    @Test
    fun probeOfAnEmptyPhoneStillGivesAPlan() {
        val plan = GameProbe.plan("")
        assertTrue(plan.cpuCurFiles.isEmpty())
        assertTrue(plan.thermalFiles.isEmpty())
        assertTrue(plan.gpuClockFiles.isNotEmpty())
    }

    @Test
    fun thermalValuesInEveryUnit() {
        assertEquals(42f, ThermalReading.celsius(42_000L)!!, 0.01f)
        assertEquals(36.5f, ThermalReading.celsius(365L)!!, 0.01f)
        assertEquals(41f, ThermalReading.celsius(41L)!!, 0.01f)
        assertNull(ThermalReading.celsius(0L))
        assertNull(ThermalReading.celsius(-5L))
        assertNull(ThermalReading.celsius(9_999_999L))
    }

    @Test
    fun liveFilesBecomeAReading() {
        val plan = GameProbe.plan(probeOutput)
        val sections = mapOf(
            "/proc/stat" to "cpu  100 0 50 850 0 0 0 0 0 0\ncpu0 1 2 3 4",
            "/sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq" to "1804800",
            "/sys/devices/system/cpu/cpu1/cpufreq/scaling_cur_freq" to "2419200",
            "/sys/devices/system/cpu/cpu2/cpufreq/scaling_cur_freq" to "",
            "/sys/class/devfreq/1c500000.mali/cur_freq" to "650000000",
            "/sys/class/misc/mali0/device/utilization" to "37",
            "/sys/class/thermal/thermal_zone1/temp" to "44500",
            "/sys/class/thermal/thermal_zone2/temp" to "41000",
        )
        val live = GameSampleParser.readLive(sections, plan)
        assertNotNull(live.cpuTimes)
        assertEquals(2419, live.cpuMhz)
        assertEquals(650, live.gpuMhz)
        assertEquals(37, live.gpuLoad)
        assertEquals(44.5f, live.cpuTempC!!, 0.01f)
    }

    @Test
    fun missingFilesGiveNulls() {
        val live = GameSampleParser.readLive(emptyMap(), GameProbe.plan(probeOutput))
        assertNull(live.cpuTimes)
        assertNull(live.cpuMhz)
        assertNull(live.gpuMhz)
        assertNull(live.gpuLoad)
        assertNull(live.cpuTempC)
    }

    @Test
    fun stillFilesGiveTheHighestClocks() {
        val plan = GameProbe.plan(probeOutput)
        val sections = mapOf(
            "/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq" to "1900800",
            "/sys/devices/system/cpu/cpu10/cpufreq/cpuinfo_max_freq" to "3207600",
            "/sys/class/devfreq/1c500000.mali/max_freq" to "900000000",
        )
        val still = GameSampleParser.readStill(sections, plan)
        assertEquals(3207, still.cpuMaxMhz)
        assertEquals(900, still.gpuMaxMhz)
    }

    @Test
    fun theTickCommandReadsFilesThenFrames() {
        val plan = GameProbe.plan(probeOutput)
        val command = GameTick.command(plan, withStill = false, layers = listOf("SurfaceView[com.game/com.game.Main]#0"))!!
        assertTrue(command.contains("/proc/stat"))
        assertTrue(command.contains("##@@frames"))
        assertTrue(command.contains("dumpsys SurfaceFlinger --latency"))
        assertFalse(command.contains("cpuinfo_max_freq"))
        val withStill = GameTick.command(plan, withStill = true, layers = emptyList())!!
        assertTrue(withStill.contains("cpuinfo_max_freq"))
        assertFalse(withStill.contains("##@@frames"))
    }

    @Test
    fun theTickOutputSplitsAtTheFramesMark() {
        val (sys, frames) = GameTick.split("##/proc/stat\ncpu 1 2 3 4\n##@@frames\n##layer\n16666666\n")
        assertTrue(sys.contains("cpu 1 2 3 4"))
        assertFalse(sys.contains("layer"))
        assertTrue(frames.contains("##layer"))
        val (all, none) = GameTick.split("##/proc/stat\ncpu 1 2 3 4")
        assertTrue(all.contains("cpu"))
        assertEquals("", none)
    }

    @Test
    fun framesBecomeFps() {
        val now = 10_000_000_000L
        val sb = StringBuilder("##SurfaceView[com.game/com.game.Main]#0\n16666666\n")
        // 31 frames, 33.3 ms apart, the newest 10 ms ago: that is 30 fps.
        for (i in 0..30) {
            val shown = now - 10_000_000L - (30 - i) * 33_333_333L
            sb.append("0 $shown 0\n")
        }
        val fps = GameTick.fps(sb.toString(), now)
        assertNotNull(fps)
        assertEquals(30f, fps!!, 0.5f)
    }

    @Test
    fun noFramesMeansNoNumber() {
        assertNull(GameTick.fps("", 1L))
        assertNull(GameTick.fps("##layer\n16666666\n", 1_000_000_000L))
    }

    @Test
    fun foregroundPackageIsReadFromTheRecord() {
        assertEquals(
            "com.game.example",
            ForegroundParse.packageOf("  topResumedActivity=ActivityRecord{1a2b3c u0 com.game.example/com.game.example.Main t42}"),
        )
        assertEquals(
            "com.other.app",
            ForegroundParse.packageOf("  mResumedActivity: ActivityRecord{aa u10 com.other.app/.Home t7}"),
        )
        assertNull(ForegroundParse.packageOf("nothing useful here"))
        assertNull(ForegroundParse.packageOf(""))
    }
}
