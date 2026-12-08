package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class RecordModesTest {
    private val utc = TimeZone.getTimeZone("UTC")

    @Test
    fun theTwoSwitchesPickTheMode() {
        assertEquals(RecordMode.NONE, RecordMode.of(device = false, voice = false))
        assertEquals(RecordMode.DEVICE, RecordMode.of(device = true, voice = false))
        assertEquals(RecordMode.VOICE, RecordMode.of(device = false, voice = true))
        assertEquals(RecordMode.DEVICE_WITH_VOICE, RecordMode.of(device = true, voice = true))
    }

    @Test
    fun theModeAlwaysReportsTheSwitchesItCameFrom() {
        for (device in listOf(false, true)) {
            for (voice in listOf(false, true)) {
                val mode = RecordMode.of(device, voice)
                assertEquals(device, mode.recordsScreen)
                assertEquals(voice, mode.recordsVoice)
            }
        }
    }

    @Test
    fun onlyTheVoiceModeMakesAnAudioFile() {
        assertNull(RecordMode.NONE.kind)
        assertEquals(RecKind.SCREEN, RecordMode.DEVICE.kind)
        assertEquals(RecKind.VOICE, RecordMode.VOICE.kind)
        assertEquals(RecKind.SCREEN, RecordMode.DEVICE_WITH_VOICE.kind)
    }

    @Test
    fun withBothSwitchesOffNothingIsRecorded() {
        assertFalse(RecordMode.NONE.recordsScreen)
        assertFalse(RecordMode.NONE.recordsVoice)
    }

    @Test
    fun voiceRecordingsGoToRecordingsOnAndroid12AndNewerElseToMusic() {
        assertEquals("Music", VoiceNames.directory(26))
        assertEquals("Music", VoiceNames.directory(29))
        assertEquals("Music", VoiceNames.directory(30))
        assertEquals("Recordings", VoiceNames.directory(31))
        assertEquals("Recordings", VoiceNames.directory(36))
    }

    @Test
    fun voiceFileIsAnM4aWithTheTimestamp() {
        assertEquals("audio/mp4", VoiceNames.MIME)
        assertEquals("NOVA-PILL_VOICE_19700101_000000.m4a", VoiceNames.fileName(0L, utc))
        assertEquals("NOVA-PILL_VOICE_19700102_010101.m4a", VoiceNames.fileName(86_400_000L + 3_661_000L, utc))
    }

    @Test
    fun voiceFileNameFollowsTheTimeZone() {
        val jakarta = TimeZone.getTimeZone("Asia/Jakarta")
        assertEquals("NOVA-PILL_VOICE_19700101_070000.m4a", VoiceNames.fileName(0L, jakarta))
    }

    @Test
    fun twoVoiceNotesASecondApartDoNotShareAName() {
        assertNotEquals(VoiceNames.fileName(0L, utc), VoiceNames.fileName(1_000L, utc))
    }

    @Test
    fun cameraFilesShareTheFolderOfTheScreenRecorder() {
        assertEquals("NOVA-PILL", CameraNames.FOLDER)
        assertEquals(RecordingNames.FOLDER, CameraNames.FOLDER)
    }

    @Test
    fun photoAndVideoNamesDifferInKindAndExtension() {
        assertEquals("NOVA-PILL_IMG_19700101_000000.jpg", CameraNames.photo(0L, utc))
        assertEquals("NOVA-PILL_VID_19700101_000000.mp4", CameraNames.video(0L, utc))
        assertTrue(CameraNames.photo(5_000L, utc).endsWith(".jpg"))
        assertTrue(CameraNames.video(5_000L, utc).endsWith(".mp4"))
        assertNotEquals(CameraNames.photo(5_000L, utc), CameraNames.video(5_000L, utc))
    }

    @Test
    fun cameraNamesFollowTheTimeZoneToo() {
        val jakarta = TimeZone.getTimeZone("Asia/Jakarta")
        assertEquals("NOVA-PILL_IMG_19700101_070000.jpg", CameraNames.photo(0L, jakarta))
        assertEquals("NOVA-PILL_VID_19700101_070000.mp4", CameraNames.video(0L, jakarta))
    }
}
