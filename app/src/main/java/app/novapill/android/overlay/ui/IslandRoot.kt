package app.novapill.android.overlay.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.core.CardKind
import app.novapill.android.media.MediaUi
import app.novapill.android.notif.PeekPayload
import app.novapill.android.overlay.IslandActions
import app.novapill.android.overlay.IslandLayout
import app.novapill.android.overlay.IslandMotion
import app.novapill.android.overlay.IslandUi
import app.novapill.android.overlay.LayoutRequest
import app.novapill.android.overlay.PillKind
import app.novapill.android.overlay.ScreenInfo
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Matches IslandCoordinator.EXPANDED_TOP_PADDING_DP: the content of a tall panel starts this far below the top edge. */
private const val EXPANDED_TOP_PADDING_DP = 16f

private data class PanelKey(val kind: PillKind, val card: CardKind?, val lyrics: Boolean, val token: String)

/**
 * Draws the island for one [IslandUi]. The same function renders the real overlay window and the
 * interactive preview on the dashboard, so what the preview shows is what the pill does.
 *
 * Text is sized only by the user's "Font size" setting, not by the system font scale: the pill has a fixed,
 * hand-tuned geometry and would otherwise clip.
 */
@Composable
fun IslandRoot(ui: IslandUi, actions: IslandActions, modifier: Modifier = Modifier) {
    val base = LocalDensity.current
    val density = remember(base.density, ui.settings.fontScalePercent) {
        Density(base.density, ui.settings.fontScalePercent / 100f)
    }
    CompositionLocalProvider(LocalDensity provides density) {
        if (ui.repositioning) {
            RepositionLayer(ui, actions, modifier)
        } else {
            // The window frame never moves or resizes sideways, so the pill is placed inside it by absolute offsets.
            Box(modifier.fillMaxSize()) {
                Pill(ui, actions, interactive = true, positioned = true)
            }
        }
    }
}

/**
 * The pill's animated width, height, corner radius and centre (all in dp). They are plain numbers that are only read
 * while the pill is laid out, placed and drawn, so a morph never recomposes the pill or the panel inside it; the
 * panels read the same numbers to decide how much of their content to show.
 */
@Stable
private class PillMorph(width: Float, height: Float, corner: Float, centerX: Float) {
    val width = Animatable(width)
    val height = Animatable(height)
    val corner = Animatable(corner)
    val centerX = Animatable(centerX)

    /**
     * Moves to a new geometry. A move that is still running is taken over with its current speed, so changing the
     * target half-way never jerks. All four numbers use the same spring, so the shape stays in proportion.
     */
    suspend fun moveTo(toWidth: Float, toHeight: Float, toCorner: Float, toCenterX: Float, reduced: Boolean) {
        val opening = IslandMotion.isOpening(width.value, height.value, toWidth, toHeight)
        val spec = morphSpec(opening, reduced)
        coroutineScope {
            launch { width.animateTo(toWidth, spec) }
            launch { height.animateTo(toHeight, spec) }
            launch { corner.animateTo(toCorner, spec) }
            launch { centerX.animateTo(toCenterX, spec) }
        }
    }
}

/** A soft spring for a pill that grows, a critically damped one (no bounce back) for a pill that shrinks. */
private fun morphSpec(opening: Boolean, reduced: Boolean): AnimationSpec<Float> = when {
    reduced -> tween<Float>(140)
    opening -> spring<Float>(dampingRatio = IslandMotion.OPEN_DAMPING, stiffness = IslandMotion.OPEN_STIFFNESS)
    else -> spring<Float>(dampingRatio = IslandMotion.CLOSE_DAMPING, stiffness = IslandMotion.CLOSE_STIFFNESS)
}

private fun pillShape(notch: Boolean, cornerDp: Float): Shape =
    if (notch) NotchShape(IslandLayout.NOTCH_EAR_DP, cornerDp) else RoundedCornerShape(cornerDp.dp)

