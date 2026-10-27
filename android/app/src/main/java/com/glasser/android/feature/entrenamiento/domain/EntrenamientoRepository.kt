package com.glasser.android.feature.entrenamiento.domain

import com.glasser.android.feature.rutinas.domain.DiaDeRutina
import kotlinx.coroutines.flow.Flow

/**
 * Entrenamiento del alumno autenticado, offline first (CLAUDE.md, reglas 1 y 2). Las lecturas salen de
 * Room y solo muestran datos del alumno de la sesión actual; las escrituras guardan el registro y su
 * fila de la cola de salida en una sola transacción, sin red, y programan el envío. Ningún método
 * recibe un alumnoId: sale siempre de la sesión. Los fallos son [ErrorDeEntrenamiento].
 */
interface EntrenamientoRepository {

    /** La sesión en curso, o `null` si no hay. */
    fun observarEnCurso(): Flow<SesionDeEntrenamiento?>

    /**
     * La sesión [entrenamientoId], en curso o finalizada (para el resumen al terminar), o `null` si no
     * existe o es de otra cuenta.
     */
    fun observarSesion(entrenamientoId: String): Flow<SesionDeEntrenamiento?>

    /** Series de la sesión [entrenamientoId], en orden, cada una con su estado de envío. */
    fun observarSeries(entrenamientoId: String): Flow<List<SerieRegistrada>>

    /** Día que toca según el último entrenamiento finalizado ([diaSugerido]), o `null` si no hay rutina. */
    fun observarDiaSugerido(): Flow<DiaDeRutina?>

    /**
     * "La última vez" ([ultimaVezPorEjercicio]) de cada ejercicio de [ejercicioIds] (ids del catálogo) que ya
     * hizo en una sesión finalizada, por id. La sesión en curso no cuenta.
     */
    fun observarUltimaVez(ejercicioIds: List<String>): Flow<Map<String, UltimaVez>>

    /** Series sin enviar y rechazadas, y si hay otras operaciones sin enviar ([estadoDeEnvio]). */
    fun observarEstadoDeEnvio(): Flow<EstadoDeEnvio>

    /**
     * Empieza una sesión del día [diaRutinaId] de la rutina guardada en el celular, con una copia del
     * día y su versión. Devuelve el id de la sesión. Falla si ya hay una en curso.
     */
    suspend fun iniciar(diaRutinaId: String): Result<String>

    /**
     * Registra [serie] en la sesión en curso [entrenamientoId], con el orden siguiente al último.
     * Devuelve el id de la serie, que se puede deshacer durante unos segundos ([deshacerSerie]).
     */
    suspend fun registrarSerie(entrenamientoId: String, serie: NuevaSerie): Result<String>

    /**
     * Borra la serie [serieId] y su envío pendiente, solo mientras siga dentro de la ventana para
     * deshacer y la sesión siga en curso. Si no, falla con [ErrorDeEntrenamiento.NoSePuedeDeshacer] y
     * no borra nada.
     */
    suspend fun deshacerSerie(serieId: String): Result<Unit>

    /**
     * Finaliza la sesión [entrenamientoId] ([instanteDeCierre]). Sobre una sesión ya finalizada no
     * hace nada y termina bien.
     */
    suspend fun finalizar(entrenamientoId: String): Result<Unit>
}
