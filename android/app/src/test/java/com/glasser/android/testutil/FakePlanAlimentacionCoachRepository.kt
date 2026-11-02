package com.glasser.android.testutil

import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.BorradorPlan
import com.glasser.android.feature.nutricion.domain.DiaBorrador
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.FuenteDeAlimento
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.PaginaDeAlimentos
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionCoach
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionCoachRepository
import com.glasser.android.feature.nutricion.domain.Porcion
import java.time.Instant

/**
 * [PlanAlimentacionCoachRepository] en memoria. Cada test define qué responde cada llamada ([alVigente], [alGuardar],
 * [alBuscar]) y después mira lo que se pidió ([guardados], [busquedas], [cantidadDeVigentes]).
 */
class FakePlanAlimentacionCoachRepository : PlanAlimentacionCoachRepository {

    var alVigente: suspend (String) -> Result<PlanAlimentacionCoach?> = { Result.success(null) }
    var alGuardar: suspend (String, BorradorPlan) -> Result<PlanAlimentacionCoach> =
        { _, borrador -> Result.success(planDePrueba(version = 1, dias = borrador.dias)) }
    var alBuscar: suspend (String, Int) -> Result<PaginaDeAlimentos> =
        { _, pagina -> Result.success(PaginaDeAlimentos(emptyList(), pagina, hayMas = false)) }

    var cantidadDeVigentes = 0
        private set
    val guardados = mutableListOf<BorradorPlan>()
    val busquedas = mutableListOf<Pair<String, Int>>()

    override suspend fun vigente(alumnoId: String): Result<PlanAlimentacionCoach?> {
        cantidadDeVigentes++
        return alVigente(alumnoId)
    }

    override suspend fun guardar(alumnoId: String, borrador: BorradorPlan): Result<PlanAlimentacionCoach> {
        guardados += borrador
        return alGuardar(alumnoId, borrador)
    }

    override suspend fun buscarAlimentos(texto: String, pagina: Int): Result<PaginaDeAlimentos> {
        busquedas += texto to pagina
        return alBuscar(texto, pagina)
    }
}

/** Un alimento con la porción "Pote 200 g" (100 kcal, P 10, C 15, G 0) y la de "100 g", como el yogur de la spec 0.5. */
fun yogurDePrueba(id: String = "a-yogur", nombre: String = "Yogur natural") = Alimento(
    id = id,
    nombre = nombre,
    marca = null,
    codigoBarras = null,
    fuente = FuenteDeAlimento.GLOBAL,
    porciones = listOf(
        Porcion("p-pote-$id", "Pote 200 g", 20_000, Macros(10_000, 1_000, 1_500, 0), base = true),
        Porcion("p-100-$id", "100 g", 10_000, Macros(5_000, 500, 750, 0), base = false),
    ),
)

/** Una versión del plan con los [dias] dados, como la devolvería el servidor. */
fun planDePrueba(version: Int = 3, dias: List<DiaBorrador> = emptyList()) = PlanAlimentacionCoach(
    versionId = "v-$version",
    version = version,
    fechaInicio = Instant.parse("2026-10-12T15:00:00Z"),
    dias = dias,
)

/** Un plan con el [dia] de una comida "Desayuno" que tiene el [alimento] (1 porción de la primera porción). */
fun planConUnDesayuno(dia: DiaDeLaSemana = DiaDeLaSemana.LUNES, alimento: Alimento = yogurDePrueba(), version: Int = 3): PlanAlimentacionCoach {
    val borrador = BorradorPlan().agregarDia(dia).agregarComida(dia, "Desayuno")
    val comida = borrador.dia(dia)!!.comidas.single().clave
    val conAlimento = borrador.agregarAlimento(dia, comida, alimento, alimento.porciones.first(), 100)
    return planDePrueba(version = version, dias = conAlimento.dias)
}