@Composable
private fun Pill(ui: IslandUi, actions: IslandActions, interactive: Boolean, positioned: Boolean) {
    val s = ui.settings
    val g = ui.geometry
    val reduced = ui.reducedMotion

    val shown = animateFloatAsState(
        targetValue = if (ui.visible) 1f else 0f,
        animationSpec = if (reduced) tween(120) else spring(dampingRatio = 0.82f, stiffness = 380f),
        label = "shown",
    )
    if (!ui.visible && shown.value < 0.01f) return

    // Size, corner and centre are animated as plain numbers and read only in the layout, placement and draw phases:
    // a morph moves the pill without recomposing it or the panel inside it.
    val morph = remember { PillMorph(g.size.widthDp, g.size.heightDp, g.size.cornerDp, g.placement.centerXDp) }
    LaunchedEffect(g.size.widthDp, g.size.heightDp, g.size.cornerDp, g.placement.centerXDp, reduced) {
        morph.moveTo(g.size.widthDp, g.size.heightDp, g.size.cornerDp, g.placement.centerXDp, reduced)
    }
    // The centre is animated in screen coordinates and the (fixed) window frame is subtracted when placing, so a
    // pill whose centre differs between sizes slides smoothly instead of jumping.
    val frameLeft = g.window.leftDp
    val notch = g.notch

    val media = rememberLatest(ui.media)
    val peek = rememberLatest(ui.peek)
    val mediaAccent = remember(media?.accentArgb, s.accentIntensity) { readableAccent(media?.accentArgb, s.accentIntensity) }

    // The soft glow rises from the bottom of the collapsed music pill; the expanded cards draw their own haze, but
    // both share the coloured border along the bottom edge, which follows the track's artwork colour.
    val onMusic = s.musicGlow && ui.card == CardKind.MEDIA
    val glowTarget = if (onMusic && ui.kind == PillKind.COMPACT) s.glowIntensity / 100f else 0f
    val borderTarget = if (onMusic && (ui.kind == PillKind.COMPACT || ui.kind == PillKind.EXPANDED)) s.glowIntensity / 100f else 0f
    val glow = animateFloatAsState(glowTarget, tween(if (reduced) 80 else 420), label = "glow")
    val borderGlow = animateFloatAsState(borderTarget, tween(if (reduced) 80 else 420), label = "borderGlow")

    val pulse = remember { Animatable(0f) }
    LaunchedEffect(ui.peek?.key, reduced) {
        if (ui.peek != null && !reduced) {
            pulse.snapTo(1f)
            pulse.animateTo(0f, tween(1000))
        }
    }

    val latestUi = rememberUpdatedState(ui)
    val latestActions = rememberUpdatedState(actions)
    val borderLevel = s.borderIntensity / 100f

    val key = PanelKey(
        kind = ui.kind,
        card = if (ui.kind == PillKind.EXPANDED || ui.kind == PillKind.COMPACT) ui.card else null,
        lyrics = ui.kind == PillKind.EXPANDED && ui.lyricsOpen,
        token = if (ui.kind == PillKind.PEEK || ui.kind == PillKind.PEEK_CALL) ui.peek?.key ?: peek?.key.orEmpty() else "",
    )

    Box(
        Modifier
            .then(
                if (positioned) {
                    Modifier.offset {
                        // The same rounded width as the layout below, so both edges move together instead of jittering.
                        val widthPx = morph.width.value.dp.roundToPx()
                        IntOffset((morph.centerX.value.dp.toPx() - frameLeft * density - widthPx / 2f).roundToInt(), 0)
                    }
                } else {
                    Modifier
                },
            )
            .layout { measurable, constraints ->
                val w = constraints.constrainWidth(morph.width.value.dp.roundToPx())
                val h = constraints.constrainHeight(morph.height.value.dp.roundToPx())
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(w, h) { placeable.place(0, 0) }
            }
            .graphicsLayer {
                val appear = shown.value
                alpha = appear
                val k = 0.84f + 0.16f * appear
                scaleX = k
                scaleY = k
                transformOrigin = TransformOrigin(0.5f, 0f)
                shape = pillShape(notch, morph.corner.value)
                clip = true
            }
            .background(Color.Black.copy(alpha = s.opacityPercent / 100f))
            .drawBehind {
                val a = glow.value
                if (a > 0.01f) {
                    // A soft, wide glow rising from the bottom edge in the colour of the track's artwork.
                    val strength = a * 0.5f
                    withTransform({ scale(1f, 0.5f, pivot = Offset(size.width / 2f, size.height)) }) {
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(
                                    mediaAccent.copy(alpha = strength),
                                    mediaAccent.copy(alpha = strength * 0.35f),
                                    Color.Transparent,
                                ),
                                center = Offset(size.width / 2f, size.height),
                                radius = size.width * 0.8f,
                            ),
                        )
                    }
                }
            }
            .drawWithContent {
                drawContent()
                val p = pulse.value
                val bottom = borderGlow.value
                if (borderLevel > 0f || p > 0f || bottom > 0.01f) {
                    val stroke = 2.dp.toPx()
                    inset(stroke / 2f) {
                        val path = pillShape(notch, morph.corner.value).createOutline(this.size, layoutDirection, this).toPath()
                        val crimson = max(0.9f * borderLevel, 0.9f * p)
                        if (borderLevel > 0f || p > 0f) {
                            drawPath(
                                path = path,
                                brush = Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.07f + 0.10f * borderLevel + 0.12f * p),
                                        NovaColors.Crimson.copy(alpha = crimson),
                                    ),
                                ),
                                style = Stroke(stroke),
                            )
                        }
                        if (bottom > 0.01f) {
                            // The border at the bottom takes the track's colour and fades out towards the top.
                            drawPath(
                                path = path,
                                brush = Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.5f to Color.Transparent,
                                    1f to mediaAccent.copy(alpha = 0.8f * bottom),
                                ),
                                style = Stroke(stroke),
                            )
                        }
                    }
                }
            }
            .then(if (interactive) Modifier.pillGestures(latestUi, latestActions) else Modifier),
    ) {
        // Short on purpose: the content also fades with the pill's size (see PanelFrame), so the old panel is gone
        // almost at once and the new one shows only when the pill has opened enough to hold it.
        Crossfade(
            targetState = key,
            modifier = Modifier.fillMaxSize(),
            animationSpec = tween(if (reduced) 80 else 170),
            label = "panel",
        ) { k ->
            PanelFrame(k, ui, media, peek, mediaAccent, actions, morph, current = k == key)
        }
        if (ui.kind == PillKind.EXPANDED) NoticeChip(ui.notice)
    }
}

