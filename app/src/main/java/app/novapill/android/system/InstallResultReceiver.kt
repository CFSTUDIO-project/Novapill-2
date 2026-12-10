package app.novapill.android.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.novapill.android.NovaGraph

/**
 * Android's answer to "install this update": the install dialog still has to be shown, or the install worked, or it
 * failed and says why. The Updates page turns each of those into words.
 */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        NovaGraph.updates.onInstallResult(intent)
    }
}
