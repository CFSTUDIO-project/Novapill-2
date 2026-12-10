package app.novapill.android.sensor

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import app.novapill.android.core.MicLevel
import app.novapill.android.core.MicSample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

/** The microphone could not be opened or stopped delivering audio. */
class MicUnavailableException(message: String) : Exception(message)

/**
 * Reads the real microphone and reports how loud it is, about twenty times a second. The microphone is held only
 * while the flow is collected: cancel the collection and it is released, so the privacy indicator goes off.
 */
object MicMeter {
    private const val SAMPLE_RATE = 44_100
    private const val CHUNK_SAMPLES = 2_048

    fun samples(): Flow<MicSample> = flow {
        val minBytes = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBytes <= 0) throw MicUnavailableException("no input format")
        val bytes = maxOf(minBytes, CHUNK_SAMPLES * 4)
        val record = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bytes,
            )
        } catch (e: SecurityException) {
            throw MicUnavailableException("permission")
        } catch (e: IllegalArgumentException) {
            throw MicUnavailableException("format")
        }
        try {
            if (record.state != AudioRecord.STATE_INITIALIZED) throw MicUnavailableException("not initialised")
            try {
                record.startRecording()
            } catch (e: IllegalStateException) {
                throw MicUnavailableException("busy")
            }
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw MicUnavailableException("busy")
            val buffer = ShortArray(CHUNK_SAMPLES)
            while (currentCoroutineContext().isActive) {
                val read = record.read(buffer, 0, buffer.size)
                if (read < 0) throw MicUnavailableException("read error $read")
                if (read > 0) emit(MicLevel.analyse(buffer, read))
            }
        } finally {
            try {
                record.stop()
            } catch (_: IllegalStateException) {
                // Never started: nothing to stop.
            }
            record.release()
        }
    }.flowOn(Dispatchers.IO)
}
