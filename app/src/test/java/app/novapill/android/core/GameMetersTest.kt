package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameMetersTest {
    @Test
    fun levelsFollowTheirThresholds() {
        assertEquals(MeterLevel.GOOD, GameMeters.loadLevel(69))
        assertEquals(MeterLevel.WARM, GameMeters.loadLevel(70))
        assertEquals(MeterLevel.HOT, GameMeters.loadLevel(90))
        assertEquals(MeterLevel.GOOD, GameMeters.tempLevel(37.9f))
        assertEquals(MeterLevel.WARM, GameMeters.tempLevel(38f))
        assertEquals(MeterLevel.HOT, GameMeters.tempLevel(43f))
        assertEquals(MeterLevel.GOOD, GameMeters.ramLevel(79))
        assertEquals(MeterLevel.HOT, GameMeters.ramLevel(95))
        assertEquals(MeterLevel.GOOD, GameMeters.batteryLevel(5, charging = true))
        assertEquals(MeterLevel.HOT, GameMeters.batteryLevel(15, charging = false))
        assertEquals(MeterLevel.WARM, GameMeters.batteryLevel(30, charging = false))
    }

    @Test
    fun aFrameRateIsJudgedAgainstTheGamesOwnBest() {
        // A game locked at 60 is fine at 59 even on a 120 Hz screen.
        assertEquals(MeterLevel.GOOD, GameMeters.fpsLevel(59f, 60f))
        assertEquals(MeterLevel.WARM, GameMeters.fpsLevel(40f, 60f))
        assertEquals(MeterLevel.HOT, GameMeters.fpsLevel(20f, 60f))
        // A very low reference never makes a slideshow look good.
        assertEquals(MeterLevel.HOT, GameMeters.fpsLevel(8f, 10f))
    }

    @Test
    fun ringFractionsAreRealOrAbsent() {
        assertNull(GameMeters.fpsFraction(null, 120f))
        assertEquals(0.5f, GameMeters.fpsFraction(60f, 120f)!!, 0.001f)
        assertEquals(1f, GameMeters.fpsFraction(200f, 120f)!!, 0.001f)
        assertEquals(0.5f, GameMeters.tempFraction(37.5f)!!, 0.001f)
        assertNull(GameMeters.tempFraction(null))
        assertEquals(0.4f, GameMeters.percentFraction(40)!!, 0.001f)
        assertNull(GameMeters.clockFraction(1000, null))
        assertEquals(0.5f, GameMeters.clockFraction(1000, 2000)!!, 0.001f)
    }

    @Test
    fun textForNumbers() {
        assertEquals("2.4 GHz", GameMeters.ghz(2419))
        assertEquals("–", GameMeters.fpsText(null))
        assertEquals("60", GameMeters.fpsText(59.6f))
    }

    @Test
    fun seriesKeepsTheLatestReadings() {
        val s = SeriesStats(capacity = 3)
        assertNull(s.average)
        assertNull(s.peak)
        for (v in listOf(10f, 20f, 30f, 40f)) s.add(v)
        assertEquals(3, s.count)
        assertEquals(40f, s.peak!!, 0.001f)
        assertEquals(20f, s.low!!, 0.001f)
        assertEquals(30f, s.average!!, 0.001f)
        assertEquals(40f, s.reference(2)!!, 0.001f)
        s.clear()
        assertEquals(0, s.count)
    }

    private val games = setOf("com.game.a", "com.game.b")

    @Test
    fun aGameInFrontStartsTheSession() {
        val (state, move) = GameSessionLogic.next(SessionState(), "com.game.a", games, true, "me", 1_000L)
        assertEquals(SessionMove.Enter("com.game.a"), move)
        assertEquals("com.game.a", state.active)
    }

    @Test
    fun theSameGameDoesNotStartTwice() {
        val (state, move) = GameSessionLogic.next(SessionState("com.game.a"), "com.game.a", games, true, "me", 2_000L)
        assertEquals(SessionMove.Stay, move)
        assertEquals("com.game.a", state.active)
    }

    @Test
    fun leavingNeedsAGracePeriod() {
        var state = SessionState("com.game.a")
        var r = GameSessionLogic.next(state, "launcher", games, true, "me", 10_000L)
        assertEquals(SessionMove.Wait, r.second)
        state = r.first
        r = GameSessionLogic.next(state, "launcher", games, true, "me", 10_000L + GameSessionLogic.GRACE_MS - 1)
        assertEquals(SessionMove.Wait, r.second)
        r = GameSessionLogic.next(r.first, "launcher", games, true, "me", 10_000L + GameSessionLogic.GRACE_MS)
        assertEquals(SessionMove.Leave, r.second)
        assertNull(r.first.active)
    }

    @Test
    fun comingBackInTimeKeepsTheSession() {
        var r = GameSessionLogic.next(SessionState("com.game.a"), "launcher", games, true, "me", 10_000L)
        r = GameSessionLogic.next(r.first, "com.game.a", games, true, "me", 11_000L)
        assertEquals(SessionMove.Stay, r.second)
        assertEquals(0L, r.first.leftAtMs)
    }

    @Test
    fun anotherGameSwitchesTheSession() {
        val r = GameSessionLogic.next(SessionState("com.game.a"), "com.game.b", games, true, "me", 3_000L)
        assertEquals(SessionMove.Enter("com.game.b"), r.second)
    }

    @Test
    fun ourOwnAppAndUnknownFrontsChangeNothing() {
        val start = SessionState("com.game.a")
        assertEquals(SessionMove.Stay, GameSessionLogic.next(start, "me", games, true, "me", 1L).second)
        assertEquals(SessionMove.Stay, GameSessionLogic.next(start, null, games, true, "me", 1L).second)
    }

    @Test
    fun turningTheFeatureOffEndsTheSession() {
        assertEquals(SessionMove.Leave, GameSessionLogic.next(SessionState("com.game.a"), "com.game.a", games, false, "me", 1L).second)
        assertEquals(SessionMove.Leave, GameSessionLogic.next(SessionState("com.game.a"), "com.game.a", emptySet(), true, "me", 1L).second)
        assertEquals(SessionMove.Stay, GameSessionLogic.next(SessionState(), "com.game.a", emptySet(), true, "me", 1L).second)
    }

    @Test
    fun restoreHelpers() {
        assertTrue(BoostRestore.isUnset("null"))
        assertTrue(BoostRestore.isUnset(" \n"))
        assertFalse(BoostRestore.isUnset("90.0"))
        assertEquals("all", BoostRestore.dndFilterFor(0))
        assertEquals("priority", BoostRestore.dndFilterFor(1))
        assertEquals("none", BoostRestore.dndFilterFor(2))
        assertEquals("alarms", BoostRestore.dndFilterFor(3))
        assertNull(BoostRestore.dndFilterFor(9))
        assertNull(BoostRestore.dndFilterFor(null))
        assertEquals(90f, BoostRestore.parseRate("90.0\n")!!, 0.001f)
        assertNull(BoostRestore.parseRate("null"))
        assertNull(BoostRestore.parseRate("5"))
    }

    @Test
    fun freedMemoryIsOnlyReportedWhenItIsReal() {
        val mb = 1024L * 1024L
        assertNull(FreedMemory.megabytes(1000 * mb, 1010 * mb))
        assertNull(FreedMemory.megabytes(1000 * mb, 900 * mb))
        assertEquals(300, FreedMemory.megabytes(1000 * mb, 1300 * mb))
    }

    @Test
    fun boostOptionsKnowWhenTheyDoNothing() {
        assertTrue(BoostOptions().any)
        assertFalse(BoostOptions(false, false, false, false).any)
    }

    @Test
    fun newShellBuilders() {
        assertTrue(ShellCommands.topActivity().contains("topResumedActivity"))
        assertEquals("am kill-all", ShellCommands.killAllBackground())
        assertEquals("settings get system min_refresh_rate", ShellCommands.settingsGet("system", "min_refresh_rate"))
        assertEquals("settings delete system min_refresh_rate", ShellCommands.settingsDelete("system", "min_refresh_rate"))
        assertNull(ShellCommands.settingsGet("system", "bad key; rm"))
        assertNull(ShellCommands.settingsGet("other", "k"))
        assertNull(ShellCommands.settingsDelete("global", "A;b"))
        val probe = ShellCommands.probeSensors()
        assertTrue(probe.contains("##zones"))
        assertTrue(probe.contains("thermal_zone"))
    }

    @Test
    fun theGpuBandwidthGovernorIsNotAClock() {
        val dirs = GpuReading.gpuDevfreqDirs(listOf("soc:qcom,gpubw", "5000000.gpu", "mali_devfreq", "gpu-llcc"))
        assertEquals(listOf("5000000.gpu", "mali_devfreq"), dirs)
    }
}
