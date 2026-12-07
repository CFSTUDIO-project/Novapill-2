package app.novapill.android.overlay.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.camera.core.ZoomState
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Observer
import app.novapill.android.NovaGraph
import app.novapill.android.core.CamFlash
import app.novapill.android.core.CameraLogic
import app.novapill.android.overlay.BubbleBadge
import app.novapill.android.overlay.FloatingHandle
import app.novapill.android.sensor.CameraEngine
import app.novapill.android.sensor.CameraSaved
import app.novapill.android.sensor.VideoProgress
import app.novapill.android.settings.CamAspect
import app.novapill.android.settings.CamPhotoQuality
import app.novapill.android.settings.CamVideoQuality
import app.novapill.android.settings.NovaSettings
import app.novapill.android.ui.components.NovaIcon
import app.novapill.android.ui.components.NovaIconView
import app.novapill.android.ui.components.NovaSwitch
import app.novapill.android.ui.components.pressable
import app.novapill.android.ui.theme.NovaColors
import app.novapill.android.ui.theme.NovaType
import app.novapill.android.util.IntentLauncher
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long the "Saved" note stays over the picture. */
private const val SAVED_NOTE_MS = 2200L

/** Grey-black plate behind the small round buttons that float over the picture. */
private val CHIP_PLATE = Color(0x73000000)

/**
 * The floating camera. A live preview with a shutter for photos and video, a flash button, a grid, a front/back switch,
 * a self-timer, pinch to zoom and tap to focus (CameraX does the last two), and a settings sheet for the picture quality.
 * Photos and videos are saved to the gallery. The camera is open only while the window is on screen or a video is being
 * recorded: folded into a bubble it lets go, so Android's camera indicator goes off.
 */
