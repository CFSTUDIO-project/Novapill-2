package app.novapill.android.overlay.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import app.novapill.android.core.BubblePhysics
import app.novapill.android.overlay.BUBBLE_FACE_DP
import app.novapill.android.overlay.BUBBLE_WINDOW_DP
import app.novapill.android.overlay.BubbleBadge
import app.novapill.android.overlay.ShellState
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.theme.NovaColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Set by the shell around a window's content: the action that folds the window into a bubble, or null when the
 * window cannot be minimised. The shared window header shows its minimise button when this is set.
 */
internal val LocalMinimizeAction = staticCompositionLocalOf<(() -> Unit)?> { null }

private const val EXIT_MS = 190

/** The size a window's content starts at when it opens from its bubble. */
private const val SETTLE_FROM = 0.955f

/** The bubble shrinks into the close target this fast. The window waits a little longer before it goes. */
private const val DISMISS_SHRINK_MS = 200

/** The face springs in this long after the window starts to fold, once the clip has shrunk far enough to show it. */
private const val POP_DELAY_MS = 110L

/** Frames the window gets to take its new size and place, while still see-through, before it unfolds from the bubble. */
private const val LAYOUT_WAIT_FRAMES = 2

/*
 * Everything that moves is a spring, so it starts and stops the way a thing with weight does. The ones below 1 in
 * damping ratio overshoot and wobble before they settle: the face of the bubble, the content of a window that
 * opens, the squash of a bubble that was let go. The window itself is nearly critically damped, because a window
 * that swings past its frame would be cut off by it.
 */
private val FOLD_SPRING = spring<Float>(dampingRatio = 0.9f, stiffness = 300f, visibilityThreshold = 0.002f)
private val ENTER_SPRING = spring<Float>(dampingRatio = 0.86f, stiffness = 420f, visibilityThreshold = 0.002f)
private val SETTLE_SPRING = spring<Float>(dampingRatio = 0.42f, stiffness = 260f, visibilityThreshold = 0.001f)
private val POP_SPRING = spring<Float>(dampingRatio = 0.38f, stiffness = 340f, visibilityThreshold = 0.002f)
private val POP_AWAY_SPRING = spring<Float>(dampingRatio = 1f, stiffness = 520f, visibilityThreshold = 0.002f)
private val JELLY_SPRING = spring<Float>(dampingRatio = 0.34f, stiffness = 380f)

/** How long the bubble stays lit after the last touch before it fades back to its quiet look. */
private const val LIT_HOLD_MS = 1500L
private const val IDLE_ALPHA = 0.5f
private const val WINDOW_CORNER_DP = 22f
private val IDLE_RING = Color(0xFF8E8E98)

/**
 * The Compose side of a floating window's motion: it grows in when it opens, shrinks away when it closes, and folds
 * into a bubble (and back).
 *
 * The bubble is a window of its own (see [BubbleHost]), and this window never changes size or place while it folds:
 * resizing an Android window shows a stale picture for a frame or two, which looked like a blink. While the window
 * folds, a rounded clip shrinks from the window to the bubble's circle at the window's top-right corner, the content
 * fades and sinks towards that point, and the bubble's window fades its face in on top. Unfolding is the same in
 * reverse. Once folded, the window is fully see-through, so nothing about it can be seen to move.
 */
