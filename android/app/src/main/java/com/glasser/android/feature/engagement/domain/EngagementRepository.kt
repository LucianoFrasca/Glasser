package com.glasser.android.feature.engagement.domain

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/**
 * Racha, zona horaria y resumen semanal del alumno de la sesión (D-157, D-163). Nunca recibe un alumnoId: es
 * siempre el de la sesión (regla 3). La UI lee de Room; `refrescar*` baja del backend y solo escribe en Room
 * (regla 1). Nada de esto pasa por la cola: son lecturas. Los fallos son [ErrorDeEngagement].
 */
interface EngagementAlumnoRepository {

    /** La racha cacheada, o `null` si nunca se bajó. Emite de nuevo cuando cambia. */
    fun observarRacha(): Flow<Racha?>

    /** Baja la racha y la guarda. La llaman Hoy al abrirse y la sincronización al vaciar la cola. */
    suspend fun refrescarRacha(): Result<Unit>

    /**
     * Informa la zona horaria del celular si es distinta de la última informada por este alumno. Es mejor
     * esfuerzo: si falla no bloquea nada y se vuelve a intentar la próxima vez.
     */
    suspend fun informarZonaHoraria(): Result<Unit>

    /** El resumen cacheado de la semana de [semana] (cualquier día de ella), o `null` si no está en Room. */
    fun observarResumen(semana: LocalDate): Flow<ResumenSemanal?>

    /**
     * Baja el resumen de la semana de [semana] (cualquier día de ella), o de la última cerrada si es `null`.
     * Con [DescargaDeResumen.SinResumen] no queda nada de esa semana en Room.
     */
    suspend fun refrescarResumen(semana: LocalDate?): Result<DescargaDeResumen>
}

/**
 * Tablero, alertas y resumen semanal de los alumnos del coach de la sesión (D-159 a D-163). El coachId sale
 * siempre de la sesión. Todo se cachea en Room para ver los últimos datos sin red; marcar una alerta vista es
 * una llamada en línea, sin cola, que toca Room solo si el backend respondió bien.
 */
interface EngagementCoachRepository {

    /** El tablero cacheado, o `null` si nunca se bajó (distinto de un tablero sin alumnos). */
    fun observarTablero(): Flow<Tablero?>

    /** Baja el tablero y reemplaza la copia local. Leerlo es lo que genera las alertas en el backend (D-159). */
    suspend fun refrescarTablero(): Result<Unit>

    /** Las alertas cacheadas de [alumnoId], o `null` si nunca se bajaron. */
    fun observarAlertas(alumnoId: String): Flow<AlertasDeAlumno?>

    /**
     * Baja las alertas de [alumnoId] y reemplaza las de Room. Con [ErrorDeEngagement.NoEncontrado] también se
     * borran sus alertas y resúmenes cacheados: el coach ya no tiene acceso.
     */
    suspend fun refrescarAlertas(alumnoId: String): Result<Unit>

    /**
     * Marca vista la alerta [alertaId] de [alumnoId] y devuelve cómo quedó. Sin red falla al instante con
     * [ErrorDeEngagement.SinConexion]; si falla, Room no cambia.
     */
    suspend fun marcarVista(alumnoId: String, alertaId: String): Result<Alerta>

    /** El resumen cacheado de [alumnoId] de la semana de [semana], o `null` si no está en Room. */
    fun observarResumen(alumnoId: String, semana: LocalDate): Flow<ResumenSemanal?>

    /**
     * Como [EngagementAlumnoRepository.refrescarResumen], para [alumnoId]. Con [ErrorDeEngagement.NoEncontrado]
     * también se borran sus alertas y resúmenes cacheados.
     */
    suspend fun refrescarResumen(alumnoId: String, semana: LocalDate?): Result<DescargaDeResumen>
}