@Composable
internal fun FloatingCameraWindow(handle: FloatingHandle) {
    val owner = handle.lifecycleOwner
    val settings by NovaGraph.settings.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val engine = remember { CameraEngine(handle.context, owner, NovaGraph.diagnostics) }
    DisposableEffect(engine) { onDispose { engine.release() } }

    var video by remember { mutableStateOf(settings.camVideoMode) }
    var front by remember { mutableStateOf(settings.camFront && engine.hasFrontCamera) }
    var flash by remember { mutableStateOf(CamFlash.OFF) }
    var torch by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var recordedMs by remember { mutableLongStateOf(0L) }
    var countdown by remember { mutableIntStateOf(0) }
    var countdownJob by remember { mutableStateOf<Job?>(null) }
    var shutterTick by remember { mutableIntStateOf(0) }
    var savedTick by remember { mutableIntStateOf(0) }
    var saveFailed by remember { mutableStateOf(false) }
    var lastUri by remember { mutableStateOf<Uri?>(null) }
    var lastVideo by remember { mutableStateOf(false) }
    var thumb by remember { mutableStateOf<Bitmap?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var streaming by remember { mutableStateOf(false) }

    val minimized = handle.minimized
    // The camera is open only while the window is on screen, or while a video is being recorded behind the bubble.
    LaunchedEffect(minimized, recording) {
        if (!minimized || recording) engine.bind() else engine.unbind()
    }
    LaunchedEffect(minimized) {
        if (minimized) {
            countdownJob?.cancel()
            countdown = 0
            showSettings = false
        }
    }
    LaunchedEffect(recording) { handle.bubbleBadge = if (recording) BubbleBadge.RECORDING else BubbleBadge.NONE }
    LaunchedEffect(front, video, settings.camAspect, settings.camPhotoQuality, settings.camVideoQuality) {
        engine.configure(settings, front, video)
    }
    LaunchedEffect(flash) { engine.setFlash(flash) }
    LaunchedEffect(front, video) { torch = false }
    LaunchedEffect(torch) { engine.setTorch(torch) }
    LaunchedEffect(video) {
        if (video != settings.camVideoMode) NovaGraph.settings.update { it.copy(camVideoMode = video) }
    }
    LaunchedEffect(front) {
        if (front != settings.camFront) NovaGraph.settings.update { it.copy(camFront = front) }
    }
    DisposableEffect(engine) {
        val observer = Observer<ZoomState?> { state -> zoom = state?.zoomRatio ?: 1f }
        engine.controller.zoomState.observe(owner, observer)
        onDispose { engine.controller.zoomState.removeObserver(observer) }
    }

    fun onSaved(result: CameraSaved) {
        savedTick += 1
        when (result) {
            is CameraSaved.Done -> {
                saveFailed = false
                lastUri = result.uri
                lastVideo = result.video
                val uri = result.uri
                if (uri != null) scope.launch { thumb = engine.thumbnail(uri, result.video) }
            }
            is CameraSaved.Failed -> saveFailed = true
        }
    }

    fun takePhoto() {
        shutterTick += 1
        engine.takePhoto(settings, front) { onSaved(it) }
    }

    fun recordVideo() {
        val started = engine.startVideo(settings) { progress ->
            when (progress) {
                VideoProgress.Started -> {
                    recording = true
                    recordedMs = 0L
                }
                is VideoProgress.Running -> recordedMs = progress.elapsedMs
                is VideoProgress.Finished -> {
                    recording = false
                    onSaved(progress.result)
                }
            }
        }
        if (started) {
            recording = true
            recordedMs = 0L
            shutterTick += 1
        } else {
            saveFailed = true
            savedTick += 1
        }
    }

    val onShutter: () -> Unit = {
        when {
            recording -> engine.stopVideo()
            countdown > 0 -> {
                countdownJob?.cancel()
                countdown = 0
            }
            else -> {
                val seconds = settings.camTimerSec
                if (seconds <= 0) {
                    if (video) recordVideo() else takePhoto()
                } else {
                    countdownJob = scope.launch {
                        for (left in seconds downTo 1) {
                            countdown = left
                            delay(1000)
                        }
                        countdown = 0
                        if (video) recordVideo() else takePhoto()
                    }
                }
            }
        }
    }

    val openGallery: () -> Unit = {
        val uri = lastUri
        // Before Android 10 the picture sits in the app's own folder and has no address another app may open.
        if (uri != null && uri.scheme == "content") {
            val view = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, if (lastVideo) "video/mp4" else "image/jpeg")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            IntentLauncher.start(NovaGraph.context, view)
        }
    }

    FloatingFrame(
        title = "Camera",
        buttonsZone = 96.dp,
        buttons = {
            RoundButton(
                icon = NovaIcon.SLIDERS,
                label = if (showSettings) "Close the camera settings" else "Camera settings",
                onClick = { showSettings = !showSettings },
                size = 36.dp,
                container = if (showSettings) NovaColors.Crimson else NovaColors.Surface3,
                iconSize = 16.dp,
            )
            Spacer(Modifier.width(4.dp))
            RoundButton(
                icon = NovaIcon.CLOSE,
                label = "Close the camera",
                onClick = { handle.close() },
                size = 36.dp,
                container = NovaColors.Surface3,
                iconSize = 16.dp,
            )
        },
    ) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp)) {
            PreviewArea(
                engine = engine,
                owner = handle,
                settings = settings,
                recording = recording,
                recordedMs = recordedMs,
                front = front,
                flash = flash,
                torch = torch,
                video = video,
                zoom = zoom,
                streaming = streaming,
                countdown = countdown,
                shutterTick = shutterTick,
                savedTick = savedTick,
                saveFailed = saveFailed,
                onStreaming = { streaming = it },
                onFlash = { flash = flash.next() },
                onTorch = { torch = !torch },
                onGrid = { NovaGraph.settings.update { it.copy(camGrid = !it.camGrid) } },
                onFlip = { front = !front },
            )
            SettingsLayer(showSettings, settings, Modifier.align(Alignment.Center))
        }
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
            Segmented(
                options = listOf("Photo", "Video"),
                selected = if (video) 1 else 0,
                onSelect = { video = it == 1 },
                modifier = Modifier.width(168.dp),
                enabled = !recording && countdown == 0,
                height = 32.dp,
            )
        }
        Row(Modifier.fillMaxWidth().height(86.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                GalleryThumb(thumb, lastVideo, lastUri != null, openGallery)
            }
            ShutterButton(video = video, recording = recording, counting = countdown > 0, onClick = onShutter)
            // The right corner belongs to the window's resize grip, so this slot stops short of it.
            Box(Modifier.weight(1f).padding(end = 36.dp), contentAlignment = Alignment.Center) {
                TimerButton(
                    seconds = settings.camTimerSec,
                    enabled = !recording && countdown == 0,
                    onClick = {
                        val next = nextTimerChoice(settings.camTimerSec)
                        NovaGraph.settings.update { it.copy(camTimerSec = next) }
                    },
                )
            }
        }
    }
}

