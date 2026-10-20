package com.glasser.android.core.network.auth

import com.glasser.android.core.datastore.SessionDataStore
import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Agrega `Authorization: Bearer <accessToken>` si hay sesión. Solo está en el cliente HTTP
 * autenticado: login y refresh usan otro cliente, así que nunca llevan el header.
 *
 * `runBlocking` es seguro acá porque OkHttp ejecuta los interceptores en sus propios hilos,
 * nunca en el principal.
 */
class AuthInterceptor @Inject constructor(
    private val sesionLocal: SessionDataStore,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val token = runBlocking { sesionLocal.leer()?.accessToken }
        val request = if (token == null) {
            chain.request()
        } else {
            chain.request().newBuilder().header(HEADER_AUTHORIZATION, PREFIJO_BEARER + token).build()
        }
        return chain.proceed(request)
    }
}
