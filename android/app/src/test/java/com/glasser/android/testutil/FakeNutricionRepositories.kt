package com.glasser.android.testutil

import com.glasser.android.feature.nutricion.domain.AlimentoPlanificado
import com.glasser.android.feature.nutricion.domain.CalculoDeMacros
import com.glasser.android.feature.nutricion.domain.ComidaPlanificada
import com.glasser.android.feature.nutricion.domain.ComparativoDelDia
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.DiaDelPlan
import com.glasser.android.feature.nutricion.domain.EstadoDeEnvioDeRegistro
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.ModalidadDeComida
import com.glasser.android.feature.nutricion.domain.NuevoAlimentoConsumido
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionAlumnoRepository
import com.glasser.android.feature.nutricion.domain.PlanDelDia
import com.glasser.android.feature.nutricion.domain.RegistroComidaRepository
import com.glasser.android.feature.nutricion.domain.RegistroDeComida
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** El plan de alimentación en memoria: el que se pone, por día, y lo que responde [sincronizar]. */
class FakePlanAlimentacionAlumnoRepository : PlanAlimentacionAlumnoRepository {

    private val planes = MutableStateFlow<Map<DiaDeLaSemana, PlanDelDia>>(emptyMap())

    var alSincronizar: suspend () -> Result<Unit> = { Result.success(Unit) }
    var sincronizacionesSolicitadas = 0
        private set

    fun ponerPlan(plan: PlanDelDia) {
        planes.value = planes.value + (plan.diaSemana to plan)
    }

    override fun observarDia(diaSemana: DiaDeLaSemana): Flow<PlanDelDia?> = planes.map { it[diaSemana] }

    override suspend fun sincronizar(): Result<Unit> {
        sincronizacionesSolicitadas++
        return alSincronizar()
    }
}

/** Una llamada a [FakeRegistroComidaRepository.registrar], para afirmar qué se registró. */
data class LlamadaARegistrar(
    val comidaPlanificadaId: String,
    val fecha: LocalDate,
    val modalidad: ModalidadDeComida,
    val alimentos: List<NuevoAlimentoConsumido>?,
    val descripcion: String?,
)

/** Los registros de comida en memoria. Lo que se registra no se agrega solo: los tests ponen [registros]. */
class FakeRegistroComidaRepository : RegistroComidaRepository {

    val registros = MutableStateFlow<List<RegistroDeComida>>(emptyList())
    val comparativo = MutableStateFlow(ComparativoDelDia(asignado = null, consumido = Macros.CERO, comidasRegistradas = 0, comidasLibres = 0))
    val rechazadas = MutableStateFlow(0)

    val llamadas = mutableListOf<LlamadaARegistrar>()
    val deshechos = mutableListOf<String>()

    var alRegistrar: suspend () -> Result<String> = { Result.success("registro-1") }
    var alDeshacer: suspend () -> Result<Unit> = { Result.success(Unit) }

    override suspend fun registrar(
        comidaPlanificadaId: String,
        fecha: LocalDate,
        modalidad: ModalidadDeComida,
        alimentos: List<NuevoAlimentoConsumido>?,
        descripcion: String?,
    ): Result<String> {
        llamadas += LlamadaARegistrar(comidaPlanificadaId, fecha, modalidad, alimentos, descripcion)
        return alRegistrar()
    }

    override suspend fun deshacer(id: String): Result<Unit> {
        deshechos += id
        return alDeshacer()
    }

    override fun observarRegistros(fecha: LocalDate): Flow<List<RegistroDeComida>> = registros.map { lista -> lista.filter { it.fecha == fecha } }

    override fun observarComparativo(fecha: LocalDate): Flow<ComparativoDelDia> = comparativo

    override fun observarRechazadas(): Flow<Int> = rechazadas
}

/** Macros de una porción de 100 g de pechuga de pollo, los que usan los tests. */
val MACROS_POR_100_G = Macros(kcalCentesimas = 16_500, proteinasCentesimas = 3_100, carbohidratosCentesimas = 0, grasasCentesimas = 360)

/**
 * Un alimento planificado de una porción de 100 g. [cantidadCentesimas] son centésimas de porción: 150 es 1,5
 * porciones, o sea 150 g.
 */
fun alimentoPlanificadoDePrueba(
    id: String,
    nombre: String = "Pechuga de pollo",
    cantidadCentesimas: Long = 150,
    porcionDescripcion: String = "100 g",
    porcionGramosCentesimas: Long = 10_000,
    macrosPorcion: Macros? = MACROS_POR_100_G,
) = AlimentoPlanificado(
    id = id,
    alimentoId = "alimento-$id",
    nombre = nombre,
    marca = null,
    porcionId = "porcion-$id",
    porcionDescripcion = porcionDescripcion,
    porcionGramosCentesimas = porcionGramosCentesimas,
    cantidadCentesimas = cantidadCentesimas,
    macros = CalculoDeMacros.macrosDe(MACROS_POR_100_G, cantidadCentesimas),
    macrosPorcion = macrosPorcion,
)

fun comidaPlanificadaDePrueba(
    id: String,
    nombre: String = "Almuerzo",
    orden: Int = 0,
    alimentos: List<AlimentoPlanificado> = listOf(alimentoPlanificadoDePrueba("$id-a1"), alimentoPlanificadoDePrueba("$id-a2", "Arroz integral", 120)),
) = ComidaPlanificada(id = id, nombre = nombre, orden = orden, alimentos = alimentos)

/** El plan de [dia] con [comidas]. Los totales del día son la suma de lo asignado a cada comida. */
fun planDelDiaDePrueba(dia: DiaDeLaSemana, comidas: List<ComidaPlanificada>, versionId: String = "v-1") = PlanDelDia(
    versionId = versionId,
    version = 1,
    diaSemana = dia,
    dia = DiaDelPlan(
        id = "dia-${dia.name}",
        diaSemana = dia,
        totales = CalculoDeMacros.sumar(comidas.map { it.asignado }),
        comidas = comidas,
    ),
)

fun registroDeComidaDePrueba(
    id: String,
    comida: ComidaPlanificada,
    fecha: LocalDate,
    modalidad: ModalidadDeComida = ModalidadDeComida.PLAN_COMPLETO,
    envio: EstadoDeEnvioDeRegistro = EstadoDeEnvioDeRegistro.ENVIADO,
    creadoEn: Instant = Instant.parse("2026-10-29T12:00:00Z"),
    versionId: String = "v-1",
) = RegistroDeComida(
    id = id,
    comidaPlanificadaId = comida.id,
    versionId = versionId,
    comidaNombre = comida.nombre,
    fecha = fecha,
    modalidad = modalidad,
    descripcion = if (modalidad == ModalidadDeComida.LIBRE) "Empanadas" else null,
    asignado = comida.asignado,
    consumido = if (modalidad == ModalidadDeComida.LIBRE) null else comida.asignado,
    envio = envio,
    creadoEn = creadoEn,
)
