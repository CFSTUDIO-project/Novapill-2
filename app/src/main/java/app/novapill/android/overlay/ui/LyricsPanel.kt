package app.novapill.android.overlay.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.core.CardKind
import app.novapill.android.core.MediaPlayState
import app.novapill.android.core.TimeFormat
import app.novapill.android.lyrics.KaraokeFill
import app.novapill.android.lyrics.LyricLine
import app.novapill.android.lyrics.LyricsSource
import app.novapill.android.lyrics.LyricsState
import app.novapill.android.lyrics.LyricsSync
import app.novapill.android.lyrics.LyricsUnavailable
import app.novapill.android.lyrics.SyncKind
import app.novapill.android.media.MediaUi
import app.novapill.android.overlay.IslandActions
import app.novapill.android.overlay.IslandUi
import app.novapill.android.settings.LyricsHighlight
import app.novapill.android.settings.NovaSettings
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.pressable
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType
import kotlinx.coroutines.delay
import kotlin.math.abs

private val LyricsTitle = NovaType.Title.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, shadow = OverlayShadow)
private val LyricsArtist = NovaType.Body.copy(fontSize = 13.sp, lineHeight = 17.sp, shadow = OverlayShadow)
private val LyricsNote = NovaType.Caption.copy(fontSize = 13.sp, lineHeight = 18.sp, shadow = OverlayShadow)

/** Where the lyric lines start: below the corner button, so no line ever runs under it. */
private const val LYRICS_TOP_INSET_DP = 40f

/**
 * The lyrics card. A large artwork on the left fades into black; title, artist, seek bar and transport sit on it.
 * The lyric lines are on the right: the current line is bold and white, the lines around it fade with distance,
 * long lines wrap. Everything shown comes from a real lyric source (an imported .LRC file or LRCLIB). Line sync is
 * labelled "Line sync" and is never drawn as word sync; text without timestamps is labelled "Unsynced lyrics" and
 * never auto-scrolls. Tap the lyrics to show the sync controls.
 */
@Composable
internal fun LyricsPanel(ui: IslandUi, media: MediaUi?, accent: Color, actions: IslandActions, topPadDp: Float, earsDp: Float) {
    val s = ui.settings
    val reduced = ui.reducedMotion
    val landscape = ui.geometry.landscape
    val hasProgress = s.showProgress && (media?.durationMs ?: 0L) > 0L
    val multi = ui.cards.size > 1
    val cardIndex = ui.cards.indexOf(CardKind.MEDIA).coerceAtLeast(0)
    // The sync controls show for a moment when a track's lyrics appear, then again whenever the lyrics are tapped.
    val tune = remember(media?.trackId) { mutableStateOf(true) }
    LaunchedEffect(tune.value, ui.lyricsOffsetMs, ui.settings.lyricsKaraoke) {
        if (tune.value) {
            delay(3400)
            tune.value = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        ArtworkBackdrop(media, s, BackdropMode.LEFT, Modifier.fillMaxSize())
        AccentWash(accent, washStrength(s.musicGlow, s.glowIntensity), Modifier.fillMaxSize())
        Row(
            Modifier
                .fillMaxSize()
                .padding(
                    start = (earsDp + 14f).dp,
                    end = (earsDp + 12f).dp,
                    top = topPadDp.dp,
                    bottom = (12f + if (multi) 14f else 0f).dp,
                ),
        ) {
            LyricsLeft(ui, media, actions, hasProgress, Modifier.weight(if (landscape) 0.4f else 0.46f).fillMaxHeight())
            Spacer(Modifier.width(10.dp))
            LyricsArea(
                ui = ui,
                media = media,
                accent = accent,
                actions = actions,
                tune = tune,
                modifier = Modifier
                    .weight(if (landscape) 0.6f else 0.54f)
                    .fillMaxHeight()
                    .padding(top = LYRICS_TOP_INSET_DP.dp)
                    .staggerIn(1, reduced, rise = 6.dp),
            )
        }
        QuoteButton(
            active = true,
            enabled = media?.hasTitle == true,
            label = "Hide lyrics",
            modifier = Modifier.align(Alignment.TopEnd).padding(top = (topPadDp + 2f).dp, end = (earsDp + 10f).dp),
            onClick = { actions.toggleLyrics() },
        )
        if (multi) {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)) {
                CardDots(ui.cards.size, cardIndex, accent)
            }
        }
    }
}

