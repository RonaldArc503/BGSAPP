package com.ronaldcolocho.guerrerobarbershop.notifications

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class CutReminderPolicyTest {
    private val cutAt = Instant.parse("2026-12-01T16:00:00Z").toEpochMilli()
    @Test fun onlyTheFourRequestedDaysCanDisplay() {
        for (day in 0..60) assertEquals("day $day", day in setOf(6, 7, 8, 11),
            CutReminderPolicy.canDisplay(cutAt, day, cutAt + day * 86_400_000L))
    }
    @Test fun neverDisplaysBeforeTheCutOrWithAnotherCampaignDay() {
        assertFalse(CutReminderPolicy.canDisplay(cutAt, 6, cutAt - 1))
        assertFalse(CutReminderPolicy.canDisplay(cutAt, 6, cutAt + 7 * 86_400_000L))
        assertFalse(CutReminderPolicy.canDisplay(0, 6, cutAt))
    }
    @Test fun localTimeAndQuietHoursAreIndependentOfDeviceTimezone() {
        assertFalse(CutReminderPolicy.canDisplay(cutAt, 6, Instant.parse("2026-12-07T15:59:59Z").toEpochMilli()))
        assertTrue(CutReminderPolicy.canDisplay(cutAt, 6, Instant.parse("2026-12-07T16:00:00Z").toEpochMilli()))
        assertTrue(CutReminderPolicy.canDisplay(cutAt, 6, Instant.parse("2026-12-08T00:59:59Z").toEpochMilli()))
        assertFalse(CutReminderPolicy.canDisplay(cutAt, 6, Instant.parse("2026-12-08T01:00:00Z").toEpochMilli()))
    }
}
