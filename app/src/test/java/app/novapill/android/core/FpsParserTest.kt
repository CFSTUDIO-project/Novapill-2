package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FpsParserTest {
    private val ms = 1_000_000L

    /** A dump with frames every [stepMs] milliseconds, newest at [newestNs]. */
    private fun dump(count: Int, stepMs: Double, newestNs: Long): String {
        val sb = StringBuilder("16666666\n")
        for (i in count - 1 downTo 0) {
            val t = newestNs - (i * stepMs * ms).toLong()
            sb.append("$t\t$t\t$t\n")
        }
        return sb.toString()
    }

    @Test
    fun sixtyFramesPerSecond() {
        val now = 10_000L * ms
        val d = FpsParser.parseLatency(dump(120, 1000.0 / 60.0, now))!!
        val fps = FpsParser.fps(d, now + 5 * ms)!!
        assertEquals(60f, fps, 1.5f)
    }

    @Test
    fun thirtyFramesPerSecond() {
        val now = 10_000L * ms
        val d = FpsParser.parseLatency(dump(100, 1000.0 / 30.0, now))!!
        assertEquals(30f, FpsParser.fps(d, now)!!, 1f)
    }

    @Test
    fun a121HertzDumpThatCoversLessThanOneSecond() {
        val now = 10_000L * ms
        val d = FpsParser.parseLatency(dump(127, 1000.0 / 120.0, now))!!
        assertEquals(120f, FpsParser.fps(d, now)!!, 3f)
    }

    @Test
    fun aFrozenGameReadsZero() {
        val now = 10_000L * ms
        val d = FpsParser.parseLatency(dump(100, 16.6, now))!!
        assertEquals(0f, FpsParser.fps(d, now + 3_000L * ms)!!, 0.001f)
    }

    @Test
    fun pendingAndZeroRowsAreIgnored() {
        val text = "16666666\n0\t0\t0\n${Long.MAX_VALUE}\t${Long.MAX_VALUE}\t${Long.MAX_VALUE}\n100000000\t100000000\t100000000\n116000000\t116000000\t116000000\n133000000\t133000000\t133000000\n"
        val d = FpsParser.parseLatency(text)!!
        assertEquals(3, d.presentedNs.size)
        assertEquals(16666666L, d.refreshPeriodNs)
    }

    @Test
    fun emptyOrBrokenInputGivesNoData() {
        assertNull(FpsParser.parseLatency(""))
        assertNull(FpsParser.parseLatency("not a number\n"))
        val onlyHeader = FpsParser.parseLatency("16666666\n")
        assertNotNull(onlyHeader)
        assertNull(FpsParser.fps(onlyHeader!!, 1L))
    }

    @Test
    fun manyLayersAreSplitAndTheBusiestWins() {
        val now = 10_000L * ms
        val text = "##SurfaceView[com.g/com.g.Main]@0(BLAST)#9\n" + dump(120, 1000.0 / 60.0, now) +
            "##com.g/com.g.Main#8\n" + dump(40, 1000.0, now)
        val map = FpsParser.parseMany(text)
        assertEquals(2, map.size)
        val fps = map.mapValues { FpsParser.fps(it.value, now) }
        assertTrue(FpsParser.best(fps)!! > 50f)
        assertNull(FpsParser.best(emptyMap()))
    }

    @Test
    fun candidateLayersPreferSurfaceViewsAndSkipGroups() {
        val layers = listOf(
            "StatusBar#0",
            "Bounds for - com.g/com.g.Main@0#0",
            "com.g/com.g.Main#4",
            "SurfaceView[com.g/com.g.Main]@0(BLAST)#9",
            "com.other/com.other.Main#2",
        )
        val c = FpsParser.candidateLayers(layers, "com.g")
        assertEquals(listOf("SurfaceView[com.g/com.g.Main]@0(BLAST)#9", "com.g/com.g.Main#4"), c)
    }
}
