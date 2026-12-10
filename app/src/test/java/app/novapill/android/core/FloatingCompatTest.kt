package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingCompatTest {
    private fun facts(
        sdk: Int = 35,
        manufacturer: String = "Xiaomi",
        incremental: String = "OS2.0.5.0.VNCCNXM",
        total: Int = 8000,
        avail: Int = 3500,
        low: Boolean = false,
        feature: Boolean = false,
        switch: Boolean? = false,
        force: Boolean? = false,
        shizuku: Boolean = true,
        miui: Boolean = true,
    ) = DeviceFacts(sdk, manufacturer, "23127PN0CG", incremental, total, avail, low, feature, switch, force, shizuku, miui)

    @Test
    fun hyperOsAndMiuiAreToldApartByTheirBuildString() {
        assertEquals(Rom.HYPEROS, FloatingCompat.rom(facts(incremental = "OS1.0.2.0.UNCCNXM")))
        assertEquals("2.0", FloatingCompat.hyperOsVersion(facts()))
        assertEquals(Rom.MIUI, FloatingCompat.rom(facts(incremental = "V14.0.23.1.1.TKQCNXM")))
        assertNull(FloatingCompat.hyperOsVersion(facts(incremental = "V14.0.23.1.1.TKQCNXM")))
        assertEquals(Rom.OTHER, FloatingCompat.rom(facts(manufacturer = "Google", incremental = "12345678", miui = false)))
        // A phone of another make with a build string that happens to start like HyperOS is not HyperOS.
        assertEquals(Rom.OTHER, FloatingCompat.rom(facts(manufacturer = "Samsung", incremental = "OS2.0.5.0.X", miui = false)))
    }

    @Test
    fun androidNamesCoverTheVersionsThatCanRunTheApp() {
        assertEquals("Android 8", FloatingCompat.androidName(26))
        assertEquals("Android 12L", FloatingCompat.androidName(32))
        assertEquals("Android 15", FloatingCompat.androidName(35))
        assertEquals("Android 16", FloatingCompat.androidName(36))
        assertEquals("Android 17 or newer", FloatingCompat.androidName(37))
    }

    @Test
    fun newerAndroidCarriesFloatingWindowsBetter() {
        var last = -1
        for (sdk in 26..38) {
            val s = FloatingCompat.support(sdk).ordinal
            assertTrue("support must not drop from ${sdk - 1} to $sdk", s >= last)
            last = s
        }
        assertEquals(Support.UNLIKELY, FloatingCompat.support(28))
        assertEquals(Support.POOR, FloatingCompat.support(29))
        assertEquals(Support.FAIR, FloatingCompat.support(31))
        assertEquals(Support.GOOD, FloatingCompat.support(34))
    }

    @Test
    fun theVersionTableMarksExactlyOneLineForEveryVersion() {
        for (sdk in 26..38) {
            val marked = FloatingCompat.versionTable(sdk).count { it.current }
            assertEquals("sdk $sdk", 1, marked)
        }
    }

    @Test
    fun memoryIsRatedByTheTotal() {
        assertEquals(Level.GOOD, FloatingCompat.memoryRating(8000))
        assertEquals(Level.WARN, FloatingCompat.memoryRating(4500))
        assertEquals(Level.BAD, FloatingCompat.memoryRating(3000))
    }

    @Test
    fun theNumberOfWindowsThatFitFollowsTheFreeMemory() {
        assertEquals(0, FloatingCompat.windowsThatFit(300))
        assertEquals(0, FloatingCompat.windowsThatFit(FloatingCompat.RESERVE_MB))
        assertEquals(1, FloatingCompat.windowsThatFit(FloatingCompat.RESERVE_MB + FloatingCompat.PER_WINDOW_MB))
        assertEquals(10, FloatingCompat.windowsThatFit(FloatingCompat.RESERVE_MB + 10 * FloatingCompat.PER_WINDOW_MB))
    }

    @Test
    fun gigabytesAreRoundedToOneDecimal() {
        assertEquals("0.0 GB", FloatingCompat.gigabytes(0))
        assertEquals("1.0 GB", FloatingCompat.gigabytes(1024))
        assertEquals("5.8 GB", FloatingCompat.gigabytes(5900))
        assertEquals("8.0 GB", FloatingCompat.gigabytes(8192))
    }

    @Test
    fun aPhoneWithMemoryToSpareGetsNoWarning() {
        assertNull(FloatingCompat.ramWarning(facts(total = 12000, avail = 6000)))
    }

    @Test
    fun aPhoneShortOfMemoryIsWarnedAndToldHowManyWindowsFit() {
        val small = FloatingCompat.ramWarning(facts(total = 4096, avail = 1000))
        assertNotNull(small)
        assertTrue(small!!.contains("4.0 GB"))
        assertTrue(small.contains("One window"))

        val strained = FloatingCompat.ramWarning(facts(total = 8000, avail = 400, low = true))
        assertNotNull(strained)
        assertTrue(strained!!.contains("short of memory"))

        val some = FloatingCompat.ramWarning(facts(total = 6000, avail = 2000))
        assertNull("6 GB with 2 GB free carries a few windows without a warning", some)
        val roomy = FloatingCompat.ramWarning(facts(total = 5000, avail = 2500))
        assertNotNull(roomy)
        assertTrue(roomy!!.contains("About 6 windows"))
    }

    @Test
    fun theTestDecidesTheVerdict() {
        assertEquals(Verdict.COMPATIBLE, FloatingCompat.assess(facts(), ProbeResult.FLOATING_AND_MOVES).verdict)
        assertEquals(Verdict.NOT_SURE, FloatingCompat.assess(facts(), ProbeResult.FLOATING_ONLY).verdict)
        assertEquals(Verdict.NOT_COMPATIBLE, FloatingCompat.assess(facts(), ProbeResult.FULLSCREEN).verdict)
        assertEquals(Verdict.NOT_COMPATIBLE, FloatingCompat.assess(facts(), ProbeResult.FAILED).verdict)
    }

    @Test
    fun withoutATestTheVerdictIsNeverAYes() {
        for (sdk in 26..38) {
            for (shizuku in listOf(true, false)) {
                val a = FloatingCompat.assess(facts(sdk = sdk, shizuku = shizuku), ProbeResult.NOT_RUN)
                assertFalse("sdk $sdk", a.verdict == Verdict.COMPATIBLE)
            }
        }
        assertEquals(Verdict.NOT_COMPATIBLE, FloatingCompat.assess(facts(sdk = 28), ProbeResult.NOT_RUN).verdict)
        assertEquals(Verdict.NOT_SURE, FloatingCompat.assess(facts(sdk = 35, shizuku = false), ProbeResult.NOT_RUN).verdict)
    }

    @Test
    fun aFailedTestSaysWhetherShizukuWasTheReason() {
        assertTrue(FloatingCompat.assess(facts(shizuku = false), ProbeResult.FAILED).detail.contains("Shizuku"))
        assertFalse(FloatingCompat.assess(facts(shizuku = true), ProbeResult.FAILED).detail.contains("Shizuku"))
    }

    @Test
    fun theRowsAlwaysCoverTheSameThings() {
        val labels = FloatingCompat.assess(facts(), ProbeResult.NOT_RUN).rows.map { it.label }
        assertEquals(listOf("Android", "Phone", "System", "Memory", "Shizuku", "System support", "Developer switches", "Test"), labels)
        val plain = FloatingCompat.assess(facts(manufacturer = "Google", incremental = "1", miui = false), ProbeResult.NOT_RUN).rows.map { it.label }
        assertFalse(plain.contains("System"))
    }

    @Test
    fun everyRowHasWordsToShow() {
        for (probe in ProbeResult.values()) {
            for (row in FloatingCompat.assess(facts(), probe).rows) {
                assertTrue("${row.label} has no value", row.value.isNotBlank())
            }
        }
    }

    @Test
    fun theNoticeTellsWhatItCostsAndWhichAndroidCarriesIt() {
        val lines = FloatingCompat.notice(facts(sdk = 35, total = 8192, avail = 3500))
        assertEquals(4, lines.size)
        assertTrue(lines[0].contains("300 MB"))
        assertTrue(lines[1].contains("8.0 GB"))
        assertTrue(lines[2].contains("Android 15"))
        assertTrue(lines[2].contains("works well"))
        assertTrue(lines[2].contains("an estimate"))
        // The notice is for everybody, even a phone with memory to spare.
        assertNull(FloatingCompat.ramWarning(facts(total = 12000, avail = 6000)))
        assertEquals(4, FloatingCompat.notice(facts(total = 12000, avail = 6000)).size)
    }

    @Test
    fun theNoticeNamesTheOldAndroidHonestly() {
        val old = FloatingCompat.notice(facts(sdk = 28))
        assertTrue(old[2].contains("Android 9"))
        assertTrue(old[2].contains("unlikely"))
    }

    @Test
    fun theReportIsPlainTextWithOneLinePerRow() {
        val a = FloatingCompat.assess(facts(), ProbeResult.FLOATING_AND_MOVES)
        val text = FloatingCompat.reportText(a, "3.0.2")
        val lines = text.lines()
        assertEquals("NOVA PILL 3.0.2 floating check", lines[0])
        assertTrue(lines[1].contains("compatible"))
        assertTrue(text.contains("Memory: "))
        assertTrue(text.contains("Test: Floats and moves"))
        assertFalse(text.endsWith("\n"))
        assertEquals(3 + 1 + a.rows.size, lines.size)
    }
}