private fun nextTimerChoice(current: Int): Int = CameraLogic.nextTimer(current, NovaSettings.CAM_TIMER_CHOICES)

/** The picture area: preview, grid, small buttons, countdown, shutter flash and the note that a file was saved. */
@Composable
private fun PreviewArea(
    engine: CameraEngine,
    owner: FloatingHandle,
    settings: NovaSettings,
    recording: Boolean,
    recordedMs: Long,
    front: Boolean,
    flash: CamFlash,
    torch: Boolean,
    video: Boolean,
    zoom: Float,
    streaming: Boolean,
    countdown: Int,
    shutterTick: Int,
    savedTick: Int,
    saveFailed: Boolean,
    onStreaming: (Boolean) -> Unit,
    onFlash: () -> Unit,
    onTorch: () -> Unit,
    onGrid: () -> Unit,
    onFlip: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    DisposableEffect(previewView) {
        val view = previewView
        val observer = Observer<PreviewView.StreamState> { state -> onStreaming(state == PreviewView.StreamState.STREAMING) }
        view?.previewStreamState?.observe(owner.lifecycleOwner, observer)
        onDispose { view?.previewStreamState?.removeObserver(observer) }
    }
    val flashLayer = remember { Animatable(0f) }
    LaunchedEffect(shutterTick) {
        if (shutterTick > 0) {
            flashLayer.snapTo(0.85f)
            flashLayer.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
        }
    }
    var noteVisible by remember { mutableStateOf(false) }
    LaunchedEffect(savedTick) {
        if (savedTick > 0) {
            noteVisible = true
            delay(SAVED_NOTE_MS)
            noteVisible = false
        }
    }
    var slowStart by remember { mutableStateOf(false) }
    LaunchedEffect(streaming) {
        slowStart = false
        if (!streaming) {
            delay(700)
            slowStart = true
        }
    }

    Box(Modifier.fillMaxSize().clip(shape).background(Color.Black)) {
        AndroidView(
            factory = { context ->
                PreviewView(context).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FIT_CENTER
                    controller = engine.controller
                }.also { previewView = it }
            },
            modifier = Modifier.fillMaxSize(),
            onRelease = { it.controller = null },
        )
        if (settings.camGrid) GridLines()

        // Waiting for the first frame.
        AnimatedVisibility(visible = slowStart && !streaming, modifier = Modifier.align(Alignment.Center), enter = fadeIn(), exit = fadeOut()) {
            PillText("Starting the camera", NovaType.Caption, color = NovaColors.Text3)
        }

        // Top left: recording time while recording, otherwise flash and grid.
        Row(
            Modifier.align(Alignment.TopStart).padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (recording) {
                RecPill(recordedMs)
            } else if (!video && engine.hasFlash && !front) {
                ChipButton(
                    icon = when (flash) {
                        CamFlash.OFF -> NovaIcon.FLASH_OFF
                        CamFlash.AUTO -> NovaIcon.FLASH_AUTO
                        CamFlash.ON -> NovaIcon.BOLT
                    },
                    label = "Flash ${flash.name.lowercase()}",
                    active = flash == CamFlash.ON,
                    onClick = onFlash,
                )
            }
            if (video && engine.hasFlash && !front) {
                ChipButton(
                    icon = if (torch) NovaIcon.BOLT else NovaIcon.FLASH_OFF,
                    label = if (torch) "Turn the light off" else "Turn the light on",
                    active = torch,
                    onClick = onTorch,
                )
            }
            if (!recording) {
                ChipButton(icon = NovaIcon.GRID, label = if (settings.camGrid) "Hide the grid" else "Show the grid", active = settings.camGrid, onClick = onGrid)
            }
        }
        // Top right: switch between the back and the front camera.
        if (engine.hasFrontCamera && !recording) {
            ChipButton(
                icon = NovaIcon.FLIP_CAMERA,
                label = if (front) "Use the back camera" else "Use the front camera",
                active = false,
                onClick = onFlip,
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
            )
        }
        // Top centre: zoom.
        AnimatedVisibility(
            visible = zoom > 1.05f,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
        ) {
            Box(Modifier.clip(CircleShape).background(CHIP_PLATE).padding(horizontal = 10.dp, vertical = 5.dp)) {
                PillText(zoomLabel(zoom), NovaType.NumberMid.copy(fontSize = 13.sp), color = Color.White)
            }
        }
        // The self-timer counts down in the middle.
        AnimatedContent(
            targetState = countdown,
            modifier = Modifier.align(Alignment.Center),
            transitionSpec = { (fadeIn(tween(120)) + scaleIn(initialScale = 1.5f, animationSpec = tween(260, easing = FastOutSlowInEasing))) togetherWith (fadeOut(tween(160)) + scaleOut(targetScale = 0.6f)) },
            label = "countdown",
        ) { value ->
            if (value > 0) {
                PillText(
                    text = value.toString(),
                    style = NovaType.Display.copy(fontSize = 96.sp, lineHeight = 100.sp, shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset.Zero, 24f)),
                    color = Color.White,
                    align = TextAlign.Center,
                )
            }
        }
        // The shutter flash.
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = flashLayer.value }.background(Color.White))
        // "Saved" note.
        AnimatedVisibility(
            visible = noteVisible,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
            enter = fadeIn(tween(140)) + slideInVertically(spring(dampingRatio = 0.7f, stiffness = 500f)) { it },
            exit = fadeOut(tween(220)) + slideOutVertically(tween(220)) { it / 2 },
        ) {
            Row(
                Modifier.clip(CircleShape).background(Color(0xE60B0B0D)).border(1.dp, NovaColors.Hairline, CircleShape).padding(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                NovaIconView(if (saveFailed) NovaIcon.CLOSE else NovaIcon.CHECK, if (saveFailed) NovaColors.Danger else NovaColors.Green, size = 16.dp)
                PillText(if (saveFailed) "Could not save" else "Saved to the gallery", NovaType.Caption.copy(fontSize = 13.sp), color = NovaColors.Text1)
            }
        }
    }
}

