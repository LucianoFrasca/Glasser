package com.glasser.android.feature.entrenamiento.data

import com.glasser.android.BuildConfig
import com.glasser.android.core.network.ClienteAutenticado
import com.glasser.android.feature.entrenamiento.domain.RutinaAlumnoRepository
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
abstract class EntrenamientoDataModule {

    @Binds
    @Singleton
    abstract fun rutinaAlumnoRepository(impl: RutinaAlumnoRepositoryImpl): RutinaAlumnoRepository

    companion object {

        @Provides
        @Singleton
        fun rutinaAlumnoApi(@ClienteAutenticado cliente: OkHttpClient, json: Json): RutinaAlumnoApi =
            Retrofit.Builder()
                .baseUrl(BuildConfig.API_BASE_URL)
                .client(cliente)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create()
    }
}
