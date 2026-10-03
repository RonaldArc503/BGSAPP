package com.ronaldcolocho.guerrerobarbershop.data.remote

import com.ronaldcolocho.guerrerobarbershop.data.model.ServiceFirestoreDto

interface ServicesRemoteDataSource {
    suspend fun getActiveServices(): List<ServiceFirestoreDto>
}
