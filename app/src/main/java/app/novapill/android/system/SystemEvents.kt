package app.novapill.android.system

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.BatteryManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import app.novapill.android.core.SystemEventWatch
import app.novapill.android.core.SystemPeekEvent
import app.novapill.android.core.SystemPeekGroup
import app.novapill.android.notif.NotificationHub
import app.novapill.android.util.Diagnostics

/**
 * Lets the pill announce what the phone itself does: a charger being connected, a full or low battery, the sound
 * mode and Do Not Disturb. It listens to three public system broadcasts while the island runs and needs no
 * permission. It reads no notification and no app data. The decisions (what counts as a change, which battery
 * steps warn) live in [SystemEventWatch], which is plain logic and unit-tested.
 */
class SystemEvents(
    private val context: Context,
    private val hub: NotificationHub,
    private val diagnostics: Diagnostics,
) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
    private var watch = SystemEventWatch()
    private var running = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            try {
                when (intent.action) {
                    Intent.ACTION_BATTERY_CHANGED -> onBattery(intent, announce = true)
                    AudioManager.RINGER_MODE_CHANGED_ACTION -> audio?.let { announce(watch.onRinger(it.ringerMode)) }
                    NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED ->
                        notifications?.let { announce(watch.onFocus(it.currentInterruptionFilter)) }
                }
            } catch (t: Throwable) {
                diagnostics.error("system-events", t)
            }
        }
    }

    fun start() {
        if (running) return
        running = true
        watch = SystemEventWatch()
        try {
            // The starting point: what is true right now. Only changes after this are announced.
            audio?.let { watch.onRinger(it.ringerMode) }
            notifications?.let { watch.onFocus(it.currentInterruptionFilter) }
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { onBattery(it, announce = false) }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
                addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            }
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (t: Throwable) {
            running = false
            diagnostics.error("system-events", t)
        }
    }

    fun stop() {
        if (!running) return
        running = false
        try {
            context.unregisterReceiver(receiver)
        } catch (_: Throwable) {
            // already gone
        }
    }

    private fun onBattery(intent: Intent, announce: Boolean) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return
        val percent = level * 100 / scale
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val full = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1) == BatteryManager.BATTERY_STATUS_FULL
        val events = watch.onBattery(percent, plugged, full)
        if (announce) for (event in events) announce(event)
    }

    private fun announce(event: SystemPeekEvent?) {
        if (event == null) return
        hub.offerSystem(event, settingsPage(event.kind.group))
    }

    /** What a tap on the peek opens: the matching page in Android's own settings. */
    private fun settingsPage(group: SystemPeekGroup): PendingIntent? {
        val action = when (group) {
            SystemPeekGroup.CHARGING, SystemPeekGroup.LOW_BATTERY -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            SystemPeekGroup.RINGER, SystemPeekGroup.FOCUS -> Settings.ACTION_SOUND_SETTINGS
        }
        return try {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            PendingIntent.getActivity(context, group.ordinal, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        } catch (t: Throwable) {
            diagnostics.error("system-events", t)
            null
        }
    }
}
