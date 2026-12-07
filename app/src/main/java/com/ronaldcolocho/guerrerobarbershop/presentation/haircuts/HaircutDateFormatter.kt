package com.ronaldcolocho.guerrerobarbershop.presentation.haircuts

import com.ronaldcolocho.guerrerobarbershop.domain.model.Haircut
import com.ronaldcolocho.guerrerobarbershop.domain.model.WeeklyHaircutCollage
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Formats a haircut timestamp and groups haircuts into weeks in El Salvador. */
object HaircutDateFormatter {
    val BARBER_ZONE: ZoneId = ZoneId.of("America/El_Salvador")
    const val MAX_PHOTOS_PER_WEEK = 3

    private val locale: Locale = Locale.forLanguageTag("es-SV")
    private val fullDate = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", locale)
    private val captureDate = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", locale)
    private val shortDate = DateTimeFormatter.ofPattern("d 'de' MMM", locale)
    private val rangeDate = DateTimeFormatter.ofPattern("d MMM", locale)

    fun currentWeekMonday(zone: ZoneId = BARBER_ZONE): LocalDate = mondayOf(LocalDate.now(zone))

    private fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    private fun localDate(epochMillis: Long): LocalDate = Instant.ofEpochMilli(epochMillis).atZone(BARBER_ZONE).toLocalDate()

    fun format(epochMillis: Long): String = if (epochMillis <= 0L) "" else
        fullDate.format(localDate(epochMillis)).replaceFirstChar { it.titlecase(locale) }

    fun weekTitle(start: LocalDate): String = "Semana del ${shortDate.format(start).trimEnd('.')}"

    fun formatWeekRange(start: LocalDate, end: LocalDate): String {
        val startDay = rangeDate.format(start).trimEnd('.')
        val endDay = rangeDate.format(end).trimEnd('.')
        val from = if (start.year == end.year) startDay else "$startDay ${start.year}"
        return "$from – $endDay ${end.year}"
    }

    fun photoCount(count: Int, includePhotos: Boolean = true): String {
        if (count > MAX_PHOTOS_PER_WEEK) return "$count fotos"
        val label = "$count de $MAX_PHOTOS_PER_WEEK"
        return if (includePhotos) "$label fotos" else label
    }

    fun captureDates(haircuts: List<Haircut>): String? {
        val dates = haircuts.mapNotNull { it.createdAt.takeIf { time -> time > 0L }?.let(::localDate) }
            .distinct().sorted().map(captureDate::format)
        return when (dates.size) {
            0 -> null
            1 -> "Tomadas el ${dates.first()}."
            else -> "Tomadas el ${dates.dropLast(1).joinToString(", el ")} y el ${dates.last()}."
        }
    }

    fun groupByWeek(haircuts: List<Haircut>): List<WeeklyHaircutCollage> = haircuts
        .groupBy { haircut ->
            if (haircut.createdAt > 0L) mondayOf(localDate(haircut.createdAt)) else currentWeekMonday()
        }
        .map { (monday, weekHaircuts) ->
            val sunday = monday.plusDays(6)
            WeeklyHaircutCollage(
                weekKey = monday.toString(),
                startOfWeek = monday,
                endOfWeek = sunday,
                formattedRange = formatWeekRange(monday, sunday),
                haircuts = weekHaircuts.sortedByDescending { it.createdAt }
            )
        }
        .sortedByDescending { it.startOfWeek }
}
