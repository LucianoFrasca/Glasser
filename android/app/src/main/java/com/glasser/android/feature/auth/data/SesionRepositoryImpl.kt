package com.glasser.android.feature.auth.data

import com.glasser.android.core.datastore.SessionDataStore
import com.glasser.android.core.network.ClienteAutenticado
import com.glasser.android.core.network.auth.AuthApi
import com.glasser.android.core.network.auth.MeApi
import com.glasser.android.core.network.auth.dto.LoginRequestDto
import com.glasser.android.core.network.auth.dto.RefreshRequestDto
import com.glasser.android.core.network.auth.toSesionGuardada
import com.glasser.android.core.network.auth.toUsuarioGuardado
import com.glasser.android.feature.auth.domain.ErrorDeSesion
import com.glasser.android.feature.auth.domain.Sesion
import com.glasser.android.feature.auth.domain.SesionRepository
import java.io.IOException
import java.security.GeneralSecurityException
import javax.inject.Inject
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okhttp3.OkHttpClient
import retrofit2.HttpException

/**
 * Los errores se traducen por código HTTP, sin leer el cuerpo: en cada endpoint de auth el código
 * determina el `ApiError.codigo` (login 401 = CREDENCIALES_INVALIDAS, /me 401 = NO_AUTENTICADO), y
 * así ningún texto del backend llega al dominio.
 */
class SesionRepositoryImpl @Inject constructor(
    private val authApi: AuthApi,
    private val meApi: MeApi,
    private val sesionLocal: SessionDataStore,
    @ClienteAutenticado private val clienteAutenticado: OkHttpClient,
) : SesionRepository {

    // distinctUntilChanged: una rotación de tokens cambia lo guardado pero no la Sesion de dominio.
    override fun sesionActual(): Flow<Sesion?> = sesionLocal.sesion
        .map { it?.usuario?.toSesion() }
        .distinctUntilChanged()

    override suspend fun login(email: String, password: String): Result<Sesion> {
        val respuesta = try {
            authApi.login(LoginRequestDto(email = email.trim(), password = password))
        } catch (e: HttpException) {
            // 400 (formato inválido) y 401 se informan igual: error de login genérico (RNF-13).
            val credenciales = e.code() == 400 || e.code() == 401
            return fallo(if (credenciales) ErrorDeSesion.CredencialesInvalidas() else ErrorDeSesion.Inesperado())
        } catch (_: IOException) {
            return fallo(ErrorDeSesion.SinConexion())
        } catch (_: SerializationException) {
            return fallo(ErrorDeSesion.Inesperado())
        }
        val guardada = respuesta.toSesionGuardada()
        val sesion = guardada.usuario.toSesion() ?: return fallo(ErrorDeSesion.Inesperado())
        try {
            sesionLocal.guardar(guardada)
        } catch (_: GeneralSecurityException) {
            return fallo(ErrorDeSesion.Inesperado())
        } catch (_: IOException) {
            return fallo(ErrorDeSesion.Inesperado())
        }
        return Result.success(sesion)
    }

    override suspend fun sincronizarUsuario(): Result<Sesion> {
        if (sesionLocal.leer() == null) return fallo(ErrorDeSesion.SesionVencida())
        val usuario = try {
            meApi.me()
        } catch (e: HttpException) {
            // Un 401 acá significa que el refresh automático ya no pudo renovar la sesión. Si la
            // borró, venció; si la conservó (el refresh dio 5xx), es un error transitorio.
            val vencida = e.code() == 401 && sesionLocal.leer() == null
            return fallo(if (vencida) ErrorDeSesion.SesionVencida() else ErrorDeSesion.Inesperado())
        } catch (_: IOException) {
            return fallo(ErrorDeSesion.SinConexion())
        } catch (_: SerializationException) {
            return fallo(ErrorDeSesion.Inesperado())
        }
        val guardado = usuario.toUsuarioGuardado()
        val sesion = guardado.toSesion() ?: return fallo(ErrorDeSesion.Inesperado())
        val actualizada = try {
            sesionLocal.actualizarUsuario(guardado)
        } catch (_: GeneralSecurityException) {
            return fallo(ErrorDeSesion.Inesperado())
        } catch (_: IOException) {
            return fallo(ErrorDeSesion.Inesperado())
        }
        // Si no se actualizó, hubo un logout (y quizás otro login) durante la llamada.
        return if (actualizada) Result.success(sesion) else fallo(ErrorDeSesion.SesionVencida())
    }

    override suspend fun logout() {
        // Las requests en curso o encoladas no tienen que salir con el token de la próxima sesión.
        clienteAutenticado.dispatcher.cancelAll()
        val refreshToken = sesionLocal.leer()?.refreshToken
        sesionLocal.borrar()
        if (refreshToken == null) return
        // Mejor esfuerzo y sin cancelar: la pantalla que llamó ya se cerró al borrarse la sesión.
        // Si falla (sin red, 5xx), el refresh vence solo en el backend.
        withContext(NonCancellable) {
            try {
                authApi.logout(RefreshRequestDto(refreshToken))
            } catch (_: HttpException) {
            } catch (_: IOException) {
            }
        }
    }

    private fun fallo(error: ErrorDeSesion): Result<Sesion> = Result.failure(error)
}