/** Any [Outline] as a [Path], so a stroke needs nothing beyond the basic DrawScope API. */
private fun Outline.toPath(): Path = when (this) {
    is Outline.Generic -> path
    is Outline.Rectangle -> Path().apply { addRect(rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(roundRect) }
}

@Composable
private fun PanelFrame(
    key: PanelKey,
    ui: IslandUi,
    media: MediaUi?,
    peek: PeekPayload?,
    mediaAccent: Color,
    actions: IslandActions,
    morph: PillMorph,
    current: Boolean,
) {
    val g = ui.geometry
    val s = ui.settings
    val screen = remember(g.screenWidthDp, g.screenHeightDp, g.landscape) {
        ScreenInfo(g.screenWidthDp, g.screenHeightDp, 1f, g.landscape, 0f, null)
    }
    val request = LayoutRequest(
        kind = key.kind,
        card = key.card,
        lyricsOpen = key.lyrics,
        showVolume = key.card == CardKind.MEDIA && s.volumeInMusicCard,
        showProgress = s.showProgress && (media?.durationMs ?: 0L) > 0L,
        cardCount = ui.cards.size,
        idleInfo = s.idleInfo,
        peekTall = peek?.body != null,
        cutoutWidthDp = g.cutoutWidthDp,
        notch = g.notch,
    )
    val natural = IslandLayout.size(request, s, screen)
    val extra = if (key.kind == PillKind.EXPANDED) max(0f, g.contentTopInsetDp - EXPANDED_TOP_PADDING_DP) else 0f
    val panelHeight = if (key.kind == PillKind.EXPANDED) min(natural.heightDp + extra, g.screenHeightDp - 24f) else natural.heightDp
    val topPad = max(EXPANDED_TOP_PADDING_DP, g.contentTopInsetDp)
    val accent = if (key.card == CardKind.MEDIA) mediaAccent else NovaColors.Crimson
    // The concave ears of the notch look belong to the shape; the content stays between them.
    val ears = if (g.notch) IslandLayout.NOTCH_EAR_DP else 0f
    val contentWidth = natural.widthDp - 2f * ears

    val reduced = ui.reducedMotion
    // What "fully open" means for this panel: its own size, but never more than the pill will finally be, so the
    // current panel always reaches full opacity. A panel on its way out keeps its own size, so it fades as the pill
    // shrinks below it.
    val openWidth = if (current) min(natural.widthDp, g.size.widthDp) else natural.widthDp
    val openHeight = if (current) min(panelHeight, g.size.heightDp) else panelHeight
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier
                .requiredSize(natural.widthDp.dp, panelHeight.dp)
                .graphicsLayer {
                    // The content is laid out at its full size from the start; it shows, and grows into place, only as
                    // the pill becomes big enough to hold it, and goes first when the pill closes.
                    val reveal = IslandMotion.reveal(morph.width.value, morph.height.value, openWidth, openHeight)
                    alpha = IslandMotion.contentAlpha(reveal)
                    val k = if (reduced) 1f else IslandMotion.contentScale(reveal)
                    scaleX = k
                    scaleY = k
                    transformOrigin = TransformOrigin(0.5f, 0f)
                },
        ) {
            // Most panels keep their content between the notch ears; the music cards paint right up to the edge
            // (their artwork backdrop must not stop short of the ears) and keep only their content inside.
            val padded = Modifier.fillMaxSize().padding(horizontal = ears.dp)
            when (key.kind) {
                PillKind.IDLE -> Box(padded) { IdlePanel(ui, contentWidth) }
                PillKind.COMPACT -> Box(padded) { CompactPanel(ui, key.card, media, contentWidth, accent) }
                PillKind.PEEK -> Box(padded) { PeekPanel(peek, actions) }
                PillKind.PEEK_CALL -> Box(padded) { CallPanel(peek, actions, ui.reducedMotion) }
                PillKind.EXPANDED -> when (key.card) {
                    CardKind.MEDIA -> if (key.lyrics) {
                        LyricsPanel(ui, media, accent, actions, topPad, ears)
                    } else {
                        MediaPanel(ui, media, accent, actions, topPad, ears)
                    }
                    CardKind.TIMER -> Box(padded) { TimerPanel(ui, accent, actions, topPad) }
                    CardKind.STOPWATCH -> Box(padded) { StopwatchPanel(ui, accent, actions, topPad) }
                    CardKind.RECORD -> Box(padded) { RecordPanel(ui, accent, actions, topPad) }
                    CardKind.TOOLS, null -> Box(padded) { ToolsPanel(ui, accent, actions, topPad) }
                }
            }
        }
    }
}

