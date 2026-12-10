package app.novapill.android.notif

import android.app.Notification
import android.service.notification.StatusBarNotification
import app.novapill.android.core.AppBadges
import app.novapill.android.core.BadgeSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How many notifications each app has waiting, for the red count on its bubble. It is rebuilt from the system's list
 * of active notifications every time one is posted or removed, so a count can never drift from what the shade shows,
 * and it goes away by itself when the notification does. Only package names and flags are read: no notification text
 * is looked at or kept.
 */
class AppBadgeTracker(private val ownPackage: String) {
    private val state = MutableStateFlow<Map<String, Int>>(emptyMap())
    val counts: StateFlow<Map<String, Int>> = state.asStateFlow()

    fun update(active: Array<StatusBarNotification>?) {
        val sources = active.orEmpty().map { sbn ->
            val flags = sbn.notification?.flags ?: 0
            BadgeSource(
                packageName = sbn.packageName,
                isOngoing = flags and Notification.FLAG_ONGOING_EVENT != 0,
                isForegroundService = flags and Notification.FLAG_FOREGROUND_SERVICE != 0,
                isGroupSummary = flags and Notification.FLAG_GROUP_SUMMARY != 0,
            )
        }
        val next = AppBadges.counts(sources, ownPackage)
        if (next != state.value) state.value = next
    }

    /** The listener is gone, so nothing can be said about what is waiting. */
    fun clear() {
        if (state.value.isNotEmpty()) state.value = emptyMap()
    }
}
