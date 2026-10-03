package com.ronaldcolocho.guerrerobarbershop.data.model

import com.ronaldcolocho.guerrerobarbershop.domain.model.Service
import java.math.BigDecimal
import java.math.RoundingMode

data class ServiceFirestoreDto(
    val id: String,
    val name: String,
    val description: String,
    val price: Number,
    val durationMinutes: Int,
    val active: Boolean,
    val imageUrl: String?
) {
    fun toDomain(): Service = Service(
        id = id,
        name = name,
        description = description,
        priceInCents = BigDecimal(price.toString())
            .movePointRight(2)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact(),
        durationMinutes = durationMinutes,
        active = active,
        imageUrl = imageUrl?.takeIf { it.isNotBlank() }
    )
}
