package com.glasser.android.feature.auth.data

import com.glasser.android.core.database.DatosLocalesDeUsuario
import com.glasser.android.core.datastore.SessionDataStore
import com.glasser.android.core.network.ClienteAutenticado
import com.glasser.android.core.network.auth.AuthApi
import com.glasser.android.core.network.auth.MeApi
import com.glasser.android.core.network.auth.dto.LoginRequestDto
import com.glasser.android.core.network.auth.dto.RefreshRequestDto
import com.glasser.android.core.network.auth.toSesionGuardada
import com.glasser.android.core.network.auth.toUsuarioGuardado
import com.glasser.android.core.sync.ConteoPorEstado
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxDao
import com.glasser.android.core.sync.ProgramadorSync
import com.glasser.android.feature.auth.domain.ErrorDeSesion
import com.glasser.android.feature.auth.domain.RegistrosSinSincronizar
import com.glasser.android.feature.auth.domain.Rol
import com.glasser.android.feature.auth.domain.Sesion
import com.glasser.android.feature.auth.domain.SesionRepository
import java.io.IOException
import java.security.GeneralSecurityException
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import okhttp3.OkHttpClient
import retrofit2.HttpException

/**
 * Los errores se traducen por código HTTP, sin leer el cuerpo: en cada endpoint de auth el código
 * determina el `ApiError.codigo` (login 401 = CREDENCIALES_INVALIDAS, /me 401 = NO_AUTENTICADO), y
 * así ningún texto del backend llega al dominio.
 *
 * Datos locales y sincronización (D-55): el logout cancela la sincronización programada y borra los
 * datos de usuario de Room, pero conserva la cola de salida, que se envía cuando ese mismo alumno
 * vuelve a entrar. Una sesión que cierra un refresh rechazado pasa por la misma limpieza
 * ([LimpiezaAlCerrarSesion], D-63). El login también borra los datos de usuario antes de guardar la
 * sesión nueva, por si quedó algo, y si es un alumno programa la sincronización.
 */
class SesionRepositoryImpl @Inject constructor(
    private val authApi: AuthApi,
    private val meApi: MeApi,
    private val sesionLocal: SessionDataStore,
    @ClienteAutenticado private val clienteAutenticado: OkHttpClient,
    private val datosLocales: DatosLocalesDeUsuario,
    private val limpieza: LimpiezaAlCerrarSesion,
    private val outboxDao: OutboxDao,
    private val programador: ProgramadorSync,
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
        // Antes de guardar la sesión, así la nueva nunca ve datos de otra. La cola se conserva.
        datosLocales.borrar()
        try {
            sesionLocal.guardar(guardada)
        } catch (_: GeneralSecurityException) {
            return fallo(ErrorDeSesion.Inesperado())
        } catch (_: IOException) {
            return fallo(ErrorDeSesion.Inesperado())
        }
        // Retoma los registros que este alumno haya dejado pendientes y el trabajo periódico.
        if (sesion.rol == Rol.ALUMNO) programador.programar()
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
        // Entero sin cancelar: quien llama corre en el viewModelScope de una pantalla que se destruye
        // apenas se borra la sesión (la navegación vuelve a Login), y el resto tiene que correr igual.
        withContext(NonCancellable) {
            // Ni la sincronización programada ni las requests en curso o encoladas tienen que salir
            // con el token de la próxima sesión. Las filas de la cola de salida quedan para este alumno.
            programador.cancelar()
            clienteAutenticado.dispatcher.cancelAll()
            val refreshToken = sesionLocal.leer()?.refreshToken
            sesionLocal.borrar()
            // Después de borrar la sesión: un repositorio que escriba tarde verifica la sesión dentro
            // de su transacción y ya no escribe. Es la misma limpieza que corre si la sesión la cierra
            // un refresh rechazado.
            limpieza.borrarDatosSiNoHaySesion()
            if (refreshToken == null) return@withContext
            // Mejor esfuerzo: si falla (sin red, 5xx), el refresh vence solo en el backend.
            try {
                authApi.logout(RefreshRequestDto(refreshToken))
            } catch (_: HttpException) {
            } catch (_: IOException) {
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun registrosSinSincronizar(): Flow<RegistrosSinSincronizar> = sesionLocal.sesion
        .map { it?.usuario?.alumnoId }
        .distinctUntilChanged()
        .flatMapLatest { alumnoId ->
            if (alumnoId == null) flowOf(RegistrosSinSincronizar.NINGUNO)
            else outboxDao.observarConteo(alumnoId).map { it.toRegistrosSinSincronizar() }
        }
        .distinctUntilChanged()

    private fun List<ConteoPorEstado>.toRegistrosSinSincronizar() = RegistrosSinSincronizar(
        pendientes = filter { it.estado == EstadoOutbox.PENDIENTE }.sumOf { it.cantidad },
        conError = filter { it.estado == EstadoOutbox.ERROR }.sumOf { it.cantidad },
    )

    private fun fallo(error: ErrorDeSesion): Result<Sesion> = Result.failure(error)
}
