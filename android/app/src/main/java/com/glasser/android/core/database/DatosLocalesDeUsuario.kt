package com.glasser.android.core.database

import com.glasser.android.feature.alumnos.data.AlumnoDao
import com.glasser.android.feature.rutinas.data.RutinaDao
import javax.inject.Inject

/**
 * Borra de Room los datos de usuario al cerrar sesión (D-57, cierra D-34). No se usa
 * `clearAllTables()` porque hay tres cosas que se conservan:
 * - la cola de salida (`outbox`): los registros que el alumno todavía no sincronizó no se descartan y
 *   se envían cuando ese mismo alumno vuelve a iniciar sesión;
 * - la marca local del consentimiento (`consentimiento_local`, D-63): solo el alumnoId y la fecha,
 *   para que ese alumno no vuelva a ver el consentimiento al entrar de nuevo;
 * - el catálogo de ejercicios, que es público.
 * Cada tabla nueva con datos de usuario se suma acá.
 */
interface DatosLocalesDeUsuario {
    suspend fun borrar()
}

class DatosLocalesDeUsuarioRoom @Inject constructor(
    private val transaccion: TransactionRunner,
    private val alumnoDao: AlumnoDao,
    private val rutinaDao: RutinaDao,
) : DatosLocalesDeUsuario {

    override suspend fun borrar() {
        transaccion {
            alumnoDao.borrarTodos()
            // Hijos antes que padres, por las claves foráneas sin cascada.
            rutinaDao.borrarTodosLosEjercicios()
            rutinaDao.borrarTodosLosDias()
            rutinaDao.borrarTodasLasRutinas()
        }
    }
}
