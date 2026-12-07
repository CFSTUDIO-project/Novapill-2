package app.novapill.android.sensor

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import app.novapill.android.NovaGraph
import app.novapill.android.overlay.FloatingKind
import app.novapill.android.settings.NovaSettings
import app.novapill.android.util.IntentLauncher

/** Why a window that needs the camera or the microphone could not be opened. */
enum class SensorDenial { CAMERA_PERMISSION, MIC_PERMISSION, START_FAILED }

/** What a window kind asks of the hardware. The microphone is optional for the camera (video sound) and required for the test. */
internal data class SensorNeeds(val camera: Boolean, val mic: Boolean, val micRequired: Boolean)

/**
 * The door between a floating window and the camera or the microphone. Opening such a window is a small
 * conversation: check the permission, ask for it in a transparent activity if needed, start [SensorService] from that
 * visible activity (Android's rule for background use), and only then open the window. Closing the last such window
 * stops the service again. Everything here runs on the main thread.
 */
object SensorGate {
    private class Request(val kind: FloatingKind, val onReady: () -> Unit, val onDenied: (SensorDenial) -> Unit)

    private val requests = ArrayList<Request>()
    private val holders = LinkedHashSet<FloatingKind>()
    private var serviceRunning = false
    private var serviceCamera = false
    private var serviceMic = false

    internal fun needs(kind: FloatingKind, settings: NovaSettings): SensorNeeds = when (kind) {
        FloatingKind.CAMERA -> SensorNeeds(camera = true, mic = settings.camVideoSound, micRequired = false)
        FloatingKind.MIC_TEST -> SensorNeeds(camera = false, mic = true, micRequired = true)
        else -> SensorNeeds(camera = false, mic = false, micRequired = false)
    }

    fun granted(context: Context, permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /**
     * Gets the camera or the microphone ready for [kind]. [onReady] runs once the permission is held and the service
     * is running with the right types; [onDenied] says why that did not work.
     */
    fun prepare(context: Context, kind: FloatingKind, settings: NovaSettings, onReady: () -> Unit, onDenied: (SensorDenial) -> Unit) {
        val needs = needs(kind, settings)
        val cameraOk = !needs.camera || granted(context, Manifest.permission.CAMERA)
        val micGranted = granted(context, Manifest.permission.RECORD_AUDIO)
        val micOk = !needs.micRequired || micGranted
        val covered = serviceRunning &&
            (!needs.camera || serviceCamera) &&
            (!needs.mic || serviceMic || (!needs.micRequired && !micGranted))
        if (cameraOk && micOk && covered) {
            onReady()
            return
        }
        requests.removeAll { it.kind == kind }
        requests += Request(kind, onReady, onDenied)
        val intent = Intent(context, SensorAccessActivity::class.java)
            .putExtra(SensorAccessActivity.EXTRA_KIND, kind.name)
            .putExtra(SensorAccessActivity.EXTRA_SOUND, needs.mic && !needs.micRequired)
        if (!IntentLauncher.start(context, intent)) {
            requests.removeAll { it.kind == kind }
            onDenied(SensorDenial.START_FAILED)
        }
    }

    /** Which hardware the service has to hold for the open windows plus [extra]: camera, microphone. */
    internal fun serviceTypes(context: Context, extra: FloatingKind?): Pair<Boolean, Boolean> {
        val kinds = HashSet<FloatingKind>(holders)
        if (extra != null) kinds += extra
        val sound = NovaGraph.settings.settings.value.camVideoSound
        val camera = granted(context, Manifest.permission.CAMERA) && FloatingKind.CAMERA in kinds
        val mic = granted(context, Manifest.permission.RECORD_AUDIO) &&
            (FloatingKind.MIC_TEST in kinds || (FloatingKind.CAMERA in kinds && sound))
        return camera to mic
    }

    /** The activity could not get what [kind] needs. */
    internal fun failed(kind: FloatingKind, denial: SensorDenial) {
        val mine = requests.filter { it.kind == kind }
        requests.removeAll(mine.toSet())
        for (request in mine) request.onDenied(denial)
    }

    /** The service is in the foreground with these types: every waiting window may open now. */
    internal fun serviceStarted(camera: Boolean, mic: Boolean) {
        serviceRunning = true
        serviceCamera = camera
        serviceMic = mic
        val waiting = requests.toList()
        requests.clear()
        val settings = NovaGraph.settings.settings.value
        for (request in waiting) {
            val needs = needs(request.kind, settings)
            val satisfied = (!needs.camera || camera) && (!needs.micRequired || mic)
            if (satisfied) request.onReady() else request.onDenied(SensorDenial.START_FAILED)
        }
    }

    /** The service could not enter the foreground. */
    internal fun startFailed() {
        val waiting = requests.toList()
        requests.clear()
        for (request in waiting) request.onDenied(SensorDenial.START_FAILED)
    }

    internal fun serviceStopped() {
        serviceRunning = false
        serviceCamera = false
        serviceMic = false
    }

    /** A window that uses the camera or the microphone opened. */
    fun acquire(kind: FloatingKind) {
        holders += kind
    }

    /** That window closed. The service goes away with the last one. */
    fun release(context: Context, kind: FloatingKind) {
        holders -= kind
        if (holders.isEmpty()) SensorService.stop(context)
    }

    /** The Close button of the notification: close every window that uses the camera or the microphone. */
    internal fun closeSensorWindows() {
        for (kind in holders.toList()) NovaGraph.floating.close(kind)
    }
}
