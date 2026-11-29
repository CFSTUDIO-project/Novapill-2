package app.novapill.android.overlay.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.novapill.android.core.CardKind
import app.novapill.android.core.MediaPlayState
import app.novapill.android.core.TimeFormat
import app.novapill.android.media.MediaUi
import app.novapill.android.media.TransportActions
import app.novapill.android.overlay.IslandActions
import app.novapill.android.overlay.IslandLayout
import app.novapill.android.overlay.IslandUi
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.components.pressable
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType
import kotlinx.coroutines.delay

private val PlayerTitle = NovaType.Title.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, shadow = OverlayShadow)
private val PlayerArtist = NovaType.Body.copy(fontSize = 13.sp, lineHeight = 17.sp, shadow = OverlayShadow)
private val PlayerTime = NovaType.NumberSmall.copy(shadow = OverlayShadow)

/** How strongly the warm haze at the bottom of a music card shows; 0 when the glow is switched off. */
internal fun washStrength(musicGlow: Boolean, glowIntensity: Int): Float =
    if (musicGlow) 0.25f + 0.75f * glowIntensity.coerceIn(0, 100) / 100f else 0f

/**
 * The expanded music card: artwork, title and artist, the live visualizer and the lyrics button on top, a thin seek
 * bar with elapsed and remaining time, and plain white transport glyphs. Behind it the artwork is softened (blur,
 * a setting) and a haze in the track's colour rises from the bottom. Row heights are the ones
 * [IslandLayout] reserves, so the card always fills the pill exactly.
 */
@Composable
internal fun MediaPanel(ui: IslandUi, media: MediaUi?, accent: Color, actions: IslandActions, topPadDp: Float, earsDp: Float) {
    val s = ui.settings
    val reduced = ui.reducedMotion
    val compactLandscape = ui.geometry.landscape && s.lsAutoAdapt && s.lsCompact
    val art = (if (compactLandscape) minOf(s.artworkSizeDp, 44) else s.artworkSizeDp).dp
    val hasProgress = s.showProgress && (media?.durationMs ?: 0L) > 0L
    val cardIndex = ui.cards.indexOf(CardKind.MEDIA).coerceAtLeast(0)

    Box(Modifier.fillMaxSize()) {
        ArtworkBackdrop(media, s, BackdropMode.FULL, Modifier.fillMaxSize())
        AccentWash(accent, washStrength(s.musicGlow, s.glowIntensity), Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().padding(horizontal = (earsDp + 16f).dp)) {
            Spacer(Modifier.height(topPadDp.dp))
            PlayerHeader(ui, media, accent, art, actions, Modifier.staggerIn(0, reduced))
            Spacer(Modifier.height(IslandLayout.PLAYER_GAP_DP.dp))
            if (hasProgress && media != null) {
                ProgressRow(media, actions, Modifier.height(IslandLayout.PLAYER_PROGRESS_DP.dp).staggerIn(1, reduced))
            }
            ControlsRow(media, actions, Modifier.height(IslandLayout.PLAYER_CONTROLS_DP.dp).staggerIn(2, reduced))
            if (s.volumeInMusicCard) {
                VolumeRow(ui, actions, Modifier.height(IslandLayout.PLAYER_VOLUME_DP.dp).staggerIn(3, reduced))
            }
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                if (ui.cards.size > 1) CardDots(ui.cards.size, cardIndex, accent)
            }
        }
        QuoteButton(
            active = false,
            enabled = media?.hasTitle == true,
            label = "Show lyrics",
            modifier = Modifier.align(Alignment.TopEnd).padding(top = (topPadDp + 2f).dp, end = (earsDp + 10f).dp),
            onClick = { actions.toggleLyrics() },
        )
    }
}