@Composable
private fun LyricsLeft(ui: IslandUi, media: MediaUi?, actions: IslandActions, hasProgress: Boolean, modifier: Modifier) {
    val reduced = ui.reducedMotion
    Column(modifier) {
        Column(Modifier.staggerIn(0, reduced)) {
            MarqueeText(
                text = media?.title?.ifBlank { null } ?: "Nothing playing",
                style = LyricsTitle,
                modifier = Modifier.fillMaxWidth().fadeEdges(8.dp),
            )
            val artist = media?.artist.orEmpty()
            if (artist.isNotBlank()) {
                MarqueeText(
                    text = artist,
                    style = LyricsArtist,
                    modifier = Modifier.fillMaxWidth().fadeEdges(8.dp),
                    color = NovaColors.Text2,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (hasProgress && media != null) {
            ProgressRow(media, actions, Modifier.height(24.dp).staggerIn(2, reduced), compact = true)
        }
        ControlsRow(media, actions, Modifier.height(50.dp).staggerIn(3, reduced), compact = true)
    }
}

@Composable
private fun LyricsArea(
    ui: IslandUi,
    media: MediaUi?,
    accent: Color,
    actions: IslandActions,
    tune: MutableState<Boolean>,
    modifier: Modifier,
) {
    Box(modifier.pointerInput(Unit) { detectTapGestures { tune.value = !tune.value } }) {
        when (val state = ui.lyrics) {
            is LyricsState.Ready -> {
                LyricsBody(state, ui, media, accent, Modifier.fillMaxSize())
                TuneBar(state, ui.lyricsOffsetMs, tune.value, actions, accent, ui.settings.lyricsKaraoke && !ui.reducedMotion, Modifier.align(Alignment.BottomCenter))
            }
            is LyricsState.Pick -> LyricsPick(state, actions)
            is LyricsState.Unavailable -> LyricsMessage(state, actions)
            is LyricsState.Loading, LyricsState.Idle -> LyricsLoading(ui.reducedMotion)
        }
    }
}

@Composable
private fun LyricsBody(state: LyricsState.Ready, ui: IslandUi, media: MediaUi?, accent: Color, modifier: Modifier) {
    val s = ui.settings
    val lines = state.lines
    if (state.instrumental || lines.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            PillText(if (state.instrumental) "Instrumental" else "No lyric text", LyricsNote, color = NovaColors.Text2)
        }
        return
    }
    val reduced = ui.reducedMotion
    val synced = state.syncKind != SyncKind.NONE
    val fontSp = 17f * s.lyricsFontPercent / 100f * (if (ui.geometry.landscape) 1.05f else 1f)
    val gap = (6f * s.lyricsSpacingPercent / 100f).dp
    val playing = media?.state == MediaPlayState.PLAYING

    val now = rememberTicker(synced && playing, 100L).value
    val position = media?.playback?.positionAt(now, media.durationMs) ?: 0L
    val lookup = LyricsSync.lookupPosition(position, ui.lyricsOffsetMs)
    val active = if (synced) LyricsSync.activeIndex(lines, lookup) else -1
    val activeColor = if (s.lyricsHighlight == LyricsHighlight.ACCENT) accent else Color.White

    // Karaoke fill (Beta): one clock for the whole list, read only while drawing the current line.
    val karaokeOn = s.lyricsKaraoke && synced && !reduced
    val frame = rememberFrameClock(karaokeOn && playing, 16L)
    val feed = if (karaokeOn) {
        KaraokeFeed(
            clock = frame,
            lookupPositionMs = { LyricsSync.lookupPosition(media?.positionNow() ?: 0L, ui.lyricsOffsetMs) },
        )
    } else {
        null
    }

    val listState = rememberLazyListState()
    LaunchedEffect(active, synced, lines.size, reduced) {
        if (synced) centerLine(listState, active.coerceAtLeast(0), animate = !reduced)
    }

    BoxWithConstraints(modifier) {
        // Half a viewport of padding on both sides lets the first and the last line reach the middle too.
        val half = maxHeight / 2
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().fadeVertical(30.dp),
            // The glow around the lit letters needs a little room beside the text, or the list would cut it off.
            contentPadding = PaddingValues(
                start = if (karaokeOn) 6.dp else 0.dp,
                top = if (synced) half else 6.dp,
                end = if (karaokeOn) 4.dp else 0.dp,
                bottom = if (synced) half else 30.dp,
            ),
            userScrollEnabled = !synced,
        ) {
            itemsIndexed(lines) { index, line ->
                val isActive = synced && index == active
                LyricRow(
                    line = line,
                    distance = if (synced) abs(index - active.coerceAtLeast(0)) else -1,
                    isActive = isActive,
                    activeWord = if (isActive && !karaokeOn && state.syncKind == SyncKind.WORD) LyricsSync.activeWordIndex(line, lookup) else -1,
                    barProgress = if (isActive && !karaokeOn && s.lyricsHighlight == LyricsHighlight.BAR) LyricsSync.lineProgress(lines, index, lookup) else 0f,
                    karaoke = feed,
                    nextStartMs = lines.getOrNull(index + 1)?.timeMs,
                    activeColor = activeColor,
                    accent = accent,
                    fontSp = fontSp,
                    gap = gap,
                    reduced = reduced,
                )
            }
        }
    }
}

/** Scrolls so that line [index] sits in the middle of the viewport; jumps first when the line is far away. */
private suspend fun centerLine(state: LazyListState, index: Int, animate: Boolean) {
    for (attempt in 0 until 3) {
        val info = state.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == index }
        if (item == null) {
            state.scrollToItem(index)
            withFrameNanos { }
            continue
        }
        val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2f
        val delta = item.offset + item.size / 2f - viewportCenter
        if (abs(delta) < 1f) return
        if (animate && attempt == 0) {
            state.animateScrollBy(delta, tween(420, easing = FastOutSlowInEasing))
        } else {
            state.scrollBy(delta)
        }
        return
    }
}

