package com.ronaldcolocho.guerrerobarbershop.domain.model

data class User(
    val uid: String,
    val name: String,
    val email: String,
    val role: String = "client",
    val status: String = "ACTIVE",
    val createdAt: Long? = null
)
