package app.novapill.android

import android.app.Application
import android.content.Context
import app.novapill.android.data.BrowserPrefs
import app.novapill.android.data.NotesDb
import app.novapill.android.data.SettingsRepository
import app.novapill.android.lyrics.LyricsRepository
import app.novapill.android.media.MediaMonitor
import app.novapill.android.notif.AppBadgeTracker
import app.novapill.android.notif.NotificationHub
import app.novapill.android.overlay.AppDock
import app.novapill.android.overlay.EdgeHud
import app.novapill.android.overlay.FloatingManager
import app.novapill.android.record.RecorderHub
import app.novapill.android.shell.ShizukuShell
import app.novapill.android.system.FloatingCheck
import app.novapill.android.system.FreeformEngine
import app.novapill.android.system.GameBoostEngine
import app.novapill.android.system.GameMonitor
import app.novapill.android.system.GameSession
import app.novapill.android.system.JunkCleaner
import app.novapill.android.system.JunkScanner
import app.novapill.android.system.SystemControls
import app.novapill.android.system.SystemEvents
import app.novapill.android.system.SystemFlags
import app.novapill.android.system.UpdateEngine
import app.novapill.android.util.AppInfoCache
import app.novapill.android.util.BatteryMonitor
import app.novapill.android.util.CrashLog
import app.novapill.android.util.ClockTools
import app.novapill.android.util.DeviceStatusReader
import app.novapill.android.util.Diagnostics
import app.novapill.android.util.Flashlight
import app.novapill.android.util.ForegroundAppMonitor
import app.novapill.android.util.RecordIndicator
import app.novapill.android.util.VolumeController
import app.novapill.android.util.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

enum class ServiceStatus { STOPPED, RUNNING, FAILED }

/**
 * Tiny service locator. One instance per process, created in [NovaApp.onCreate] before any activity,
 * service or receiver runs. Components only hold references while they are started; everything that
 * registers callbacks has an explicit start()/stop() driven by the island service.
 */
object NovaGraph {
    private lateinit var app: Application

    val context: Context get() = app

    /** Background work (network, disk). */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Work that must touch the main thread (media callbacks, timers). */
    val mainScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var diagnostics: Diagnostics
        private set
    lateinit var crashLog: CrashLog
        private set
    lateinit var settings: SettingsRepository
        private set
    lateinit var http: OkHttpClient
        private set
    lateinit var appInfo: AppInfoCache
        private set
    lateinit var system: SystemFlags
        private set
    lateinit var notifications: NotificationHub
        private set
    lateinit var media: MediaMonitor
        private set
    lateinit var lyrics: LyricsRepository
        private set
    lateinit var flashlight: Flashlight
        private set
    lateinit var volume: VolumeController
        private set
    lateinit var battery: BatteryMonitor
        private set
    lateinit var weather: WeatherRepository
        private set
    lateinit var clocks: ClockTools
        private set
    lateinit var record: RecordIndicator
        private set
    lateinit var foreground: ForegroundAppMonitor
        private set
    lateinit var recorder: RecorderHub
        private set
    lateinit var floating: FloatingManager
        private set
    lateinit var edgeHud: EdgeHud
        private set
    lateinit var notes: NotesDb
        private set
    lateinit var browser: BrowserPrefs
        private set
    lateinit var deviceStatus: DeviceStatusReader
        private set

    /** The optional Shizuku link. Nothing in it runs until the island service starts it. */
    val shizuku: ShizukuShell by lazy { ShizukuShell(app, diagnostics) }

    /** Reads and changes volume, screen, radios and Do Not Disturb for the control sheets. Reads only while the Quick panel is open. */
    val controls: SystemControls by lazy { SystemControls(app, shizuku, mainScope, diagnostics) }

    /** Opens other apps in real floating windows (Shizuku) or asks Android the one public way. */
    val freeform: FreeformEngine by lazy { FreeformEngine(app, shizuku, appInfo, diagnostics) }

    /** The bubbles at the screen edge for apps that are open in floating windows. */
    internal val appDock: AppDock by lazy { AppDock(app, freeform, settings, badges, system, diagnostics) }

    /** The red counts for the bubbles: how many notifications each app has waiting. */
    val badges: AppBadgeTracker by lazy { AppBadgeTracker(app.packageName) }

    /** Reads what this phone says about floating windows and, when asked, tests them live with a small window. */
    val floatingCheck: FloatingCheck by lazy { FloatingCheck(app, shizuku, diagnostics) }

    /** The Game Boost meters (CPU, GPU, frame rate, temperature, memory). Runs only while something shows them. */
    val gameMonitor: GameMonitor by lazy { GameMonitor(app, shizuku, appScope, diagnostics) }

    /** What Game Boost changes on the phone, and how it is put back. */
    val gameBoost: GameBoostEngine by lazy { GameBoostEngine(app, shizuku, diagnostics) }

    /** Starts and ends Game Boost when a chosen game comes to the front. */
    val gameSession: GameSession by lazy {
        GameSession(app, settings, foreground, floating, gameMonitor, gameBoost, shizuku, mainScope, diagnostics)
    }

    /** Reads cache sizes and junk files. Never changes anything. */
    val junkScanner: JunkScanner by lazy { JunkScanner(app, appInfo, diagnostics) }

    /** The cleaner: looks for junk and clears it, for the Cleaner page and the Quick panel tile. */
    val junk: JunkCleaner by lazy { JunkCleaner(app, shizuku, junkScanner, appScope, diagnostics) }

    /** Announces charging, battery, sound-mode and Do Not Disturb changes through the pill while the island runs. */
    val systemEvents: SystemEvents by lazy { SystemEvents(app, notifications, diagnostics) }

    /** Looks for a newer release on GitHub, downloads it and hands it to Android's installer. Only talks to github.com. */
    val updates: UpdateEngine by lazy { UpdateEngine(app, http, appScope, diagnostics) }

    private val _serviceStatus = MutableStateFlow(ServiceStatus.STOPPED)
    val serviceStatus: StateFlow<ServiceStatus> = _serviceStatus.asStateFlow()
    private val _serviceError = MutableStateFlow<String?>(null)
    val serviceError: StateFlow<String?> = _serviceError.asStateFlow()

    fun setServiceStatus(status: ServiceStatus, error: String? = null) {
        _serviceStatus.value = status
        _serviceError.value = error
    }

    fun init(application: Application) {
        app = application
        diagnostics = Diagnostics()
        crashLog = CrashLog(java.io.File(application.filesDir, "crash.log"))
        http = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .followSslRedirects(false)
            .build()
        settings = SettingsRepository(application, appScope)
        appInfo = AppInfoCache(application)
        system = SystemFlags(application)
        notifications = NotificationHub(application, settings, appInfo, system)
        media = MediaMonitor(application, settings, appInfo, http, diagnostics)
        lyrics = LyricsRepository(application, settings, http, diagnostics, appScope)
        flashlight = Flashlight(application, diagnostics)
        volume = VolumeController(application)
        battery = BatteryMonitor(application)
        weather = WeatherRepository(application, settings, http, appScope, diagnostics)
        clocks = ClockTools(application, mainScope, diagnostics)
        record = RecordIndicator(application, settings, diagnostics)
        foreground = ForegroundAppMonitor(application, settings, system)
        recorder = RecorderHub(application, mainScope, diagnostics)
        floating = FloatingManager(application, diagnostics)
        edgeHud = EdgeHud(application, diagnostics)
        notes = NotesDb(application)
        browser = BrowserPrefs(application)
        deviceStatus = DeviceStatusReader(application, diagnostics)
    }
}
