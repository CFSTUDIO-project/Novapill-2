package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellResultTest {
    @Test
    fun silentSuccessIsOk() {
        val r = ShellResult(0, "", "")
        assertTrue(r.ok)
        assertNull(r.reason)
    }

    @Test
    fun exitCodeAloneDecides_whenNothingWasPrinted() {
        assertFalse(ShellResult(1, "", "").ok)
        assertFalse(ShellResult(255, "", "").ok)
    }

    @Test
    fun exceptionOnStderrFailsEvenWithExitZero() {
        val r = ShellResult(0, "", "java.lang.SecurityException: Permission Denial: not allowed")
        assertFalse(r.ok)
        assertEquals("SecurityException: Permission Denial: not allowed", r.reason)
    }

    @Test
    fun unknownCommandOnStdoutFails() {
        assertFalse(ShellResult(0, "Unknown command: airplane-mode\nUsage: ...", "").ok)
        assertFalse(ShellResult(0, "Can't find service: wifi", "").ok)
        assertFalse(ShellResult(0, "Error: not connected", "").ok)
    }

    @Test
    fun normalOutputIsNotTreatedAsFailure() {
        assertTrue(ShellResult(0, "Wifi is enabled\nWifi scanning is always available", "").ok)
        assertTrue(ShellResult(0, "Connection initiated", "").ok)
    }

    @Test
    fun timeoutAndUnavailableNeverCountAsOk() {
        val late = ShellResult(0, "", "", timedOut = true)
        assertFalse(late.ok)
        assertEquals("Android did not answer in time", late.reason)
        val none = ShellResult.unavailable("Shizuku is not ready")
        assertFalse(none.ok)
        assertEquals("Shizuku is not ready", none.reason)
    }

    @Test
    fun reasonIsOneShortLine() {
        val long = "x".repeat(300)
        val r = ShellResult(1, "", "\n\n$long\nsecond")
        assertEquals(90, r.reason!!.length)
        assertEquals("Android refused it (code 3)", ShellResult(3, "", "").reason)
    }
}
