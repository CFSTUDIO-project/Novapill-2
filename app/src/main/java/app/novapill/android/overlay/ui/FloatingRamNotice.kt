package app.novapill.android.overlay.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType

/**
 * Shown once in the Apps window, before the first app is opened in a floating window: what a floating app costs in
 * memory and which Android versions carry floating windows. [lines] is null while the card is hidden. It is a card
 * inside the window, because a system dialog cannot open from an overlay.
 */
@Composable
internal fun FloatingRamNotice(lines: List<String>?, onContinue: () -> Unit, onCancel: () -> Unit) {
    val shown = rememberLatest(lines)
    AnimatedVisibility(
        visible = lines != null,
        enter = fadeIn(tween(160)) + scaleIn(spring(dampingRatio = 0.8f, stiffness = 520f), initialScale = 0.92f),
        exit = fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.96f),
    ) {
        // The dim layer takes every touch, so the apps below cannot be tapped while the card is up.
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .pointerInput(Unit) { detectTapGestures { } },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .padding(horizontal = 10.dp, vertical = 10.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(NovaColors.Surface2)
                    .border(1.dp, NovaColors.Hairline, RoundedCornerShape(20.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                PillText("Before the first floating app", NovaType.BodyStrong, maxLines = 2)
                shown.orEmpty().forEach { paragraph ->
                    PillText(
                        paragraph,
                        NovaType.Caption.copy(fontSize = 12.sp, lineHeight = 17.sp),
                        Modifier.padding(top = 8.dp),
                        NovaColors.Text2,
                        maxLines = 12,
                    )
                }
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("Not now", onCancel, Modifier.weight(1f))
                    PillButton("Continue", onContinue, Modifier.weight(1f), container = NovaColors.Crimson, content = Color.White)
                }
            }
        }
    }
}
