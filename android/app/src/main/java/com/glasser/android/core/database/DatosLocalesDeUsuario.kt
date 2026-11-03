package com.glasser.android.core.database

import com.glasser.android.feature.alumnos.data.AlumnoDao
import com.glasser.android.feature.entrenamiento.data.DescansoDao
import com.glasser.android.feature.entrenamiento.data.EntrenamientoDao
import com.glasser.android.feature.engagement.data.RachaDao
import com.glasser.android.feature.engagement.data.ResumenSemanalDao
import com.glasser.android.feature.engagement.data.TableroDao
import com.glasser.android.feature.engagement.data.ZonasInformadas
import com.glasser.android.feature.nutricion.data.AlimentoDao
import com.glasser.android.feature.nutricion.data.PlanAlimentacionDao
import com.glasser.android.feature.nutricion.data.RegistroComidaDao
import com.glasser.android.feature.progreso.data.AlmacenDeFotos
import com.glasser.android.feature.progreso.data.FotoProgresoDao
import com.glasser.android.feature.progreso.data.LimpiadorDeFotosEnCache
import com.glasser.android.feature.progreso.data.RegistroPesoDao
import com.glasser.android.feature.rutinas.data.RutinaDao
import java.io.IOException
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
 *   (D-96). Se borran las finalizadas que ya se enviaron enteras;
 * - parte de la nutrición (D-104): los registros de comida que tienen alguna fila en la cola (pendiente,
 *   retenida o en ERROR), con sus alimentos consumidos, y los alimentos guardados que esos registros usan,
 *   con todas sus porciones, para poder calcular sus macros cuando ese alumno vuelva. Se borran los
 *   registros ya enviados y el resto de los alimentos guardados (también los MANUAL, que son privados).
 * - parte del progreso (D-134): los pesos y las fotos con alguna fila en la cola (pendiente o en ERROR), con
 *   el archivo de cada foto. Se borran los ya enviados y los archivos de las fotos que ya no están en Room.
 * - las fotos temporales de la cámara de Progreso y la caché de imágenes en memoria (D-149): se borran siempre.
 * El descanso en curso (D-83) y la copia del plan de alimentación (D-102) sí se borran enteros: el plan
 * se vuelve a descargar y cada registro guarda la copia de su comida. También la caché del engagement (D-168):
 * racha, tablero, alertas y resúmenes semanales, y las zonas horarias informadas, que el próximo login vuelve
 * a mandar.
 * Cada tabla nueva con datos de usuario se suma acá, siempre de hijos a padres por las claves foráneas sin
 * cascada. El login llama al mismo borrado, así que no toca lo que conserva quien vuelve a entrar.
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
    private val planAlimentacionDao: PlanAlimentacionDao,
    private val registroComidaDao: RegistroComidaDao,
    private val alimentoDao: AlimentoDao,
    private val registroPesoDao: RegistroPesoDao,
    private val fotoProgresoDao: FotoProgresoDao,
    private val almacenDeFotos: AlmacenDeFotos,
    private val limpiadorDeFotosEnCache: LimpiadorDeFotosEnCache,
    private val rachaDao: RachaDao,
    private val tableroDao: TableroDao,
    private val resumenSemanalDao: ResumenSemanalDao,
    private val zonasInformadas: ZonasInformadas,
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
            planAlimentacionDao.borrarTodosLosAlimentos()
            planAlimentacionDao.borrarTodasLasComidas()
            planAlimentacionDao.borrarTodosLosDias()
            planAlimentacionDao.borrarTodosLosPlanes()
            // Primero los registros: lo que queda de ellos decide qué alimentos guardados se conservan.
            registroComidaDao.borrarConsumidosDeRegistrosEnviados()
            registroComidaDao.borrarRegistrosEnviados()
            alimentoDao.borrarPorcionesSinRegistros()
            alimentoDao.borrarAlimentosSinRegistros()
            registroPesoDao.borrarEnviados()
            fotoProgresoDao.borrarSubidas()
            // Engagement (D-168): es caché del backend, sin filas en la cola. No tiene claves foráneas.
            rachaDao.borrarTodas()
            tableroDao.borrarTodasLasAlertasDelTablero()
            tableroDao.borrarTodasLasFilasDelTablero()
            tableroDao.borrarTodasLasMarcasDelTablero()
            tableroDao.borrarTodasLasAlertas()
            tableroDao.borrarTodasLasMarcasDeAlertas()
            resumenSemanalDao.borrarTodos()
        }
        // Los archivos, después de Room: nunca queda un JPEG sin fila. Si la transacción de afuera se revirtiera,
        // una foto subida que quedó sin archivo se vuelve a bajar con `descargarFoto`.
        almacenDeFotos.conservarSolo(fotoProgresoDao.todosLosIds())
        // Y lo que dejó la cámara: temporales sin guardar y las miniaturas en la memoria de Coil (D-149).
        limpiadorDeFotosEnCache.limpiar()
        // Fuera de Room: las zonas horarias informadas (D-169).
        try {
            zonasInformadas.olvidarTodas()
        } catch (_: IOException) {
            // No hace fallar el logout: queda una zona IANA por alumnoId, fuera del backup, que el próximo login
            // vuelve a borrar antes de guardar la sesión (D-169).
        }
    }
}
