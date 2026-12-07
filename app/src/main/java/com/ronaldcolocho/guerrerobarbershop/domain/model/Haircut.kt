package com.ronaldcolocho.guerrerobarbershop.domain.model

import java.time.LocalDate

/** A haircut photo registered by the user. The image itself lives in Cloudinary. */
data class Haircut(
    val id: String,
    val imageUrl: String,
    val createdAt: Long = 0L
)

/** Group of haircut photos registered in the same calendar week. */
data class WeeklyHaircutCollage(
    val weekKey: String,
    val startOfWeek: LocalDate,
    val endOfWeek: LocalDate,
    val formattedRange: String,
    val haircuts: List<Haircut>
)
