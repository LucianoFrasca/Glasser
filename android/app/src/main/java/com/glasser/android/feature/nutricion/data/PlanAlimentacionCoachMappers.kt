package com.glasser.android.feature.nutricion.data

import com.glasser.android.core.network.ApiErrorDto
import com.glasser.android.core.network.DetalleCampoDto
import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.AlimentoBorrador
import com.glasser.android.feature.nutricion.domain.BorradorPlan
import com.glasser.android.feature.nutricion.domain.ComidaBorrador
import com.glasser.android.feature.nutricion.domain.DetalleDeValidacionPlan
import com.glasser.android.feature.nutricion.domain.DiaBorrador
import com.glasser.android.feature.nutricion.domain.ErrorDePlanCoach
import com.glasser.android.feature.nutricion.domain.FuenteDeAlimento
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.PlanAlimentacionCoach
import com.glasser.android.feature.nutricion.domain.Porcion
import java.time.Instant
import kotlinx.serialization.SerializationException

/*
 * Conversiones del plan de alimentación del coach (parte 14) entre DTO de red y modelo de dominio, y traducción
 * de sus errores HTTP. No hay entidades de Room: el constructor es en línea (spec 0.2).
 */

// ---- Plan: red → dominio ----

/**
 * La versión como la edita el coach: días de lunes a domingo y claves locales nuevas, en orden desde 1. Falla
 * con [SerializationException] si un día de la semana no se reconoce o se repite, si un macro es negativo o si
 * a un alimento le faltan los macros de la porción (D-106: sin ellos no se pueden recalcular los totales), y con
 * `DateTimeParseException` si la fecha no es ISO-8601.
 */
internal fun PlanAlimentacionDto.toPlanCoach(): PlanAlimentacionCoach {
    var clave = 1L
    val diasDelPlan = dias.map { dia ->
        DiaBorrador(
            dia = diaDeLaSemana(dia.diaSemana),
            comidas = dia.comidas.map { comida ->
                val claveDeComida = clave++
                ComidaBorrador(claveDeComida, comida.nombre, comida.alimentos.map { it.toBorrador(clave++) })
            },
        )
    }
    if (diasDelPlan.map { it.dia }.toSet().size != diasDelPlan.size) throw SerializationException("Día de la semana repetido en el plan")
    return PlanAlimentacionCoach(
        versionId = versionId,
        version = version,
        fechaInicio = Instant.parse(fechaInicio),
        dias = diasDelPlan.sortedBy { it.dia },
    )
}

private fun AlimentoPlanificadoDto.toBorrador(clave: Long) = AlimentoBorrador(
    clave = clave,
    alimentoId = alimentoId,
    nombre = nombre,
    marca = marca,
    porcionId = porcionId,
    porcionDescripcion = porcionDescripcion,
    porcionGramosCentesimas = porcionGramos,
    macrosPorcion = (macrosPorcion ?: throw SerializationException("Alimento del plan sin los macros de la porción")).toMacros(),
    cantidadCentesimas = cantidad,
)

private fun MacrosDto.toMacros(): Macros = macros(kcal, proteinas, carbohidratos, grasas)

/** [Macros] de valores del backend: uno negativo es una respuesta que no se puede interpretar. */
private fun macros(kcal: Long, proteinas: Long, carbohidratos: Long, grasas: Long): Macros = try {
    Macros(kcal, proteinas, carbohidratos, grasas)
} catch (_: IllegalArgumentException) {
    throw SerializationException("Macros negativos")
}

// ---- Plan: dominio → red ----

/** El borrador como lo pide el backend, en su orden: nombres sin los espacios de las puntas y porciones por id. */
internal fun BorradorPlan.toRequestDto(): GuardarPlanAlimentacionRequestDto = GuardarPlanAlimentacionRequestDto(
    dias = dias.map { dia ->
        DiaPlanRequestDto(
            diaSemana = dia.dia.name,
            comidas = dia.comidas.map { comida ->
                ComidaPlanificadaRequestDto(
                    nombre = comida.nombreLimpio,
                    alimentos = comida.alimentos.map { AlimentoPlanificadoRequestDto(it.alimentoId, it.porcionId, it.cantidadCentesimas) },
                )
            },
        )
    },
)

// ---- Alimentos: red → dominio ----

/** El alimento de la búsqueda del coach, con la porción base primero como la manda el backend. */
internal fun AlimentoDto.toDomain(): Alimento = Alimento(
    id = id,
    nombre = nombre,
    marca = marca,
    codigoBarras = codigoBarras,
    fuente = if (fuente == FUENTE_MANUAL) FuenteDeAlimento.MANUAL else FuenteDeAlimento.GLOBAL,
    porciones = porciones.map { porcion ->
        Porcion(
            id = porcion.id,
            descripcion = porcion.descripcion,
            gramosCentesimas = porcion.gramos,
            macros = macros(porcion.kcal, porcion.proteinas, porcion.carbohidratos, porcion.grasas),
            base = porcion.base,
        )
    },
)

// ---- Errores ----

/** Código del `ApiError` de un `400` con las reglas del plan. */
private const val CODIGO_VALIDACION = "VALIDACION"

/**
 * Traduce una respuesta no exitosa de los endpoints del plan. Se decide por código HTTP; el cuerpo solo se usa en
 * el `400` `VALIDACION` de un guardado, para el mensaje del backend y para ubicar cada detalle en [enviado]. Un
 * `400` de otro código (por ejemplo `JSON_INVALIDO`) o fuera de un guardado es un bug del cliente: [ErrorDePlanCoach.Inesperado].
 */
internal fun errorDePlanCoach(codigoHttp: Int, apiError: ApiErrorDto?, enviado: BorradorPlan?): ErrorDePlanCoach = when (codigoHttp) {
    400 -> if (apiError?.codigo == CODIGO_VALIDACION && enviado != null) {
        ErrorDePlanCoach.Validacion(apiError.mensaje, apiError.detalles.map { it.ubicarEn(enviado) })
    } else {
        ErrorDePlanCoach.Inesperado()
    }
    404 -> ErrorDePlanCoach.AlumnoNoDisponible()
    409 -> ErrorDePlanCoach.ConflictoDeConcurrencia()
    else -> ErrorDePlanCoach.Inesperado()
}

/**
 * Ruta de campo de Spring en el request: `dias[0]`, `dias[0].comidas[1].nombre`,
 * `dias[0].comidas[1].alimentos[2].cantidad`. Se busca como prefijo; `dias` solo no tiene índice y no matchea.
 */
private val RUTA_DE_CAMPO = Regex("""^dias\[(\d+)](?:\.comidas\[(\d+)](?:\.alimentos\[(\d+)])?)?""")

/**
 * Pasa los índices del detalle a lo que el borrador [enviado] tenía en esas posiciones: el día y las claves locales
 * de la comida y del alimento (spec 10). Lo que no se puede ubicar queda en `null` y el mensaje se conserva.
 */
private fun DetalleCampoDto.ubicarEn(enviado: BorradorPlan): DetalleDeValidacionPlan {
    val grupos = RUTA_DE_CAMPO.find(campo)?.groupValues
    val dia = grupos?.get(1)?.toIntOrNull()?.let(enviado.dias::getOrNull)
    val comida = grupos?.get(2)?.toIntOrNull()?.let { dia?.comidas?.getOrNull(it) }
    val alimento = grupos?.get(3)?.toIntOrNull()?.let { comida?.alimentos?.getOrNull(it) }
    return DetalleDeValidacionPlan(dia = dia?.dia, comida = comida?.clave, alimento = alimento?.clave, mensaje = mensaje)
}
