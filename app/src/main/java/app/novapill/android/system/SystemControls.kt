package app.novapill.android.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.UiModeManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import app.novapill.android.core.ShellCommands
import app.novapill.android.core.ShellResult
import app.novapill.android.core.SvcTarget
import app.novapill.android.core.WifiParse
import app.novapill.android.perm.Permissions
import app.novapill.android.perm.ShizukuState
import app.novapill.android.shell.PermissionAsk
import app.novapill.android.shell.ShizukuShell
import app.novapill.android.util.Diagnostics
import app.novapill.android.util.IntentLauncher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Reads what Android says about volume, screen, radios and Do Not Disturb, and changes it when Android allows it.
 *
 * Three honest levels, from most to least direct:
 *  1. Android lets an app do it (volume, ringer, and brightness once "Modify system settings" is allowed).
 *  2. Android keeps it from apps (Wi-Fi, mobile data, airplane mode, Bluetooth, dark mode): with Shizuku ready the
 *     shell does it, and the sheet shows the result Android reports afterwards.
 *  3. Neither: Android's own page for that setting opens, and the sheet says so before it does.
 *
 * Nothing is assumed. After every change the state is read back from Android a few times, and a toggle only moves
 * when Android says it moved. The reading runs only while the Quick panel is open ([start] and [stop]).
 */