@Composable
internal fun FloatingShell(
    state: ShellState,
    canMinimize: Boolean,
    onMinimize: () -> Unit,
    onSettled: (Boolean) -> Unit,
    onClosed: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (!canMinimize) {
        content()
        return
    }
    val density = LocalDensity.current
    val bubblePx = with(density) { BUBBLE_WINDOW_DP.dp.roundToPx() }
    val faceRadiusPx = with(density) { (BUBBLE_FACE_DP / 2f).dp.toPx() }
    val cornerPx = with(density) { WINDOW_CORNER_DP.dp.toPx() }

    val fold = remember { Animatable(if (state.minimized) 1f else 0f) }
    // The content of a window that opens from its bubble starts a little small and springs up, past its size and back.
    val settle = remember { Animatable(1f) }
    val settled by rememberUpdatedState(onSettled)
    LaunchedEffect(state.minimized) {
        val target = if (state.minimized) 1f else 0f
        if (fold.value != target) {
            if (!state.minimized) {
                // The window is being moved and grown while it is see-through. Let that reach the screen first.
                repeat(LAYOUT_WAIT_FRAMES) { withFrameNanos { } }
                launch {
                    settle.snapTo(SETTLE_FROM)
                    settle.animateTo(1f, SETTLE_SPRING)
                }
            }
            // The bubble's window reads the same number, so both pictures move together.
            fold.animateTo(target, FOLD_SPRING) { state.fold = value }
        }
        state.fold = target
        settled(state.minimized)
    }

    // A new window grows in; one that comes back from its bubble unfolds instead.
    val enter = remember { Animatable(if (state.minimized) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (enter.value < 1f) enter.animateTo(1f, ENTER_SPRING)
    }
    val exit = remember { Animatable(0f) }
    val closed by rememberUpdatedState(onClosed)
    LaunchedEffect(state.closing) {
        if (state.closing) {
            exit.animateTo(1f, tween(EXIT_MS, easing = FastOutLinearInEasing))
            closed()
        }
    }

    // Opening and closing: a small scale about the window's middle, with a fade.
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            val scale = (0.9f + 0.1f * enter.value) * (1f - 0.07f * exit.value)
            scaleX = scale
            scaleY = scale
            alpha = enter.value.coerceIn(0f, 1f) * (1f - exit.value)
        },
    ) {
        // Folding: clipped to the shrinking shape and faded.
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val p = fold.value
                shape = MorphShape(
                    progress = p,
                    faceCx = state.anchorX + bubblePx / 2f,
                    faceCy = state.anchorY + bubblePx / 2f,
                    faceRadius = faceRadiusPx,
                    corner = cornerPx,
                )
                clip = true
                alpha = 1f - smooth(0.28f, 0.78f, p)
            },
        ) {
            // ...and sunk towards the bubble.
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val s = (1f - 0.14f * smooth(0f, 1f, fold.value)) * settle.value
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(
                        (state.anchorX + bubblePx / 2f) / size.width.coerceAtLeast(1f),
                        (state.anchorY + bubblePx / 2f) / size.height.coerceAtLeast(1f),
                    )
                },
            ) {
                CompositionLocalProvider(LocalMinimizeAction provides onMinimize) { content() }
            }
        }
    }
}

/**
 * What the bubble's own window shows: the round face. It fades in while the window folds and out while it opens,
 * following the same number as the window's shell ([ShellState.fold]).
 */
@Composable
internal fun BubbleHost(state: ShellState, icon: NovaIcon) {
    BubbleFace(state = state, icon = icon, progress = { state.fold }, modifier = Modifier.fillMaxSize())
}

/** The rounded clip of the morph: the window's rectangle at 0, the bubble's circle at 1. Coordinates are those of the full window. */
private class MorphShape(
    private val progress: Float,
    private val faceCx: Float,
    private val faceCy: Float,
    private val faceRadius: Float,
    private val corner: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val e = progress.coerceIn(0f, 1f)
        val radius = lerp(corner, faceRadius, e)
        return Outline.Rounded(
            RoundRect(
                left = lerp(0f, faceCx - faceRadius, e),
                top = lerp(0f, faceCy - faceRadius, e),
                right = lerp(size.width, faceCx + faceRadius, e),
                bottom = lerp(size.height, faceCy + faceRadius, e),
                cornerRadius = CornerRadius(radius, radius),
            ),
        )
    }
}

/**
 * The round face of the bubble: a black disc with a thin ring and the window's icon. Quiet by default (half
 * transparent, grey ring and icon); it lights up (full opacity, crimson ring and a soft glow, white icon) while it
 * is touched and for a moment after.
 */
