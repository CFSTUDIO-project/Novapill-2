package app.novapill.android.sensor

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.novapill.android.MainActivity
import app.novapill.android.NovaGraph
import app.novapill.android.R
import app.novapill.android.service.NotificationChannels

/**
 * Keeps the camera and the microphone available to the floating camera and the microphone test.
 *
 * Android only lets an app use the camera or the microphone while the person can see it or while a foreground
 * service of that type is running. NOVA PILL's windows are overlays, so this service is what makes them work after the
 * person switches to another app. It is started from [SensorAccessActivity] (a visible screen) and stopped when the
 * last window that needs it closes. The notification names what is on and has a Close button.
 */
class SensorService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == ACTION_STOP) {
            // A stop request, or a restart after the process died: no window is open any more.
            if (intent != null) SensorGate.closeSensorWindows()
            leave()
            return START_NOT_STICKY
        }
        val camera = intent.getBooleanExtra(EXTRA_CAMERA, false)
        val mic = intent.getBooleanExtra(EXTRA_MIC, false)
        if (!enterForeground(camera, mic)) {
            SensorGate.startFailed()
            leave()
            return START_NOT_STICKY
        }
        SensorGate.serviceStarted(camera, mic)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        SensorGate.serviceStopped()
        super.onDestroy()
    }

    private fun enterForeground(camera: Boolean, mic: Boolean): Boolean {
        val notification = buildNotification(camera, mic)
        return try {
            if (Build.VERSION.SDK_INT >= 30) {
                var type = 0
                if (camera) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                if (mic) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                if (type == 0) return false
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: SecurityException) {
            NovaGraph.diagnostics.error("sensors", e)
            false
        } catch (e: IllegalStateException) {
            NovaGraph.diagnostics.error("sensors", e)
            false
        }
    }

    private fun buildNotification(camera: Boolean, mic: Boolean): Notification {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val close = PendingIntent.getService(this, 11, Intent(this, SensorService::class.java).setAction(ACTION_STOP), flags)
        val open = PendingIntent.getActivity(
            this,
            12,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            flags,
        )
        val text = when {
            camera && mic -> R.string.sensor_notification_both
            camera -> R.string.sensor_notification_camera
            else -> R.string.sensor_notification_mic
        }
        return NotificationCompat.Builder(this, NotificationChannels.SENSORS)
            .setSmallIcon(R.drawable.ic_stat_nova)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(open)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, getString(R.string.sensor_close), close)
            .build()
    }

    private fun leave() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val ACTION_STOP = "app.novapill.android.sensor.STOP"
        private const val EXTRA_CAMERA = "camera"
        private const val EXTRA_MIC = "mic"
        private const val NOTIFICATION_ID = 4108

        /** Starts (or widens) the service. Call it from a visible activity. False when Android refuses. */
        fun start(context: Context, camera: Boolean, mic: Boolean): Boolean {
            NotificationChannels.ensure(context)
            val intent = Intent(context, SensorService::class.java).putExtra(EXTRA_CAMERA, camera).putExtra(EXTRA_MIC, mic)
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: IllegalStateException) {
                NovaGraph.diagnostics.error("sensors", e)
                false
            } catch (e: SecurityException) {
                NovaGraph.diagnostics.error("sensors", e)
                false
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, SensorService::class.java))
            } catch (e: IllegalStateException) {
                NovaGraph.diagnostics.error("sensors", e)
            }
        }
    }
}
