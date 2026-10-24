package com.glasser.android.testutil

import com.glasser.android.feature.alumnos.domain.Alumno
import com.glasser.android.feature.alumnos.domain.AltaAlumnoResult
import com.glasser.android.feature.alumnos.domain.AlumnoRepository
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno
import com.glasser.android.feature.alumnos.domain.EstadoAlumno
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** [AlumnoRepository] en memoria para tests de ViewModels. */
class FakeAlumnoRepository : AlumnoRepository {

    private val alumnos = MutableStateFlow<List<Alumno>>(emptyList())
    private val consentimientoAceptadoFlow = MutableStateFlow(false)

    var alSincronizar: suspend () -> Result<Unit> = { Result.success(Unit) }
    var alAlta: suspend (String, String, String?) -> Result<AltaAlumnoResult> =
        { _, _, _ -> error("alta no configurada") }
    var alEditar: suspend (String, String?) -> Result<Alumno> =
        { _, _ -> error("editar no configurado") }
    var alPausar: suspend (String) -> Result<Alumno> = { error("pausar no configurado") }
    var alReactivar: suspend (String) -> Result<Alumno> = { error("reactivar no configurado") }
    var alBaja: suspend (String) -> Result<Unit> = { error("baja no configurada") }
    /** Por defecto hace lo que el repositorio real: guarda la marca local y tiene éxito. */
    var alAceptarConsentimiento: suspend () -> Result<Unit> = {
        consentimientoAceptadoFlow.value = true
        Result.success(Unit)
    }

    var sincronizacionesSolicitadas = 0
        private set

    fun ponerAlumnos(lista: List<Alumno>) {
        alumnos.value = lista
    }

    fun ponerConsentimientoAceptado(aceptado: Boolean) {
        consentimientoAceptadoFlow.value = aceptado
    }

    override fun alumnos(): Flow<List<Alumno>> = alumnos

    override fun alumno(id: String): Flow<Alumno?> = alumnos.map { lista -> lista.find { it.id == id } }

    override suspend fun sincronizar(): Result<Unit> {
        sincronizacionesSolicitadas++
        return alSincronizar()
    }

    override suspend fun altaEInvitacion(nombre: String, email: String, restriccionesSalud: String?): Result<AltaAlumnoResult> =
        alAlta(nombre, email, restriccionesSalud)

    override suspend fun editar(id: String, restriccionesSalud: String?): Result<Alumno> =
        alEditar(id, restriccionesSalud)

    override suspend fun pausar(id: String): Result<Alumno> = alPausar(id)

    override suspend fun reactivar(id: String): Result<Alumno> = alReactivar(id)

    override suspend fun baja(id: String): Result<Unit> = alBaja(id)

    override suspend fun aceptarConsentimiento(): Result<Unit> = alAceptarConsentimiento()

    override fun consentimientoAceptado(): Flow<Boolean> = consentimientoAceptadoFlow
}

fun alumnoActivo(
    id: String = "1",
    nombre: String = "Tomás Medina",
    email: String = "tomas@mail.com",
    restriccionesSalud: String? = null,
) = Alumno(
    id = id,
    nombre = nombre,
    email = email,
    estado = EstadoAlumno.ACTIVO,
    restriccionesSalud = restriccionesSalud,
    consentimientoEn = null,
    creadoEn = Instant.parse("2026-01-01T00:00:00Z"),
)
