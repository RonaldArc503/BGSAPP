package com.ronaldcolocho.guerrerobarbershop.presentation.haircuts

import com.ronaldcolocho.guerrerobarbershop.domain.model.Haircut
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class HaircutDateFormatterTest {
    @Test
    fun weeksStartOnMondayInElSalvadorAndKeepLegacyPhotos() {
        val sunday = photo("sunday", "2026-11-30T05:59:59Z")
        val monday = photo("monday", "2026-11-30T06:00:00Z")
        val thursday = photo("thursday", "2026-12-03T16:00:00Z")
        val friday = photo("friday", "2026-12-04T16:00:00Z")
        val saturday = photo("saturday", "2026-12-05T16:00:00Z")

        val weeks = HaircutDateFormatter.groupByWeek(listOf(sunday, monday, thursday, friday, saturday))

        assertEquals(listOf("2026-11-30", "2026-11-23"), weeks.map { it.weekKey })
        assertEquals(listOf(saturday, friday, thursday, monday), weeks.first().haircuts)
        assertEquals("30 nov – 6 dic 2026", weeks.first().formattedRange)
        assertEquals("Semana del 30 de nov", HaircutDateFormatter.weekTitle(weeks.first().startOfWeek))
        assertEquals("4 fotos", HaircutDateFormatter.photoCount(weeks.first().haircuts.size))
        assertEquals("3 de 3 fotos", HaircutDateFormatter.photoCount(3))
    }

    @Test
    fun collageCaptionListsEachCaptureDateOnlyOnce() {
        val first = photo("a", "2026-12-03T16:00:00Z")
        val second = photo("b", "2026-12-03T17:00:00Z")
        val third = photo("c", "2026-12-04T16:00:00Z")

        assertEquals("Tomadas el jueves 3 de diciembre.", HaircutDateFormatter.captureDates(listOf(first, second)))
        assertEquals(
            "Tomadas el jueves 3 de diciembre y el viernes 4 de diciembre.",
            HaircutDateFormatter.captureDates(listOf(third, first, second))
        )
    }

    private fun photo(id: String, time: String) = Haircut(id, "photo", Instant.parse(time).toEpochMilli())
}