/** Short message chip pinned to the bottom of the expanded panel (for example "This player does not offer next"). */
@Composable
private fun NoticeChip(notice: String?) {
    val text = rememberLatest(notice)
    val visible by animateFloatAsState(if (notice != null) 1f else 0f, tween(180), label = "notice")
    if (text == null || visible < 0.01f) return
    Box(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier
                .graphicsLayer {
                    alpha = visible
                    translationY = (1f - visible) * 8.dp.toPx()
                }
                .clip(CircleShape)
                .background(NovaColors.Surface3)
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            PillText(text, NovaType.Caption.copy(fontSize = 12.sp, lineHeight = 15.sp), color = NovaColors.Text1, align = TextAlign.Center)
        }
    }
}

/**
 * Tap, long press, swipe and "hold to keep the peek". The hold observer watches the Initial pass so it never
 * consumes anything; buttons inside the pill consume their own presses first, so none of these fire for them.
 */
private fun Modifier.pillGestures(
    uiState: androidx.compose.runtime.State<IslandUi>,
    actionsState: androidx.compose.runtime.State<IslandActions>,
): Modifier = this
    .pointerInput(Unit) {
        awaitPointerEventScope {
            var held = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val down = event.changes.any { it.pressed }
                if (down != held) {
                    held = down
                    actionsState.value.peekHold(down)
                }
            }
        }
    }
    .pointerInput(Unit) {
        detectTapGestures(
            onTap = {
                val kind = uiState.value.kind
                if (kind == PillKind.IDLE || kind == PillKind.COMPACT) actionsState.value.haptic()
                actionsState.value.tap()
            },
            onLongPress = { actionsState.value.longPress() },
        )
    }
    .pointerInput(Unit) {
        var dx = 0f
        var dy = 0f
        detectDragGestures(
            onDragStart = {
                dx = 0f
                dy = 0f
            },
            onDrag = { change, amount ->
                change.consume()
                dx += amount.x
                dy += amount.y
            },
            onDragEnd = {
                val ui = uiState.value
                val actions = actionsState.value
                if (!ui.settings.swipeGestures) return@detectDragGestures
                val horizontal = 36.dp.toPx()
                val vertical = 24.dp.toPx()
                when {
                    abs(dx) > abs(dy) && abs(dx) > horizontal -> {
                        if (ui.cards.size > 1 && (ui.kind == PillKind.COMPACT || ui.kind == PillKind.EXPANDED)) {
                            actions.haptic()
                            actions.swipeCard(if (dx < 0f) 1 else -1)
                        }
                    }
                    dy > vertical -> actions.expand()
                    dy < -vertical -> when (ui.kind) {
                        PillKind.EXPANDED -> actions.collapse()
                        PillKind.PEEK, PillKind.PEEK_CALL -> actions.peekDismiss()
                        else -> Unit
                    }
                }
            },
        )
    }

