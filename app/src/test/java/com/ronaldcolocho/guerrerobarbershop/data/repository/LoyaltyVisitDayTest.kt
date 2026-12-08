package com.ronaldcolocho.guerrerobarbershop.data.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class LoyaltyVisitDayTest {
    @Test
    fun visitsResetAtMidnightInElSalvador() {
        val visit = Instant.parse("2026-01-01T01:00:00Z").toEpochMilli()
        assertTrue(LoyaltyRepository.isRegisteredToday(visit, Instant.parse("2026-01-01T05:59:59Z").toEpochMilli()))
        assertFalse(LoyaltyRepository.isRegisteredToday(visit, Instant.parse("2026-01-01T06:00:00Z").toEpochMilli()))
        assertFalse(LoyaltyRepository.isRegisteredToday(visit, Instant.parse("2026-01-01T14:00:00Z").toEpochMilli()))
        assertFalse(LoyaltyRepository.isRegisteredToday(null, Instant.parse("2026-01-01T14:00:00Z").toEpochMilli()))
    }
}
