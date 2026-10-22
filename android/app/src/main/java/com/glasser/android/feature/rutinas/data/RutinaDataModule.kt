package com.glasser.android.feature.rutinas.data

import com.glasser.android.BuildConfig
import com.glasser.android.core.network.ClienteAutenticado
import com.glasser.android.feature.rutinas.domain.RutinaRepository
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
abstract class RutinaDataModule {

    @Binds
    @Singleton
    abstract fun rutinaRepository(impl: RutinaRepositoryImpl): RutinaRepository

    companion object {

        @Provides
        @Singleton
        fun rutinaApi(@ClienteAutenticado cliente: OkHttpClient, json: Json): RutinaApi =
            Retrofit.Builder()
                .baseUrl(BuildConfig.API_BASE_URL)
                .client(cliente)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create()
    }
}
