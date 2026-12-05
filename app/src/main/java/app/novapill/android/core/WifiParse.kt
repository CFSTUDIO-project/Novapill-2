package app.novapill.android.core

/** A Wi-Fi network seen in a scan. */
data class WifiNetwork(
    val ssid: String,
    val rssiDbm: Int,
    val frequencyMhz: Int,
    val secured: Boolean,
    /** WPA3 (SAE) networks are joined with a different security type than WPA2 ones. */
    val wpa3: Boolean,
) {
    /** 0..4 bars. */
    val level: Int get() = WifiParse.level(rssiDbm)
    val is5Ghz: Boolean get() = frequencyMhz >= 4900
}

/** What `cmd wifi status` says. Null fields were not in the answer. */
data class WifiStatus(
    val enabled: Boolean?,
    val ssid: String?,
    val rssiDbm: Int?,
    val linkMbps: Int?,
    val frequencyMhz: Int?,
)

/**
 * Reads the text output of `cmd wifi status` and `cmd wifi list-scan-results`. Their layout changes a little between
 * Android versions, so the parsers look for labelled facts and never trust a column position.
 */
object WifiParse {
    private val ENABLED = Regex("Wifi is (enabled|disabled)", RegexOption.IGNORE_CASE)
    private val CONNECTED_TO = Regex("connected to \"([^\"]*)\"", RegexOption.IGNORE_CASE)
    private val INFO_SSID = Regex("SSID: \"([^\"]*)\"")
    private val RSSI = Regex("RSSI: (-?\\d+)")
    private val LINK = Regex("(?<!Tx )(?<!Rx )Link speed: (\\d+)")
    private val FREQ = Regex("Frequency: (\\d+)")
    private val ROW = Regex("^\\s*([0-9a-fA-F]{2}(?::[0-9a-fA-F]{2}){5})\\s+(\\d{4,5})\\s+(-?\\d+)\\S*\\s+(?:[\\d.]+\\s+)?(.*?)\\s*((?:\\[[^\\]]*\\])*)\\s*$")

    fun parseStatus(text: String): WifiStatus {
        val enabled = ENABLED.find(text)?.groupValues?.get(1)?.lowercase()?.let { it == "enabled" }
        val ssid = (INFO_SSID.find(text) ?: CONNECTED_TO.find(text))?.groupValues?.get(1)?.takeIf { it.isNotEmpty() && it != "<unknown ssid>" }
        return WifiStatus(
            enabled = enabled,
            ssid = ssid,
            rssiDbm = RSSI.find(text)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in -127..0 },
            linkMbps = LINK.find(text)?.groupValues?.get(1)?.toIntOrNull(),
            frequencyMhz = FREQ.find(text)?.groupValues?.get(1)?.toIntOrNull(),
        )
    }

    /** One entry per network name (the strongest signal), strongest first. Hidden names are left out. */
    fun parseScan(text: String): List<WifiNetwork> {
        val best = LinkedHashMap<String, WifiNetwork>()
        for (line in text.lineSequence()) {
            val m = ROW.find(line) ?: continue
            val freq = m.groupValues[2].toIntOrNull() ?: continue
            val rssi = m.groupValues[3].toIntOrNull() ?: continue
            val ssid = m.groupValues[4].trim()
            if (ssid.isEmpty()) continue
            val flags = m.groupValues[5]
            val wpa3 = flags.contains("SAE")
            val secured = wpa3 || flags.contains("WPA") || flags.contains("WEP") || flags.contains("RSN") || flags.contains("PSK")
            val entry = WifiNetwork(ssid, rssi, freq, secured, wpa3)
            val old = best[ssid]
            if (old == null || entry.rssiDbm > old.rssiDbm) best[ssid] = entry
        }
        return best.values.sortedByDescending { it.rssiDbm }
    }

    /** Four bars from the usual thresholds. */
    fun level(rssiDbm: Int): Int = when {
        rssiDbm >= -55 -> 4
        rssiDbm >= -67 -> 3
        rssiDbm >= -78 -> 2
        rssiDbm >= -88 -> 1
        else -> 0
    }
}
