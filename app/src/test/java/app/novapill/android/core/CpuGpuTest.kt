package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CpuGpuTest {
    @Test
    fun cpuLoadFromTwoReadings() {
        val a = CpuStat.parse("cpu  100 0 100 800 0 0 0 0 0 0\ncpu0 1 2 3 4")!!
        val b = CpuStat.parse("cpu  200 0 200 1000 0 0 0 0 0 0")!!
        assertEquals(50, CpuStat.loadPercent(a, b))
    }

    @Test
    fun cpuParseRejectsGarbage() {
        assertNull(CpuStat.parse("hello"))
        assertNull(CpuStat.parse("cpu  1 2"))
        val same = CpuStat.parse("cpu  1 1 1 1")!!
        assertNull(CpuStat.loadPercent(same, same))
    }

    @Test
    fun khzToGhz() {
        assertEquals(2.4f, CpuStat.khzToGhz(2_400_000), 0.001f)
    }

    @Test
    fun gpuUnitsAreTold() {
        assertEquals(650, GpuReading.toMhz(650_000_000))
        assertEquals(650, GpuReading.toMhz(650_000))
        assertEquals(650, GpuReading.toMhz(650))
        assertNull(GpuReading.toMhz(0))
        assertNull(GpuReading.toMhz(5))
    }

    @Test
    fun gpuNumbersAndLoads() {
        assertEquals(650000000L, GpuReading.firstNumber("650000000\n"))
        assertEquals(900_000_000L, GpuReading.maxNumber("257000000 342000000 900000000"))
        assertEquals(45, GpuReading.loadPercent("45 %"))
        assertEquals(25, GpuReading.loadPercent("250 1000"))
        assertNull(GpuReading.loadPercent("abc"))
        assertNull(GpuReading.loadPercent("0 0"))
    }

    @Test
    fun devfreqDirectoriesThatBelongToTheGpu() {
        val dirs = GpuReading.gpuDevfreqDirs(listOf("1c500000.mali", "soc:qcom,cpubw", "5000000.gpu", "ddr_devfreq"))
        assertEquals(listOf("1c500000.mali", "5000000.gpu"), dirs)
        assertNotNull(dirs)
    }

    @Test
    fun gaugeMath() {
        assertEquals(0.5f, GaugeMath.fraction(1.5f, 1f, 2f)!!, 0.0001f)
        assertNull(GaugeMath.fraction(null, 0f, 1f))
        assertNull(GaugeMath.fraction(1f, 1f, 1f))
        assertEquals(1f, GaugeMath.fraction(5f, 0f, 1f)!!, 0.0001f)
        assertEquals(10f, GaugeMath.smooth(null, 10f), 0.0001f)
        assertEquals(15f, GaugeMath.smooth(10f, 20f, 0.5f), 0.0001f)
        assertEquals("01:05", GaugeMath.clock(65))
        assertEquals("1:01:01", GaugeMath.clock(3661))
    }
}
