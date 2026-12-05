package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellCommandsTest {
    @Test
    fun quoteEscapesSingleQuotes() {
        assertEquals("'abc'", ShellCommands.quote("abc"))
        assertEquals("'it'\\''s'", ShellCommands.quote("it's"))
        assertEquals("'a b; rm -rf /'", ShellCommands.quote("a b; rm -rf /"))
    }

    @Test
    fun packageAndComponentAreValidated() {
        assertTrue(ShellCommands.isPackage("com.android.chrome"))
        assertTrue(ShellCommands.isPackage("app.novapill.android"))
        assertFalse(ShellCommands.isPackage("chrome"))
        assertFalse(ShellCommands.isPackage("com.a; reboot"))
        assertFalse(ShellCommands.isPackage("com.a b"))
        assertTrue(ShellCommands.isComponent("com.android.chrome/com.google.android.apps.chrome.Main"))
        assertTrue(ShellCommands.isComponent("com.x.y/.MainActivity"))
        assertTrue(ShellCommands.isComponent("com.x.y/com.x.y.Outer\$Inner"))
        assertFalse(ShellCommands.isComponent("com.x.y/.Main; reboot"))
        assertFalse(ShellCommands.isComponent("com.x.y"))
    }

    @Test
    fun startInFreeformIsBuiltOnlyForValidComponents() {
        val cmd = ShellCommands.startInWindowingMode("com.x.y/.Main", 0, ShellCommands.WINDOWING_MODE_FREEFORM)
        assertEquals("am start --user 0 --windowingMode 5 -n 'com.x.y/.Main'", cmd)
        assertNull(ShellCommands.startInWindowingMode("bad component", 0, 5))
        assertNull(ShellCommands.startInWindowingMode("com.x.y/.Main", -1, 5))
    }

    @Test
    fun resizeNeedsARealRectangle() {
        assertEquals("am task resize 42 10,20,300,400", ShellCommands.resizeTask(42, 10, 20, 300, 400))
        assertNull(ShellCommands.resizeTask(42, 300, 20, 10, 400))
        assertNull(ShellCommands.resizeTask(-1, 0, 0, 10, 10))
    }

    @Test
    fun settingsPutRejectsOddValues() {
        assertEquals("settings put system min_refresh_rate 90.0", ShellCommands.settingsPut("system", "min_refresh_rate", "90.0"))
        assertNull(ShellCommands.settingsPut("system", "min_refresh_rate", "90; reboot"))
        assertNull(ShellCommands.settingsPut("other", "a", "1"))
        assertNull(ShellCommands.settingsPut("global", "Bad Key", "1"))
    }

    @Test
    fun wifiConnectQuotesAndValidates() {
        assertEquals("cmd -w wifi connect-network 'Home' wpa2 'secret123'", ShellCommands.wifiConnect("Home", "secret123"))
        assertEquals("cmd -w wifi connect-network 'Cafe' open", ShellCommands.wifiConnect("Cafe", null))
        assertNull(ShellCommands.wifiConnect("Home", "short"))
        assertNull(ShellCommands.wifiConnect("", null))
        val tricky = ShellCommands.wifiConnect("Bob's", "pass'word1")
        assertNotNull(tricky)
        assertTrue(tricky!!.contains("'Bob'\\''s'"))
    }

    @Test
    fun gameModeAndForceStopNeedPackages() {
        assertEquals("cmd game mode performance 'com.a.b'", ShellCommands.gameMode("com.a.b", GameModeCmd.PERFORMANCE))
        assertNull(ShellCommands.gameMode("nope", GameModeCmd.BATTERY))
        assertEquals("am force-stop 'com.a.b'", ShellCommands.forceStop("com.a.b"))
        assertNull(ShellCommands.forceStop("x; y"))
    }

    @Test
    fun frameTimesAsksForAtMostFourLayers() {
        val cmd = ShellCommands.frameTimes(listOf("a#0", "b#0", "c#0", "d#0", "e#0"))!!
        assertEquals(4, Regex("--latency").findAll(cmd).count())
        assertNull(ShellCommands.frameTimes(emptyList()))
        assertTrue(cmd.contains("echo '##a#0'; dumpsys SurfaceFlinger --latency 'a#0'"))
    }

    @Test
    fun catAllKeepsToProcAndSys() {
        assertNull(ShellCommands.catAll(listOf("/data/data/x", "/sys/../etc/passwd", "/sys/a b")))
        val cmd = ShellCommands.catAll(listOf("/proc/stat", "/sys/class/kgsl/kgsl-3d0/gpuclk"))!!
        assertTrue(cmd.contains("cat '/proc/stat'"))
        assertTrue(cmd.contains("##/sys/class/kgsl/kgsl-3d0/gpuclk"))
    }

    @Test
    fun svcCommands() {
        assertEquals("svc wifi enable", ShellCommands.svc(SvcTarget.WIFI, true))
        assertEquals("svc data disable", ShellCommands.svc(SvcTarget.DATA, false))
        assertEquals("cmd connectivity airplane-mode enable", ShellCommands.airplane(true))
    }
}

class ShellCommandsSetupTest {
    @Test
    fun grantsAndAppOpsAreValidated() {
        assertEquals("pm grant 'a.b.c' 'android.permission.BLUETOOTH_CONNECT'", ShellCommands.grantPermission("a.b.c", "android.permission.BLUETOOTH_CONNECT"))
        assertNull(ShellCommands.grantPermission("a.b.c", "bad perm"))
        assertEquals("appops set 'a.b.c' WRITE_SETTINGS allow", ShellCommands.appOps("a.b.c", "WRITE_SETTINGS", true))
        assertNull(ShellCommands.appOps("a.b.c", "write; reboot", true))
        assertEquals("cmd notification allow_dnd 'a.b.c'", ShellCommands.allowDndAccess("a.b.c"))
        assertEquals("cmd notification set_dnd priority", ShellCommands.setDnd("priority"))
        assertNull(ShellCommands.setDnd("loud"))
        assertEquals("cmd uimode night yes", ShellCommands.nightMode("yes"))
        assertNull(ShellCommands.nightMode("maybe"))
    }

    @Test
    fun refreshRateOnlyForSaneValues() {
        assertEquals(listOf("settings put system min_refresh_rate 90.0", "settings put system peak_refresh_rate 120.0"), ShellCommands.refreshRate(90f, 120f))
        assertEquals(emptyList<String>(), ShellCommands.refreshRate(5f, 999f))
    }

    @Test
    fun wifiConnectPicksWpa3WhenAsked() {
        assertEquals("cmd -w wifi connect-network 'Home' wpa3 'secret123'", ShellCommands.wifiConnect("Home", "secret123", true))
    }

    @Test
    fun fallbackRadioCommands() {
        assertEquals("cmd wifi set-wifi-enabled enabled", ShellCommands.wifiEnabled(true))
        assertEquals("cmd wifi set-wifi-enabled disabled", ShellCommands.wifiEnabled(false))
        assertEquals("cmd bluetooth_manager enable", ShellCommands.bluetoothManager(true))
        assertEquals("cmd bluetooth_manager disable", ShellCommands.bluetoothManager(false))
        assertEquals(
            listOf(
                "settings put global airplane_mode_on 1",
                "am broadcast -a android.intent.action.AIRPLANE_MODE --ez state true",
            ),
            ShellCommands.airplaneLegacy(true),
        )
    }

    @Test
    fun focusTaskNeedsARealId() {
        assertEquals("am task focus 42", ShellCommands.focusTask(42))
        assertEquals(null, ShellCommands.focusTask(-1))
    }
}
