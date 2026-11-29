package app.novapill.android.overlay.ui

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.novapill.android.media.MediaUi
import app.novapill.android.settings.NovaSettings
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.components.pressable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------------------------
// Backdrop: the artwork, softened, behind the music cards
// ---------------------------------------------------------------------------------------------

/**
 * A very small, smooth copy of [src] to stretch over a larger area. Repeated halving averages every source pixel
 * (one big downscale would only sample some of them) and the bilinear stretch leaves no pixel grid.
 * [strength] 0..100 picks the final side, from 64 px (barely soft) down to 8 px (a pure colour wash).
 */
internal fun blurredThumb(src: Bitmap, strength: Int): Bitmap {
    val side = (64f - 56f * strength.coerceIn(0, 100) / 100f).toInt().coerceAtLeast(8)
    if (src.width <= 0 || src.height <= 0) return src
    var cur = src
    var w = src.width
    var h = src.height
    while (w > side * 2 || h > side * 2) {
        w = (w / 2).coerceAtLeast(side)
        h = (h / 2).coerceAtLeast(side)
        cur = Bitmap.createScaledBitmap(cur, w, h, true)
    }
    return Bitmap.createScaledBitmap(cur, side, side, true)
}

private fun softThumb(src: Bitmap, strength: Int): Bitmap = try {
    blurredThumb(src, strength)
} catch (e: Throwable) {
    src
}

internal enum class BackdropMode {
    /** Soft artwork over the whole card (player). */
    FULL,

    /** Sharp artwork on the left that fades into black on its right edge (lyrics). */
    LEFT,
}

private fun horizontalScrim(): Brush = Brush.horizontalGradient(
    0f to Color.Black.copy(alpha = 0.08f),
    0.26f to Color.Black.copy(alpha = 0.12f),
    0.5f to Color.Black.copy(alpha = 0.62f),
    0.64f to Color.Black.copy(alpha = 0.94f),
    0.7f to Color.Black,
    1f to Color.Black,
)

private fun leftTopBottomScrim(): Brush = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.52f),
    0.3f to Color.Black.copy(alpha = 0.06f),
    0.55f to Color.Transparent,
    1f to Color.Black.copy(alpha = 0.7f),
)

private fun fullScrim(): Brush = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.36f),
    1f to Color.Black.copy(alpha = 0.6f),
)

/**
 * The picture behind a music card. With blur on, the artwork is stretched softly over the card (strength is a
 * setting); with blur off the card stays plain black. The lyrics card additionally shows the artwork sharp on
 * its left side.
 */
