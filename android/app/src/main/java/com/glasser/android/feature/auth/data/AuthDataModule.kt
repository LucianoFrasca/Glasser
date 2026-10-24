package com.glasser.android.feature.auth.data

import com.glasser.android.feature.auth.domain.Conectividad
import com.glasser.android.feature.auth.domain.SesionRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AuthDataModule {

    @Binds
    @Singleton
    abstract fun sesionRepository(impl: SesionRepositoryImpl): SesionRepository

    @Binds
    abstract fun conectividad(impl: ConectividadAndroid): Conectividad
}