private fun zoomLabel(zoom: Float): String = String.format(java.util.Locale.US, "%.1fx", zoom)

@Composable
private fun GridLines() {
    Canvas(Modifier.fillMaxSize()) {
        val line = Color.White.copy(alpha = 0.38f)
        val stroke = 1.dp.toPx()
        for (i in 1..2) {
            val x = size.width * i / 3f
            val y = size.height * i / 3f
            drawLine(line, Offset(x, 0f), Offset(x, size.height), stroke)
            drawLine(line, Offset(0f, y), Offset(size.width, y), stroke)
        }
    }
}

/** A small round button that floats over the picture. Active ones turn white. */
@Composable
private fun ChipButton(icon: NovaIcon, label: String, active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val plate by animateColorAsState(if (active) Color.White else CHIP_PLATE, tween(160), label = "chipPlate")
    val tint by animateColorAsState(if (active) Color.Black else Color.White, tween(160), label = "chipTint")
    Box(
        modifier
            .size(36.dp)
            .pressable(label = label, pressedScale = 0.88f, onClick = onClick)
            .clip(CircleShape)
            .background(plate),
        contentAlignment = Alignment.Center,
    ) {
        NovaIconView(icon, tint, size = 18.dp)
    }
}

/** Red dot that breathes, and the time recorded so far. */
@Composable
private fun RecPill(elapsedMs: Long) {
    val transition = rememberInfiniteTransition(label = "rec")
    val blink by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "recBlink",
    )
    Row(
        Modifier.height(36.dp).clip(CircleShape).background(CHIP_PLATE).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(Modifier.size(9.dp).graphicsLayer { alpha = blink }.clip(CircleShape).background(NovaColors.Danger))
        PillText(CameraLogic.elapsed(elapsedMs), NovaType.NumberMid.copy(fontSize = 14.sp), color = Color.White)
    }
}

