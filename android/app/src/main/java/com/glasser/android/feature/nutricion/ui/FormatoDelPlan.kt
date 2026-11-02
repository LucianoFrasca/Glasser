package com.glasser.android.feature.nutricion.ui

import android.content.res.Resources
import com.glasser.android.R
import com.glasser.android.feature.nutricion.domain.AlimentoBorrador
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.Macros

/**
 * Un valor en centésimas como lo calcula `CalculoDeMacros`, sin redondear más (spec 13, punto 6): miles con punto,
 * coma decimal y sin ceros finales. `272_000` es "2.720" y `2_250` es "22,5".
 */
internal fun centesimasConMiles(centesimas: Long): String {
    val decimales = (centesimas % 100).toInt()
    val entero = conMiles(centesimas / 100)
    return when {
        decimales == 0 -> entero
        decimales % 10 == 0 -> "$entero,${decimales / 10}"
        else -> "$entero,${decimales.toString().padStart(2, '0')}"
    }
}

/** "310 kcal · P 21 · C 47,5 · G 4": los macros del plan, con los decimales que tienen (spec 0.5). */
internal fun Resources.macrosDelPlan(macros: Macros): String = getString(
    R.string.nutricion_macros_linea,
    centesimasConMiles(macros.kcalCentesimas),
    centesimasConMiles(macros.proteinasCentesimas),
    centesimasConMiles(macros.carbohidratosCentesimas),
    centesimasConMiles(macros.grasasCentesimas),
)

/** "P 55 · C 92,5 · G 9": solo los tres macros. */
internal fun Resources.proteinasCarbosGrasas(macros: Macros): String = getString(
    R.string.plan_macros_pcg,
    centesimasConMiles(macros.proteinasCentesimas),
    centesimasConMiles(macros.carbohidratosCentesimas),
    centesimasConMiles(macros.grasasCentesimas),
)

/** "310 kilocalorías, 21 de proteínas, 47,5 de carbohidratos, 4 de grasas" para TalkBack. */
internal fun Resources.macrosDelPlanHablados(macros: Macros): String = getString(
    R.string.nutricion_macros_hablado,
    centesimasConMiles(macros.kcalCentesimas),
    centesimasConMiles(macros.proteinasCentesimas),
    centesimasConMiles(macros.carbohidratosCentesimas),
    centesimasConMiles(macros.grasasCentesimas),
)

/** "Yogur natural · 1,5 x pote 200 g" (spec 0.9). */
internal fun Resources.alimentoDelPlan(alimento: AlimentoBorrador): String = getString(
    R.string.plan_alimento_linea,
    alimento.nombre,
    formatearCentesimas(alimento.cantidadCentesimas),
    alimento.porcionDescripcion,
)

/** "Yogur natural, 1,5 de pote 200 g" para TalkBack. */
internal fun Resources.alimentoDelPlanHablado(alimento: AlimentoBorrador): String = getString(
    R.string.plan_alimento_hablado,
    alimento.nombre,
    formatearCentesimas(alimento.cantidadCentesimas),
    alimento.porcionDescripcion,
)

/** "Lunes", "Miércoles"... */
internal fun Resources.nombreDelDia(dia: DiaDeLaSemana): String = getString(
    when (dia) {
        DiaDeLaSemana.LUNES -> R.string.plan_dia_lunes
        DiaDeLaSemana.MARTES -> R.string.plan_dia_martes
        DiaDeLaSemana.MIERCOLES -> R.string.plan_dia_miercoles
        DiaDeLaSemana.JUEVES -> R.string.plan_dia_jueves
        DiaDeLaSemana.VIERNES -> R.string.plan_dia_viernes
        DiaDeLaSemana.SABADO -> R.string.plan_dia_sabado
        DiaDeLaSemana.DOMINGO -> R.string.plan_dia_domingo
    },
)

/** "el lunes", "el miércoles": para los avisos ("Quitaste el lunes."). */
internal fun Resources.nombreDelDiaConArticulo(dia: DiaDeLaSemana): String =
    getString(R.string.plan_dia_con_articulo, nombreDelDia(dia).lowercase())

/** "2 días · 4 comidas". */
internal fun Resources.resumenDelPlan(dias: Int, comidas: Int): String = getString(
    R.string.plan_resumen,
    getQuantityString(R.plurals.plan_dias_cantidad, dias, dias),
    getQuantityString(R.plurals.plan_comidas_cantidad, comidas, comidas),
)
