package com.ronaldcolocho.guerrerobarbershop.di

import com.ronaldcolocho.guerrerobarbershop.data.repository.AuthRepositoryImpl
import com.ronaldcolocho.guerrerobarbershop.data.repository.ServicesRepositoryImpl
import com.ronaldcolocho.guerrerobarbershop.domain.repository.AuthRepository
import com.ronaldcolocho.guerrerobarbershop.domain.repository.ServicesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindAuthRepository(
        authRepositoryImpl: AuthRepositoryImpl
    ): AuthRepository

    @Binds
    @Singleton
    abstract fun bindServicesRepository(
        servicesRepositoryImpl: ServicesRepositoryImpl
    ): ServicesRepository
}
