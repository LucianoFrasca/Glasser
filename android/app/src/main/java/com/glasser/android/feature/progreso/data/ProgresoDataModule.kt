package com.glasser.android.feature.progreso.data

import android.content.Context
import com.glasser.android.BuildConfig
import com.glasser.android.core.network.ClienteAutenticado
import com.glasser.android.core.sync.ManejadorDeOperacion
import com.glasser.android.feature.progreso.domain.ProgresoRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.io.File
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

@Module
@InstallIn(SingletonComponent::class)
abstract class ProgresoDataModule {

    @Binds
    @Singleton
    abstract fun progresoRepository(impl: ProgresoRepositoryImpl): ProgresoRepository

    @Binds
    abstract fun compresorDeFotos(impl: CompresorDeFotosAndroid): CompresorDeFotos

    @Binds
    abstract fun limpiadorDeFotosEnCache(impl: LimpiadorDeFotosEnCacheAndroid): LimpiadorDeFotosEnCache

    @Binds
    @IntoSet
    abstract fun manejadorPesoRegistrado(impl: ManejadorPesoRegistrado): ManejadorDeOperacion

    @Binds
    @IntoSet
    abstract fun manejadorFotoSubida(impl: ManejadorFotoSubida): ManejadorDeOperacion

    companion object {

        @Provides
        @Singleton
        fun progresoApi(@ClienteAutenticado cliente: OkHttpClient, json: Json): ProgresoApi = Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(cliente)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create()

        /** En el almacenamiento privado de la app: no lo ven otras apps ni la galería (D-130). */
        @Provides
        @Singleton
        fun almacenDeFotos(@ApplicationContext contexto: Context): AlmacenDeFotos =
            AlmacenDeFotos(File(contexto.filesDir, DIRECTORIO_FOTOS))

        private const val DIRECTORIO_FOTOS = "progreso"
    }
}
