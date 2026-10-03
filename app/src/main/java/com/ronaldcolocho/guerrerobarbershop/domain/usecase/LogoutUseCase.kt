package com.ronaldcolocho.guerrerobarbershop.domain.usecase

import com.ronaldcolocho.guerrerobarbershop.domain.repository.AuthRepository
import javax.inject.Inject

class LogoutUseCase @Inject constructor(
    private val authRepository: AuthRepository
) {
    suspend operator fun invoke(): Result<Unit> {
        return authRepository.logout()
    }
}