@Composable
private fun LyricRow(
    line: LyricLine,
    distance: Int,
    isActive: Boolean,
    activeWord: Int,
    barProgress: Float,
    karaoke: KaraokeFeed?,
    nextStartMs: Long?,
    activeColor: Color,
    accent: Color,
    fontSp: Float,
    gap: Dp,
    reduced: Boolean,
) {
    // With the karaoke fill the current line starts dim and is lit letter by letter, so its base is dimmer.
    val karaokeLine = karaoke != null && line.text.isNotBlank()
    // The current line is solid white; the lines around it fade out with their distance from it.
    val target = when {
        distance < 0 -> 0.86f
        isActive -> if (karaokeLine) 0.5f else 1f
        distance == 1 -> 0.56f
        distance == 2 -> 0.38f
        else -> 0.26f
    }
    val level by animateFloatAsState(target, tween(if (reduced) 0 else 320), label = "lyricLevel")
    val hot by animateFloatAsState(if (isActive) 1f else 0f, tween(if (reduced) 0 else 300), label = "lyricHot")
    val style = TextStyle(
        fontSize = fontSp.sp,
        lineHeight = (fontSp * 1.26f).sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.1f).sp,
        color = (if (karaokeLine) Color.White else lerp(Color.White, activeColor, hot)).copy(alpha = level),
        shadow = OverlayShadow,
    )
    val words = line.words
    val layoutHolder = remember { KaraokeText() }
    val text: AnnotatedString = if (!karaokeLine && isActive && words != null && activeWord >= 0) {
        buildAnnotatedString {
            words.forEachIndexed { i, w ->
                if (i > 0) append(" ")
                withStyle(SpanStyle(color = if (i <= activeWord) activeColor else Color.White.copy(alpha = 0.42f))) { append(w.text) }
            }
        }
    } else {
        AnnotatedString(line.text.ifBlank { "···" })
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = gap)
            .drawBehind {
                if (barProgress > 0f) {
                    val h = 2.dp.toPx()
                    drawRoundRect(
                        color = accent.copy(alpha = 0.9f),
                        topLeft = Offset(0f, size.height - h),
                        size = Size(size.width * barProgress, h),
                        cornerRadius = CornerRadius(h / 2f, h / 2f),
                    )
                }
            },
    ) {
        BasicText(
            text = text,
            style = style,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { layoutHolder.layout = it },
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val k = 0.9f + 0.1f * hot
                    scaleX = k
                    scaleY = k
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .then(
                    if (karaoke != null && karaokeLine && (isActive || hot > 0.01f)) {
                        Modifier.karaokeFill(
                            text = layoutHolder,
                            feed = karaoke,
                            charsAt = { position -> KaraokeFill.filledChars(line, nextStartMs, position) },
                            fontSp = fontSp,
                            fill = activeColor,
                            glow = accent,
                            strength = hot,
                        )
                    } else {
                        Modifier
                    },
                ),
        )
    }
}

