package com.ronaldcolocho.guerrerobarbershop.data.model

import com.google.firebase.Timestamp
import com.ronaldcolocho.guerrerobarbershop.domain.model.User

data class UserDto(
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    val role: String = "client",
    val status: String = "ACTIVE",
    val createdAt: Timestamp? = null
) {
    fun toDomain(): User {
        return User(
            uid = uid,
            name = name,
            email = email,
            role = role,
            status = status,
            createdAt = createdAt?.toDate()?.time
        )
    }

    companion object {
        fun fromDomain(user: User): UserDto {
            return UserDto(
                uid = user.uid,
                name = user.name,
                email = user.email,
                role = user.role,
                status = user.status,
                createdAt = user.createdAt?.let { Timestamp(java.util.Date(it)) }
            )
        }
    }
}