class SystemControls(
    context: Context,
    private val shell: ShizukuShell,
    private val scope: CoroutineScope,
    private val diagnostics: Diagnostics,
) {
    private val app: Context = context.applicationContext
    private val resolver = app.contentResolver
    private val audio: AudioManager? = app.getSystemService(AudioManager::class.java)
    private val wifi: WifiManager? = app.getSystemService(WifiManager::class.java)
    private val connectivity: ConnectivityManager? = app.getSystemService(ConnectivityManager::class.java)
    private val bluetooth: BluetoothAdapter? = app.getSystemService(BluetoothManager::class.java)?.adapter
    private val notifications: NotificationManager? = app.getSystemService(NotificationManager::class.java)
    private val uiMode: UiModeManager? = app.getSystemService(UiModeManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private val _state = MutableStateFlow(ControlState())
    val state: StateFlow<ControlState> = _state.asStateFlow()

    /** Called after an action sent the user to another screen, so the island can fold its panel away. */
    var onLeave: (() -> Unit)? = null

    private var running = false
    private var settleJob: Job? = null
    private var messageJob: Job? = null
    private var linkJob: Job? = null

    private val refreshRunnable = Runnable { refresh() }

    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            refreshSoon()
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            refreshSoon()
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            refreshSoon()
        }

        override fun onLost(network: Network) {
            refreshSoon()
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            refreshSoon()
        }
    }

    init {
        _state.value = read(_state.value)
    }

    // ---------------------------------------------------------------------------------------------
    // Lifetime
    // ---------------------------------------------------------------------------------------------

    fun start() {
        if (running) return
        running = true
        try {
            resolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
            resolver.registerContentObserver(Settings.Global.CONTENT_URI, true, observer)
        } catch (t: Throwable) {
            diagnostics.error("controls", t)
        }
        val filter = IntentFilter().apply {
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(VOLUME_CHANGED_ACTION)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
        }
        try {
            ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (t: Throwable) {
            diagnostics.error("controls", t)
        }
        try {
            connectivity?.registerDefaultNetworkCallback(networkCallback)
        } catch (t: Throwable) {
            diagnostics.error("controls", t)
        }
        linkJob = scope.launch { shell.state.collect { refresh() } }
        refresh()
    }

    fun stop() {
        if (!running) return
        running = false
        handler.removeCallbacks(refreshRunnable)
        settleJob?.cancel()
        linkJob?.cancel()
        try {
            resolver.unregisterContentObserver(observer)
        } catch (_: Throwable) {
            // already gone
        }
        try {
            app.unregisterReceiver(receiver)
        } catch (_: Throwable) {
            // already gone
        }
        try {
            connectivity?.unregisterNetworkCallback(networkCallback)
        } catch (_: Throwable) {
            // already gone
        }
    }

    /** A sheet just opened: read everything, and for Internet also what only the shell can tell (name, speed, networks). */
    fun sheetOpened(sheet: ControlSheet) {
        shell.refresh()
        refresh()
        if (sheet == ControlSheet.INTERNET && shell.ready()) {
            refreshWifiDetails()
            val now = _state.value
            if (now.wifiEnabled && now.wifiNetworks.isEmpty()) scanWifi()
        }
    }

    fun refresh() {
        _state.update { read(it) }
    }

    private fun refreshSoon() {
        handler.removeCallbacks(refreshRunnable)
        handler.postDelayed(refreshRunnable, 60L)
    }

    /** Radios and settings take a moment: read again a few times so the sheet shows what really happened. */
    private fun settle() {
        settleJob?.cancel()
        settleJob = scope.launch {
            for (wait in SETTLE_STEPS_MS) {
                delay(wait)
                refresh()
            }
        }
    }

    private fun say(text: String) {
        messageJob?.cancel()
        val seq = _state.updateAndSeq(text)
        messageJob = scope.launch {
            delay(3_400L)
            _state.update { if (it.messageSeq == seq) it.copy(message = null) else it }
        }
    }

    private fun MutableStateFlow<ControlState>.updateAndSeq(text: String): Int {
        var seq = 0
        update {
            seq = it.messageSeq + 1
            it.copy(message = text, messageSeq = seq)
        }
        return seq
    }

    // ---------------------------------------------------------------------------------------------
    // Reading
    // ---------------------------------------------------------------------------------------------

    /** A reading that fails halfway keeps the last known state: the sheets must never be the reason the island stops. */
    private fun read(old: ControlState): ControlState = try {
        readNow(old)
    } catch (t: Throwable) {
        diagnostics.error("controls", t)
        old
    }

    private fun readNow(old: ControlState): ControlState {
        val volumes = LinkedHashMap<VolumeStream, VolumeLevelOf>()
        audio?.let { am ->
            for (stream in VolumeStream.entries) {
                val type = streamType(stream)
                volumes[stream] = VolumeLevelOf(am.getStreamVolume(type), minVolume(am, type), am.getStreamMaxVolume(type))
            }
        }

        val wifiState = wifi?.wifiState ?: WifiManager.WIFI_STATE_UNKNOWN
        val wifiOn = wifiState == WifiManager.WIFI_STATE_ENABLED || wifiState == WifiManager.WIFI_STATE_ENABLING
        val wifiBusy = wifiState == WifiManager.WIFI_STATE_ENABLING || wifiState == WifiManager.WIFI_STATE_DISABLING
        val connected = wifiOn && !wifiBusy && isOnWifi()

        val btState = try {
            bluetooth?.state
        } catch (_: SecurityException) {
            null
        }
        val btOn = btState == BluetoothAdapter.STATE_ON || btState == BluetoothAdapter.STATE_TURNING_ON
        val btBusy = btState == BluetoothAdapter.STATE_TURNING_ON || btState == BluetoothAdapter.STATE_TURNING_OFF
        val canList = canConnectBluetooth()
        val devices = if (btState == BluetoothAdapter.STATE_ON && canList) bondedDevices() else emptyList()

        val dndAccess = try {
            notifications?.isNotificationPolicyAccessGranted == true
        } catch (_: Exception) {
            false
        }
        val focus = try {
            ControlLogic.focusFromFilter(notifications?.currentInterruptionFilter ?: 1)
        } catch (_: Exception) {
            FocusMode.OFF
        }

        return old.copy(
            volumes = volumes,
            ringer = audio?.let { ControlLogic.ringerFromAudio(it.ringerMode) } ?: RingerMode.NORMAL,
            brightness = systemInt(Settings.System.SCREEN_BRIGHTNESS, old.brightness).coerceIn(ControlLogic.BRIGHTNESS_MIN, ControlLogic.BRIGHTNESS_MAX),
            autoBrightness = systemInt(Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
            screenTimeoutMs = systemInt(Settings.System.SCREEN_OFF_TIMEOUT, old.screenTimeoutMs),
            autoRotate = systemInt(Settings.System.ACCELEROMETER_ROTATION, 1) == 1,
            canWriteSettings = canWrite(),
            nightMode = uiMode?.let { ControlLogic.nightFromUiMode(it.nightMode) },

            wifiEnabled = wifiOn,
            wifiBusy = wifiBusy,
            wifiConnected = connected,
            wifiSsid = if (connected) (readableSsid() ?: old.wifiSsid) else null,
            wifiRssiDbm = if (connected) (currentRssi() ?: old.wifiRssiDbm) else null,
            wifiLinkMbps = if (connected) old.wifiLinkMbps else null,
            wifiFrequencyMhz = if (connected) old.wifiFrequencyMhz else null,
            wifiNetworks = if (wifiOn) old.wifiNetworks else emptyList(),
            mobileData = mobileDataSetting(),
            airplane = systemGlobalInt(Settings.Global.AIRPLANE_MODE_ON, 0) == 1,

            bluetoothEnabled = btOn,
            bluetoothBusy = btBusy,
            bluetoothDevices = devices,
            bluetoothCanList = canList,

            focus = focus,
            dndAccess = dndAccess,
            link = shell.link(),
        )
    }

    private fun streamType(stream: VolumeStream): Int = when (stream) {
        VolumeStream.MEDIA -> AudioManager.STREAM_MUSIC
        VolumeStream.RING -> AudioManager.STREAM_RING
        VolumeStream.ALARM -> AudioManager.STREAM_ALARM
        VolumeStream.NOTIFICATION -> AudioManager.STREAM_NOTIFICATION
    }

    private fun minVolume(am: AudioManager, type: Int): Int =
        if (Build.VERSION.SDK_INT >= 28) am.getStreamMinVolume(type) else 0

    private fun systemInt(name: String, fallback: Int): Int = try {
        Settings.System.getInt(resolver, name, fallback)
    } catch (_: Exception) {
        fallback
    }

    private fun systemGlobalInt(name: String, fallback: Int): Int = try {
        Settings.Global.getInt(resolver, name, fallback)
    } catch (_: Exception) {
        fallback
    }

    private fun mobileDataSetting(): Boolean? = when (systemGlobalInt("mobile_data", -1)) {
        1 -> true
        0 -> false
        else -> null
    }

    private fun canWrite(): Boolean = try {
        Settings.System.canWrite(app)
    } catch (_: Exception) {
        false
    }

    private fun isOnWifi(): Boolean = try {
        val cm = connectivity
        val caps = if (cm == null) null else cm.getNetworkCapabilities(cm.activeNetwork)
        caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    } catch (_: Exception) {
        false
    }

    /** Signal strength is not private, so Android gives it to every app; the network's name is, and may be missing. */
    @Suppress("DEPRECATION")
    private fun currentRssi(): Int? = try {
        val rssi = wifi?.connectionInfo?.rssi
        if (rssi != null && rssi in -126..-1) rssi else null
    } catch (_: Exception) {
        null
    }

    @Suppress("DEPRECATION")
    private fun readableSsid(): String? = try {
        val raw = wifi?.connectionInfo?.ssid
        raw?.removeSurrounding("\"")?.takeIf { it.isNotEmpty() && it != "<unknown ssid>" }
    } catch (_: Exception) {
        null
    }

    private fun canConnectBluetooth(): Boolean =
        if (Build.VERSION.SDK_INT >= 31) {
            ContextCompat.checkSelfPermission(app, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    @SuppressLint("MissingPermission")
    private fun bondedDevices(): List<BluetoothDeviceInfo> = try {
        val live = connectedAudioNames()
        bluetooth?.bondedDevices.orEmpty().map { device ->
            val name = device.name?.takeIf { it.isNotBlank() } ?: "Unnamed device"
            val audioClass = device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
            // Android reports live links for audio only; for anything else "connected" is simply not known.
            val connected = when {
                name in live -> true
                audioClass -> false
                else -> null
            }
            BluetoothDeviceInfo(name, connected)
        }.sortedWith(compareByDescending<BluetoothDeviceInfo> { it.connected == true }.thenBy { it.name.lowercase() })
    } catch (_: SecurityException) {
        emptyList()
    }

    private fun connectedAudioNames(): Set<String> {
        val am = audio ?: return emptySet()
        return try {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .filter { isBluetoothOutput(it.type) }
                .mapNotNull { it.productName?.toString() }
                .toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun isBluetoothOutput(type: Int): Boolean = when {
        type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> true
        Build.VERSION.SDK_INT >= 28 && type == AudioDeviceInfo.TYPE_HEARING_AID -> true
        Build.VERSION.SDK_INT >= 31 && type == AudioDeviceInfo.TYPE_BLE_HEADSET -> true
        else -> false
    }

    // ---------------------------------------------------------------------------------------------
    // Doing
    // ---------------------------------------------------------------------------------------------

    /** Does what a sheet asked. Returns true when it sent the user to another screen, so the panel folds away. */
    fun perform(action: ControlAction): Boolean {
        when (action) {
            is ControlAction.SetVolume -> setVolume(action.stream, action.fraction)
            is ControlAction.SetRinger -> setRinger(action.mode)
            is ControlAction.SetBrightness -> setBrightness(action.fraction)
            is ControlAction.SetAutoBrightness -> setAutoBrightness(action.on)
            is ControlAction.SetScreenTimeout -> writeSystem(Settings.System.SCREEN_OFF_TIMEOUT, action.ms, "the screen timeout")
            is ControlAction.SetAutoRotate -> writeSystem(Settings.System.ACCELEROMETER_ROTATION, if (action.on) 1 else 0, "auto-rotate")
            is ControlAction.SetNightMode -> return setNightMode(action.mode)
            is ControlAction.SetWifi -> return setWifi(action.on)
            ControlAction.ScanWifi -> scanWifi()
            is ControlAction.ConnectWifi -> return connectWifi(action)
            is ControlAction.SetMobileData -> return setMobileData(action.on)
            is ControlAction.SetAirplane -> return setAirplane(action.on)
            is ControlAction.SetBluetooth -> return setBluetooth(action.on)
            is ControlAction.SetFocus -> return setFocus(action.mode)
            is ControlAction.OpenSystem -> return openPanel(action.panel)
            is ControlAction.Allow -> return allow(action.access)
            ControlAction.SetUpShell -> return setUpShell()
        }
        return false
    }

    private fun setVolume(stream: VolumeStream, fraction: Float) {
        val am = audio ?: return
        val type = streamType(stream)
        val target = ControlLogic.volumeIndex(fraction, minVolume(am, type), am.getStreamMaxVolume(type))
        if (am.getStreamVolume(type) == target) return
        try {
            am.setStreamVolume(type, target, 0)
        } catch (_: SecurityException) {
            say("Do Not Disturb is holding this volume")
        }
        refresh()
    }

    private fun setRinger(mode: RingerMode) {
        val am = audio ?: return
        val wanted = ControlLogic.audioRinger(mode)
        try {
            am.ringerMode = wanted
            refresh()
            return
        } catch (_: SecurityException) {
            // Android wants Do Not Disturb access for silent and vibrate.
        }
        if (shell.ready()) {
            val grant = ShellCommands.allowDndAccess(app.packageName)
            scope.launch {
                val granted = grant?.let { shell.exec(it) }
                try {
                    if (granted?.ok == true) am.ringerMode = wanted else say(granted?.reason ?: "Android refused the change")
                } catch (_: SecurityException) {
                    say("Android refused the change")
                }
                refresh()
            }
        } else {
            say("Silent and vibrate need Do Not Disturb access")
        }
    }

    private fun setBrightness(fraction: Float) {
        if (!canWrite()) {
            say("Allow changing the brightness first")
            return
        }
        val level = ControlLogic.brightnessLevel(fraction)
        val now = _state.value
        if (level == now.brightness && !now.autoBrightness) return
        try {
            if (now.autoBrightness) {
                Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            }
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, level)
            _state.update { it.copy(brightness = level, autoBrightness = false) }
        } catch (e: RuntimeException) {
            diagnostics.error("controls", e)
            say("Android refused the brightness change")
        }
    }

    private fun setAutoBrightness(on: Boolean) {
        if (!canWrite()) {
            say("Allow changing the brightness first")
            return
        }
        val mode = if (on) Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC else Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        try {
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, mode)
            _state.update { it.copy(autoBrightness = on) }
        } catch (e: RuntimeException) {
            diagnostics.error("controls", e)
            say("Android refused the change")
        }
    }

    private fun writeSystem(name: String, value: Int, what: String) {
        if (!canWrite()) {
            say("Allow changing $what first")
            return
        }
        try {
            Settings.System.putInt(resolver, name, value)
        } catch (e: RuntimeException) {
            diagnostics.error("controls", e)
            say("Android refused the change")
            return
        }
        refresh()
    }

    private fun setNightMode(mode: NightMode): Boolean =
        viaShell("Dark mode", SystemPanel.DISPLAY, listOfNotNull(ShellCommands.nightMode(ControlLogic.nightArg(mode))))

    private fun setWifi(on: Boolean): Boolean = viaShell(
        "Wi-Fi",
        SystemPanel.WIFI,
        listOf(ShellCommands.svc(SvcTarget.WIFI, on)),
        listOf(ShellCommands.wifiEnabled(on)),
    )

    private fun setMobileData(on: Boolean): Boolean =
        viaShell("Mobile data", SystemPanel.DATA, listOf(ShellCommands.svc(SvcTarget.DATA, on)))

    private fun setAirplane(on: Boolean): Boolean = viaShell(
        "Airplane mode",
        SystemPanel.AIRPLANE,
        listOf(ShellCommands.airplane(on)),
        ShellCommands.airplaneLegacy(on),
    )

    private fun setBluetooth(on: Boolean): Boolean = viaShell(
        "Bluetooth",
        SystemPanel.BLUETOOTH,
        listOf(ShellCommands.svc(SvcTarget.BLUETOOTH, on)),
        listOf(ShellCommands.bluetoothManager(on)),
    )

    private fun setFocus(mode: FocusMode): Boolean {
        val nm = notifications
        val granted = try {
            nm?.isNotificationPolicyAccessGranted == true
        } catch (_: Exception) {
            false
        }
        if (nm != null && granted) {
            try {
                nm.setInterruptionFilter(ControlLogic.filterOf(mode))
                settle()
                return false
            } catch (_: SecurityException) {
                // fall through to the shell
            }
        }
        val command = ShellCommands.setDnd(ControlLogic.dndArg(mode))
        if (command != null && shell.ready()) {
            scope.launch {
                val r = shell.exec(command)
                if (!r.ok) say("Focus: ${r.reason}")
                settle()
            }
            return false
        }
        say("Allow Do Not Disturb access to switch Focus here")
        return false
    }

    /**
     * Runs [primary] (then [backup] if that failed) through Shizuku. Without Shizuku, Android's own page for [panel]
     * opens instead. Returns true when that page opened.
     */
    private fun viaShell(label: String, panel: SystemPanel, primary: List<String>, backup: List<String> = emptyList()): Boolean {
        if (primary.isEmpty() || !shell.ready()) return openPanel(panel)
        scope.launch {
            var result = runAll(primary)
            if (!result.ok && backup.isNotEmpty()) result = runAll(backup)
            if (!result.ok) say("$label: ${result.reason}")
            settle()
        }
        return false
    }

    private suspend fun runAll(commands: List<String>): ShellResult {
        var last = ShellResult(0, "", "")
        for (command in commands) {
            last = shell.exec(command)
            if (!last.ok) return last
        }
        return last
    }

    // ---- Wi-Fi details that only the shell can read ----

    private fun scanWifi() {
        if (!shell.ready()) {
            say("Listing networks needs Shizuku")
            return
        }
        _state.update { it.copy(wifiScanning = true) }
        scope.launch {
            val r = shell.exec(ShellCommands.wifiScan(), 10_000L)
            val found = if (r.ok) WifiParse.parseScan(r.out) else emptyList()
            _state.update { it.copy(wifiScanning = false, wifiNetworks = found) }
            if (!r.ok) say("Wi-Fi scan: ${r.reason}")
        }
    }

    private fun refreshWifiDetails() {
        scope.launch {
            val r = shell.exec(ShellCommands.wifiStatus())
            if (!r.ok) return@launch
            val status = WifiParse.parseStatus(r.out)
            _state.update { cur ->
                if (!cur.wifiConnected) {
                    cur
                } else {
                    cur.copy(
                        wifiSsid = status.ssid ?: cur.wifiSsid,
                        wifiRssiDbm = status.rssiDbm ?: cur.wifiRssiDbm,
                        wifiLinkMbps = status.linkMbps,
                        wifiFrequencyMhz = status.frequencyMhz,
                    )
                }
            }
        }
    }

    private fun connectWifi(action: ControlAction.ConnectWifi): Boolean {
        if (!shell.ready()) return openPanel(SystemPanel.WIFI)
        val command = ShellCommands.wifiConnect(action.ssid, action.password, action.wpa3)
        if (command == null) {
            say("That network name or password cannot be used here")
            return false
        }
        scope.launch {
            val r = shell.exec(command, 15_000L)
            say(if (r.ok) "Joining ${action.ssid}" else "Wi-Fi: ${r.reason}")
            settle()
            delay(2_500L)
            refreshWifiDetails()
        }
        return false
    }

    // ---- Android's own pages, and the accesses the user gives ----

    private fun openPanel(panel: SystemPanel): Boolean {
        val intent = when (panel) {
            SystemPanel.WIFI ->
                if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_WIFI) else Intent(Settings.ACTION_WIFI_SETTINGS)
            SystemPanel.BLUETOOTH -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            SystemPanel.DATA ->
                if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) else Intent(Settings.ACTION_WIRELESS_SETTINGS)
            SystemPanel.AIRPLANE -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            SystemPanel.DISPLAY -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            SystemPanel.SOUND -> Intent(Settings.ACTION_SOUND_SETTINGS)
        }
        return startPage(intent)
    }

    private fun startPage(intent: Intent): Boolean {
        val opened = IntentLauncher.start(app, intent)
        if (opened) onLeave?.invoke() else say("Android has no page for this")
        return opened
    }

    private fun accessIntent(access: SystemAccess): Intent = when (access) {
        SystemAccess.WRITE_SETTINGS ->
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${app.packageName}"))
        SystemAccess.DO_NOT_DISTURB -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        SystemAccess.BLUETOOTH -> Permissions.appDetailsIntent(app)
    }

    private fun allow(access: SystemAccess): Boolean {
        if (shell.ready()) {
            val pkg = app.packageName
            val command = when (access) {
                SystemAccess.WRITE_SETTINGS -> ShellCommands.appOps(pkg, "WRITE_SETTINGS", true)
                SystemAccess.DO_NOT_DISTURB -> ShellCommands.allowDndAccess(pkg)
                SystemAccess.BLUETOOTH ->
                    if (Build.VERSION.SDK_INT >= 31) ShellCommands.grantPermission(pkg, Manifest.permission.BLUETOOTH_CONNECT) else null
            }
            if (command != null) {
                scope.launch {
                    val r = shell.exec(command)
                    if (r.ok) {
                        refresh()
                    } else {
                        say(r.reason ?: "Android refused it")
                        startPage(accessIntent(access))
                    }
                }
                return false
            }
        }
        return startPage(accessIntent(access))
    }

    private fun setUpShell(): Boolean {
        shell.refresh()
        return when (shell.state.value) {
            ShizukuState.NOT_INSTALLED -> startPage(Intent(Intent.ACTION_VIEW, Uri.parse(SHIZUKU_PAGE)))
            ShizukuState.NOT_RUNNING -> openShizukuApp("Open the Shizuku app and start it")
            ShizukuState.PERMISSION_NEEDED -> when (shell.requestPermission()) {
                PermissionAsk.ASKED -> {
                    onLeave?.invoke()
                    true
                }
                PermissionAsk.DENIED_BEFORE -> openShizukuApp("Allow NOVA PILL in the Shizuku app")
                PermissionAsk.FAILED -> {
                    say("Shizuku did not answer. Try starting it again")
                    false
                }
            }
            ShizukuState.READY -> {
                refresh()
                false
            }
        }
    }

    private fun openShizukuApp(hint: String): Boolean {
        val intent = app.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        if (intent == null) {
            say(hint)
            return false
        }
        say(hint)
        return startPage(intent)
    }

    private companion object {
        const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val SHIZUKU_PAGE = "https://shizuku.rikka.app/download/"
        val SETTLE_STEPS_MS = longArrayOf(250L, 350L, 600L, 900L, 1_500L)
    }
}
