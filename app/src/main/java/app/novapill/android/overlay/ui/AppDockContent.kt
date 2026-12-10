package app.novapill.android.overlay.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.NovaGraph
import app.novapill.android.core.AppBadges
import app.novapill.android.core.DockItem
import app.novapill.android.ui.components.AppIconView
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType
import kotlinx.coroutines.delay

/** The face of a dock bubble, as large as the bubbles of the tool windows. */
internal const val DOCK_BUBBLE_DP = 48

/** The bubble plus the room its red count needs outside the circle. */
internal const val DOCK_CELL_DP = DOCK_BUBBLE_DP + 10

private val POP = spring<Float>(dampingRatio = 0.4f, stiffness = 360f, visibilityThreshold = 0.002f)
private val BOUNCE = spring<Float>(dampingRatio = 0.3f, stiffness = 380f, visibilityThreshold = 0.002f)
private val IDLE_RING = Color(0xFF8E8E98)
private const val IDLE_ALPHA = 0.62f
private const val TRAY_OPEN_MS = 4_500L

/**
 * One round bubble for each app that has a floating window. The bubble carries the icon of its app and, when that app
 * has notifications waiting, a red count that appears and disappears with them. A tap brings the window forward; a
 * long press opens a small tray with the same action and one to close the app.
 */
@Composable
internal fun AppDockContent(
    items: List<DockItem>,
    counts: Map<String, Int>,
    onFront: (DockItem) -> Unit,
    onClose: (DockItem) -> Unit,
) {
    var trayFor by remember { mutableStateOf<String?>(null) }
    // A window that takes no outside touches cannot see a tap somewhere else, so the tray folds back by itself.
    LaunchedEffect(trayFor) {
        if (trayFor != null) {
            delay(TRAY_OPEN_MS)
            trayFor = null
        }
    }
    LaunchedEffect(items) {
        if (items.none { it.packageName == trayFor }) trayFor = null
    }

    Column(
        Modifier.padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        for (item in items) {
            key(item.packageName) {
                DockBubble(
                    item = item,
                    count = counts[item.packageName] ?: 0,
                    tray = trayFor == item.packageName,
                    onTap = {
                        trayFor = null
                        onFront(item)
                    },
                    onLongPress = { trayFor = if (trayFor == item.packageName) null else item.packageName },
                    onClose = {
                        trayFor = null
                        onClose(item)
                    },
                )
            }
        }
    }
}

@Composable
private fun DockBubble(
    item: DockItem,
    count: Int,
    tray: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onClose: () -> Unit,
) {
    val label = remember(item.packageName) { NovaGraph.appInfo.label(item.packageName) }

    // It pops in with a small wobble when its window appears.
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, POP) }

    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (pressed) 0.9f else 1f, spring(dampingRatio = 0.55f, stiffness = 600f), label = "dockPress")

    // Something new came in: the bubble squeezes and springs back.
    val bounce = remember { Animatable(1f) }
    var seen by remember { mutableIntStateOf(count) }
    LaunchedEffect(count) {
        if (count > seen) {
            bounce.snapTo(0.8f)
            bounce.animateTo(1f, BOUNCE)
        }
        seen = count
    }

    // Quiet while nobody touches it and nothing is waiting, lit when there is something to see.
    val lit by animateFloatAsState(if (pressed || tray || count > 0) 1f else 0f, tween(if (pressed) 120 else 420), label = "dockLit")

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(DOCK_CELL_DP.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(DOCK_BUBBLE_DP.dp)
                    .graphicsLayer {
                        val s = pop.value * press * bounce.value
                        scaleX = s
                        scaleY = s
                        alpha = pop.value.coerceIn(0f, 1f) * (IDLE_ALPHA + (1f - IDLE_ALPHA) * lit)
                    }
                    .semantics { contentDescription = if (count > 0) "$label, $count notifications" else label }
                    .pointerInput(item.packageName) {
                        detectTapGestures(
                            onPress = {
                                pressed = true
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    pressed = false
                                }
                            },
                            onTap = { onTap() },
                            onLongPress = { onLongPress() },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val c = center
                    val r = size.minDimension / 2f
                    drawCircle(Color.Black, r, c)
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.13f), Color.Transparent),
                            center = Offset(c.x - r * 0.35f, c.y - r * 0.45f),
                            radius = r * 1.25f,
                        ),
                        radius = r,
                        center = c,
                    )
                    drawCircle(lerp(IDLE_RING, NovaColors.Crimson, lit), r - 0.75.dp.toPx(), c, style = Stroke(1.5.dp.toPx()))
                }
                AppIconView(item.packageName, 32.dp, Modifier.clip(CircleShape))
            }
            CountBadge(count, Modifier.align(Alignment.TopEnd))
        }
        AnimatedVisibility(
            visible = tray,
            enter = fadeIn(tween(140)) + expandVertically(spring(dampingRatio = 0.8f, stiffness = 500f)),
            exit = fadeOut(tween(100)) + shrinkVertically(tween(140)),
        ) {
            Column(
                Modifier.padding(top = 2.dp, bottom = 2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                RoundButton(NovaIcon.WINDOW, "Bring $label forward", onTap, size = 38.dp, container = NovaColors.Surface3, iconSize = 18.dp)
                RoundButton(NovaIcon.CLOSE, "Close $label", onClose, size = 38.dp, container = NovaColors.Crimson, tint = Color.White, iconSize = 18.dp)
            }
        }
    }
}

/** The red count: it springs in when the first notification arrives and shrinks away when the last one is gone. */
@Composable
private fun CountBadge(count: Int, modifier: Modifier) {
    val text = AppBadges.label(count)
    // The badge shrinks away still showing its last number, not an empty circle.
    val shown = rememberLatest(text)
    val scale by animateFloatAsState(if (text != null) 1f else 0f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "dockBadge")
    if (shown != null && scale > 0.01f) {
        Box(
            modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .defaultMinSize(minWidth = 19.dp, minHeight = 19.dp)
                .clip(CircleShape)
                .background(Color.Black)
                .padding(2.dp)
                .clip(CircleShape)
                .background(NovaColors.Crimson)
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            PillText(shown, NovaType.BodyStrong.copy(fontSize = 10.sp, lineHeight = 13.sp), color = Color.White)
        }
    }
}