/** Source, kind of sync and the timing offset. Appears over the bottom of the lyrics and fades away by itself. */
@Composable
private fun TuneBar(
    state: LyricsState.Ready,
    offsetMs: Int,
    visible: Boolean,
    actions: IslandActions,
    accent: Color,
    karaokeOn: Boolean,
    modifier: Modifier,
) {
    val a by animateFloatAsState(if (visible) 1f else 0f, tween(220), label = "tune")
    if (a < 0.01f) return
    val kind = when (state.syncKind) {
        SyncKind.WORD -> "Word sync"
        SyncKind.LINE -> "Line sync"
        SyncKind.NONE -> "Unsynced lyrics"
    }
    val source = when (state.source) {
        LyricsSource.IMPORTED -> "Imported file"
        LyricsSource.LRCLIB -> "LRCLIB"
    }
    Column(
        modifier
            .graphicsLayer {
                alpha = a
                translationY = (1f - a) * 10.dp.toPx()
            }
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black.copy(alpha = 0.8f))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PillText("$kind · $source", NovaType.Caption.copy(fontSize = 10.sp, lineHeight = 13.sp), color = NovaColors.Text2)
        if (state.syncKind != SyncKind.NONE) {
            val label = if (offsetMs == 0) "0 ms" else (if (offsetMs > 0) "+$offsetMs ms" else "$offsetMs ms")
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(
                    icon = NovaIcon.MINUS,
                    label = "Lyrics earlier by 50 milliseconds",
                    onClick = { actions.nudgeLyricsOffset(-NovaSettings.OFFSET_STEP_MS) },
                    size = 32.dp,
                    iconSize = 14.dp,
                )
                PillText(label, NovaType.NumberSmall.copy(fontSize = 11.sp), Modifier.width(48.dp), color = NovaColors.Text1, align = TextAlign.Center)
                RoundButton(
                    icon = NovaIcon.PLUS,
                    label = "Lyrics later by 50 milliseconds",
                    onClick = { actions.nudgeLyricsOffset(NovaSettings.OFFSET_STEP_MS) },
                    size = 32.dp,
                    iconSize = 14.dp,
                )
                RoundButton(
                    icon = NovaIcon.RESET,
                    label = "Reset lyrics timing",
                    onClick = { actions.resetLyricsOffset() },
                    size = 32.dp,
                    iconSize = 14.dp,
                    enabled = offsetMs != 0,
                )
            }
            KaraokeChip(on = karaokeOn, accent = accent, onClick = { actions.toggleKaraoke() })
        }
    }
}

