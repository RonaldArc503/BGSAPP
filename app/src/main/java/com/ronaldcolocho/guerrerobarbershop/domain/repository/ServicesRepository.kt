package com.ronaldcolocho.guerrerobarbershop.domain.repository

import com.ronaldcolocho.guerrerobarbershop.domain.model.Service

interface ServicesRepository {
    suspend fun getActiveServices(): Result<List<Service>>
}
