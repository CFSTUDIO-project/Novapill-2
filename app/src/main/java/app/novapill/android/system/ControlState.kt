package app.novapill.android.system

import app.novapill.android.core.WifiNetwork

/** The sheets of the More page that replace Android's own panels. */
enum class ControlSheet(val title: String) {
    VOLUME("Volume"),
    DISPLAY("Display"),
    INTERNET("Internet"),
    BLUETOOTH("Bluetooth"),
    FOCUS("Focus"),
}

enum class VolumeStream(val label: String) { MEDIA("Media"), RING("Ring"), ALARM("Alarm"), NOTIFICATION("Notifications") }

enum class RingerMode { NORMAL, VIBRATE, SILENT }

/** Do Not Disturb filters, in the words people use for them. */
enum class FocusMode(val label: String, val detail: String) {
    OFF("Off", "Every sound and notification comes through"),
    PRIORITY("Priority only", "Only what your Android priority rules allow"),
    ALARMS("Alarms only", "Alarms ring, everything else stays quiet"),
    TOTAL("Total silence", "Nothing makes a sound, alarms included"),
}

enum class NightMode { LIGHT, DARK, AUTO }

/** Android's own pages, for the things an app may not switch by itself. */
enum class SystemPanel { WIFI, BLUETOOTH, DATA, AIRPLANE, DISPLAY, SOUND }

/** Special accesses that only the user grants in Android, or Shizuku in one step. */
enum class SystemAccess { WRITE_SETTINGS, DO_NOT_DISTURB, BLUETOOTH }

/** How far the optional Shizuku link has come, in the steps the sheets talk about. */
enum class ShellLink { MISSING, STOPPED, NEEDS_PERMISSION, READY }

data class VolumeLevelOf(val index: Int, val min: Int, val max: Int) {
    val fraction: Float get() = if (max <= min) 0f else ((index - min).toFloat() / (max - min)).coerceIn(0f, 1f)
}

/** [connected] is null when Android cannot say (a keyboard or a watch, for example). */
data class BluetoothDeviceInfo(val name: String, val connected: Boolean?)

/**
 * Everything the control sheets show, as one immutable snapshot of what Android reports right now. A value that
 * cannot be read stays null; the sheets then say so instead of guessing.
 */
data class ControlState(
    val volumes: Map<VolumeStream, VolumeLevelOf> = emptyMap(),
    val ringer: RingerMode = RingerMode.NORMAL,
    /** 1..255 like Android's own setting. */
    val brightness: Int = 128,
    val autoBrightness: Boolean = false,
    val screenTimeoutMs: Int = 30_000,
    val autoRotate: Boolean = true,
    val canWriteSettings: Boolean = false,
    val nightMode: NightMode? = null,

    val wifiEnabled: Boolean = false,
    /** Android is still switching Wi-Fi on or off. */
    val wifiBusy: Boolean = false,
    val wifiConnected: Boolean = false,
    val wifiSsid: String? = null,
    val wifiRssiDbm: Int? = null,
    val wifiLinkMbps: Int? = null,
    val wifiFrequencyMhz: Int? = null,
    val wifiNetworks: List<WifiNetwork> = emptyList(),
    val wifiScanning: Boolean = false,
    val mobileData: Boolean? = null,
    val airplane: Boolean = false,

    val bluetoothEnabled: Boolean = false,
    val bluetoothBusy: Boolean = false,
    val bluetoothDevices: List<BluetoothDeviceInfo> = emptyList(),
    /** Android lets the app list paired devices (Nearby devices access on Android 12 and newer). */
    val bluetoothCanList: Boolean = false,

    val focus: FocusMode = FocusMode.OFF,
    val dndAccess: Boolean = false,

    val link: ShellLink = ShellLink.MISSING,
    /** A short line about the last thing that could not be done, or null. */
    val message: String? = null,
    /** Changes with every message, so the same words twice still show twice. */
    val messageSeq: Int = 0,
) {
    /** Shizuku is ready, so radios and system settings can be switched from here. */
    val shell: Boolean get() = link == ShellLink.READY

    fun volume(stream: VolumeStream): VolumeLevelOf = volumes[stream] ?: VolumeLevelOf(0, 0, 1)
}

/** Everything a control sheet can ask for. [SystemControls] does the work and publishes the new [ControlState]. */
sealed interface ControlAction {
    data class SetVolume(val stream: VolumeStream, val fraction: Float) : ControlAction
    data class SetRinger(val mode: RingerMode) : ControlAction
    data class SetBrightness(val fraction: Float) : ControlAction
    data class SetAutoBrightness(val on: Boolean) : ControlAction
    data class SetScreenTimeout(val ms: Int) : ControlAction
    data class SetAutoRotate(val on: Boolean) : ControlAction
    data class SetNightMode(val mode: NightMode) : ControlAction
    data class SetWifi(val on: Boolean) : ControlAction
    data object ScanWifi : ControlAction
    data class ConnectWifi(val ssid: String, val password: String?, val wpa3: Boolean) : ControlAction
    data class SetMobileData(val on: Boolean) : ControlAction
    data class SetAirplane(val on: Boolean) : ControlAction
    data class SetBluetooth(val on: Boolean) : ControlAction
    data class SetFocus(val mode: FocusMode) : ControlAction
    data class OpenSystem(val panel: SystemPanel) : ControlAction

    /** Asks for one special access: Shizuku grants it in one step, otherwise Android's own page opens. */
    data class Allow(val access: SystemAccess) : ControlAction

    /** The next step of getting Shizuku ready: download it, start it, or allow NOVA PILL in it. */
    data object SetUpShell : ControlAction
}
