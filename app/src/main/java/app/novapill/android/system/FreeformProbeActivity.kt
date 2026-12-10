package app.novapill.android.system

import android.app.Activity
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import app.novapill.android.ui.components.AppButton
import app.novapill.android.ui.components.ButtonKind
import app.novapill.android.ui.components.NText
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.lang.ref.WeakReference

/** What the test window knows about itself: which task it is in, whether Android made it a floating window, how big it is and where. */
data class ProbeReport(
    val taskId: Int,
    val multiWindow: Boolean,
    val widthPx: Int,
    val heightPx: Int,
    val left: Int,
    val top: Int,
)

/**
 * Connects the test window with the floating check that opened it. Both live in this process, so a plain object is
 * enough: the window publishes what it sees, the check reads it and, when it is done, asks the window to close.
 */
object ProbeBridge {
    private val current = MutableStateFlow<ProbeReport?>(null)
    val report: StateFlow<ProbeReport?> = current
    private var window: WeakReference<Activity>? = null

    fun attach(activity: Activity) {
        window = WeakReference(activity)
    }

    fun detach(activity: Activity) {
        if (window?.get() === activity) window = null
    }

    fun publish(report: ProbeReport) {
        current.value = report
    }

    fun reset() {
        current.value = null
    }

    /** Closes the test window, task and all. */
    fun finish() {
        val activity = window?.get() ?: return
        activity.runOnUiThread {
            if (!activity.isFinishing) activity.finishAndRemoveTask()
        }
    }
}

/**
 * A small window for the floating check. The check opens it the way a floating app is opened, and this window tells
 * whether Android really made it a floating window and how big it became. It can also be closed by hand.
 */
class FreeformProbeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ProbeBridge.attach(this)
        setContent { ProbeScreen(floating = { isInMultiWindowMode }, onClose = { finishAndRemoveTask() }) }
    }

    override fun onResume() {
        super.onResume()
        publish()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        publish()
    }

    override fun onDestroy() {
        ProbeBridge.detach(this)
        super.onDestroy()
    }

    /** Reports once the window has been laid out, so the size and place are the real ones. */
    private fun publish() {
        val decor = window.decorView
        decor.post {
            val at = IntArray(2)
            decor.getLocationOnScreen(at)
            val metrics = resources.displayMetrics
            ProbeBridge.publish(
                ProbeReport(
                    taskId = taskId,
                    multiWindow = isInMultiWindowMode,
                    widthPx = if (decor.width > 0) decor.width else metrics.widthPixels,
                    heightPx = if (decor.height > 0) decor.height else metrics.heightPixels,
                    left = at[0],
                    top = at[1],
                ),
            )
        }
    }
}

@Composable
private fun ProbeScreen(floating: () -> Boolean, onClose: () -> Unit) {
    // Read from the configuration so the text follows the window while it is resized.
    val config = LocalConfiguration.current
    Column(
        Modifier.fillMaxSize().background(NovaColors.Black).padding(20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        NText("Floating test", style = NovaType.BodyStrong)
        NText(
            "This window is ${config.screenWidthDp} x ${config.screenHeightDp} dp.",
            Modifier.padding(top = 8.dp),
            NovaType.Body,
            NovaColors.Text2,
        )
        NText(
            if (floating()) "Android made it a window of its own." else "Android opened it full screen.",
            Modifier.padding(top = 4.dp),
            NovaType.Body,
            NovaColors.Text2,
        )
        NText(
            "NOVA PILL closes it by itself when the test is done.",
            Modifier.padding(top = 4.dp, bottom = 16.dp),
            NovaType.Caption,
            NovaColors.Text3,
        )
        AppButton("Close", onClose, Modifier.fillMaxWidth(), ButtonKind.SECONDARY, height = 46.dp)
    }
}
