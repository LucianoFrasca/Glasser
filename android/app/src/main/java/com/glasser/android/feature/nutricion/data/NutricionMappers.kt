package com.glasser.android.feature.nutricion.data

import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.AlimentoPlanificado
import com.glasser.android.feature.nutricion.domain.AlimentoRegistrado
import com.glasser.android.feature.nutricion.domain.CalculoDeMacros
import com.glasser.android.feature.nutricion.domain.ComidaPlanificada
import com.glasser.android.feature.nutricion.domain.ConsumoConPorcion
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.DiaDelPlan
import com.glasser.android.feature.nutricion.domain.EstadoDeEnvioDeRegistro
import com.glasser.android.feature.nutricion.domain.FuenteDeAlimento
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.ModalidadDeComida
import com.glasser.android.feature.nutricion.domain.PlanDelDia
import com.glasser.android.feature.nutricion.domain.Porcion
import com.glasser.android.feature.nutricion.domain.RegistroDeComida
import com.glasser.android.feature.nutricion.domain.consumidoDe
import com.glasser.android.feature.nutricion.domain.macrosDelConsumo
import com.glasser.android.feature.nutricion.domain.macrosDeLaPorcion
import com.glasser.android.feature.rutinas.data.normalizarBusqueda
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.SerializationException

/*
 * Conversiones entre DTO de red, entidad de Room y modelo de dominio de la nutrición. Ninguna reutiliza
 * una representación para otra.
 */

// ---- Plan: red → Room ----

/**
 * La respuesta del plan como filas de [alumnoId] (el de la sesión, nunca uno de la respuesta). El orden de
 * comidas y alimentos es el de las listas. Falla con [SerializationException] si un día de la semana no se
 * reconoce o se repite, y con `DateTimeParseException` si la fecha no es ISO-8601.
 */
fun PlanAlimentacionDto.toEntidades(alumnoId: String): PlanAlimentacionEntidades {
    val diasSemana = dias.map { diaDeLaSemana(it.diaSemana) }
    if (diasSemana.toSet().size != diasSemana.size) throw SerializationException("Día de la semana repetido en el plan")
    return PlanAlimentacionEntidades(
        plan = PlanAlimentacionEntity(
            alumnoId = alumnoId,
            versionId = versionId,
            numero = version,
            fechaInicioMillis = Instant.parse(fechaInicio).toEpochMilli(),
        ),
        dias = dias.map { dia ->
            DiaPlanEntity(
                id = dia.id,
                alumnoId = alumnoId,
                diaSemana = diaDeLaSemana(dia.diaSemana).name,
                kcalCentesimas = dia.totales.kcal,
                proteinasCentesimas = dia.totales.proteinas,
                carbohidratosCentesimas = dia.totales.carbohidratos,
                grasasCentesimas = dia.totales.grasas,
            )
        },
        comidas = dias.flatMap { dia ->
            dia.comidas.mapIndexed { orden, comida -> ComidaPlanificadaEntity(comida.id, dia.id, alumnoId, comida.nombre, orden) }
        },
        alimentos = dias.flatMap { dia ->
            dia.comidas.flatMap { comida ->
                comida.alimentos.mapIndexed { orden, alimento -> alimento.toEntity(comida.id, alumnoId, orden) }
            }
        },
    )
}

private fun AlimentoPlanificadoDto.toEntity(comidaId: String, alumnoId: String, orden: Int) = AlimentoPlanificadoEntity(
    id = id,
    comidaId = comidaId,
    alumnoId = alumnoId,
    orden = orden,
    alimentoId = alimentoId,
    nombre = nombre,
    marca = marca,
    porcionId = porcionId,
    porcionDescripcion = porcionDescripcion,
    porcionGramosCentesimas = porcionGramos,
    cantidadCentesimas = cantidad,
    kcalCentesimas = macros.kcal,
    proteinasCentesimas = macros.proteinas,
    carbohidratosCentesimas = macros.carbohidratos,
    grasasCentesimas = macros.grasas,
    porcionKcalCentesimas = macrosPorcion?.kcal,
    porcionProteinasCentesimas = macrosPorcion?.proteinas,
    porcionCarbohidratosCentesimas = macrosPorcion?.carbohidratos,
    porcionGrasasCentesimas = macrosPorcion?.grasas,
)

/** Los macros de una porción entera si están los cuatro (D-106); si falta alguno, ninguno. */
private fun macrosDePorcion(kcal: Long?, proteinas: Long?, carbohidratos: Long?, grasas: Long?): Macros? =
    if (kcal == null || proteinas == null || carbohidratos == null || grasas == null) {
        null
    } else {
        Macros(kcal, proteinas, carbohidratos, grasas)
    }

internal fun diaDeLaSemana(texto: String): DiaDeLaSemana =
    DiaDeLaSemana.entries.firstOrNull { it.name == texto } ?: throw SerializationException("Día de la semana desconocido")

// ---- Plan: Room → dominio ----

