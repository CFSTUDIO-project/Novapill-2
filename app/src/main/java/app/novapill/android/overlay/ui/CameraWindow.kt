package app.novapill.android.overlay.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import app.novapill.android.overlay.FloatingHandle

/** Placeholder until the real camera window lands in the next step. */
@Composable
internal fun FloatingCameraWindow(handle: FloatingHandle) {
    FloatingFrame(title = "Camera", buttonsZone = 96.dp, buttons = {}) {}
}
