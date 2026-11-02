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

/**
 * Un alimento que el alumno carga a mano (spec 7): queda privado de él (D-52). [marca] y [codigoBarras] son
 * opcionales (vacíos cuentan como sin valor). [macrosPor100Gramos] son los valores de la etiqueta por 100 g:
 * se guardan como la única porción del alimento, "100 g".
 */
data class NuevoAlimento(
    val nombre: String,
    val marca: String?,
    val codigoBarras: String?,
    val macrosPor100Gramos: Macros,
) {
    /** El nombre sin los espacios de las puntas, como lo guarda el backend. */
    val nombreLimpio: String get() = nombre.trim()

    /** La marca sin los espacios de las puntas, o `null` si queda vacía. */
    val marcaLimpia: String? get() = marca?.trim()?.takeIf { it.isNotEmpty() }

    /** El código sin los espacios de las puntas, o `null` si queda vacío. */
    val codigoLimpio: String? get() = codigoBarras?.trim()?.takeIf { it.isNotEmpty() }
}

/** Los límites de un alimento cargado a mano: los de `LimitesAlimento` del backend. */
object LimitesAlimento {
    const val NOMBRE_MAX = 150
    const val MARCA_MAX = 100

    /** 10.000 en centésimas: el tope de los gramos, las kcal y los macros de una porción. */
    const val VALOR_MAX_CENTESIMAS = 1_000_000L
}

/** Solo dígitos, de 8 a 14 (`CODIGO_BARRAS_REGEX` del backend). */
private val FORMATO_CODIGO_DE_BARRAS = Regex("^[0-9]{8,14}$")

/** Si [codigo] tiene el formato de un código de barras: solo dígitos, de 8 a 14. */
fun esCodigoDeBarrasValido(codigo: String): Boolean = FORMATO_CODIGO_DE_BARRAS.matches(codigo)

/**
 * Valida [alimento] con las reglas del backend (`CrearAlimentoRequest` y `PorcionRequest`) y devuelve el
 * primer error, en el orden de los campos de la pantalla (spec 7.6), o `null`. Un valor en 0 es válido.
 */
fun validarNuevoAlimento(alimento: NuevoAlimento): ErrorDeCargaDeAlimento? {
    val nombre = alimento.nombreLimpio
    val marca = alimento.marcaLimpia
    val codigo = alimento.codigoLimpio
    val valores = with(alimento.macrosPor100Gramos) {
        listOf(kcalCentesimas, proteinasCentesimas, carbohidratosCentesimas, grasasCentesimas)
    }
    return when {
        nombre.isEmpty() -> ErrorDeCargaDeAlimento.NombreVacio()
        nombre.length > LimitesAlimento.NOMBRE_MAX -> ErrorDeCargaDeAlimento.NombreMuyLargo()
        marca != null && marca.length > LimitesAlimento.MARCA_MAX -> ErrorDeCargaDeAlimento.MarcaMuyLarga()
        CARACTERES_NO_PERMITIDOS.containsMatchIn(nombre) || (marca != null && CARACTERES_NO_PERMITIDOS.containsMatchIn(marca)) ->
            ErrorDeCargaDeAlimento.TextoConCaracteresNoPermitidos()
        codigo != null && !esCodigoDeBarrasValido(codigo) -> ErrorDeCargaDeAlimento.CodigoInvalido()
        valores.any { it > LimitesAlimento.VALOR_MAX_CENTESIMAS } -> ErrorDeCargaDeAlimento.ValorFueraDeRango()
        else -> null
    }
}

/** Resultado de traer una página de la búsqueda en línea: los alimentos ya quedaron en el celular. */
data class PaginaEnLinea(
    val pagina: Int,
    val hayMas: Boolean,
)