@Composable
private fun PlayerHeader(ui: IslandUi, media: MediaUi?, accent: Color, art: Dp, actions: IslandActions, modifier: Modifier) {
    val s = ui.settings
    val playing = media?.state == MediaPlayState.PLAYING
    // The artwork settles a little when the music pauses and springs back when it plays.
    val artScale by animateFloatAsState(if (playing) 1f else 0.93f, spring(dampingRatio = 0.55f, stiffness = 360f), label = "artScale")
    Row(modifier.fillMaxWidth().height(art), verticalAlignment = Alignment.CenterVertically) {
        if (s.showArtwork) {
            Box(
                Modifier
                    .graphicsLayer {
                        scaleX = artScale
                        scaleY = artScale
                    }
                    .pressable(enabled = media != null, label = "Open player", pressedScale = 0.95f) { actions.openPlayer() },
            ) {
                Artwork(media, art, 12.dp)
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            if (s.showTitleArtist) {
                MarqueeText(
                    text = media?.title?.ifBlank { null } ?: "Nothing playing",
                    style = PlayerTitle,
                    modifier = Modifier.fillMaxWidth().fadeEdges(8.dp),
                )
                val artist = media?.artist.orEmpty()
                if (artist.isNotBlank()) {
                    MarqueeText(
                        text = artist,
                        style = PlayerArtist,
                        modifier = Modifier.fillMaxWidth().fadeEdges(8.dp),
                        color = NovaColors.Text2,
                    )
                }
            }
        }
        if (s.visualizerEnabled) {
            Spacer(Modifier.width(8.dp))
            Visualizer(playing, accent, s.visualizerIntensity, ui.reducedMotion, Modifier.size(width = 22.dp, height = 22.dp))
        }
        // Room for the lyrics button, which sits in the top right corner of the card.
        Spacer(Modifier.width(48.dp))
    }
}

/** Elapsed time, a thin seek bar, remaining time. [compact] is the narrow variant used beside the lyrics. */
@Composable
internal fun ProgressRow(media: MediaUi, actions: IslandActions, modifier: Modifier, compact: Boolean = false) {
    val playing = media.state == MediaPlayState.PLAYING
    val now = rememberTicker(playing, 250L).value
    val duration = media.durationMs
    val position = media.playback.positionAt(now, duration).coerceIn(0L, duration)
    val live = if (duration > 0L) position.toFloat() / duration.toFloat() else 0f
    var drag by remember { mutableStateOf<Float?>(null) }
    var held by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(held) {
        if (held != null) {
            delay(900)
            held = null
        }
    }
    val fraction = drag ?: held ?: live
    val shownMs = (fraction * duration).toLong()
    val canSeek = TransportActions.canSeek(media.playback.actions)

    val timeStyle = if (compact) PlayerTime.copy(fontSize = 10.sp) else PlayerTime
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PillText(TimeFormat.trackTime(shownMs), timeStyle, Modifier.width(if (compact) 28.dp else 40.dp), color = NovaColors.Text2)
        PillSlider(
            fraction = fraction,
            onChange = { drag = it },
            onFinished = { f ->
                drag = null
                held = f
                actions.seekTo((f * duration).toLong())
            },
            onCancel = { drag = null },
            enabled = canSeek,
            accent = Color.White,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        PillText(
            "-" + TimeFormat.trackTime((duration - shownMs).coerceAtLeast(0L)),
            timeStyle,
            Modifier.width(if (compact) 34.dp else 46.dp),
            color = NovaColors.Text2,
            align = TextAlign.End,
        )
    }
}

/** Previous, play or pause, next as plain white glyphs. [compact] is the narrow variant used beside the lyrics. */
@Composable
internal fun ControlsRow(media: MediaUi?, actions: IslandActions, modifier: Modifier, compact: Boolean = false) {
    val playbackActions = media?.playback?.actions ?: 0L
    val playing = media?.state == MediaPlayState.PLAYING || media?.state == MediaPlayState.BUFFERING
    val canToggle = media != null && (if (playing) TransportActions.canPause(playbackActions) else TransportActions.canPlay(playbackActions))
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = if (compact) Arrangement.SpaceBetween else Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkipButton(
            icon = NovaIcon.PREVIOUS,
            label = "Previous track",
            direction = -1,
            enabled = media != null && TransportActions.canPrevious(playbackActions),
            glyph = if (compact) 22.dp else 30.dp,
            touchWidth = if (compact) 40.dp else 76.dp,
            touchHeight = if (compact) 48.dp else 60.dp,
            onClick = { actions.previous() },
        )
        PlayPauseButton(
            playing = playing,
            enabled = canToggle,
            label = if (playing) "Pause" else "Play",
            glyph = if (compact) 26.dp else 34.dp,
            touch = if (compact) 48.dp else 68.dp,
            onClick = { actions.playPause() },
        )
        SkipButton(
            icon = NovaIcon.NEXT,
            label = "Next track",
            direction = 1,
            enabled = media != null && TransportActions.canNext(playbackActions),
            glyph = if (compact) 22.dp else 30.dp,
            touchWidth = if (compact) 40.dp else 76.dp,
            touchHeight = if (compact) 48.dp else 60.dp,
            onClick = { actions.next() },
        )
    }
}

@Composable
private fun VolumeRow(ui: IslandUi, actions: IslandActions, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        NovaIconView(NovaIcon.VOLUME_LOW, NovaColors.Text3, size = 16.dp)
        Spacer(Modifier.width(10.dp))
        PillSlider(
            fraction = ui.tools.volume.fraction,
            onChange = { actions.setVolume(it) },
            onFinished = { actions.setVolume(it) },
            enabled = ui.tools.volume.max > 0,
            accent = Color.White,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        Spacer(Modifier.width(10.dp))
        NovaIconView(NovaIcon.VOLUME, NovaColors.Text3, size = 16.dp)
    }
}