/** Lo que el plan asigna a [diaSemana]: [PlanDelDia.dia] es `null` si la versión no incluye ese día. */
fun PlanConDiasFila.toPlanDelDia(diaSemana: DiaDeLaSemana): PlanDelDia = PlanDelDia(
    versionId = plan.versionId,
    version = plan.numero,
    diaSemana = diaSemana,
    dia = dias.firstOrNull { it.dia.diaSemana == diaSemana.name }?.toDomain(),
)

fun DiaConComidasFila.toDomain(): DiaDelPlan = DiaDelPlan(
    id = dia.id,
    diaSemana = DiaDeLaSemana.valueOf(dia.diaSemana),
    totales = Macros(dia.kcalCentesimas, dia.proteinasCentesimas, dia.carbohidratosCentesimas, dia.grasasCentesimas),
    comidas = comidas.sortedBy { it.comida.orden }.map { fila ->
        ComidaPlanificada(
            id = fila.comida.id,
            nombre = fila.comida.nombre,
            orden = fila.comida.orden,
            alimentos = fila.alimentos.sortedBy { it.orden }.map { it.toDomain() },
        )
    },
)

fun AlimentoPlanificadoEntity.toDomain(): AlimentoPlanificado = AlimentoPlanificado(
    id = id,
    alimentoId = alimentoId,
    nombre = nombre,
    marca = marca,
    porcionId = porcionId,
    porcionDescripcion = porcionDescripcion,
    porcionGramosCentesimas = porcionGramosCentesimas,
    cantidadCentesimas = cantidadCentesimas,
    macros = Macros(kcalCentesimas, proteinasCentesimas, carbohidratosCentesimas, grasasCentesimas),
    macrosPorcion = macrosDePorcion(
        porcionKcalCentesimas,
        porcionProteinasCentesimas,
        porcionCarbohidratosCentesimas,
        porcionGrasasCentesimas,
    ),
)

// ---- Alimentos ----

/** La única fuente privada del backend; `CURADURIA` y `OPEN_FOOD_FACTS` son globales (D-52). */
internal const val FUENTE_MANUAL = "MANUAL"

/** El alimento como filas de [alumnoId], con el nombre y la marca normalizados para buscar como el backend. */
fun AlimentoDto.toEntidades(alumnoId: String): AlimentoConPorciones = AlimentoConPorciones(
    alimento = AlimentoEntity(
        alumnoId = alumnoId,
        id = id,
        nombre = nombre,
        marca = marca,
        nombreBusqueda = normalizarBusqueda(listOfNotNull(nombre, marca).joinToString(" ")),
        codigoBarras = codigoBarras,
        fuente = fuente,
    ),
    porciones = porciones.mapIndexed { orden, porcion ->
        PorcionAlimentoEntity(
            alumnoId = alumnoId,
            id = porcion.id,
            alimentoId = id,
            orden = orden,
            descripcion = porcion.descripcion,
            gramosCentesimas = porcion.gramos,
            kcalCentesimas = porcion.kcal,
            proteinasCentesimas = porcion.proteinas,
            carbohidratosCentesimas = porcion.carbohidratos,
            grasasCentesimas = porcion.grasas,
            base = porcion.base,
        )
    },
)

fun AlimentoConPorciones.toDomain(): Alimento = Alimento(
    id = alimento.id,
    nombre = alimento.nombre,
    marca = alimento.marca,
    codigoBarras = alimento.codigoBarras,
    fuente = if (alimento.fuente == FUENTE_MANUAL) FuenteDeAlimento.MANUAL else FuenteDeAlimento.GLOBAL,
    porciones = porciones.sortedBy { it.orden }.map { it.toDomain() },
)

fun PorcionAlimentoEntity.macros(): Macros =
    Macros(kcalCentesimas, proteinasCentesimas, carbohidratosCentesimas, grasasCentesimas)

fun PorcionAlimentoEntity.toDomain(): Porcion = Porcion(
    id = id,
    descripcion = descripcion,
    gramosCentesimas = gramosCentesimas,
    macros = macros(),
    base = base,
)

// ---- Registro de comida ----

/** La comida del plan tal como está ahora, para guardarla con el registro (regla 4). */
fun ComidaPlanificadaEntity.toCopia(alimentos: List<AlimentoPlanificadoEntity>): CopiaComida = CopiaComida(
    nombre = nombre,
    orden = orden,
    alimentos = alimentos.sortedBy { it.orden }.map {
        CopiaAlimentoPlanificado(
            id = it.id,
            alimentoId = it.alimentoId,
            nombre = it.nombre,
            marca = it.marca,
            porcionId = it.porcionId,
            porcionDescripcion = it.porcionDescripcion,
            porcionGramosCentesimas = it.porcionGramosCentesimas,
            cantidadCentesimas = it.cantidadCentesimas,
            kcalCentesimas = it.kcalCentesimas,
            proteinasCentesimas = it.proteinasCentesimas,
            carbohidratosCentesimas = it.carbohidratosCentesimas,
            grasasCentesimas = it.grasasCentesimas,
            porcionKcalCentesimas = it.porcionKcalCentesimas,
            porcionProteinasCentesimas = it.porcionProteinasCentesimas,
            porcionCarbohidratosCentesimas = it.porcionCarbohidratosCentesimas,
            porcionGrasasCentesimas = it.porcionGrasasCentesimas,
        )
    },
)

