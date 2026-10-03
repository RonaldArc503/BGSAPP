package com.ronaldcolocho.guerrerobarbershop.domain.model

data class Service(
    val id: String,
    val name: String,
    val description: String,
    val priceInCents: Long,
    val durationMinutes: Int,
    val active: Boolean,
    val imageUrl: String? = null
)
