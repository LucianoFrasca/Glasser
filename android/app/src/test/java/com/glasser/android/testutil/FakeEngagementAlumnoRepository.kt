package com.glasser.android.testutil

import com.glasser.android.feature.engagement.domain.DescargaDeResumen
import com.glasser.android.feature.engagement.domain.EngagementAlumnoRepository
import com.glasser.android.feature.engagement.domain.Racha
import com.glasser.android.feature.engagement.domain.ResumenSemanal
import com.glasser.android.feature.engagement.domain.lunesDe
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** [EngagementAlumnoRepository] en memoria: Room son [racha] y [resumenes]; la red, las lambdas `alRefrescar*`. */
class FakeEngagementAlumnoRepository : EngagementAlumnoRepository {

    val racha = MutableStateFlow<Racha?>(null)
    private val resumenes = MutableStateFlow<Map<LocalDate, ResumenSemanal>>(emptyMap())

    var alRefrescarRacha: suspend () -> Result<Unit> = { Result.success(Unit) }
    var alInformarZona: suspend () -> Result<Unit> = { Result.success(Unit) }
    var alRefrescarResumen: suspend (LocalDate?) -> Result<DescargaDeResumen> = { semana ->
        Result.success(DescargaDeResumen.Disponible(lunesDe(semana ?: LocalDate.now())))
    }

    var refrescosDeRacha = 0
        private set
    var zonasInformadas = 0
        private set
    val semanasPedidas = mutableListOf<LocalDate?>()

    fun ponerResumen(resumen: ResumenSemanal) = resumenes.value.let { resumenes.value = it + (resumen.semanaInicio to resumen) }

    override fun observarRacha(): Flow<Racha?> = racha

    override suspend fun refrescarRacha(): Result<Unit> {
        refrescosDeRacha++
        return alRefrescarRacha()
    }

    override suspend fun informarZonaHoraria(): Result<Unit> {
        zonasInformadas++
        return alInformarZona()
    }

    override fun observarResumen(semana: LocalDate): Flow<ResumenSemanal?> = resumenes.map { it[lunesDe(semana)] }

    override suspend fun refrescarResumen(semana: LocalDate?): Result<DescargaDeResumen> {
        semanasPedidas += semana
        return alRefrescarResumen(semana)
    }
}

fun rachaDePrueba(
    actual: Int = 5,
    maxima: Int = 12,
    ultimaActividad: LocalDate? = LocalDate.of(2026, 11, 2),
    enRiesgoHoy: Boolean = false,
    diasActivosEstaSemana: Int = 4,
    actualizadaEn: Instant = Instant.parse("2026-11-03T09:00:00Z"),
) = Racha(actual, maxima, ultimaActividad, enRiesgoHoy, diasActivosEstaSemana, actualizadaEn)

fun resumenDePrueba(
    semanaInicio: LocalDate = LocalDate.of(2026, 10, 26),
    entrenamientos: Int = 4,
    comidasRegistradas: Int = 17,
    comidasAsignadas: Int = 21,
    adherenciaCentesimas: Long? = 81,
    variacionPesoCentesimasKg: Long? = -80,
) = ResumenSemanal(
    alumnoId = "alumno-1",
    semanaInicio = semanaInicio,
    semanaFin = semanaInicio.plusDays(6),
    entrenamientos = entrenamientos,
    series = 18,
    volumenCentesimasKg = 1_245_000,
    comidasRegistradas = comidasRegistradas,
    comidasAsignadas = comidasAsignadas,
    adherenciaCentesimas = adherenciaCentesimas,
    rachaAlCierre = 5,
    variacionPesoCentesimasKg = variacionPesoCentesimasKg,
    calculadoEn = Instant.parse("2026-11-02T11:14:00Z"),
    actualizadoEn = Instant.parse("2026-11-02T11:15:00Z"),
)
