package com.glasser.android.feature.alumnos.data

import com.glasser.android.core.network.ClienteAutenticado
import com.glasser.android.core.sync.ManejadorDeOperacion
import com.glasser.android.feature.alumnos.domain.AlumnoRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.time.Instant
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create
import com.glasser.android.BuildConfig

@Module
@InstallIn(SingletonComponent::class)
abstract class AlumnoDataModule {

    @Binds
    @Singleton
    abstract fun alumnoRepository(impl: AlumnoRepositoryImpl): AlumnoRepository

    @Binds
    @IntoSet
    abstract fun manejadorConsentimiento(impl: ManejadorConsentimiento): ManejadorDeOperacion

    companion object {

        @Provides
        @Singleton
        fun alumnoApi(@ClienteAutenticado cliente: OkHttpClient, json: Json): AlumnoApi =
            Retrofit.Builder()
                .baseUrl(BuildConfig.API_BASE_URL)
                .client(cliente)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()
                .create()

        /** Reloj real. Se inyecta como función para que los tests pasen un instante fijo. */
        @Provides
        fun reloj(): () -> Instant = Instant::now
    }
}
