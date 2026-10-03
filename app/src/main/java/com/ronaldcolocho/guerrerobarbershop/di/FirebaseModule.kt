package com.ronaldcolocho.guerrerobarbershop.di

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.ronaldcolocho.guerrerobarbershop.data.remote.FirebaseAuthDataSource
import com.ronaldcolocho.guerrerobarbershop.data.remote.FirebaseAuthDataSourceImpl
import com.ronaldcolocho.guerrerobarbershop.data.remote.FirestoreServicesRemoteDataSource
import com.ronaldcolocho.guerrerobarbershop.data.remote.ServicesRemoteDataSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object FirebaseModule {

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = FirebaseAuth.getInstance()

    @Provides
    @Singleton
    fun provideFirebaseFirestore(): FirebaseFirestore = FirebaseFirestore.getInstance()

    @Provides
    @Singleton
    fun provideFirebaseAuthDataSource(
        firebaseAuth: FirebaseAuth,
        firestore: FirebaseFirestore
    ): FirebaseAuthDataSource {
        return FirebaseAuthDataSourceImpl(firebaseAuth, firestore)
    }

    @Provides
    @Singleton
    fun provideServicesRemoteDataSource(
        firestore: FirebaseFirestore
    ): ServicesRemoteDataSource = FirestoreServicesRemoteDataSource(firestore)
}
