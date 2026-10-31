package com.glasser.android.feature.nutricion.domain

import java.time.LocalDate

/** Los límites del registro de comidas, los mismos que `LimitesRegistroComida` del backend (D-101). */
object LimitesRegistroComida {
    const val DESCRIPCION_MAX = 300
    const val ALIMENTOS_MAX = 20
    const val REGISTROS_POR_FECHA_MAX = 16

    /** 9999,99 porciones, en centésimas. */
    const val CANTIDAD_MAX_CENTESIMAS = 999_999L
    const val DIAS_DE_PASADO_MAX = 90L
    const val DIAS_DE_FUTURO_MAX = 1L
}

/** Caracteres de control y de formato: el `SIN_CARACTERES_DE_CONTROL` del backend, al revés. */
internal val CARACTERES_NO_PERMITIDOS = Regex("[\\p{Cntrl}\\p{Cf}]")

/**
 * Valida lo que se registra según la [modalidad] (D-101), sin mirar el plan. Devuelve el primer error
 * o `null`. La [descripcion] se valida cruda para los caracteres no permitidos y sin los espacios de las
 * puntas para el largo, como el backend.
 */
fun validarContenido(
    modalidad: ModalidadDeComida,
    alimentos: List<NuevoAlimentoConsumido>?,
    descripcion: String?,
): ErrorDeRegistroComida? {
    val sinAlimentos = alimentos.isNullOrEmpty()
    val sinDescripcion = descripcion.isNullOrBlank()
    return when (modalidad) {
        ModalidadDeComida.PLAN_COMPLETO ->
            if (!sinAlimentos || !sinDescripcion) ErrorDeRegistroComida.ContenidoNoCorrespondeALaModalidad() else null
        ModalidadDeComida.LIBRE -> when {
            !sinAlimentos -> ErrorDeRegistroComida.ContenidoNoCorrespondeALaModalidad()
            else -> validarDescripcion(descripcion)
        }
        ModalidadDeComida.EDITADO, ModalidadDeComida.REEMPLAZADO -> when {
            !sinDescripcion -> ErrorDeRegistroComida.ContenidoNoCorrespondeALaModalidad()
            alimentos.isNullOrEmpty() -> ErrorDeRegistroComida.SinAlimentos()
            alimentos.size > LimitesRegistroComida.ALIMENTOS_MAX -> ErrorDeRegistroComida.DemasiadosAlimentos()
            alimentos.map { it.alimentoId }.toSet().size != alimentos.size -> ErrorDeRegistroComida.AlimentoRepetido()
            alimentos.any { it.cantidadCentesimas !in 1..LimitesRegistroComida.CANTIDAD_MAX_CENTESIMAS } ->
                ErrorDeRegistroComida.CantidadFueraDeRango()
            else -> null
        }
    }
}

private fun validarDescripcion(descripcion: String?): ErrorDeRegistroComida? {
    val texto = descripcion?.trim().orEmpty()
    return when {
        texto.isEmpty() -> ErrorDeRegistroComida.DescripcionVacia()
        texto.length > LimitesRegistroComida.DESCRIPCION_MAX -> ErrorDeRegistroComida.DescripcionMuyLarga()
        CARACTERES_NO_PERMITIDOS.containsMatchIn(descripcion.orEmpty()) -> ErrorDeRegistroComida.DescripcionConCaracteresNoPermitidos()
        else -> null
    }
}

/** La [fecha] tiene que estar entre [hoy] − 90 días y [hoy] + 1 día (D-101). */
fun validarFecha(fecha: LocalDate, hoy: LocalDate): ErrorDeRegistroComida? {
    val desde = hoy.minusDays(LimitesRegistroComida.DIAS_DE_PASADO_MAX)
    val hasta = hoy.plusDays(LimitesRegistroComida.DIAS_DE_FUTURO_MAX)
    return if (fecha < desde || fecha > hasta) ErrorDeRegistroComida.FechaFueraDeRango() else null
}

/**
 * Los macros de una porción entera de [porcionId] de [alimentoId] que el celular conoce sin red (regla 5), o
 * `null` si no los tiene:
 * - [guardada]: los de la porción guardada de una búsqueda o un escaneo, que quien llama ya verificó que es
 *   de ese alimento.
 * - Si no, los que trajo el plan (D-106) para ese mismo alimento y porción entre los [planificados] de la
 *   comida. Así un EDITADO puede cambiar la cantidad de un alimento del plan que el alumno nunca buscó, por
 *   ejemplo un MANUAL del coach. Solo los de la comida: el backend acepta un alimento que el alumno no ve en
 *   su catálogo solo si es de esa comida (D-101).
 * Los dos valores son los mismos en el backend (las porciones no cambian, D-73).
 */
fun macrosDeLaPorcion(
    alimentoId: String,
    porcionId: String,
    planificados: List<AlimentoPlanificado>,
    guardada: Macros?,
): Macros? = guardada
    ?: planificados.firstOrNull { it.alimentoId == alimentoId && it.porcionId == porcionId }?.macrosPorcion

/**
 * Valida los [alimentos] de un EDITADO o un REEMPLAZADO contra los [planificados] de la comida, con la
 * regla del backend (D-101): un EDITADO tiene solo alimentos de la comida y cambia algo (un alimento
 * menos, otra porción u otra cantidad); un REEMPLAZADO tiene al menos uno que no es de la comida.
 */
fun validarContraLaComida(
    modalidad: ModalidadDeComida,
    alimentos: List<NuevoAlimentoConsumido>,
    planificados: List<AlimentoPlanificado>,
): ErrorDeRegistroComida? {
    val delPlan = planificados.associateBy { it.alimentoId }
    val hayAlimentoNuevo = alimentos.any { it.alimentoId !in delPlan }
    return when (modalidad) {
        ModalidadDeComida.REEMPLAZADO -> if (!hayAlimentoNuevo) ErrorDeRegistroComida.ReemplazadoSinAlimentosNuevos() else null
        ModalidadDeComida.EDITADO -> {
            if (hayAlimentoNuevo) return ErrorDeRegistroComida.EditadoConAlimentosFueraDeLaComida()
            val cambia = alimentos.size < planificados.size || alimentos.any { consumido ->
                val plan = delPlan.getValue(consumido.alimentoId)
                plan.porcionId != consumido.porcionId || plan.cantidadCentesimas != consumido.cantidadCentesimas
            }
            if (cambia) null else ErrorDeRegistroComida.EditadoSinCambios()
        }
        ModalidadDeComida.PLAN_COMPLETO, ModalidadDeComida.LIBRE -> null
    }
}
