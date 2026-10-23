package com.glasser.android.feature.rutinas.data

import com.glasser.android.BuildConfig
import com.glasser.android.core.network.ClienteAutenticado
import com.glasser.android.feature.rutinas.domain.EjercicioRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

@Module
@InstallIn(SingletonComponent::class)
abstract class EjercicioDataModule {

    @Binds
    @Singleton
    abstract fun ejercicioRepository(impl: EjercicioRepositoryImpl): EjercicioRepository

    companion object {

        @Provides
        @Singleton
        fun ejercicioApi(@ClienteAutenticado cliente: OkHttpClient, json: Json): EjercicioApi =
            Retrofit.Builder()
                .baseUrl(BuildConfig.API_BASE_URL)
                .client(cliente)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create()
    }
}
