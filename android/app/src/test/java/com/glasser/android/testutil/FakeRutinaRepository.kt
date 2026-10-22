package com.glasser.android.testutil

import com.glasser.android.feature.rutinas.domain.BorradorRutina
import com.glasser.android.feature.rutinas.domain.DiaDeRutina
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.EjercicioDeRutina
import com.glasser.android.feature.rutinas.domain.Rutina
import com.glasser.android.feature.rutinas.domain.RutinaRepository
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * [RutinaRepository] en memoria para tests de ViewModels. [cargar] y [guardar] se configuran con
 * [alCargar] y [alGuardar]; por defecto cargar tiene éxito y guardar devuelve la versión siguiente.
 */
class FakeRutinaRepository : RutinaRepository {

    private val vigente = MutableStateFlow<Rutina?>(null)

    var alCargar: suspend (String) -> Result<Unit> = { Result.success(Unit) }
    var alGuardar: suspend (String, BorradorRutina) -> Result<Rutina> =
        { _, _ -> Result.success(rutinaDePrueba(version = (vigente.value?.version ?: 0) + 1)) }

    /** Alumnos para los que se llamó a [cargar], en orden. */
    val cargas = mutableListOf<String>()

    /** Borradores recibidos por [guardar], en orden. */
    val guardados = mutableListOf<BorradorRutina>()

    fun ponerRutina(rutina: Rutina?) {
        vigente.value = rutina
    }

    override fun rutinaVigente(alumnoId: String): Flow<Rutina?> = vigente

    override suspend fun cargar(alumnoId: String): Result<Unit> {
        cargas += alumnoId
        return alCargar(alumnoId)
    }

    override suspend fun guardar(alumnoId: String, borrador: BorradorRutina): Result<Rutina> {
        guardados += borrador
        return alGuardar(alumnoId, borrador)
    }
}

/** Una rutina vigente con los [dias] dados (nombre y ejercicios), con los parámetros por defecto. */
fun rutinaDePrueba(
    version: Int = 1,
    dias: List<Pair<String, List<Ejercicio>>> = listOf("Día 1" to listOf(PRESS_BANCA)),
) = Rutina(
    version = version,
    fechaInicio = Instant.parse("2026-10-12T15:00:00Z"),
    dias = dias.mapIndexed { i, (nombre, ejercicios) ->
        DiaDeRutina(
            id = "d$i",
            nombre = nombre,
            ejercicios = ejercicios.mapIndexed { j, ejercicio ->
                EjercicioDeRutina(
                    id = "d$i-e$j",
                    ejercicioId = ejercicio.id,
                    nombre = ejercicio.nombre,
                    grupoMuscular = ejercicio.grupoMuscular.nombre,
                    series = 3,
                    repeticionesMin = 10,
                    repeticionesMax = 10,
                    descansoSegundos = 90,
                    cargaSugeridaKg = null,
                    pideRir = false,
                    nota = null,
                )
            },
        )
    },
)