/** The shutter: a white ring around a disc. It turns red for video and shrinks to a square while recording. */
@Composable
private fun ShutterButton(video: Boolean, recording: Boolean, counting: Boolean, onClick: () -> Unit) {
    val squareShape = recording || counting
    val inner by animateDpAsState(if (squareShape) 26.dp else 54.dp, spring(dampingRatio = 0.7f, stiffness = 520f), label = "shutterInner")
    val corner by animateDpAsState(if (squareShape) 8.dp else 27.dp, spring(dampingRatio = 0.7f, stiffness = 520f), label = "shutterCorner")
    val color by animateColorAsState(if (video || recording) NovaColors.Danger else Color.White, tween(200), label = "shutterColor")
    val label = when {
        recording -> "Stop recording"
        counting -> "Cancel the timer"
        video -> "Record a video"
        else -> "Take a photo"
    }
    Box(Modifier.size(72.dp).pressable(label = label, pressedScale = 0.92f, onClick = onClick), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color.White.copy(alpha = 0.92f), radius = size.minDimension / 2f - 2.dp.toPx(), style = Stroke(3.dp.toPx()))
        }
        if (recording) RecordingHalo()
        Box(Modifier.size(inner).clip(RoundedCornerShape(corner)).background(color))
    }
}

/** A soft red ring that swells and fades while a video is recorded. */
@Composable
private fun RecordingHalo() {
    val transition = rememberInfiniteTransition(label = "halo")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing)),
        label = "haloPhase",
    )
    Canvas(Modifier.fillMaxSize()) {
        val base = size.minDimension / 2f - 2.dp.toPx()
        drawCircle(
            NovaColors.Danger.copy(alpha = 0.55f * (1f - phase)),
            radius = base + 8.dp.toPx() * phase,
            style = Stroke(2.dp.toPx()),
        )
    }
}

/** The last photo or video, to open it in the gallery. */
@Composable
private fun GalleryThumb(bitmap: Bitmap?, video: Boolean, available: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        Modifier
            .size(48.dp)
            .pressable(enabled = available, label = "Open the last photo or video", pressedScale = 0.92f, onClick = onClick)
            .clip(shape)
            .background(NovaColors.Surface3)
            .border(1.5.dp, if (bitmap != null) Color.White.copy(alpha = 0.75f) else NovaColors.Hairline, shape),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = bitmap,
            transitionSpec = { (fadeIn(tween(220)) + scaleIn(initialScale = 0.7f, animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f))) togetherWith fadeOut(tween(120)) },
            label = "thumb",
        ) { current ->
            if (current != null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Image(current.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    if (video) {
                        Box(Modifier.size(22.dp).clip(CircleShape).background(CHIP_PLATE), contentAlignment = Alignment.Center) {
                            NovaIconView(NovaIcon.PLAY, Color.White, size = 12.dp)
                        }
                    }
                }
            } else {
                NovaIconView(NovaIcon.IMAGE, NovaColors.Text3, size = 22.dp)
            }
        }
    }
}

