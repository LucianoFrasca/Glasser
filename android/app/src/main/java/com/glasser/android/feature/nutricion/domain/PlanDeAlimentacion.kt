package com.glasser.android.feature.nutricion.domain

import java.time.LocalDate

/** Día de la semana del plan (D-71). Empieza en lunes, igual que `java.time.DayOfWeek`. */
enum class DiaDeLaSemana {
    LUNES,
    MARTES,
    MIERCOLES,
    JUEVES,
    VIERNES,
    SABADO,
    DOMINGO,
    ;

    companion object {
        /** El día de la semana de [fecha]. */
        fun de(fecha: LocalDate): DiaDeLaSemana = entries[fecha.dayOfWeek.ordinal]
    }
}

/**
 * Lo que el plan vigente asigna a un día de la semana. [dia] es `null` si la versión vigente no incluye
 * ese día (no es lo mismo que un día de descanso, que existe y no tiene comidas). Los ids de día,
 * comida y alimento son estables dentro de la versión [versionId] (D-71).
 */
data class PlanDelDia(
    val versionId: String,
    val version: Int,
    val diaSemana: DiaDeLaSemana,
    val dia: DiaDelPlan?,
)

/** Un día del plan con sus comidas en orden. [totales] son los del backend: suma de los alimentos ya redondeados (D-73). */
data class DiaDelPlan(
    val id: String,
    val diaSemana: DiaDeLaSemana,
    val totales: Macros,
    val comidas: List<ComidaPlanificada>,
)

/** Una comida del plan, con nombre del coach y sus alimentos en orden. */
data class ComidaPlanificada(
    val id: String,
    val nombre: String,
    val orden: Int,
    val alimentos: List<AlimentoPlanificado>,
) {
    /** Lo asignado a la comida: la suma de sus alimentos ([AlimentoPlanificado.macros]). */
    val asignado: Macros get() = CalculoDeMacros.sumar(alimentos.map { it.macros })
}

/**
 * Un alimento planificado en una comida. [macros] es lo asignado para [cantidadCentesimas] porciones,
 * tal como lo calculó el backend (`cantidad × macros de la porción`, D-73): es la copia de un valor
 * derivado y nunca se usa como macros de la porción (D-102). [macrosPorcion] son los de una porción entera
 * tal como los manda el plan (D-106): con ellos se calcula otra cantidad de este alimento sin haberlo
 * buscado; `null` si el backend no los mandó. Las cantidades y gramos van en centésimas.
 */
data class AlimentoPlanificado(
    val id: String,
    val alimentoId: String,
    val nombre: String,
    val marca: String?,
    val porcionId: String,
    val porcionDescripcion: String,
    val porcionGramosCentesimas: Long,
    val cantidadCentesimas: Long,
    val macros: Macros,
    val macrosPorcion: Macros?,
)
