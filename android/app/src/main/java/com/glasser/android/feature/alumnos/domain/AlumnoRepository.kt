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
     * (cola de salida + marca local del consentimiento) en una transacción y programa el envío, que hace
     * WorkManager cuando hay red. No espera a la red: tiene éxito en cuanto la escritura local quedó
     * hecha. Fallo: [ErrorDeAlumno.Inesperado] si la sesión no es de un alumno.
     */
    suspend fun aceptarConsentimiento(): Result<Unit>

    /**
     * Si el alumno de la sesión ya aceptó el consentimiento en este dispositivo, leído de Room (D-63).
     * Emite `false` sin sesión de alumno, y `true` en cuanto [aceptarConsentimiento] guardó la marca,
     * aunque el envío al backend siga pendiente.
     */
    fun consentimientoAceptado(): Flow<Boolean>
}
