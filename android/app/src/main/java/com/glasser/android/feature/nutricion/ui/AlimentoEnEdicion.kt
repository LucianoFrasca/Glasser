package com.glasser.android.feature.nutricion.ui

import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.AlimentoPlanificado
import com.glasser.android.feature.nutricion.domain.CalculoDeMacros
import com.glasser.android.feature.nutricion.domain.LimitesRegistroComida
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.ModalidadDeComida

/** En qué unidad se muestra y se edita la cantidad de un alimento (spec 4.7). */
enum class UnidadDeCantidad {
    /** La porción pesa lo que dice su descripción ("100 g"): se edita en gramos, de a 10. */
    GRAMOS,

    /** Cualquier otra porción ("1 unidad", "1 taza"): se edita en porciones, de a 0,5. */
    PORCIONES,
}

/** Gramos de un paso del stepper cuando la cantidad va en gramos. */
internal const val PASO_EN_GRAMOS = 10.0

/** Porciones de un paso del stepper cuando la cantidad va en porciones. */
internal const val PASO_EN_PORCIONES = 0.5

/**
 * Si la porción del alimento es de gramos: su descripción dice exactamente cuánto pesa ("100 g" con 100 g).
 * Con una descripción distinta ("1 taza (240 g)") no se asume nada y se edita en porciones.
 */
internal val AlimentoPlanificado.unidad: UnidadDeCantidad
    get() {
        val dichoEnGramos = "${formatearCentesimas(porcionGramosCentesimas)}g"
        val descripcion = porcionDescripcion.replace(" ", "").lowercase()
        return if (porcionGramosCentesimas > 0 && descripcion == dichoEnGramos) UnidadDeCantidad.GRAMOS else UnidadDeCantidad.PORCIONES
    }

/** [cantidadCentesimas] porciones expresadas en la unidad visible, en centésimas (200 porciones de 100 g son 20.000: 200 g). */
internal fun AlimentoPlanificado.enUnidadVisible(cantidadCentesimas: Long): Long = when (unidad) {
    UnidadDeCantidad.GRAMOS -> (cantidadCentesimas * porcionGramosCentesimas + 50) / 100
    UnidadDeCantidad.PORCIONES -> cantidadCentesimas
}

/** Lo inverso de [enUnidadVisible]: las centésimas de porción de una cantidad visible. */
internal fun AlimentoPlanificado.enPorciones(visibleCentesimas: Long): Long = when (unidad) {
    UnidadDeCantidad.GRAMOS -> (visibleCentesimas * 100 + porcionGramosCentesimas / 2) / porcionGramosCentesimas
    UnidadDeCantidad.PORCIONES -> visibleCentesimas
}

/**
 * Un alimento de la comida mientras se edita (spec 4). Puede ser uno del plan o uno que el alumno sumó o cambió
 * desde la Búsqueda ([deAlimento]): en ese caso [base] se arma con la porción base del alimento y su
 * `cantidadCentesimas` es la cantidad con la que arrancó. [cantidadTexto] es lo que se ve en el campo, en la
 * unidad visible: la cantidad que se guarda sale de ahí, salvo que sea la asignada, que se conserva exacta.
 * La cantidad que se registra es siempre `cantidad × macros de la porción` (regla 5).
 */
data class AlimentoEnEdicion(val base: AlimentoPlanificado, val cantidadTexto: String) {

    val clave: String get() = base.id

    val unidad: UnidadDeCantidad get() = base.unidad

    /** Los macros de la porción entera: sin ellos no se puede calcular otra cantidad y el alimento no se edita. */
    val editable: Boolean get() = base.macrosPorcion != null

    /** La cantidad asignada, con el texto con que se muestra al empezar. */
    private val textoAsignado: String get() = formatearCentesimas(base.enUnidadVisible(base.cantidadCentesimas))

    /** Centésimas de porción (0,01 a 9.999,99), o `null` si el texto no es una cantidad válida. */
    val cantidadCentesimas: Long?
        get() {
            val visible = interpretarCentesimas(cantidadTexto) ?: return null
            if (cantidadTexto == textoAsignado) return base.cantidadCentesimas
            return base.enPorciones(visible).takeIf { it in 1..LimitesRegistroComida.CANTIDAD_MAX_CENTESIMAS }
        }

    val cantidadConError: Boolean get() = cantidadCentesimas == null