@Composable
internal fun ArtworkBackdrop(
    media: MediaUi?,
    s: NovaSettings,
    mode: BackdropMode,
    modifier: Modifier = Modifier,
) {
    val bitmap = media?.artwork
    Box(modifier) {
        if (s.blurEnabled) {
            Crossfade(targetState = bitmap, modifier = Modifier.fillMaxSize(), animationSpec = tween(420), label = "blurBackdrop") { b ->
                if (b != null) {
                    val image = remember(b, s.blurStrength) { softThumb(b, s.blurStrength).asImageBitmap() }
                    Image(
                        bitmap = image,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (mode == BackdropMode.FULL) 0.62f else 0.4f },
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.Medium,
                    )
                }
            }
        }
        if (mode == BackdropMode.LEFT) {
            Crossfade(targetState = bitmap, modifier = Modifier.fillMaxSize(), animationSpec = tween(420), label = "leftArtwork") { b ->
                if (b != null) {
                    val image = remember(b) { b.asImageBitmap() }
                    Image(
                        bitmap = image,
                        contentDescription = null,
                        modifier = Modifier.fillMaxHeight().fillMaxWidth(0.66f),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            Box(Modifier.fillMaxSize().background(horizontalScrim()))
            Box(Modifier.fillMaxSize().background(leftTopBottomScrim()))
        } else {
            Box(Modifier.fillMaxSize().background(fullScrim()))
        }
    }
}

/** The warm haze in the track's colour that rises from the bottom of a music card (and fades in smoothly). */
@Composable
internal fun AccentWash(accent: Color, strength: Float, modifier: Modifier = Modifier) {
    val k by animateFloatAsState(strength, tween(520), label = "wash")
    Box(
        modifier.drawBehind {
            if (k <= 0.01f) return@drawBehind
            drawRect(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.34f to Color.Transparent,
                    1f to accent.copy(alpha = (0.9f * k).coerceAtMost(0.95f)),
                ),
            )
            val r = this.size.width * 0.75f
            val c = Offset(this.size.width / 2f, this.size.height)
            drawCircle(
                brush = Brush.radialGradient(listOf(accent.copy(alpha = (0.6f * k).coerceAtMost(0.9f)), Color.Transparent), center = c, radius = r),
                radius = r,
                center = c,
            )
        },
    )
}

// ---------------------------------------------------------------------------------------------
// Text and edges
// ---------------------------------------------------------------------------------------------

/** Soft shadow that keeps white text readable on top of artwork. */
internal val OverlayShadow = Shadow(color = Color.Black.copy(alpha = 0.65f), offset = Offset(0f, 2f), blurRadius = 8f)

/** One line of text that scrolls sideways (after a pause) when it is longer than the room it has. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MarqueeText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    animate: Boolean = true,
) {
    BasicText(
        text = text,
        modifier = if (animate) modifier.basicMarquee(iterations = Int.MAX_VALUE, velocity = 30.dp) else modifier,
        style = if (color != Color.Unspecified) style.copy(color = color) else style,
        maxLines = 1,
        softWrap = false,
        overflow = if (animate) TextOverflow.Clip else TextOverflow.Ellipsis,
    )
}

/** Fades the left and right [edge] of whatever is drawn, so scrolling text slides out instead of being cut. */
internal fun Modifier.fadeEdges(edge: Dp = 10.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val w = size.width
        if (w <= 0f) return@drawWithContent
        val f = (edge.toPx() / w).coerceIn(0f, 0.5f)
        drawRect(
            brush = Brush.horizontalGradient(
                0f to Color.Transparent,
                f to Color.Black,
                1f - f to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

/** Fades the top and bottom [edge], used for the scrolling lyrics. */
internal fun Modifier.fadeVertical(edge: Dp = 26.dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val h = size.height
        if (h <= 0f) return@drawWithContent
        val f = (edge.toPx() / h).coerceIn(0f, 0.5f)
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                f to Color.Black,
                1f - f to Color.Black,
                1f to Color.Transparent,
            ),
            blendMode = BlendMode.DstIn,
        )
    }

// ---------------------------------------------------------------------------------------------
// Artwork with a progress ring (collapsed music pill)
// ---------------------------------------------------------------------------------------------

/**
 * Round artwork inside a thin ring that fills as the track plays (real position from the player). The picture
 * shrinks a little when the music is paused and springs back when it plays.
 */
@Composable
internal fun RingArtwork(
    media: MediaUi?,
    diameter: Dp,
    accent: Color,
    playing: Boolean,
    reduced: Boolean,
    showRing: Boolean,
    modifier: Modifier = Modifier,
) {
    val now by rememberTicker(playing && showRing, 1000L)
    val duration = media?.durationMs ?: 0L
    val target = if (showRing && media != null && duration > 0L) {
        media.playback.positionAt(now, duration).coerceIn(0L, duration).toFloat() / duration.toFloat()
    } else {
        0f
    }
    val progress by animateFloatAsState(target, tween(if (reduced) 0 else 950, easing = LinearEasing), label = "ring")
    val scale by animateFloatAsState(if (playing) 1f else 0.88f, spring(dampingRatio = 0.6f, stiffness = 380f), label = "ringArtwork")
    val stroke = 2.dp
    Box(
        modifier
            .size(diameter)
            .drawBehind {
                val sw = stroke.toPx()
                val d = this.size.minDimension - sw
                val topLeft = Offset(sw / 2f, sw / 2f)
                val arc = Size(d, d)
                drawArc(
                    color = Color.White.copy(alpha = 0.16f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arc,
                    style = Stroke(width = sw),
                )
                if (progress > 0.003f) {
                    drawArc(
                        color = accent,
                        startAngle = -90f,
                        sweepAngle = 360f * progress.coerceAtMost(1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arc,
                        style = Stroke(width = sw, cap = StrokeCap.Round),
                    )
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val inner = diameter - 6.dp
        Box(Modifier.size(inner).graphicsLayer {
            scaleX = scale
            scaleY = scale
        }) {
            Artwork(media, inner, 99.dp)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Buttons that move
// ---------------------------------------------------------------------------------------------

/** A ring that grows and fades behind a control when it is tapped. */
internal class Halo {
    val progress = Animatable(1f)

    suspend fun fire() {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(460))
    }
}

internal fun Modifier.halo(halo: Halo, color: Color, from: Dp, to: Dp): Modifier = drawBehind {
    val p = halo.progress.value
    if (p < 0.999f) {
        val a = 1f - p
        drawCircle(color.copy(alpha = color.alpha * a * a), radius = from.toPx() + (to.toPx() - from.toPx()) * p)
    }
}

/**
 * Previous / next. A plain white glyph with a wide touch area; on tap it kicks a few dp in the direction it
 * points, springs back, and a soft ring spreads out behind it.
 */
@Composable
internal fun SkipButton(
    icon: NovaIcon,
    label: String,
    direction: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    glyph: Dp = 30.dp,
    touchWidth: Dp = 76.dp,
    touchHeight: Dp = 60.dp,
    onClick: () -> Unit,
) {
    val kick = remember { Animatable(0f) }
    val halo = remember { Halo() }
    val scope = rememberCoroutineScope()
    Box(
        modifier
            .size(width = touchWidth, height = touchHeight)
            .halo(halo, Color.White.copy(alpha = 0.2f), touchHeight * 0.27f, touchHeight * 0.57f)
            .pressable(enabled = enabled, label = label, pressedScale = 0.82f) {
                scope.launch {
                    kick.snapTo(0f)
                    kick.animateTo(direction.toFloat(), tween(80))
                    kick.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 420f))
                }
                scope.launch { halo.fire() }
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        NovaIconView(
            icon,
            if (enabled) tint else tint.copy(alpha = 0.32f),
            Modifier.graphicsLayer { translationX = kick.value * 8.dp.toPx() },
            size = glyph,
        )
    }
}

private val PLAY_LEFT = floatArrayOf(0.24f, 0.10f, 0.55f, 0.30f, 0.55f, 0.70f, 0.24f, 0.90f)
private val PLAY_RIGHT = floatArrayOf(0.55f, 0.30f, 0.86f, 0.50f, 0.86f, 0.50f, 0.55f, 0.70f)
private val PAUSE_LEFT = floatArrayOf(0.18f, 0.12f, 0.42f, 0.12f, 0.42f, 0.88f, 0.18f, 0.88f)
private val PAUSE_RIGHT = floatArrayOf(0.58f, 0.12f, 0.82f, 0.12f, 0.82f, 0.88f, 0.58f, 0.88f)

/** Draws the play triangle ([t] = 0) turning into two pause bars ([t] = 1), corner by corner. */
private fun DrawScope.drawPlayPause(t: Float, color: Color) {
    val w = this.size.minDimension
    val path = Path()
    fun polygon(from: FloatArray, to: FloatArray) {
        for (i in 0 until 4) {
            val x = (from[i * 2] + (to[i * 2] - from[i * 2]) * t) * w
            val y = (from[i * 2 + 1] + (to[i * 2 + 1] - from[i * 2 + 1]) * t) * w
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }
    polygon(PLAY_LEFT, PAUSE_LEFT)
    polygon(PLAY_RIGHT, PAUSE_RIGHT)
    drawPath(path, color)
    // A round-joined outline in the same colour softens every corner.
    drawPath(path, color, style = Stroke(width = w * 0.09f, join = StrokeJoin.Round))
}

/** Play / pause as a plain white glyph that morphs between the two shapes, with a ring that spreads on tap. */
@Composable
internal fun PlayPauseButton(
    playing: Boolean,
    enabled: Boolean,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    glyph: Dp = 34.dp,
    touch: Dp = 68.dp,
    onClick: () -> Unit,
) {
    val morph by animateFloatAsState(if (playing) 1f else 0f, spring(dampingRatio = 0.72f, stiffness = 420f), label = "playMorph")
    val halo = remember { Halo() }
    val scope = rememberCoroutineScope()
    val ink = if (enabled) tint else tint.copy(alpha = 0.34f)
    Box(
        modifier
            .size(touch)
            .halo(halo, Color.White.copy(alpha = 0.22f), touch * 0.3f, touch * 0.62f)
            .pressable(enabled = enabled, label = label, pressedScale = 0.84f) {
                scope.launch { halo.fire() }
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(glyph)) { drawPlayPause(morph, ink) }
    }
}

/**
 * The round quote button that opens and closes the lyrics. Idle: a dim disc with a white quote mark. Active:
 * a white disc with a black mark. The colours cross-fade and the whole button pops when it toggles.
 */
@Composable
internal fun QuoteButton(
    active: Boolean,
    enabled: Boolean,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    onClick: () -> Unit,
) {
    val fill by animateColorAsState(if (active) Color.White else Color.White.copy(alpha = 0.18f), tween(240), label = "quoteFill")
    val ink by animateColorAsState(if (active) Color.Black else Color.White, tween(240), label = "quoteInk")
    val pop = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(active) {
        if (first) {
            first = false
        } else {
            pop.snapTo(0.78f)
            pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 380f))
        }
    }
    Box(
        modifier
            .size(size)
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
                alpha = if (enabled) 1f else 0.4f
            }
            .pressable(enabled = enabled, label = label, pressedScale = 0.86f, onClick = onClick)
            .clip(CircleShape)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        NovaIconView(NovaIcon.QUOTE, ink, size = size * 0.5f)
    }
}

/**
 * Fades and lifts its content in once, [index] steps after the others, so a card builds up row by row
 * instead of popping in all at once.
 */
internal fun Modifier.staggerIn(index: Int, reduced: Boolean, rise: Dp = 10.dp): Modifier = composed {
    val a = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduced) {
            delay(index * 55L)
            a.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
        }
    }
    graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * rise.toPx()
    }
}
