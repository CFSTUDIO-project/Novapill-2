package app.novapill.android.sensor

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Size
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.video.AudioConfig
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.lifecycle.LifecycleOwner
import app.novapill.android.core.CamFlash
import app.novapill.android.core.CameraNames
import app.novapill.android.settings.CamAspect
import app.novapill.android.settings.CamPhotoQuality
import app.novapill.android.settings.CamVideoQuality
import app.novapill.android.settings.NovaSettings
import app.novapill.android.util.Diagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** What happened to a photo or a video the camera tried to save. */
internal sealed interface CameraSaved {
    /** [uri] is the gallery item; it is a content address from Android 10 on and a plain file address before. */
    data class Done(val uri: Uri?, val video: Boolean) : CameraSaved

    data class Failed(val video: Boolean) : CameraSaved
}

/** Progress of a running video recording. */
internal sealed interface VideoProgress {
    data object Started : VideoProgress

    data class Running(val elapsedMs: Long) : VideoProgress

    data class Finished(val result: CameraSaved) : VideoProgress
}

/**
 * Everything the floating camera asks of CameraX, in one place: preview, photo, video, flash, zoom, and saving to the
 * gallery. The window's Compose code only deals with plain values. The camera is open only while [bind] is in effect, so
 * Android's privacy indicator goes off the moment the window folds into a bubble or closes.
 */
