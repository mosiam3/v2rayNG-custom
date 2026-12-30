package com.v2ray.ang.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Calendar
import java.util.TimeZone

class RealPingScheduleTest {
    private val tehran = TimeZone.getTimeZone("Asia/Tehran")

    @Test
    fun windowIncludesTwoAndExcludesSevenTehranTime() {
        assertNotNull(RealPingSchedule.windowFor(tehranTime(2, 0)))
        assertNotNull(RealPingSchedule.windowFor(tehranTime(6, 58)))
        assertNull(RealPingSchedule.windowFor(tehranTime(1, 59)))
        assertNull(RealPingSchedule.windowFor(tehranTime(6, 59)))
        assertNull(RealPingSchedule.windowFor(tehranTime(7, 0)))
    }

    @Test
    fun windowHasTheLocalDateAndStopsOneMinuteBeforeSeven() {
        val window = RealPingSchedule.windowFor(tehranTime(6, 58))!!
        val deadline = Calendar.getInstance(tehran).apply {
            timeInMillis = window.stopAtEpochMillis
        }

        assertEquals("2026-01-02", window.dateKey)
        assertEquals(6, deadline.get(Calendar.HOUR_OF_DAY))
        assertEquals(59, deadline.get(Calendar.MINUTE))
        assertEquals(0, deadline.get(Calendar.SECOND))
        assertEquals(0, deadline.get(Calendar.SECOND))
    }

    @Test
    fun automaticRunRequiresOptInCellularNetworkAndUnusedDailyWindow() {
        val window = RealPingSchedule.windowFor(tehranTime(2, 0))

        assertTrue(RealPingSchedule.shouldRunAutomatically(true, true, false, window))
        assertFalse(RealPingSchedule.shouldRunAutomatically(false, true, false, window))
        assertFalse(RealPingSchedule.shouldRunAutomatically(true, false, false, window))
        assertFalse(RealPingSchedule.shouldRunAutomatically(true, true, true, window))
        assertFalse(RealPingSchedule.shouldRunAutomatically(true, true, false, null))
    }

    private fun tehranTime(hour: Int, minute: Int): Long =
        Calendar.getInstance(tehran).apply {
            set(2026, Calendar.JANUARY, 2, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}