@Composable
private fun BubbleFace(state: ShellState, icon: NovaIcon, progress: () -> Float, modifier: Modifier) {
    var lit by remember { mutableStateOf(true) }
    LaunchedEffect(state.touchTick, state.pressed, state.minimized) {
        lit = true
        if (!state.pressed) {
            delay(LIT_HOLD_MS)
            lit = false
        }
    }
    val level = animateFloatAsState(if (lit) 1f else 0f, tween(if (lit) 140 else 520), label = "bubbleLit")
    val touch = animateFloatAsState(
        targetValue = when {
            state.armed -> 1.12f
            state.dragging -> 1.06f
            state.pressed -> 0.92f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 600f),
        label = "bubbleTouch",
    )
    // Dropped on the close target: the face shrinks into it and is gone.
    val gone = animateFloatAsState(
        targetValue = if (state.dismissing) 1f else 0f,
        animationSpec = tween(DISMISS_SHRINK_MS, easing = FastOutLinearInEasing),
        label = "bubbleGone",
    )

    // The face springs in a moment after the window starts to fold, swells past its size and wobbles back.
    // When the window opens again it shrinks away.
    val pop = remember { Animatable(0f) }
    LaunchedEffect(state.minimized) {
        if (state.minimized) {
            delay(POP_DELAY_MS)
            pop.animateTo(1f, POP_SPRING)
        } else {
            pop.animateTo(0f, POP_AWAY_SPRING)
        }
    }

    // Squash and lean follow the speed of the bubble. The springs carry on when it stops, so the face wobbles.
    val jellyX = remember { Animatable(1f) }
    val jellyY = remember { Animatable(1f) }
    val tilt = remember { Animatable(0f) }
    LaunchedEffect(state) {
        snapshotFlow { BubblePhysics.jelly(state.velX, state.velY) }.collectLatest { jelly ->
            coroutineScope {
                launch { jellyX.animateTo(jelly.scaleX, JELLY_SPRING) }
                launch { jellyY.animateTo(jelly.scaleY, JELLY_SPRING) }
                launch { tilt.animateTo(jelly.tiltDeg, JELLY_SPRING) }
            }
        }
    }

    Box(
        modifier.graphicsLayer {
            val s = touch.value * lerp(0.5f, 1f, pop.value) * (1f - 0.85f * gone.value)
            scaleX = s * jellyX.value
            scaleY = s * jellyY.value
            rotationZ = tilt.value
            alpha = smooth(0.45f, 0.95f, progress()) * lerp(IDLE_ALPHA, 1f, level.value) * (1f - gone.value)
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = BUBBLE_FACE_DP.dp.toPx() / 2f
            val lv = level.value
            if (lv > 0.01f) {
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to Color.Transparent,
                        0.74f to Color.Transparent,
                        0.8f to NovaColors.Crimson.copy(alpha = 0.45f * lv),
                        1f to Color.Transparent,
                        center = c,
                        radius = size.minDimension / 2f,
                    ),
                    radius = size.minDimension / 2f,
                    center = c,
                )
            }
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
            drawCircle(lerpColor(IDLE_RING, NovaColors.Crimson, lv), r - 0.75.dp.toPx(), c, style = Stroke(1.5.dp.toPx()))
        }
        NovaIconView(icon, lerpColor(NovaColors.Text3, Color.White, level.value), size = 22.dp)
        when (state.badge) {
            BubbleBadge.RECORDING -> RecordingBadge()
            BubbleBadge.ACTIVE -> BadgeDot(NovaColors.Green)
            BubbleBadge.NONE -> Unit
        }
    }
}

@Composable
private fun BoxScope.BadgeDot(color: Color) {
    Box(
        Modifier
            .align(Alignment.TopStart)
            .offset(41.dp, 7.dp)
            .size(11.dp)
            .clip(CircleShape)
            .background(Color.Black)
            .padding(2.dp)
            .clip(CircleShape)
            .background(color),
    )
}

/** A red ring that runs round the face and a blinking dot: something is being recorded behind the bubble. */
@Composable
private fun BoxScope.RecordingBadge() {
    val transition = rememberInfiniteTransition(label = "recBadge")
    val blink by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "blink",
    )
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing)),
        label = "spin",
    )
    Canvas(Modifier.fillMaxSize()) {
        val r = BUBBLE_FACE_DP.dp.toPx() / 2f - 1.dp.toPx()
        drawArc(
            color = NovaColors.Danger,
            startAngle = spin,
            sweepAngle = 84f,
            useCenter = false,
            topLeft = Offset(center.x - r, center.y - r),
            size = Size(2 * r, 2 * r),
            style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
    BadgeDot(NovaColors.Danger.copy(alpha = blink))
}

/** Smooth 0..1 ramp between two edges (the usual smoothstep). */
private fun smooth(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
