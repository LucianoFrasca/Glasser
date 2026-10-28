package com.glasser.android.feature.entrenamiento.domain

import kotlin.math.roundToInt

/**
 * Lo que trae precargado Registrar serie (spec 6.3). [pesoCentesimasKg] `null` es "vacío": el peso nunca
 * arranca en 0, porque 0 es válido (peso corporal) pero tiene que ser una decisión del alumno.
 * [repeticiones] `null` también es "vacío": pasa con un extra que nunca se hizo, que no tiene rango (D-96).
 */
data class ValoresIniciales(
    val pesoCentesimasKg: Int?,
    val repeticiones: Int?,
    val rir: Int?,
)

/**
 * Valores con los que abre Registrar serie para la próxima serie de [ejercicio] (spec 6.3), por orden de
 * prioridad:
 * - **Peso:** la serie anterior de este ejercicio en esta sesión, la serie del mismo número la última vez,
 *   la carga sugerida del coach, vacío.
 * - **Repeticiones:** la serie anterior de esta sesión, la misma serie la última vez, el mínimo del rango
 *   (nunca el máximo: no se registra de más sin querer), vacío si no tiene rango (un extra).
 * - **RIR:** el de la serie anterior de esta sesión; si no, sin elegir. Solo si el ejercicio lo pide.
 *
 * [seriesDeLaSesion] son las series ya registradas de este ejercicio en la sesión; la próxima es la
 * número `size + 1`. Con alguna serie hecha manda la anterior, así que la última vez solo se consulta
 * para la primera (y entonces siempre existe la "serie del mismo número"). Al deshacer una serie esa ya
 * no está en la lista y los valores vuelven a los de antes.
 */
fun valoresIniciales(
    ejercicio: EjercicioEnSesion,
    seriesDeLaSesion: List<SerieRegistrada>,
    ultimaVez: UltimaVez?,
): ValoresIniciales {
    val anterior = seriesDeLaSesion.maxByOrNull { it.orden }
    val mismaSerieLaUltimaVez = ultimaVez?.serieNumero(seriesDeLaSesion.size + 1)
    val cargaSugerida = ejercicio.cargaSugeridaKg?.takeIf { it > 0.0 }?.let { (it * 100).roundToInt() }
    return ValoresIniciales(
        pesoCentesimasKg = anterior?.pesoCentesimasKg ?: mismaSerieLaUltimaVez?.pesoCentesimasKg ?: cargaSugerida,
        repeticiones = anterior?.repeticiones ?: mismaSerieLaUltimaVez?.repeticiones
            ?: ejercicio.objetivo?.repeticionesMin,
        rir = if (ejercicio.pideRir) anterior?.rir else null,
    )
}
