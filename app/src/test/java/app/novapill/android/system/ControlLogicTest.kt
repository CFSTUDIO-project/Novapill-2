package app.novapill.android.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlLogicTest {
    @Test
    fun brightnessNeverReachesZero() {
        assertEquals(1, ControlLogic.brightnessLevel(0f))
        assertEquals(255, ControlLogic.brightnessLevel(1f))
        assertEquals(255, ControlLogic.brightnessLevel(7f))
        assertEquals(1, ControlLogic.brightnessLevel(-3f))
        assertEquals(128, ControlLogic.brightnessLevel(0.5f))
    }

    @Test
    fun brightnessFractionRoundTrips() {
        for (level in listOf(1, 20, 128, 200, 255)) {
            assertEquals(level, ControlLogic.brightnessLevel(ControlLogic.brightnessFraction(level)))
        }
        assertEquals(1f, ControlLogic.brightnessFraction(900), 0.0001f)
    }

    @Test
    fun volumeIndexStaysInsideTheStreamsRange() {
        assertEquals(1, ControlLogic.volumeIndex(0f, 1, 7))
        assertEquals(7, ControlLogic.volumeIndex(1f, 1, 7))
        assertEquals(4, ControlLogic.volumeIndex(0.5f, 1, 7))
        assertEquals(0, ControlLogic.volumeIndex(0.7f, 0, 0))
        assertEquals(15, ControlLogic.volumeIndex(2f, 0, 15))
    }

    @Test
    fun percentIsRounded() {
        assertEquals(0, ControlLogic.percent(0f))
        assertEquals(67, ControlLogic.percent(2f / 3f))
        assertEquals(100, ControlLogic.percent(5f))
    }

    @Test
    fun timeoutLabels() {
        assertEquals("15s", ControlLogic.timeoutShort(15_000))
        assertEquals("2m", ControlLogic.timeoutShort(120_000))
        assertEquals("30 seconds", ControlLogic.timeoutLong(30_000))
        assertEquals("1 minute", ControlLogic.timeoutLong(60_000))
        assertEquals("30 minutes", ControlLogic.timeoutLong(1_800_000))
        assertEquals("Never", ControlLogic.timeoutLong(Int.MAX_VALUE))
        assertEquals("Never", ControlLogic.timeoutLong(-1))
    }

    @Test
    fun timeoutIndexIsOnlyForOfferedDelays() {
        assertEquals(1, ControlLogic.timeoutIndex(30_000))
        assertEquals(-1, ControlLogic.timeoutIndex(45_000))
    }

    @Test
    fun doNotDisturbFiltersMapBothWays() {
        for (mode in FocusMode.entries) {
            assertEquals(mode, ControlLogic.focusFromFilter(ControlLogic.filterOf(mode)))
        }
        assertEquals(FocusMode.OFF, ControlLogic.focusFromFilter(0))
        assertEquals(FocusMode.OFF, ControlLogic.focusFromFilter(1))
        assertEquals(FocusMode.PRIORITY, ControlLogic.focusFromFilter(2))
        assertEquals(FocusMode.TOTAL, ControlLogic.focusFromFilter(3))
        assertEquals(FocusMode.ALARMS, ControlLogic.focusFromFilter(4))
    }

    @Test
    fun doNotDisturbShellWords() {
        assertEquals("all", ControlLogic.dndArg(FocusMode.OFF))
        assertEquals("priority", ControlLogic.dndArg(FocusMode.PRIORITY))
        assertEquals("alarms", ControlLogic.dndArg(FocusMode.ALARMS))
        assertEquals("none", ControlLogic.dndArg(FocusMode.TOTAL))
    }

    @Test
    fun darkModeMapping() {
        assertEquals(NightMode.AUTO, ControlLogic.nightFromUiMode(0))
        assertEquals(NightMode.LIGHT, ControlLogic.nightFromUiMode(1))
        assertEquals(NightMode.DARK, ControlLogic.nightFromUiMode(2))
        assertNull(ControlLogic.nightFromUiMode(3))
        assertEquals("no", ControlLogic.nightArg(NightMode.LIGHT))
        assertEquals("yes", ControlLogic.nightArg(NightMode.DARK))
        assertEquals("auto", ControlLogic.nightArg(NightMode.AUTO))
    }

    @Test
    fun ringerMapsBothWays() {
        for (mode in RingerMode.entries) {
            assertEquals(mode, ControlLogic.ringerFromAudio(ControlLogic.audioRinger(mode)))
        }
        assertEquals(RingerMode.NORMAL, ControlLogic.ringerFromAudio(99))
    }

    @Test
    fun wifiCaptionSaysOnlyWhatIsKnown() {
        assertEquals("Off", ControlLogic.wifiCaption(enabled = false, busy = false, connected = false, ssid = null))
        assertEquals("Switching", ControlLogic.wifiCaption(enabled = true, busy = true, connected = false, ssid = null))
        assertEquals("On, not connected", ControlLogic.wifiCaption(enabled = true, busy = false, connected = false, ssid = null))
        assertEquals("Connected", ControlLogic.wifiCaption(enabled = true, busy = false, connected = true, ssid = null))
        assertEquals("Home", ControlLogic.wifiCaption(enabled = true, busy = false, connected = true, ssid = "Home"))
        assertEquals("Connected", ControlLogic.wifiCaption(enabled = true, busy = false, connected = true, ssid = ""))
    }

    @Test
    fun mobileDataAndBluetoothCaptions() {
        assertEquals("On", ControlLogic.mobileDataCaption(true))
        assertEquals("Off", ControlLogic.mobileDataCaption(false))
        assertEquals("Android does not say", ControlLogic.mobileDataCaption(null))
        assertEquals("On", ControlLogic.bluetoothCaption(enabled = true, busy = false))
        assertEquals("Switching", ControlLogic.bluetoothCaption(enabled = false, busy = true))
        assertEquals("Off", ControlLogic.bluetoothCaption(enabled = false, busy = false))
    }

    @Test
    fun linkCaptionNamesTheBand() {
        assertEquals("5 GHz · 433 Mbps", ControlLogic.linkCaption(5180, 433))
        assertEquals("2.4 GHz", ControlLogic.linkCaption(2437, null))
        assertEquals("6 GHz · 1200 Mbps", ControlLogic.linkCaption(6000, 1200))
        assertEquals("72 Mbps", ControlLogic.linkCaption(null, 72))
        assertNull(ControlLogic.linkCaption(null, null))
        assertNull(ControlLogic.linkCaption(1000, 0))
    }

    @Test
    fun everySheetHasATitle() {
        assertTrue(ControlSheet.entries.all { it.title.isNotBlank() })
    }
}
