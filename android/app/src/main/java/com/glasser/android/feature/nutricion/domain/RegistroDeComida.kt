package com.glasser.android.feature.nutricion.domain

import java.time.Instant
import java.time.LocalDate

/** Cómo comió el alumno una comida del plan (RF-03, D-101). */
enum class ModalidadDeComida {
    /** "Comí lo asignado": sin alimentos ni descripción. */
    PLAN_COMPLETO,

    /** Solo alimentos de la comida, con algo distinto (una cantidad, una porción o un alimento menos). */
    EDITADO,

    /** Al menos un alimento que no es de la comida. */
    REEMPLAZADO,

    /** Otra cosa, descripta con texto. Cuenta como registrada y no suma macros (regla 5). */
    LIBRE,
}

/** Un alimento que el alumno comió, para registrar un EDITADO o un REEMPLAZADO. La cantidad va en centésimas de porción. */
data class NuevoAlimentoConsumido(
    val alimentoId: String,
    val porcionId: String,
    val cantidadCentesimas: Long,
)

/** Estado de envío de un registro, desde la cola de salida (spec 0.8). Sin textos de UI. */
enum class EstadoDeEnvioDeRegistro {
    /** Sin fila en la cola: ya llegó al backend. */
    ENVIADO,

    /** Con fila pendiente, incluida la ventana de deshacer. */
    PENDIENTE,

    /** El backend lo rechazó de forma definitiva (4xx): queda en el celular y no se reenvía. */
    RECHAZADO,
}

/**
 * Una comida registrada en una fecha. [asignado] es lo que daba la versión del plan con la que se
 * registró ([versionId], regla 4), aunque después el coach haya publicado otra. [consumido] es `null`
 * solo en una comida LIBRE (nunca 0, regla 5).
 */
data class RegistroDeComida(
    val id: String,
    val comidaPlanificadaId: String,
    val versionId: String,
    val comidaNombre: String,
    val fecha: LocalDate,
    val modalidad: ModalidadDeComida,
    val descripcion: String?,
    val asignado: Macros,
    val consumido: Macros?,
    val envio: EstadoDeEnvioDeRegistro,
    val creadoEn: Instant,
    val alimentos: List<AlimentoRegistrado> = emptyList(),
)

/**
 * Un alimento de un EDITADO o un REEMPLAZADO tal como se registró, para el detalle (spec 3.6). [macros] son los de
 * esa cantidad. [porcionDescripcion] y [porcionGramosCentesimas] son los de su porción, si el celular la conoce.
 */
data class AlimentoRegistrado(
    val nombre: String,
    val porcionDescripcion: String?,
    val porcionGramosCentesimas: Long?,
    val cantidadCentesimas: Long,
    val macros: Macros?,
)

/**
 * Comparativo de un día. [asignado] son los totales del día en la versión vigente del plan (spec 0.6),
 * o `null` si no hay plan o no incluye ese día. [consumido] suma solo las comidas que no son LIBRE;
 * [comidasLibres] dice cuántas quedaron afuera (spec 0.5: "1 comida libre no suma macros").
 */
data class ComparativoDelDia(
    val asignado: Macros?,
    val consumido: Macros,
    val comidasRegistradas: Int,
    val comidasLibres: Int,
)

/**
 * Un alimento consumido de un registro, con los macros de su porción si el celular los conoce
 * ([macrosDeLaPorcion]; `null` si no: en ese caso tiene que coincidir con un alimento planificado de la
 * comida, ver [consumidoDe]).
 */
data class ConsumoConPorcion(
    val alimentoId: String,
    val porcionId: String,
    val cantidadCentesimas: Long,
    val macrosDeLaPorcion: Macros?,
)

/**
 * Lo consumido en un registro (D-101, D-102):
 * - LIBRE: `null`, nunca 0.
 * - PLAN_COMPLETO: lo planificado, que es la suma de [planificados].
 * - EDITADO y REEMPLAZADO: la suma de cada alimento. Uno igual a un planificado (mismo alimento,
 *   porción y cantidad) vale lo mismo que ese planificado, que el backend calculó con la misma regla;
 *   el resto es `cantidad × macros de la porción` ([CalculoDeMacros]). El registro solo se guarda si
 *   el celular conoce esas porciones (guardadas, que el logout conserva mientras el registro siga, o
 *   de la copia de la comida, D-106), así que siempre están.
 */
fun consumidoDe(
    modalidad: ModalidadDeComida,
    planificados: List<AlimentoPlanificado>,
    consumos: List<ConsumoConPorcion>,
): Macros? = when (modalidad) {
    ModalidadDeComida.LIBRE -> null
    ModalidadDeComida.PLAN_COMPLETO -> CalculoDeMacros.sumar(planificados.map { it.macros })
    ModalidadDeComida.EDITADO, ModalidadDeComida.REEMPLAZADO -> CalculoDeMacros.sumar(
        consumos.map { consumo ->
            checkNotNull(macrosDelConsumo(planificados, consumo)) { "Falta en el celular la porción de un alimento registrado" }
        },
    )
}

/** Si [consumo] es exactamente este alimento planificado: mismo alimento, porción y cantidad. */
fun AlimentoPlanificado.coincideCon(consumo: ConsumoConPorcion): Boolean =
    alimentoId == consumo.alimentoId && porcionId == consumo.porcionId && cantidadCentesimas == consumo.cantidadCentesimas

/** El comparativo de un día con lo [asignado] por el plan vigente y los [registros] de esa fecha. */
fun comparativoDelDia(asignado: Macros?, registros: List<RegistroDeComida>): ComparativoDelDia = ComparativoDelDia(
    asignado = asignado,
    consumido = CalculoDeMacros.sumar(registros.mapNotNull { it.consumido }),
    comidasRegistradas = registros.size,
    comidasLibres = registros.count { it.modalidad == ModalidadDeComida.LIBRE },
)

/**
 * Lo que aporta [consumo]: lo mismo que el planificado igual (mismo alimento, porción y cantidad) o `cantidad × macros de
 * la porción`. `null` si el celular no conoce la porción.
 */
fun macrosDelConsumo(planificados: List<AlimentoPlanificado>, consumo: ConsumoConPorcion): Macros? =
    planificados.firstOrNull { it.coincideCon(consumo) }?.macros
        ?: consumo.macrosDeLaPorcion?.let { CalculoDeMacros.macrosDe(it, consumo.cantidadCentesimas) }
