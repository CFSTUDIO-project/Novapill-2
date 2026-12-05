package app.novapill.android.overlay.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.settings.EdgeSide
import app.novapill.android.ui.components.NText
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType
import kotlin.math.roundToInt

/** What the edge bar is showing the level of. */
internal enum class HudKind { MEDIA, RING, ALARM, NOTIFICATION, CALL, BRIGHTNESS }

/** Everything the edge bar draws. The controller writes it, the composition reads it. */
internal class EdgeHudState {
    var visible by mutableStateOf(false)
    var kind by mutableStateOf(HudKind.MEDIA)
    var fraction by mutableFloatStateOf(0f)
    var side by mutableStateOf(EdgeSide.RIGHT)

    /** False when the level cannot be changed from here (brightness without the "modify system settings" permission). */
    var interactive by mutableStateOf(true)
    var dragging by mutableStateOf(false)

    /** The ringer is on vibrate, so the ring bar shows the vibrate icon instead of a speaker. */
    var vibrate by mutableStateOf(false)
}

internal object EdgeHudMetrics {
    const val WIDTH_DP = 46
    const val HEIGHT_DP = 190
}

/**
 * A slim bar that slides out of the screen edge. It is flat where it touches the edge and round on the other
 * side, fills from the bottom with the level, shows the percentage on top and what it controls at the bottom.
 * Dragging anywhere on it sets the level.
 */
@Composable
internal fun EdgeHudContent(state: EdgeHudState, onFraction: (Float) -> Unit, onTouch: (Boolean) -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        // The first composition always starts hidden, so the bar slides in even though it is added already "visible".
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(state.visible) { shown = state.visible }
        val appear by animateFloatAsState(
            targetValue = if (shown) 1f else 0f,
            animationSpec = if (shown) spring(dampingRatio = 0.74f, stiffness = 380f) else tween(220, easing = FastOutLinearInEasing),
            label = "hudAppear",
        )
        val right = state.side == EdgeSide.RIGHT
        Box(Modifier.fillMaxSize()) {
            HudBar(
                state = state,
                right = right,
                onFraction = onFraction,
                onTouch = onTouch,
                modifier = Modifier
                    .align(if (right) Alignment.CenterEnd else Alignment.CenterStart)
                    .graphicsLayer {
                        translationX = (1f - appear) * this.size.width * (if (right) 1f else -1f)
                        alpha = appear.coerceIn(0f, 1f)
                    },
            )
        }
    }
}

@Composable
private fun HudBar(
    state: EdgeHudState,
    right: Boolean,
    onFraction: (Float) -> Unit,
    onTouch: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val kind = state.kind
    val brightness = kind == HudKind.BRIGHTNESS
    val target = state.fraction.coerceIn(0f, 1f)
    val fraction by animateFloatAsState(
        targetValue = target,
        animationSpec = if (state.dragging) tween(40) else spring(dampingRatio = 0.9f, stiffness = 520f),
        label = "hudFill",
    )
    val level = fraction.coerceIn(0f, 1f)

    val radius = (EdgeHudMetrics.WIDTH_DP / 2).dp
    val shape = if (right) {
        RoundedCornerShape(topStart = radius, topEnd = 0.dp, bottomEnd = 0.dp, bottomStart = radius)
    } else {
        RoundedCornerShape(topStart = 0.dp, topEnd = radius, bottomEnd = radius, bottomStart = 0.dp)
    }

    val fill = if (brightness) {
        Brush.verticalGradient(colors = listOf(Color(0xFFFFFFFF), Color(0xFFFFD98A)))
    } else {
        Brush.verticalGradient(colors = listOf(Color(0xFFFF3D5E), NovaColors.Crimson))
    }
    // Text and icon sit on the dark bar or on the fill, so their colour follows the level.
    val numberColor by animateColorAsState(
        if (brightness && level > 0.84f) Color.Black else Color.White,
        tween(160),
        label = "hudNumber",
    )
    val iconColor by animateColorAsState(
        if (brightness && level > 0.14f) Color.Black else Color.White,
        tween(160),
        label = "hudIcon",
    )
    val icon = when (kind) {
        HudKind.BRIGHTNESS -> NovaIcon.SUN
        HudKind.ALARM -> NovaIcon.ALARM
        HudKind.CALL -> NovaIcon.PHONE
        HudKind.NOTIFICATION -> NovaIcon.BELL
        HudKind.RING -> when {
            state.vibrate -> NovaIcon.VIBRATE
            target <= 0.001f -> NovaIcon.MUTE
            else -> NovaIcon.VOLUME
        }
        HudKind.MEDIA -> when {
            target <= 0.001f -> NovaIcon.MUTE
            target < 0.5f -> NovaIcon.VOLUME_LOW
            else -> NovaIcon.VOLUME
        }
    }

    Box(
        modifier
            .size(EdgeHudMetrics.WIDTH_DP.dp, EdgeHudMetrics.HEIGHT_DP.dp)
            .clip(shape)
            .background(Color(0xF2070708))
            .border(1.dp, Color(0x2EFFFFFF), shape)
            .pointerInput(state.interactive) {
                if (!state.interactive) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val height = size.height.toFloat().coerceAtLeast(1f)
                    onTouch(true)
                    onFraction((1f - down.position.y / height).coerceIn(0f, 1f))
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        onFraction((1f - change.position.y / height).coerceIn(0f, 1f))
                        change.consume()
                    }
                    onTouch(false)
                }
            },
    ) {
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(level)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .background(fill),
        )
        NText(
            "${(level * 100f).roundToInt()}%",
            Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
            NovaType.NumberMid.copy(fontSize = 13.sp, lineHeight = 16.sp),
            color = numberColor,
        )
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)) {
            Crossfade(targetState = icon, animationSpec = tween(160), label = "hudIconSwap") { shownIcon ->
                NovaIconView(shownIcon, iconColor, size = 20.dp)
            }
        }
    }
}
