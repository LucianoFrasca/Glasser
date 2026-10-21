package com.glasser.android.feature.alumnos.domain

import kotlinx.coroutines.flow.Flow

/** Datos del alta de un alumno: el alumno creado y su contraseña provisoria, que se muestra una vez. */
data class AltaAlumnoResult(
    val alumno: Alumno,
    val passwordProvisoria: String,
)

/**
 * Acceso a los alumnos del coach. Los `Flow` leen de la copia local (Room): son la fuente de verdad
 * para la UI (CLAUDE.md, regla 1). Las operaciones `suspend` escriben en la red y actualizan Room; su
 * fallo es siempre un [ErrorDeAlumno].
 */
interface AlumnoRepository {

    /** Alumnos del coach autenticado, desde Room. */
    fun alumnos(): Flow<List<Alumno>>

    /** Un alumno por id desde Room, o `null` si no está en local. */
    fun alumno(id: String): Flow<Alumno?>

    /** Trae del backend la lista de alumnos y reemplaza la copia local del coach. */
    suspend fun sincronizar(): Result<Unit>

    /** Da de alta e invita a un alumno. Fallos: [ErrorDeAlumno.EmailEnUso], [ErrorDeAlumno.SinConexion], [ErrorDeAlumno.Inesperado]. */
    suspend fun altaEInvitacion(nombre: String, email: String, restriccionesSalud: String?): Result<AltaAlumnoResult>

    /** Edita las restricciones de salud. Null o vacío las borra. Fallos: [ErrorDeAlumno.NoEncontrado], [ErrorDeAlumno.SinConexion], [ErrorDeAlumno.Inesperado]. */
    suspend fun editar(id: String, restriccionesSalud: String?): Result<Alumno>

    /** Pausa a un alumno. Fallos: [ErrorDeAlumno.NoEncontrado], [ErrorDeAlumno.SinConexion], [ErrorDeAlumno.Inesperado]. */
    suspend fun pausar(id: String): Result<Alumno>

    /** Reactiva a un alumno pausado. Fallos: [ErrorDeAlumno.NoEncontrado], [ErrorDeAlumno.SinConexion], [ErrorDeAlumno.Inesperado]. */
    suspend fun reactivar(id: String): Result<Alumno>

    /** Da de baja (lógica) a un alumno. Fallos: [ErrorDeAlumno.NoEncontrado], [ErrorDeAlumno.SinConexion], [ErrorDeAlumno.Inesperado]. */
    suspend fun baja(id: String): Result<Unit>

    /**
     * Acepta el consentimiento del propio alumno autenticado. Funciona sin conexión: escribe en Room
     * (outbox + alumno) en una transacción y luego intenta sincronizar; si la red falla, la escritura
     * local queda hecha y WorkManager la enviará después.
     */
    suspend fun aceptarConsentimiento(): Result<Unit>

    /**
     * El alumno autenticado, leído de Room. Emite `null` si no hay alumnoId en la sesión o si el
     * alumno no está en la copia local todavía. Usado por la pantalla de consentimiento para saber
     * si el alumno ya aceptó sin ir a la red.
     */
    fun alumnoActual(): Flow<Alumno?>
}