/**
 * Reposition mode: the window covers the screen, the pill is drawn at its current place plus the drag so far,
 * and a finger anywhere moves it. "Done" saves, "Reset" restores the default place.
 */
@Composable
private fun RepositionLayer(ui: IslandUi, actions: IslandActions, modifier: Modifier) {
    val g = ui.geometry
    val density = LocalDensity.current.density
    val latestActions = rememberUpdatedState(actions)
    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .pointerInput(density) {
                detectDragGestures { change, amount ->
                    change.consume()
                    latestActions.value.repositionBy(amount.x / density, amount.y / density)
                }
            },
    ) {
        Box(Modifier.offset(x = (g.placement.leftDp + g.dragDxDp).dp, y = (g.placement.topDp + g.dragDyDp).dp)) {
            Pill(ui, actions, interactive = false, positioned = false)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = (g.placement.topDp + g.dragDyDp + g.size.heightDp + 20f).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PillText("Drag anywhere to move the pill", NovaType.Body.copy(fontSize = 14.sp), color = NovaColors.Text1, align = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Reset", { actions.repositionReset() }, height = 48.dp, fontSize = 14)
                PillButton("Done", { actions.repositionDone() }, container = NovaColors.Crimson, content = Color.White, height = 48.dp, fontSize = 14)
            }
        }
    }
}
