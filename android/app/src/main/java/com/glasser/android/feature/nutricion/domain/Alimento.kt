package com.glasser.android.feature.nutricion.domain

/**
 * De dónde viene un alimento (D-52): [GLOBAL] reúne curaduría y Open Food Facts; [MANUAL] es uno
 * cargado a mano, que solo ve quien lo creó.
 */
enum class FuenteDeAlimento {
    GLOBAL,
    MANUAL,
}

/** Un alimento con sus porciones, la base primero. */
data class Alimento(
    val id: String,
    val nombre: String,
    val marca: String?,
    val codigoBarras: String?,
    val fuente: FuenteDeAlimento,
    val porciones: List<Porcion>,
)

/**
 * Una porción de un alimento. [macros] son los de la porción entera, el único lugar donde se guardan
 * (regla 5): los de una cantidad salen de [CalculoDeMacros.macrosDe]. Los gramos van en centésimas.
 */
data class Porcion(
    val id: String,
    val descripcion: String,
    val gramosCentesimas: Long,
    val macros: Macros,
    val base: Boolean,
)

/** Resultado de traer una página de la búsqueda en línea: los alimentos ya quedaron en el celular. */
data class PaginaEnLinea(
    val pagina: Int,
    val hayMas: Boolean,
)
