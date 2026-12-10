package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiParseTest {
    private val status = """
        Wifi is enabled
        Wifi scanning is only available when wifi is enabled
        ==== ClientModeManager instance: ClientModeManager{id=1}
        Wifi is connected to "Rumah Kita"
        WifiInfo: SSID: "Rumah Kita", BSSID: aa:bb:cc:dd:ee:ff, MAC: 02:00:00:00:00:00, Security type: 2, Supplicant state: COMPLETED, RSSI: -52, Link speed: 433Mbps, Tx Link speed: 433Mbps, Max Supported Tx Link speed: 866Mbps, Frequency: 5180MHz
    """.trimIndent()

    private val scan = """
        BSSID              Frequency      RSSI           Age(sec)     SSID                                 Flags
        aa:bb:cc:dd:ee:01   2437        -45(0:-45/1:-50)   1.2     Rumah Kita                        [WPA2-PSK-CCMP][RSN-PSK-CCMP][ESS]
        aa:bb:cc:dd:ee:02   5180        -60(0:-60/1:-62)   1.2     Rumah Kita                        [WPA2-PSK-CCMP][ESS]
        aa:bb:cc:dd:ee:03   2412        -81                  3.0     Kafe Terbuka                      [ESS]
        aa:bb:cc:dd:ee:04   5745        -70                  3.0     Kantor WPA3                       [RSN-SAE-CCMP][ESS]
        aa:bb:cc:dd:ee:05   2462        -90                  3.0                                       [ESS]
    """.trimIndent()

    @Test
    fun statusReadsTheLabelledFacts() {
        val s = WifiParse.parseStatus(status)
        assertEquals(true, s.enabled)
        assertEquals("Rumah Kita", s.ssid)
        assertEquals(-52, s.rssiDbm)
        assertEquals(433, s.linkMbps)
        assertEquals(5180, s.frequencyMhz)
    }

    @Test
    fun disabledStatus() {
        val s = WifiParse.parseStatus("Wifi is disabled")
        assertEquals(false, s.enabled)
        assertNull(s.ssid)
    }

    @Test
    fun scanKeepsTheStrongestPerNameAndSkipsHiddenOnes() {
        val list = WifiParse.parseScan(scan)
        assertEquals(listOf("Rumah Kita", "Kantor WPA3", "Kafe Terbuka").sorted(), list.map { it.ssid }.sorted())
        assertEquals(-45, list.first { it.ssid == "Rumah Kita" }.rssiDbm)
        assertTrue(list.first { it.ssid == "Rumah Kita" }.secured)
        assertFalse(list.first { it.ssid == "Kafe Terbuka" }.secured)
        assertTrue(list.first { it.ssid == "Kantor WPA3" }.wpa3)
        assertEquals("Rumah Kita", list.first().ssid)
    }

    @Test
    fun levels() {
        assertEquals(4, WifiParse.level(-40))
        assertEquals(2, WifiParse.level(-75))
        assertEquals(0, WifiParse.level(-95))
    }
}
