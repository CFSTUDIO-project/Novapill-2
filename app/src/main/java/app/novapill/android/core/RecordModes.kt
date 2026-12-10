package app.novapill.android.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** What a press on the Record tile does, from the two switches "Rekam perangkat" and "Rekam suara". */
enum class RecordMode {
    /** Both switches are off. */
    NONE,

    /** Rekam perangkat only: the screen, without sound. */
    DEVICE,

    /** Rekam suara only: the microphone, saved as an audio file. */
    VOICE,

    /** Both: the screen with the microphone. */
    DEVICE_WITH_VOICE;

    val recordsScreen: Boolean get() = this == DEVICE || this == DEVICE_WITH_VOICE
    val recordsVoice: Boolean get() = this == VOICE || this == DEVICE_WITH_VOICE

    /** The kind of file this mode ends up with. NONE has none. */
    val kind: RecKind? get() = when (this) {
        NONE -> null
        VOICE -> RecKind.VOICE
        else -> RecKind.SCREEN
    }

    companion object {
        fun of(device: Boolean, voice: Boolean): RecordMode = when {
            device && voice -> DEVICE_WITH_VOICE
            device -> DEVICE
            voice -> VOICE
            else -> NONE
        }
    }
}

/** What the recorder makes: a video of the screen or an audio file of the microphone. */
enum class RecKind { SCREEN, VOICE }

object VoiceNames {
    const val MIME = "audio/mp4"

    /**
     * The shared folder voice recordings go to, under which sits the NOVA-PILL folder. Android 12 added Recordings;
     * before that, Music is the audio folder that fits.
     */
    fun directory(sdkInt: Int): String = if (sdkInt >= 31) "Recordings" else "Music"

    fun fileName(epochMs: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val format = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        format.timeZone = zone
        return "NOVA-PILL_VOICE_${format.format(Date(epochMs))}.m4a"
    }
}

/** File names of the floating camera. Same folder name as the screen recorder, so everything sits together. */
object CameraNames {
    const val FOLDER = RecordingNames.FOLDER

    private fun stamp(epochMs: Long, zone: TimeZone): String {
        val format = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        format.timeZone = zone
        return format.format(Date(epochMs))
    }

    fun photo(epochMs: Long, zone: TimeZone = TimeZone.getDefault()): String = "NOVA-PILL_IMG_${stamp(epochMs, zone)}.jpg"

    fun video(epochMs: Long, zone: TimeZone = TimeZone.getDefault()): String = "NOVA-PILL_VID_${stamp(epochMs, zone)}.mp4"
}
