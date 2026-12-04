package app.novapill.android.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.novapill.android.NovaGraph
import app.novapill.android.perm.Permissions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Brings the island back in two cases, and only when the overlay permission is still granted:
 *  - after a reboot, when the user turned "start after reboot" on and had the island running;
 *  - after this app was updated, when the island was running. Android stops an app to replace it, so without this
 *    the island would stay gone until the person opened the app again.
 * Some phone makers block these starts; in that case nothing happens and the user simply taps START.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val afterBoot = intent?.action == Intent.ACTION_BOOT_COMPLETED
        val afterUpdate = intent?.action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (!afterBoot && !afterUpdate) return
        val pending = goAsync()
        NovaGraph.appScope.launch {
            try {
                withTimeoutOrNull(4_000L) { NovaGraph.settings.loaded.first { it } }
                val s = NovaGraph.settings.settings.value
                val wanted = s.islandEnabled && (afterUpdate || s.autoStartOnBoot)
                if (wanted && Permissions.canDrawOverlays(context)) {
                    IslandService.start(context)
                }
            } catch (e: Exception) {
                NovaGraph.diagnostics.error("boot", e)
            } finally {
                pending.finish()
            }
        }
    }
}
