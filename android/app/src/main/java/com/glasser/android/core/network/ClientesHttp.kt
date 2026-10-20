package com.glasser.android.core.network

import okhttp3.Authenticator
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient

/**
 * Cliente para los endpoints que requieren sesión, derivado del cliente público (comparte el pool
 * de conexiones).
 *
 * Lleva su propio [Dispatcher] a propósito: mientras una request espera en el [Authenticator] a
 * que termine el refresh, sigue ocupando un lugar del dispatcher (máximo 5 por host). Si el refresh
 * saliera por el mismo dispatcher, con 5 requests esperando nunca conseguiría lugar y se trabaría
 * todo. Con dispatchers separados el refresh siempre puede salir.
 */
fun clienteAutenticado(
    clientePublico: OkHttpClient,
    interceptor: Interceptor,
    authenticator: Authenticator,
): OkHttpClient = clientePublico.newBuilder()
    .dispatcher(Dispatcher())
    .addInterceptor(interceptor)
    .authenticator(authenticator)
    .build()
