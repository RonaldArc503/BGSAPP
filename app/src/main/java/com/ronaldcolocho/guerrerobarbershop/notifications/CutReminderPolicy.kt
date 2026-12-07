package com.ronaldcolocho.guerrerobarbershop.notifications

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

internal object CutReminderPolicy {
    private val zone = ZoneId.of("America/El_Salvador")
    val days = setOf(6, 7, 8, 11)

    fun canDisplay(cutAt: Long, day: Int, now: Long): Boolean {
        if (cutAt <= 0 || now < cutAt || day !in days) return false
        val localNow = Instant.ofEpochMilli(now).atZone(zone)
        val cutDate = Instant.ofEpochMilli(cutAt).atZone(zone).toLocalDate()
        return ChronoUnit.DAYS.between(cutDate, localNow.toLocalDate()) == day.toLong() && localNow.hour in 10..18
    }
}
