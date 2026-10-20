package com.glasser.android.core.network

import com.glasser.android.BuildConfig
import com.glasser.android.core.network.auth.AuthApi
import com.glasser.android.core.network.auth.AuthInterceptor
import com.glasser.android.core.network.auth.MeApi
import com.glasser.android.core.network.auth.TokenAuthenticator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

/** Cliente HTTP sin token: login y refresh. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ClientePublico

/** Cliente HTTP que agrega el token y lo renueva ante un 401. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ClienteAutenticado

/**
 * No se agrega HttpLoggingInterceptor: los cuerpos de login y refresh llevan la contraseña y los
 * tokens, y no se loguean ni en debug (CLAUDE.md, regla 9). Ver D-22.
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun json(): Json = Json { ignoreUnknownKeys = true }

    @Provides
    @Singleton
    @ClientePublico
    fun okHttpPublico(): OkHttpClient = OkHttpClient.Builder().build()

    @Provides
    @Singleton
    @ClienteAutenticado
    fun okHttpAutenticado(
        @ClientePublico clientePublico: OkHttpClient,
        interceptor: AuthInterceptor,
        authenticator: TokenAuthenticator,
    ): OkHttpClient = clienteAutenticado(clientePublico, interceptor, authenticator)

    @Provides
    @Singleton
    fun authApi(@ClientePublico cliente: OkHttpClient, json: Json): AuthApi = retrofit(cliente, json).create()

    @Provides
    @Singleton
    fun meApi(@ClienteAutenticado cliente: OkHttpClient, json: Json): MeApi = retrofit(cliente, json).create()

    private fun retrofit(cliente: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL)
        .client(cliente)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
}
