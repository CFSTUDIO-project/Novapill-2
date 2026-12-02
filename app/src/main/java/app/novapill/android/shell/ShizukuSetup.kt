package app.novapill.android.shell

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.novapill.android.perm.ShizukuState
import app.novapill.android.util.IntentLauncher

/** What one tap on "get Shizuku ready" did. */
data class SetupOutcome(
    /** Another screen is now in front (the download page, the Shizuku app, Shizuku's own permission dialog). */
    val leftApp: Boolean,
    /** What the person has to do next, or null when nothing is left to do. */
    val hint: String?,
)

/**
 * The three steps between "Shizuku is not here" and "NOVA PILL may use it": install it, start it, allow NOVA PILL.
 * One place, so the control sheets, the Apps window and the settings all offer the same button with the same words.
 */
object ShizukuSetup {
    const val PACKAGE = "moe.shizuku.privileged.api"
    const val DOWNLOAD_PAGE = "https://shizuku.rikka.app/download/"

    /** The label of the button for the state Shizuku is in, or null when it is ready and there is nothing to press. */
    fun label(state: ShizukuState): String? = when (state) {
        ShizukuState.NOT_INSTALLED -> "Get Shizuku"
        ShizukuState.NOT_RUNNING -> "Open Shizuku"
        ShizukuState.PERMISSION_NEEDED -> "Allow"
        ShizukuState.READY -> null
    }

    /** Does the next step for the state Shizuku is in right now. */
    fun next(context: Context, shell: ShizukuShell): SetupOutcome {
        shell.refresh()
        return when (shell.state.value) {
            ShizukuState.NOT_INSTALLED -> {
                val opened = IntentLauncher.start(context, Intent(Intent.ACTION_VIEW, Uri.parse(DOWNLOAD_PAGE)))
                SetupOutcome(opened, if (opened) null else "No browser to open the Shizuku page")
            }
            ShizukuState.NOT_RUNNING -> openApp(context, "Start Shizuku, then come back")
            ShizukuState.PERMISSION_NEEDED -> when (shell.requestPermission()) {
                PermissionAsk.ASKED -> SetupOutcome(true, null)
                PermissionAsk.DENIED_BEFORE -> openApp(context, "Allow NOVA PILL in the Shizuku app")
                PermissionAsk.FAILED -> SetupOutcome(false, "Shizuku did not answer. Try starting it again")
            }
            ShizukuState.READY -> SetupOutcome(false, null)
        }
    }

    private fun openApp(context: Context, hint: String): SetupOutcome {
        val intent = context.packageManager.getLaunchIntentForPackage(PACKAGE)
        val opened = intent != null && IntentLauncher.start(context, intent)
        return SetupOutcome(opened, hint)
    }
}
