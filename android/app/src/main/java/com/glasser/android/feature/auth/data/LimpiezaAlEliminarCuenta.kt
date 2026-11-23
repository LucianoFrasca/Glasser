package com.glasser.android.feature.auth.data

import com.glasser.android.core.database.DatosLocalesDeUsuario
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.SessionDataStore
import com.glasser.android.core.sync.OutboxDao
import com.glasser.android.core.sync.ProgramadorSync
import com.glasser.android.feature.alumnos.data.ConsentimientoLocalDao
import com.glasser.android.feature.entrenamiento.data.AlarmaDeDescanso
import com.glasser.android.feature.entrenamiento.data.EntrenamientoDao
import com.glasser.android.feature.perfil.data.ArchivosDeExportacion
import javax.inject.Inject
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Lo que pasa en el dispositivo cuando el backend confirmó que eliminó la cuenta del alumno (RNF-29). A diferencia
 * del cierre de sesión ([LimpiezaAlCerrarSesion], D-57), no se conserva nada de esa cuenta: no va a volver a entrar.
 *
 * 1. Cancela la sincronización programada y borra la sesión, como el logout: la navegación vuelve a Login y un
 *    repositorio que escriba tarde ya no encuentra sesión dentro de su transacción.
 * 2. En una sola transacción borra la cola de salida del alumno (también lo pendiente y lo rechazado), su marca de
 *    consentimiento (que el logout conserva, D-63), los datos de usuario de Room y las sesiones de entrenamiento del
 *    alumno, también la que estaba en curso. Las filas de otras cuentas no se tocan.
 * 3. Cancela el aviso del descanso y borra las exportaciones del caché. Las fotos temporales de la cámara y la caché de
 *    imágenes las barre [DatosLocalesDeUsuario.borrar] (D-149).
 *
 * No hace requests: el refresh token ya no existe en el backend. Corre entera aunque se cancele quien la llama (la
 * pantalla se destruye al borrarse la sesión). Es idempotente: una segunda pasada no encuentra nada que borrar.
 */
class LimpiezaAlEliminarCuenta @Inject constructor(
    private val sesionLocal: SessionDataStore,
    private val transaccion: TransactionRunner,
    private val datosLocales: DatosLocalesDeUsuario,
    private val outboxDao: OutboxDao,
    private val consentimientoLocalDao: ConsentimientoLocalDao,
    private val entrenamientoDao: EntrenamientoDao,
    private val programador: ProgramadorSync,
    private val alarmaDeDescanso: AlarmaDeDescanso,
    private val exportaciones: ArchivosDeExportacion,
) {

    /** Limpia todo lo local del alumno [alumnoId], cuya cuenta ya no existe. */
    suspend fun limpiar(alumnoId: String) {
        withContext(NonCancellable) {
            programador.cancelar()
            sesionLocal.borrar()
            transaccion {
                // La cola primero: lo que conserva el borrado de datos de usuario depende de lo que haya en ella.
                outboxDao.borrarDelAlumno(alumnoId)
                consentimientoLocalDao.borrar(alumnoId)
                // Borra también el descanso, antes que las sesiones por la clave foránea.
                datosLocales.borrar()
                entrenamientoDao.borrarSeriesDelAlumno(alumnoId)
                entrenamientoDao.borrarEjerciciosDeSesionDelAlumno(alumnoId)
                entrenamientoDao.borrarEntrenamientosDelAlumno(alumnoId)
            }
            alarmaDeDescanso.cancelar()
            exportaciones.limpiar()
        }
    }
}
