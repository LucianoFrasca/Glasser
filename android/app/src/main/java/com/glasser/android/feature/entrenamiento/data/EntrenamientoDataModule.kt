package com.glasser.android.feature.entrenamiento.data

import com.glasser.android.BuildConfig
import com.glasser.android.core.network.ClienteAutenticado
import com.glasser.android.core.sync.ManejadorDeOperacion
import com.glasser.android.feature.entrenamiento.domain.DescansoRepository
import com.glasser.android.feature.entrenamiento.domain.EntrenamientoRepository
import com.glasser.android.feature.entrenamiento.domain.RutinaAlumnoRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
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

    @Binds
    @Singleton
    abstract fun entrenamientoRepository(impl: EntrenamientoRepositoryImpl): EntrenamientoRepository

    @Binds
    @Singleton
    abstract fun descansoRepository(impl: DescansoRepositoryImpl): DescansoRepository

    @Binds
    abstract fun alarmaDeDescanso(impl: AlarmaDeDescansoAlarmManager): AlarmaDeDescanso

    @Binds
    abstract fun notificacionDeDescanso(impl: NotificacionDeDescansoSistema): NotificacionDeDescanso

    @Binds
    @IntoSet
    abstract fun manejadorEntrenamientoIniciado(impl: ManejadorEntrenamientoIniciado): ManejadorDeOperacion

    @Binds
    @IntoSet
    abstract fun manejadorSerieRegistrada(impl: ManejadorSerieRegistrada): ManejadorDeOperacion

    @Binds
    @IntoSet
    abstract fun manejadorEntrenamientoFinalizado(impl: ManejadorEntrenamientoFinalizado): ManejadorDeOperacion

    companion object {

        @Provides
        @Singleton
        fun rutinaAlumnoApi(@ClienteAutenticado cliente: OkHttpClient, json: Json): RutinaAlumnoApi =
            retrofit(cliente, json).create()

        @Provides
        @Singleton
        fun entrenamientoApi(@ClienteAutenticado cliente: OkHttpClient, json: Json): EntrenamientoApi =
            retrofit(cliente, json).create()

        private fun retrofit(cliente: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(cliente)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }
}