internal class CameraEngine(
    private val context: Context,
    private val owner: LifecycleOwner,
    private val diagnostics: Diagnostics,
) {
    val controller = LifecycleCameraController(context)
    private val executor = ContextCompat.getMainExecutor(context)
    private var bound = false
    private var recording: Recording? = null
    private var applied: Config? = null

    private data class Config(
        val front: Boolean,
        val video: Boolean,
        val aspect: CamAspect,
        val photoQuality: CamPhotoQuality,
        val videoQuality: CamVideoQuality,
    )

    init {
        controller.isPinchToZoomEnabled = true
        controller.isTapToFocusEnabled = true
        controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE)
    }

    val isRecording: Boolean get() = recording != null

    val hasFrontCamera: Boolean = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT)
    val hasFlash: Boolean = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)

    /** Opens the camera for as long as the window's lifecycle lasts. */
    fun bind() {
        if (bound) return
        bound = true
        try {
            controller.bindToLifecycle(owner)
        } catch (e: RuntimeException) {
            bound = false
            diagnostics.error("camera", e)
        }
    }

    /** Lets go of the camera. A recording in progress keeps it: the window asks again once the recording is over. */
    fun unbind() {
        if (!bound || recording != null) return
        bound = false
        controller.unbind()
    }

    /** The window is closing: finish any recording, then release everything. */
    fun release() {
        recording?.stop()
        recording = null
        if (bound) {
            bound = false
            controller.unbind()
        }
    }

    /** Applies the picture settings. A change that matters makes CameraX rebuild its pipeline, so equal settings are skipped. */
    fun configure(settings: NovaSettings, front: Boolean, video: Boolean) {
        val config = Config(front, video, settings.camAspect, settings.camPhotoQuality, settings.camVideoQuality)
        if (config == applied) return
        applied = config
        controller.cameraSelector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        controller.setEnabledUseCases(if (video) CameraController.VIDEO_CAPTURE else CameraController.IMAGE_CAPTURE)
        val ratio = if (video || settings.camAspect == CamAspect.R16_9) AspectRatio.RATIO_16_9 else AspectRatio.RATIO_4_3
        val selector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy(ratio, AspectRatioStrategy.FALLBACK_RULE_AUTO))
            .build()
        controller.previewResolutionSelector = selector
        controller.imageCaptureResolutionSelector = selector
        controller.imageCaptureMode = when (settings.camPhotoQuality) {
            CamPhotoQuality.BEST -> ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
            CamPhotoQuality.FAST -> ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
        }
        val quality = when (settings.camVideoQuality) {
            CamVideoQuality.SD -> Quality.SD
            CamVideoQuality.HD -> Quality.HD
            CamVideoQuality.FHD -> Quality.FHD
            CamVideoQuality.UHD -> Quality.UHD
        }
        // The nearest quality the camera really has, so a phone without 4K still records.
        controller.videoCaptureQualitySelector = QualitySelector.from(quality, FallbackStrategy.lowerQualityOrHigherThan(quality))
    }

    fun setFlash(mode: CamFlash) {
        controller.imageCaptureFlashMode = when (mode) {
            CamFlash.OFF -> ImageCapture.FLASH_MODE_OFF
            CamFlash.AUTO -> ImageCapture.FLASH_MODE_AUTO
            CamFlash.ON -> ImageCapture.FLASH_MODE_ON
        }
    }

    /** The torch lights the scene while a video is recorded. */
    fun setTorch(on: Boolean) {
        try {
            controller.enableTorch(on)
        } catch (e: RuntimeException) {
            diagnostics.error("camera", e)
        }
    }

    fun takePhoto(settings: NovaSettings, front: Boolean, onDone: (CameraSaved) -> Unit) {
        val name = CameraNames.photo(System.currentTimeMillis())
        val metadata = ImageCapture.Metadata().apply { isReversedHorizontal = front && settings.camMirrorFront }
        var file: File? = null
        val options = if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/${CameraNames.FOLDER}")
            }
            ImageCapture.OutputFileOptions.Builder(context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                .setMetadata(metadata)
                .build()
        } else {
            val target = legacyFile(Environment.DIRECTORY_PICTURES, name)
            file = target
            ImageCapture.OutputFileOptions.Builder(target).setMetadata(metadata).build()
        }
        val legacy = file
        try {
            controller.takePicture(
                options,
                executor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        if (legacy != null) scan(legacy, "image/jpeg")
                        onDone(CameraSaved.Done(output.savedUri ?: legacy?.let { Uri.fromFile(it) }, video = false))
                    }

                    override fun onError(exception: ImageCaptureException) {
                        diagnostics.error("camera", exception)
                        onDone(CameraSaved.Failed(video = false))
                    }
                },
            )
        } catch (e: RuntimeException) {
            diagnostics.error("camera", e)
            onDone(CameraSaved.Failed(video = false))
        }
    }

    /** Starts recording. False when a recording is already running or CameraX refuses. */
    @SuppressLint("MissingPermission")
    fun startVideo(settings: NovaSettings, onProgress: (VideoProgress) -> Unit): Boolean {
        if (recording != null) return false
        val name = CameraNames.video(System.currentTimeMillis())
        val withSound = settings.camVideoSound &&
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val audio = AudioConfig.create(withSound)
        var file: File? = null
        val listener = Consumer<VideoRecordEvent> { event ->
            when (event) {
                is VideoRecordEvent.Start -> onProgress(VideoProgress.Started)
                is VideoRecordEvent.Status ->
                    onProgress(VideoProgress.Running(event.recordingStats.recordedDurationNanos / 1_000_000L))
                is VideoRecordEvent.Finalize -> {
                    recording = null
                    val legacy = file
                    val ok = !event.hasError()
                    if (ok && legacy != null) scan(legacy, "video/mp4")
                    val uri = if (ok) event.outputResults.outputUri.takeIf { it != Uri.EMPTY } ?: legacy?.let { Uri.fromFile(it) } else null
                    if (!ok) diagnostics.note("camera", "video finished with error ${event.error}")
                    onProgress(VideoProgress.Finished(if (ok) CameraSaved.Done(uri, video = true) else CameraSaved.Failed(video = true)))
                }
                else -> Unit
            }
        }
        return try {
            recording = if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "DCIM/${CameraNames.FOLDER}")
                }
                val output = MediaStoreOutputOptions.Builder(context.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
                    .setContentValues(values)
                    .build()
                controller.startRecording(output, audio, executor, listener)
            } else {
                val target = legacyFile(Environment.DIRECTORY_MOVIES, name)
                file = target
                controller.startRecording(FileOutputOptions.Builder(target).build(), audio, executor, listener)
            }
            true
        } catch (e: RuntimeException) {
            diagnostics.error("camera", e)
            recording = null
            false
        }
    }

    fun stopVideo() {
        recording?.stop()
    }

    /** A small picture of a saved photo or video for the gallery button. Null when Android cannot make one. */
    suspend fun thumbnail(uri: Uri, video: Boolean): Bitmap? = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                context.contentResolver.loadThumbnail(uri, Size(192, 192), null)
            } else {
                val path = uri.path ?: return@withContext null
                if (video) {
                    @Suppress("DEPRECATION")
                    ThumbnailUtils.createVideoThumbnail(path, MediaStore.Video.Thumbnails.MINI_KIND)
                } else {
                    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 8 })
                }
            }
        } catch (e: Exception) {
            diagnostics.note("camera", "no thumbnail: ${e.javaClass.simpleName}")
            null
        }
    }

    /** Before Android 10 the file goes to the app's own folder and the media scanner shows it in the gallery. */
    private fun legacyFile(directory: String, name: String): File {
        val folder = File(context.getExternalFilesDir(directory), CameraNames.FOLDER)
        folder.mkdirs()
        return File(folder, name)
    }

    private fun scan(file: File, mime: String) {
        MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf(mime), null)
    }
}
