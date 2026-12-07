package app.novapill.android.sensor

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import app.novapill.android.overlay.FloatingKind

/**
 * Invisible helper for the floating camera and the microphone test. It asks for the camera or microphone permission
 * when it is missing and then starts [SensorService] while this activity is still on screen, which is the moment Android
 * allows a service to use those sensors. The window itself opens when the service reports that it is running.
 */
class SensorAccessActivity : ComponentActivity() {
    private lateinit var kind: FloatingKind
    private var wantsSound = false

    private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        proceed()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val requested = FloatingKind.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_KIND) }
        if (requested == null || !requested.usesSensors) {
            finish()
            return
        }
        kind = requested
        wantsSound = intent.getBooleanExtra(EXTRA_SOUND, false)
        // Recreated while the permission dialog is open: the pending launcher delivers its result to this instance.
        if (savedInstanceState != null) return
        val missing = ArrayList<String>()
        if (kind == FloatingKind.CAMERA && !SensorGate.granted(this, Manifest.permission.CAMERA)) missing += Manifest.permission.CAMERA
        val needsMic = kind == FloatingKind.MIC_TEST || wantsSound
        if (needsMic && !SensorGate.granted(this, Manifest.permission.RECORD_AUDIO)) missing += Manifest.permission.RECORD_AUDIO
        if (missing.isEmpty()) proceed() else permissionRequest.launch(missing.toTypedArray())
    }

    private fun proceed() {
        val cameraGranted = SensorGate.granted(this, Manifest.permission.CAMERA)
        val micGranted = SensorGate.granted(this, Manifest.permission.RECORD_AUDIO)
        when {
            kind == FloatingKind.CAMERA && !cameraGranted -> SensorGate.failed(kind, SensorDenial.CAMERA_PERMISSION)
            kind == FloatingKind.MIC_TEST && !micGranted -> SensorGate.failed(kind, SensorDenial.MIC_PERMISSION)
            else -> {
                val (camera, mic) = SensorGate.serviceTypes(this, kind)
                if (!SensorService.start(this, camera, mic)) SensorGate.failed(kind, SensorDenial.START_FAILED)
            }
        }
        finish()
    }

    companion object {
        internal const val EXTRA_KIND = "kind"
        internal const val EXTRA_SOUND = "sound"
    }
}
