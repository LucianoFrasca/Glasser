package com.glasser.android.testutil

import com.glasser.android.feature.engagement.domain.Alerta
import com.glasser.android.feature.engagement.domain.AlertasDeAlumno
import com.glasser.android.feature.engagement.domain.AlumnoEnTablero
import com.glasser.android.feature.engagement.domain.DescargaDeResumen
import com.glasser.android.feature.engagement.domain.EngagementCoachRepository
import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import com.glasser.android.feature.engagement.domain.EstadoDeAlerta
import com.glasser.android.feature.engagement.domain.ResumenSemanal
import com.glasser.android.feature.engagement.domain.Tablero
import com.glasser.android.feature.engagement.domain.TipoDeAlerta
import com.glasser.android.feature.engagement.domain.lunesDe
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * [EngagementCoachRepository] en memoria: Room son [tablero], [alertas] y [resumenes]; la red, las lambdas `alRefrescar*` y
 * [alMarcarVista] (por defecto marca la alerta en [alertas], como hace el repositorio real al responder bien).
 */
class FakeEngagementCoachRepository : EngagementCoachRepository {

    val tablero = MutableStateFlow<Tablero?>(null)
    val alertas = MutableStateFlow<Map<String, AlertasDeAlumno>>(emptyMap())
    private val resumenes = MutableStateFlow<Map<Pair<String, LocalDate>, ResumenSemanal>>(emptyMap())

    var alRefrescarTablero: suspend () -> Result<Unit> = { Result.success(Unit) }
    var alRefrescarAlertas: suspend (String) -> Result<Unit> = { Result.success(Unit) }
    var alMarcarVista: suspend (String, String) -> Result<Alerta> = { alumnoId, alertaId -> marcarEnRoom(alumnoId, alertaId) }
    var alRefrescarResumen: suspend (String, LocalDate?) -> Result<DescargaDeResumen> = { _, semana ->
        Result.success(DescargaDeResumen.Disponible(lunesDe(semana ?: LocalDate.now())))
    }

    var refrescosDeTablero = 0
        private set
    val alertasPedidas = mutableListOf<String>()
    val alertasMarcadas = mutableListOf<Pair<String, String>>()
    val semanasPedidas = mutableListOf<Pair<String, LocalDate?>>()

    fun ponerAlertas(alumnoId: String, lista: List<Alerta>) {
        alertas.value = alertas.value + (alumnoId to AlertasDeAlumno(lista, Instant.parse("2026-11-03T12:00:00Z")))
    }

    fun ponerResumen(alumnoId: String, resumen: ResumenSemanal) {
        resumenes.value = resumenes.value + ((alumnoId to resumen.semanaInicio) to resumen)
    }

    override fun observarTablero(): Flow<Tablero?> = tablero

    override suspend fun refrescarTablero(): Result<Unit> {
        refrescosDeTablero++
        return alRefrescarTablero()
    }

    override fun observarAlertas(alumnoId: String): Flow<AlertasDeAlumno?> = alertas.map { it[alumnoId] }

    override suspend fun refrescarAlertas(alumnoId: String): Result<Unit> {
        alertasPedidas += alumnoId
        return alRefrescarAlertas(alumnoId)
    }

    override suspend fun marcarVista(alumnoId: String, alertaId: String): Result<Alerta> {
        alertasMarcadas += alumnoId to alertaId
        return alMarcarVista(alumnoId, alertaId)
    }

    override fun observarResumen(alumnoId: String, semana: LocalDate): Flow<ResumenSemanal?> =
        resumenes.map { it[alumnoId to lunesDe(semana)] }

    override suspend fun refrescarResumen(alumnoId: String, semana: LocalDate?): Result<DescargaDeResumen> {
        semanasPedidas += alumnoId to semana
        return alRefrescarResumen(alumnoId, semana)
    }

    private fun marcarEnRoom(alumnoId: String, alertaId: String): Result<Alerta> {
        val actuales = alertas.value[alumnoId] ?: return Result.failure(ErrorDeEngagement.NoEncontrado())
        val alerta = actuales.alertas.firstOrNull { it.id == alertaId } ?: return Result.failure(ErrorDeEngagement.NoEncontrado())
        val vista = alerta.copy(estado = EstadoDeAlerta.VISTA, vistaEn = Instant.parse("2026-11-03T13:00:00Z"))
        alertas.value = alertas.value + (alumnoId to actuales.copy(alertas = actuales.alertas.map { if (it.id == alertaId) vista else it }))
        return Result.success(vista)
    }
}

fun alertaDePrueba(
    id: String = "alerta-1",
    alumnoId: String = "alumno-1",
    tipo: TipoDeAlerta = TipoDeAlerta.INACTIVIDAD,
    estado: EstadoDeAlerta = EstadoDeAlerta.ABIERTA,
    semanaInicio: LocalDate = LocalDate.of(2026, 11, 2),
    valor: Int? = 5,
) = Alerta(
    id = id,
    alumnoId = alumnoId,
    tipo = tipo,
    estado = estado,
    semanaInicio = semanaInicio,
    creadaEn = Instant.parse("2026-11-03T12:00:00Z"),
    vistaEn = if (estado == EstadoDeAlerta.VISTA) Instant.parse("2026-11-03T13:00:00Z") else null,
    valor = valor,
)

fun alumnoEnTableroDePrueba(
    alumnoId: String = "alumno-1",
    nombre: String = "Julia Pérez",
    entrenamientosSemana: Int = 3,
    adherenciaCentesimas: Long? = 85,
    rachaActual: Int = 5,
    ultimaActividad: LocalDate? = LocalDate.of(2026, 11, 3),
    inactivo: Boolean = false,
    alertasAbiertas: List<Alerta> = emptyList(),
) = AlumnoEnTablero(
    alumnoId = alumnoId,
    nombre = nombre,
    entrenamientosSemana = entrenamientosSemana,
    adherenciaCentesimas = adherenciaCentesimas,
    rachaActual = rachaActual,
    ultimaActividad = ultimaActividad,
    inactivo = inactivo,
    alertasAbiertas = alertasAbiertas,
)

fun tableroDePrueba(vararg alumnos: AlumnoEnTablero) =
    Tablero(alumnos = alumnos.toList(), actualizadoEn = Instant.parse("2026-11-03T11:00:00Z"))