fun CopiaAlimentoPlanificado.toDomain(): AlimentoPlanificado = AlimentoPlanificado(
    id = id,
    alimentoId = alimentoId,
    nombre = nombre,
    marca = marca,
    porcionId = porcionId,
    porcionDescripcion = porcionDescripcion,
    porcionGramosCentesimas = porcionGramosCentesimas,
    cantidadCentesimas = cantidadCentesimas,
    macros = Macros(kcalCentesimas, proteinasCentesimas, carbohidratosCentesimas, grasasCentesimas),
    macrosPorcion = macrosDePorcion(
        porcionKcalCentesimas,
        porcionProteinasCentesimas,
        porcionCarbohidratosCentesimas,
        porcionGrasasCentesimas,
    ),
)

/**
 * El registro con su asignado (la copia de la comida) y su consumido calculado ([consumidoDe]).
 * [consumidos] son sus alimentos consumidos y [porciones], las porciones guardadas por id. Los macros de
 * cada porción salen de [macrosDeLaPorcion]: la guardada o, si no está, la de la copia de la comida.
 */
fun RegistroConEnvioFila.toDomain(
    consumidos: List<AlimentoConsumidoEntity>,
    porciones: Map<String, PorcionAlimentoEntity>,
    nombres: Map<String, String> = emptyMap(),
): RegistroDeComida {
    val modalidad = ModalidadDeComida.valueOf(registro.modalidad)
    val planificados = registro.copiaComida.alimentos.map { it.toDomain() }
    val consumos = consumidos.sortedBy { it.orden }.map { consumido ->
        val guardada = porciones[consumido.porcionId]?.takeIf { it.alimentoId == consumido.alimentoId }?.macros()
        ConsumoConPorcion(
            alimentoId = consumido.alimentoId,
            porcionId = consumido.porcionId,
            cantidadCentesimas = consumido.cantidadCentesimas,
            macrosDeLaPorcion = macrosDeLaPorcion(consumido.alimentoId, consumido.porcionId, planificados, guardada),
        )
    }
    return RegistroDeComida(
        id = registro.id,
        comidaPlanificadaId = registro.comidaPlanificadaId,
        versionId = registro.versionId,
        comidaNombre = registro.copiaComida.nombre,
        fecha = LocalDate.parse(registro.fecha),
        modalidad = modalidad,
        descripcion = registro.descripcion,
        asignado = CalculoDeMacros.sumar(planificados.map { it.macros }),
        consumido = consumidoDe(modalidad, planificados, consumos),
        envio = when (estadoEnvio) {
            null -> EstadoDeEnvioDeRegistro.ENVIADO
            EstadoOutbox.ERROR -> EstadoDeEnvioDeRegistro.RECHAZADO
            else -> EstadoDeEnvioDeRegistro.PENDIENTE
        },
        creadoEn = Instant.ofEpochMilli(registro.creadoEnMillis),
        alimentos = if (modalidad == ModalidadDeComida.LIBRE || modalidad == ModalidadDeComida.PLAN_COMPLETO) {
            emptyList()
        } else {
            alimentosRegistrados(consumidos.sortedBy { it.orden }, consumos, planificados, porciones, nombres)
        },
    )
}

/**
 * Los alimentos de un EDITADO o REEMPLAZADO para el detalle. El nombre sale de los alimentos guardados [nombres] o,
 * si no está, de la copia de la comida; sin ninguno de los dos el alimento no se lista (el total ya lo incluye).
 */
private fun alimentosRegistrados(
    consumidos: List<AlimentoConsumidoEntity>,
    consumos: List<ConsumoConPorcion>,
    planificados: List<AlimentoPlanificado>,
    porciones: Map<String, PorcionAlimentoEntity>,
    nombres: Map<String, String>,
): List<AlimentoRegistrado> = consumidos.zip(consumos).mapNotNull { (consumido, consumo) ->
    val delPlan = planificados.firstOrNull { it.alimentoId == consumido.alimentoId }
    val nombre = nombres[consumido.alimentoId] ?: delPlan?.nombre ?: return@mapNotNull null
    val porcion = porciones[consumido.porcionId]?.takeIf { it.alimentoId == consumido.alimentoId }
    val delPlanConLaPorcion = delPlan?.takeIf { it.porcionId == consumido.porcionId }
    AlimentoRegistrado(
        nombre = nombre,
        porcionDescripcion = porcion?.descripcion ?: delPlanConLaPorcion?.porcionDescripcion,
        porcionGramosCentesimas = porcion?.gramosCentesimas ?: delPlanConLaPorcion?.porcionGramosCentesimas,
        cantidadCentesimas = consumido.cantidadCentesimas,
        macros = macrosDelConsumo(planificados, consumo),
    )
}
