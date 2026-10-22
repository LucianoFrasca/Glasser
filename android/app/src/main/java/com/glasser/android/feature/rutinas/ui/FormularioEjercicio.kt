package com.glasser.android.feature.rutinas.ui

import com.glasser.android.feature.rutinas.domain.BorradorEjercicio
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.LimitesRutina
import com.glasser.android.feature.rutinas.domain.esCargaSugeridaValida
import java.util.Locale

/** Lo que el coach tipeó en el campo de carga sugerida, ya interpretado. */
sealed interface CargaTipeada {
    /** Campo vacío o en 0: "sin carga sugerida" (nunca se guarda 0). */
    data object Vacia : CargaTipeada

    data class Valida(val kg: Double) : CargaTipeada

    /** No es un número, o está fuera de rango, o tiene más de dos decimales. */
    data object Invalida : CargaTipeada
}

/**
 * Estado del formulario de parámetros de un ejercicio (pantalla D). Los tres steppers están
 * acotados por [LimitesRutina], así que solo la carga, que se tipea, puede quedar inválida.
 * [indiceEnEdicion] es la posición del ejercicio en el día cuando se edita uno ya agregado; `null`
 * si se está agregando uno recién elegido del catálogo.
 */
data class FormularioEjercicio(
    val ejercicio: Ejercicio,
    val indiceEnEdicion: Int?,
    val inicial: BorradorEjercicio,
    val series: Int,
    val repeticiones: Int,
    val descansoSegundos: Int,
    val cargaTexto: String,
    val pideRir: Boolean,
) {
    val esEdicion: Boolean get() = indiceEnEdicion != null

    val carga: CargaTipeada get() = interpretarCarga(cargaTexto)

    val cargaInvalida: Boolean get() = carga == CargaTipeada.Invalida

    val esValido: Boolean get() = !cargaInvalida

    /** El ejercicio con los valores del formulario, o `null` si la carga tipeada no es válida. */
    fun aBorradorEjercicio(): BorradorEjercicio? {
        val cargaSugerida = when (val c = carga) {
            CargaTipeada.Vacia -> null
            is CargaTipeada.Valida -> c.kg
            CargaTipeada.Invalida -> return null
        }
        // El stepper carga un número fijo de repeticiones (mínimo = máximo). La nota todavía no tiene
        // campo en esta pantalla: se conserva la del ejercicio que se está editando.
        return BorradorEjercicio(
            ejercicio = ejercicio,
            series = series,
            repeticionesMin = repeticiones,
            repeticionesMax = repeticiones,
            descansoSegundos = descansoSegundos,
            cargaSugeridaKg = cargaSugerida,
            pideRir = pideRir,
            nota = inicial.nota,
        )
    }

    /** Hay algo distinto de los valores con los que se abrió el formulario. */
    val hayCambios: Boolean get() = aBorradorEjercicio()?.let { it != inicial } ?: true

    fun conSeries(valor: Int): FormularioEjercicio = copy(series = valor.coerceIn(LimitesRutina.SERIES))

    fun conRepeticiones(valor: Int): FormularioEjercicio =
        copy(repeticiones = valor.coerceIn(LimitesRutina.REPETICIONES))

    fun conDescanso(valor: Int): FormularioEjercicio =
        copy(descansoSegundos = valor.coerceIn(LimitesRutina.DESCANSO_SEGUNDOS))

    /** Deja pasar solo dígitos y separador decimal; el resto del tipeo se ignora. */
    fun conCarga(texto: String): FormularioEjercicio =
        copy(cargaTexto = texto.filter { it.isDigit() || it == ',' || it == '.' }.take(MAXIMO_CARACTERES_CARGA))

    fun conPideRir(valor: Boolean): FormularioEjercicio = copy(pideRir = valor)

    companion object {
        private const val MAXIMO_CARACTERES_CARGA = 7

        /** Formulario para un ejercicio recién elegido del catálogo, con los valores iniciales. */
        fun alta(ejercicio: Ejercicio): FormularioEjercicio = desde(BorradorEjercicio.nuevo(ejercicio), null)

        /** Formulario para editar el ejercicio que está en [indice] del día. */
        fun edicion(indice: Int, ejercicio: BorradorEjercicio): FormularioEjercicio = desde(ejercicio, indice)

        private fun desde(base: BorradorEjercicio, indice: Int?) = FormularioEjercicio(
            ejercicio = base.ejercicio,
            indiceEnEdicion = indice,
            inicial = base,
            series = base.series,
            repeticiones = base.repeticionesMin,
            descansoSegundos = base.descansoSegundos,
            cargaTexto = base.cargaSugeridaKg?.let(::formatearKg).orEmpty(),
            pideRir = base.pideRir,
        )
    }
}

internal fun interpretarCarga(texto: String): CargaTipeada {
    val limpio = texto.trim().replace(',', '.')
    if (limpio.isEmpty()) return CargaTipeada.Vacia
    val kg = limpio.toDoubleOrNull() ?: return CargaTipeada.Invalida
    return when {
        kg == 0.0 -> CargaTipeada.Vacia
        esCargaSugeridaValida(kg) -> CargaTipeada.Valida(kg)
        else -> CargaTipeada.Invalida
    }
}

private val LOCALE_AR: Locale = Locale.forLanguageTag("es-AR")

/** "60" si es entero, "62,5" o "62,25" si tiene decimales (formato rioplatense). */
internal fun formatearKg(kg: Double): String =
    if (kg % 1.0 == 0.0) kg.toLong().toString() else String.format(LOCALE_AR, "%.2f", kg).trimEnd('0')
