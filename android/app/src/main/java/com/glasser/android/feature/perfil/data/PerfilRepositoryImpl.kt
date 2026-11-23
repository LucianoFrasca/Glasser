package com.glasser.android.feature.perfil.data

import com.glasser.android.feature.auth.domain.AvisoDeCuentaEliminada
import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.feature.auth.data.LimpiezaAlEliminarCuenta
import com.glasser.android.feature.perfil.domain.ErrorDePerfil
import com.glasser.android.feature.perfil.domain.PerfilRepository
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import retrofit2.HttpException

/**
 * Exportar y eliminar la cuenta (RNF-29), en línea y fuera de la cola de salida. Los errores se traducen por código
 * HTTP, sin leer el cuerpo, así ningún texto del backend llega al dominio. Un 401 llega después de que el refresh
 * automático no pudo renovar la sesión: es [ErrorDePerfil.SesionInvalida] y no borra nada por su cuenta (el refresh
 * rechazado ya cierra la sesión con [com.glasser.android.feature.auth.data.LimpiezaAlCerrarSesion]).
 *
 * Al eliminar, un 404 cuenta como éxito: la cuenta ya no existe, por ejemplo porque el DELETE anterior llegó y se
 * perdió la respuesta. Solo entonces corre [LimpiezaAlEliminarCuenta].
 */
class PerfilRepositoryImpl @Inject constructor(
    private val api: PerfilApi,
    private val sesion: SesionActual,
    private val archivos: ArchivosDeExportacion,
    private val limpieza: LimpiezaAlEliminarCuenta,
    private val aviso: AvisoDeCuentaEliminada,
    private val reloj: () -> Instant,
    @IoDispatcher private val io: CoroutineDispatcher,
) : PerfilRepository {

    override suspend fun exportarDatos(): Result<File> = withContext(io) {
        val nombre = "$PREFIJO_EXPORTACION${hoy()}.json"
        try {
            val archivo = withTimeout(TOPE_EXPORTACION) {
                val cuerpo = api.exportacion()
                // Interrumpible: si se pasa el tope mientras baja el cuerpo, la lectura bloqueante se corta.
                runInterruptible { cuerpo.use { archivos.guardar(nombre, it.byteStream()) } }
            }
            Result.success(archivo)
        } catch (e: HttpException) {
            fallo(if (e.code() == 401) ErrorDePerfil.SesionInvalida() else ErrorDePerfil.Servidor())
        } catch (_: TimeoutCancellationException) {
            fallo(ErrorDePerfil.Servidor())
        } catch (_: IOException) {
            fallo(ErrorDePerfil.SinConexion())
        }
    }

    override suspend fun eliminarCuenta(): Result<Unit> = withContext(io) {
        val alumnoId = sesion.alumnoId() ?: return@withContext fallo(ErrorDePerfil.SesionInvalida())
        try {
            api.eliminarCuenta()
        } catch (e: HttpException) {
            when (e.code()) {
                404 -> Unit
                401 -> return@withContext fallo(ErrorDePerfil.SesionInvalida())
                else -> return@withContext fallo(ErrorDePerfil.Servidor())
            }
        } catch (_: IOException) {
            return@withContext fallo(ErrorDePerfil.SinConexion())
        }
        // Antes de cerrar la sesión: al cerrarla la navegación vuelve a Login y el ViewModel de Perfil se cancela,
        // así que avisar después podría no llegar nunca.
        aviso.avisar()
        limpieza.limpiar(alumnoId)
        Result.success(Unit)
    }

    private fun hoy(): LocalDate = reloj().atZone(ZoneId.systemDefault()).toLocalDate()

    private fun <T> fallo(error: ErrorDePerfil): Result<T> = Result.failure(error)

    private companion object {
        const val PREFIJO_EXPORTACION = "glasser-mis-datos-"
        val TOPE_EXPORTACION = 30.seconds
    }
}
