package com.glasser.android.feature.nutricion.data

import com.glasser.android.BuildConfig
import com.glasser.android.core.network.ClienteAutenticado
import com.glasser.android.core.sync.ManejadorDeOperacion
import com.glasser.android.feature.nutricion.domain.AlimentoRepository
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionAlumnoRepository
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionCoachRepository
import com.glasser.android.feature.nutricion.domain.RegistroComidaRepository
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
abstract class NutricionDataModule {

    @Binds
    @Singleton
    abstract fun planAlimentacionAlumnoRepository(impl: PlanAlimentacionAlumnoRepositoryImpl): PlanAlimentacionAlumnoRepository

    @Binds
    @Singleton
    abstract fun alimentoRepository(impl: AlimentoRepositoryImpl): AlimentoRepository

    @Binds
    @Singleton
    abstract fun registroComidaRepository(impl: RegistroComidaRepositoryImpl): RegistroComidaRepository

    @Binds
    @Singleton
    abstract fun planAlimentacionCoachRepository(impl: PlanAlimentacionCoachRepositoryImpl): PlanAlimentacionCoachRepository

    @Binds
    @IntoSet
    abstract fun manejadorComidaRegistrada(impl: ManejadorComidaRegistrada): ManejadorDeOperacion

    companion object {

        @Provides
        @Singleton
        fun planAlimentacionAlumnoApi(@ClienteAutenticado cliente: OkHttpClient, json: Json): PlanAlimentacionAlumnoApi =
            retrofit(cliente, json).create()

        @Provides
        @Singleton
        fun alimentoApi(@ClienteAutenticado cliente: OkHttpClient, json: Json): AlimentoApi = retrofit(cliente, json).create()

        @Provides
        @Singleton
        fun planAlimentacionCoachApi(@ClienteAutenticado cliente: OkHttpClient, json: Json): PlanAlimentacionCoachApi =
            retrofit(cliente, json).create()

        @Provides
        @Singleton
        fun registroComidaApi(@ClienteAutenticado cliente: OkHttpClient, json: Json): RegistroComidaApi =
            retrofit(cliente, json).create()

        private fun retrofit(cliente: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(cliente)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }
}