    /** Lo que aporta a la comida: lo asignado si no cambió y, si cambió, `cantidad × macros de la porción`. */
    val macros: Macros?
        get() {
            val cantidad = cantidadCentesimas ?: return null
            if (cantidad == base.cantidadCentesimas) return base.macros
            return base.macrosPorcion?.let { CalculoDeMacros.macrosDe(it, cantidad) }
        }

    /** El valor del stepper, en la unidad visible. */
    val valorDelStepper: Double get() = (interpretarCentesimas(cantidadTexto) ?: 0L) / 100.0

    /** Lo más que admite el stepper, en la unidad visible. */
    val maximoDelStepper: Double
        get() = base.enUnidadVisible(LimitesRegistroComida.CANTIDAD_MAX_CENTESIMAS) / 100.0

    companion object {
        /** El alimento asignado, con su cantidad asignada. */
        fun de(base: AlimentoPlanificado): AlimentoEnEdicion =
            AlimentoEnEdicion(base, formatearCentesimas(base.enUnidadVisible(base.cantidadCentesimas)))

        /**
         * Un [alimento] que no es de la comida, con su porción base (spec 4.7). [reemplazado] es el alimento que
         * cambia: si está en la misma unidad (gramos o porciones), [alimento] hereda su cantidad. Si no, arranca en
         * 100 g o en 1 porción. `null` si el alimento no tiene porciones.
         */
        fun deAlimento(alimento: Alimento, reemplazado: AlimentoEnEdicion? = null): AlimentoEnEdicion? {
            val porcion = alimento.porciones.firstOrNull { it.base } ?: alimento.porciones.firstOrNull() ?: return null
            val sinCantidad = AlimentoPlanificado(
                id = "$PREFIJO_DE_CLAVE_NUEVA${alimento.id}",
                alimentoId = alimento.id,
                nombre = alimento.nombre,
                marca = alimento.marca,
                porcionId = porcion.id,
                porcionDescripcion = porcion.descripcion,
                porcionGramosCentesimas = porcion.gramosCentesimas,
                cantidadCentesimas = 0,
                macros = Macros.CERO,
                macrosPorcion = porcion.macros,
            )
            val heredada = reemplazado?.takeIf { it.unidad == sinCantidad.unidad }?.cantidadTexto
            val texto = listOfNotNull(heredada, textoInicial(sinCantidad)).first { sinCantidad.cantidadEnPorciones(it) != null }
            val cantidad = checkNotNull(sinCantidad.cantidadEnPorciones(texto))
            val base = sinCantidad.copy(cantidadCentesimas = cantidad, macros = CalculoDeMacros.macrosDe(porcion.macros, cantidad))
            return AlimentoEnEdicion(base, texto)
        }

        /** 100 g si la porción es de gramos y 1 porción si no (spec 4.7). */
        private fun textoInicial(base: AlimentoPlanificado): String = when (base.unidad) {
            UnidadDeCantidad.GRAMOS -> "100"
            UnidadDeCantidad.PORCIONES -> "1"
        }

        /** Las centésimas de porción de lo que dice [texto] en la unidad visible, o `null` si no es una cantidad válida. */
        private fun AlimentoPlanificado.cantidadEnPorciones(texto: String): Long? =
            interpretarCentesimas(texto)?.let(::enPorciones)?.takeIf { it in 1..LimitesRegistroComida.CANTIDAD_MAX_CENTESIMAS }
    }
}

/** Empieza la clave de un alimento que no es de la comida: no se confunde con el id de uno planificado. */
private const val PREFIJO_DE_CLAVE_NUEVA = "nuevo-"

/**
 * La modalidad que se deduce de lo que el alumno hizo (spec 4.3), con la regla del backend (D-101): algún alimento
 * que no es de la comida es un REEMPLAZADO; si no, sin cambios (los mismos alimentos con su porción y su cantidad
 * asignadas) es el plan completo y cualquier otra cosa es un EDITADO.
 */
internal fun modalidadDeducida(planificados: List<AlimentoPlanificado>, alimentos: List<AlimentoEnEdicion>): ModalidadDeComida {
    val delPlan = planificados.associateBy { it.alimentoId }
    if (alimentos.any { it.base.alimentoId !in delPlan }) return ModalidadDeComida.REEMPLAZADO
    val sinCambios = alimentos.size == planificados.size && alimentos.all { alimento ->
        val asignado = delPlan.getValue(alimento.base.alimentoId)
        asignado.porcionId == alimento.base.porcionId && asignado.cantidadCentesimas == alimento.cantidadCentesimas
    }
    return if (sinCambios) ModalidadDeComida.PLAN_COMPLETO else ModalidadDeComida.EDITADO
}
