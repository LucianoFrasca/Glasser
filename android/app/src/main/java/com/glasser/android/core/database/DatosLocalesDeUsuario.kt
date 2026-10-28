package com.glasser.android.core.database

import com.glasser.android.feature.alumnos.data.AlumnoDao
import com.glasser.android.feature.entrenamiento.data.DescansoDao
import com.glasser.android.feature.entrenamiento.data.EntrenamientoDao
import com.glasser.android.feature.rutinas.data.RutinaDao
import javax.inject.Inject

/**
 * Borra de Room los datos de usuario al cerrar sesión (D-57, cierra D-34). No se usa
 * `clearAllTables()` porque hay cosas que se conservan:
 * - la cola de salida (`outbox`): los registros que el alumno todavía no sincronizó no se descartan y
 *   se envían cuando ese mismo alumno vuelve a iniciar sesión;
 * - la marca local del consentimiento (`consentimiento_local`, D-63): solo el alumnoId y la fecha,
 *   para que ese alumno no vuelva a ver el consentimiento al entrar de nuevo;
 * - el catálogo de ejercicios, que es público;
 * - parte de los entrenamientos (D-76): la sesión en curso y las que tienen alguna fila en la cola (de
 *   la sesión o de una de sus series, en cualquier estado), con todas sus series y sus reemplazos y extras
 *   (D-96). Se borran las finalizadas que ya se enviaron enteras.
 * El descanso en curso (D-83) sí se borra entero, también el de la sesión en curso que se conserva.
 * Cada tabla nueva con datos de usuario se suma acá. El login llama al mismo borrado, así que no toca
 * la sesión en curso de quien vuelve a entrar.
 */
interface DatosLocalesDeUsuario {
    suspend fun borrar()
}

class DatosLocalesDeUsuarioRoom @Inject constructor(
    private val transaccion: TransactionRunner,
    private val alumnoDao: AlumnoDao,
    private val rutinaDao: RutinaDao,
    private val entrenamientoDao: EntrenamientoDao,
    private val descansoDao: DescansoDao,
) : DatosLocalesDeUsuario {

    override suspend fun borrar() {
        transaccion {
            alumnoDao.borrarTodos()
            // Hijos antes que padres, por las claves foráneas sin cascada.
            rutinaDao.borrarTodosLosEjercicios()
            rutinaDao.borrarTodosLosDias()
            rutinaDao.borrarTodasLasRutinas()
            descansoDao.borrarTodos()
            entrenamientoDao.borrarSeriesDeSesionesFinalizadasEnviadas()
            entrenamientoDao.borrarEjerciciosDeSesionesFinalizadasEnviadas()
            entrenamientoDao.borrarSesionesFinalizadasEnviadas()
        }
    }
}
