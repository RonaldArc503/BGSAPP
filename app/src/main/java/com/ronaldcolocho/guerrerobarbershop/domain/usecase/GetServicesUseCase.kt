package com.ronaldcolocho.guerrerobarbershop.domain.usecase

import com.ronaldcolocho.guerrerobarbershop.domain.model.Service
import com.ronaldcolocho.guerrerobarbershop.domain.repository.ServicesRepository
import javax.inject.Inject

class GetServicesUseCase @Inject constructor(
    private val servicesRepository: ServicesRepository
) {
    suspend operator fun invoke(): Result<List<Service>> = servicesRepository.getActiveServices()
}
