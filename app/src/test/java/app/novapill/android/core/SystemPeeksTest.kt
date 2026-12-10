package app.novapill.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemPeeksTest {
    private fun kinds(events: List<SystemPeekEvent>) = events.map { it.kind }

    // ---- battery -------------------------------------------------------------------------------

    @Test
    fun theFirstBatteryReadingOnlySetsTheStartingPoint() {
        assertTrue(BatteryWatch().onReading(50, plugged = true, full = false).isEmpty())
        assertTrue(BatteryWatch().onReading(4, plugged = false, full = false).isEmpty())
        assertTrue(BatteryWatch().onReading(100, plugged = true, full = true).isEmpty())
    }

    @Test
    fun aChargerBeingConnectedIsAnnouncedOnce() {
        val w = BatteryWatch()
        w.onReading(63, plugged = false, full = false)
        val first = w.onReading(63, plugged = true, full = false)
        assertEquals(listOf(SystemPeekKind.CHARGING), kinds(first))
        assertEquals(63, first[0].level)
        assertTrue(w.onReading(64, plugged = true, full = false).isEmpty())
        assertTrue(w.onReading(65, plugged = true, full = false).isEmpty())
    }

    @Test
    fun connectingAChargerToAFullBatteryIsAnnouncedAsFullAndNotAsCharging() {
        val w = BatteryWatch()
        w.onReading(100, plugged = false, full = false)
        assertEquals(listOf(SystemPeekKind.BATTERY_FULL), kinds(w.onReading(100, plugged = true, full = true)))
    }

    @Test
    fun fullIsAnnouncedOncePerCharge() {
        val w = BatteryWatch()
        w.onReading(90, plugged = false, full = false)
        w.onReading(90, plugged = true, full = false)
        assertTrue(w.onReading(99, plugged = true, full = false).isEmpty())
        assertEquals(listOf(SystemPeekKind.BATTERY_FULL), kinds(w.onReading(100, plugged = true, full = true)))
        // Trickle charging wobbles around the top: still the same charge.
        assertTrue(w.onReading(99, plugged = true, full = false).isEmpty())
        assertTrue(w.onReading(100, plugged = true, full = true).isEmpty())
        // After the level has really dropped, a later top-up counts as a new full battery.
        assertTrue(w.onReading(94, plugged = true, full = false).isEmpty())
        assertEquals(listOf(SystemPeekKind.BATTERY_FULL), kinds(w.onReading(100, plugged = true, full = true)))
    }

    @Test
    fun aPhoneThatStopsAtItsChargeLimitDoesNotRepeatTheFullPeek() {
        val w = BatteryWatch()
        w.onReading(70, plugged = false, full = false)
        w.onReading(70, plugged = true, full = false)
        val full = w.onReading(80, plugged = true, full = true)
        assertEquals(listOf(SystemPeekKind.BATTERY_FULL), kinds(full))
        assertEquals(80, full[0].level)
        // Dropping a point and charging again to the limit is the same charge.
        assertTrue(w.onReading(79, plugged = true, full = false).isEmpty())
        assertTrue(w.onReading(80, plugged = true, full = true).isEmpty())
    }

    @Test
    fun lowBatteryWarnsOncePerStep() {
        val w = BatteryWatch()
        w.onReading(25, plugged = false, full = false)
        assertTrue(w.onReading(21, plugged = false, full = false).isEmpty())
        val at20 = w.onReading(20, plugged = false, full = false)
        assertEquals(listOf(SystemPeekKind.BATTERY_LOW), kinds(at20))
        assertEquals(20, at20[0].level)
        assertTrue(w.onReading(19, plugged = false, full = false).isEmpty())
        assertTrue(w.onReading(11, plugged = false, full = false).isEmpty())
        assertEquals(10, w.onReading(10, plugged = false, full = false)[0].level)
        assertTrue(w.onReading(6, plugged = false, full = false).isEmpty())
        assertEquals(5, w.onReading(5, plugged = false, full = false)[0].level)
        assertTrue(w.onReading(4, plugged = false, full = false).isEmpty())
        assertTrue(w.onReading(1, plugged = false, full = false).isEmpty())
    }

    @Test
    fun aBigDropWarnsOnceAndUsesUpTheStepsItPassed() {
        val w = BatteryWatch()
        w.onReading(30, plugged = false, full = false)
        val jump = w.onReading(8, plugged = false, full = false)
        assertEquals(1, jump.size)
        assertEquals(8, jump[0].level)
        assertTrue(w.onReading(7, plugged = false, full = false).isEmpty())
        assertEquals(5, w.onReading(5, plugged = false, full = false)[0].level)
    }

    @Test
    fun stepsTheBatteryWasAlreadyBelowAtStartAreNotAnnounced() {
        val w = BatteryWatch()
        w.onReading(15, plugged = false, full = false)
        assertTrue(w.onReading(14, plugged = false, full = false).isEmpty())
        assertEquals(10, w.onReading(10, plugged = false, full = false)[0].level)
    }

    @Test
    fun chargingSilencesWarningsAndRemovingTheChargerStartsFromTheCurrentLevel() {
        val w = BatteryWatch()
        w.onReading(9, plugged = false, full = false)
        assertEquals(listOf(SystemPeekKind.CHARGING), kinds(w.onReading(9, plugged = true, full = false)))
        assertTrue(w.onReading(11, plugged = true, full = false).isEmpty())
        assertTrue(w.onReading(12, plugged = false, full = false).isEmpty())
        // Back below 10 again: warned, because the battery was above it when the charger came off.
        assertEquals(10, w.onReading(10, plugged = false, full = false)[0].level)
        assertEquals(5, w.onReading(5, plugged = false, full = false)[0].level)
    }

    @Test
    fun removingTheChargerBelowAStepDoesNotWarnForThatStep() {
        val w = BatteryWatch()
        w.onReading(40, plugged = true, full = false)
        w.onReading(15, plugged = false, full = false)
        assertTrue(w.onReading(14, plugged = false, full = false).isEmpty())
        assertEquals(10, w.onReading(10, plugged = false, full = false)[0].level)
    }

    @Test
    fun readingsAreClampedToAPercentage() {
        val w = BatteryWatch()
        w.onReading(-5, plugged = false, full = false)
        w.onReading(150, plugged = true, full = false)
        // 150 clamps to 100, which is full: the first reading set the start, then the charger came on at full.
        val w2 = BatteryWatch()
        w2.onReading(80, plugged = false, full = false)
        assertEquals(100, w2.onReading(150, plugged = true, full = false)[0].level)
    }

    // ---- sound mode and Do Not Disturb ---------------------------------------------------------

    @Test
    fun theSoundModeIsAnnouncedWhenItChangesAndNotAtStart() {
        val w = SystemEventWatch()
        assertNull(w.onRinger(2))
        assertNull(w.onRinger(2))
        assertEquals(SystemPeekKind.RINGER_SILENT, w.onRinger(0)?.kind)
        assertNull(w.onRinger(0))
        assertEquals(SystemPeekKind.RINGER_VIBRATE, w.onRinger(1)?.kind)
        assertEquals(SystemPeekKind.RINGER_NORMAL, w.onRinger(2)?.kind)
    }

    @Test
    fun anUnknownSoundModeIsIgnoredAndDoesNotCountAsAChange() {
        val w = SystemEventWatch()
        w.onRinger(2)
        assertNull(w.onRinger(7))
        assertNull(w.onRinger(2))
    }

    @Test
    fun doNotDisturbIsAnnouncedWhenItTurnsOnOrOffAndKeepsItsFilter() {
        val w = SystemEventWatch()
        assertNull(w.onFocus(SystemPeekText.INTERRUPTION_ALL))
        val on = w.onFocus(SystemPeekText.INTERRUPTION_PRIORITY)
        assertEquals(SystemPeekKind.FOCUS_ON, on?.kind)
        assertEquals(SystemPeekText.INTERRUPTION_PRIORITY, on?.filter)
        // Moving from one "on" mode to another is not a new announcement.
        assertNull(w.onFocus(SystemPeekText.INTERRUPTION_ALARMS))
        assertEquals(SystemPeekKind.FOCUS_OFF, w.onFocus(SystemPeekText.INTERRUPTION_ALL)?.kind)
    }

    @Test
    fun anUnknownInterruptionFilterIsIgnored() {
        val w = SystemEventWatch()
        w.onFocus(SystemPeekText.INTERRUPTION_ALL)
        assertNull(w.onFocus(SystemPeekText.INTERRUPTION_UNKNOWN))
        assertNull(w.onFocus(SystemPeekText.INTERRUPTION_ALL))
    }

    @Test
    fun theWatchForTheBatteryIsPartOfTheCombinedWatch() {
        val w = SystemEventWatch()
        w.onBattery(50, plugged = false, full = false)
        assertEquals(listOf(SystemPeekKind.CHARGING), kinds(w.onBattery(50, plugged = true, full = false)))
    }

    // ---- keys, groups, text --------------------------------------------------------------------

    @Test
    fun eachGroupHasItsOwnKeyAndNewerSoundModesReplaceOlderOnes() {
        val silent = SystemPeekEvent(SystemPeekKind.RINGER_SILENT)
        val ring = SystemPeekEvent(SystemPeekKind.RINGER_NORMAL)
        assertEquals(silent.key, ring.key)
        assertEquals(SystemPeekEvent(SystemPeekKind.CHARGING, 40).key, SystemPeekEvent(SystemPeekKind.BATTERY_FULL, 100).key)
        assertFalse(silent.key == SystemPeekEvent(SystemPeekKind.FOCUS_ON).key)
        assertTrue(SystemPeekEvent.isSystemKey(silent.key))
        assertFalse(SystemPeekEvent.isSystemKey("0|com.chat.app|12|null|10001"))
    }

    @Test
    fun groupsAreFoundByTheirKeys() {
        for (g in SystemPeekGroup.entries) assertEquals(g, SystemPeekGroup.fromKey(g.key))
        assertNull(SystemPeekGroup.fromKey("nope"))
        assertEquals(SystemPeekGroup.entries.size, SystemPeekGroup.entries.map { it.key }.toSet().size)
    }

    @Test
    fun onlyBatteryEventsHaveAMeterAndOnlyLowBatteryIsUrgent() {
        assertEquals(0.63f, SystemPeekEvent(SystemPeekKind.CHARGING, 63).meter!!, 0.0001f)
        assertNotNull(SystemPeekEvent(SystemPeekKind.BATTERY_LOW, 9).meter)
        assertNull(SystemPeekEvent(SystemPeekKind.RINGER_SILENT).meter)
        assertNull(SystemPeekEvent(SystemPeekKind.FOCUS_ON, filter = 2).meter)
        assertNull(SystemPeekEvent(SystemPeekKind.CHARGING, -1).meter)
        assertEquals(listOf(SystemPeekKind.BATTERY_LOW), SystemPeekKind.entries.filter { it.urgent })
    }

    @Test
    fun everyKindHasATitleAndADetail() {
        for (kind in SystemPeekKind.entries) {
            val e = SystemPeekEvent(kind, level = 42, filter = 2)
            assertTrue(SystemPeekText.title(e).isNotBlank())
            assertTrue(SystemPeekText.detail(e).isNotBlank())
        }
    }

    @Test
    fun theWordsMatchWhatHappened() {
        assertEquals("Battery at 63%", SystemPeekText.detail(SystemPeekEvent(SystemPeekKind.CHARGING, 63)))
        assertEquals("You can unplug it", SystemPeekText.detail(SystemPeekEvent(SystemPeekKind.BATTERY_FULL, 100)))
        assertEquals("Battery at 80%", SystemPeekText.detail(SystemPeekEvent(SystemPeekKind.BATTERY_FULL, 80)))
        assertEquals("10% left. Plug in soon", SystemPeekText.detail(SystemPeekEvent(SystemPeekKind.BATTERY_LOW, 10)))
        assertEquals("5% left. Plug in now", SystemPeekText.detail(SystemPeekEvent(SystemPeekKind.BATTERY_LOW, 5)))
        assertEquals("Only alarms get through", SystemPeekText.detail(SystemPeekEvent(SystemPeekKind.FOCUS_ON, filter = 4)))
        assertEquals("Nothing gets through", SystemPeekText.detail(SystemPeekEvent(SystemPeekKind.FOCUS_ON, filter = 3)))
        assertEquals("Do Not Disturb off", SystemPeekText.title(SystemPeekEvent(SystemPeekKind.FOCUS_OFF)))
        assertEquals("Silent", SystemPeekText.title(SystemPeekEvent(SystemPeekKind.RINGER_SILENT)))
    }
}