/** Quick switch for the karaoke fill. It is labelled Beta because the timing of line-synced lyrics is an estimate. */
@Composable
private fun KaraokeChip(on: Boolean, accent: Color, onClick: () -> Unit) {
    val tint by animateFloatAsState(if (on) 1f else 0f, tween(200), label = "karaokeChip")
    Row(
        Modifier
            .height(30.dp)
            .pressable(label = if (on) "Turn the karaoke fill off (Beta)" else "Turn the karaoke fill on (Beta)", onClick = onClick)
            .clip(CircleShape)
            .background(lerp(Color.White.copy(alpha = 0.12f), accent.copy(alpha = 0.34f), tint))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PillText("Karaoke", NovaType.Button.copy(fontSize = 11.sp), color = if (on) Color.White else NovaColors.Text2)
        Spacer(Modifier.width(5.dp))
        PillText("[Beta]", NovaType.Caption.copy(fontSize = 9.sp), color = NovaColors.Text3)
        Spacer(Modifier.width(7.dp))
        PillText(if (on) "On" else "Off", NovaType.Button.copy(fontSize = 11.sp), color = if (on) Color.White else NovaColors.Text2)
    }
}

@Composable
private fun LyricsLoading(reduced: Boolean) {
    val pulse = rememberBlink(!reduced, low = 0.3f, periodMs = 800)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        PillText("Loading lyrics", LyricsNote, color = Color.White.copy(alpha = 0.7f * pulse))
    }
}

@Composable
private fun LyricsMessage(state: LyricsState.Unavailable, actions: IslandActions) {
    val message = when (state.reason) {
        LyricsUnavailable.PROVIDER_OFF -> "Online lyrics are off. Import a .LRC file, or enable LRCLIB in Settings."
        LyricsUnavailable.NOT_FOUND -> "Lyrics unavailable for this track"
        LyricsUnavailable.NETWORK -> "Couldn't reach the lyrics service"
        LyricsUnavailable.ERROR -> "Lyrics unavailable for this track"
        LyricsUnavailable.NO_TRACK -> "No track playing"
    }
    val canRetry = state.reason == LyricsUnavailable.NOT_FOUND || state.reason == LyricsUnavailable.NETWORK || state.reason == LyricsUnavailable.ERROR
    Column(Modifier.fillMaxSize().padding(bottom = 6.dp), verticalArrangement = Arrangement.Center) {
        PillText(message, LyricsNote, color = NovaColors.Text2, maxLines = 4)
        if (state.reason != LyricsUnavailable.NO_TRACK) {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (canRetry) {
                    PillButton("Retry", { actions.retryLyrics() }, container = Color.White.copy(alpha = 0.14f), icon = NovaIcon.RESET, height = 34.dp, fontSize = 12)
                }
                PillButton("Import .LRC", { actions.importLyrics() }, container = Color.White.copy(alpha = 0.14f), icon = NovaIcon.UPLOAD, height = 34.dp, fontSize = 12)
            }
        }
    }
}

@Composable
private fun LyricsPick(state: LyricsState.Pick, actions: IslandActions) {
    Column(Modifier.fillMaxSize()) {
        PillText("Pick the matching version", NovaType.Caption.copy(fontSize = 11.sp, shadow = OverlayShadow), Modifier.height(20.dp), color = NovaColors.Text2)
        LazyColumn(Modifier.weight(1f).fadeVertical(16.dp)) {
            itemsIndexed(state.options) { index, option ->
                val c = option.candidate
                val duration = if (c.durationMs > 0L) " · ${TimeFormat.trackTime(c.durationMs)}" else ""
                val sync = if (c.hasSynced) " · synced" else " · plain"
                val text = "${c.title} — ${c.artist}$duration$sync"
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .pressable(label = text, pressedScale = 0.97f) { actions.chooseLyrics(index) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PillText(text, NovaType.BodyStrong.copy(fontSize = 12.sp, lineHeight = 16.sp, shadow = OverlayShadow), maxLines = 3)
                }
            }
        }
    }
}
