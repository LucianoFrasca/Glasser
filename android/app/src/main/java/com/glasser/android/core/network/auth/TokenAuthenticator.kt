package com.glasser.android.core.network.auth

import javax.inject.Inject
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/**
 * Ante un 401 del cliente autenticado, pide a [RenovadorDeSesion] un token válido y reintenta la
 * request **una sola vez**. Si no hay token para reintentar, devuelve `null` y el 401 llega a quien
 * hizo la llamada.
 */
class TokenAuthenticator @Inject constructor(
    private val renovador: RenovadorDeSesion,
) : Authenticator {

    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.code != 401) return null
        if (response.priorResponse?.code == 401) return null // ya se reintentó con un token nuevo

        val tokenRechazado = response.request.header(HEADER_AUTHORIZATION)?.removePrefix(PREFIJO_BEARER)
        val token = runBlocking { renovador.tokenParaReintentar(tokenRechazado) } ?: return null
        return response.request.newBuilder()
            .header(HEADER_AUTHORIZATION, PREFIJO_BEARER + token)
            .build()
    }
}