/** The self-timer: shows the seconds when it is on, a clock when it is off. A tap goes to the next choice. */
@Composable
private fun TimerButton(seconds: Int, enabled: Boolean, onClick: () -> Unit) {
    val on = seconds > 0
    Box(
        Modifier
            .size(48.dp)
            .pressable(enabled = enabled, label = "Self-timer: ${CameraLogic.timerLabel(seconds)}", pressedScale = 0.9f, onClick = onClick)
            .clip(CircleShape)
            .background(NovaColors.Surface3)
            .border(1.dp, if (on) NovaColors.Crimson else NovaColors.Hairline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (on) {
            PillText("${seconds}s", NovaType.NumberMid.copy(fontSize = 15.sp), color = NovaColors.Crimson)
        } else {
            NovaIconView(NovaIcon.TIMER, NovaColors.Text2, size = 22.dp)
        }
    }
}

/**
 * Slides the settings sheet in over the picture. A function of its own, because AnimatedVisibility called straight
 * inside the window's column would be taken for the column's version and refused.
 */
@Composable
private fun SettingsLayer(visible: Boolean, settings: NovaSettings, modifier: Modifier) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(160)) + slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 8 },
        exit = fadeOut(tween(120)) + slideOutVertically(tween(180)) { it / 8 },
    ) {
        CameraSettingsSheet(settings, Modifier.fillMaxSize())
    }
}

/** The camera settings, laid over the picture. Every change is saved at once and the camera follows. */
@Composable
private fun CameraSettingsSheet(s: NovaSettings, modifier: Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(shape)
            .background(Color(0xF50B0B0D))
            .border(1.dp, NovaColors.Hairline, shape)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SettingBlock("Photo size") {
            Segmented(listOf("4:3", "16:9"), s.camAspect.ordinal, { i -> NovaGraph.settings.update { it.copy(camAspect = CamAspect.entries[i]) } })
        }
        SettingBlock("Photo quality", "Best takes a little longer to save.") {
            Segmented(listOf("Fast", "Best"), s.camPhotoQuality.ordinal, { i -> NovaGraph.settings.update { it.copy(camPhotoQuality = CamPhotoQuality.entries[i]) } })
        }
        SettingBlock("Video quality", "The camera uses the nearest quality it supports.") {
            Segmented(listOf("480p", "720p", "1080p", "4K"), s.camVideoQuality.ordinal, { i -> NovaGraph.settings.update { it.copy(camVideoQuality = CamVideoQuality.entries[i]) } })
        }
        SwitchLine("Record sound", s.camVideoSound) { on -> NovaGraph.settings.update { it.copy(camVideoSound = on) } }
        SwitchLine("Grid lines", s.camGrid) { on -> NovaGraph.settings.update { it.copy(camGrid = on) } }
        SwitchLine("Mirror selfies", s.camMirrorFront) { on -> NovaGraph.settings.update { it.copy(camMirrorFront = on) } }
    }
}

@Composable
private fun SettingBlock(title: String, hint: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        PillText(title, NovaType.BodyStrong.copy(fontSize = 14.sp, lineHeight = 18.sp))
        content()
        if (hint != null) PillText(hint, NovaType.Caption, color = NovaColors.Text3, maxLines = 2)
    }
}

@Composable
private fun SwitchLine(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().pressable(label = title, pressedScale = 0.99f) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PillText(title, NovaType.BodyStrong.copy(fontSize = 14.sp, lineHeight = 18.sp), modifier = Modifier.weight(1f))
        NovaSwitch(checked, null)
    }
}
