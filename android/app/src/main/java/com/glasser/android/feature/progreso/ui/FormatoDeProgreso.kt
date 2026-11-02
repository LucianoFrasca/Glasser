package com.glasser.android.feature.progreso.ui

import android.content.res.Resources
import com.glasser.android.R
import com.glasser.android.feature.progreso.domain.EstadoDeFoto
import com.glasser.android.feature.progreso.domain.EstadoDePeso
import com.glasser.android.feature.progreso.domain.FotoDeProgreso
import com.glasser.android.feature.progreso.domain.RegistroDePeso
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val LOCALE_AR: Locale = Locale.forLanguageTag("es-AR")
private val FECHA_CORTA = DateTimeFormatter.ofPattern("d MMM", LOCALE_AR)
private val FECHA_CON_DIA = DateTimeFormatter.ofPattern("EEE d MMM", LOCALE_AR)
private val FECHA_LARGA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", LOCALE_AR)

/** Largo máximo de lo que se tipea en el campo de peso: "500,0" son 5, y con más ya no entra en el rango. */
internal const val LARGO_MAXIMO_DEL_PESO = 8

/** A partir de esta escala de fuente las filas, la grilla y el pie se reacomodan (progreso.md, 9). */
internal const val ESCALA_DE_FUENTE_GRANDE = 1.5f

/** "72" para 720 y "72,5" para 725: coma decimal, sin cero de más. */
internal fun formatearKg(decimas: Int): String {
    val entero = decimas / 10
    val decimal = abs(decimas % 10)
    return if (decimal == 0) entero.toString() else "$entero,$decimal"
}

/** Lo que el alumno tipeó en el campo de peso, ya interpretado. */
internal sealed interface KgTipeado {

    /** Campo vacío (o solo con el separador): todavía no cargó el peso. */
    data object Vacio : KgTipeado

    /** No es un número. */
    data object Invalido : KgTipeado

    /** Un número no negativo. Todavía puede estar fuera de rango o tener demasiados decimales. */
    data class Numero(val kg: BigDecimal) : KgTipeado
}

private val SOLO_NUMERO = Regex("""\d*\.?\d*""")

/** Interpreta el texto del campo de peso. Acepta coma o punto como separador decimal. */
internal fun interpretarKg(texto: String): KgTipeado {
    val limpio = texto.trim().replace(',', '.')
    return when {
        limpio.isEmpty() || limpio == "." -> KgTipeado.Vacio
        !SOLO_NUMERO.matches(limpio) -> KgTipeado.Invalido
        else -> KgTipeado.Numero(BigDecimal(limpio))
    }
}

/** "Hoy", "Ayer" o "lun 26 oct" (con la inicial en mayúscula). */
internal fun etiquetaDeDia(fecha: LocalDate, hoy: LocalDate, resources: Resources): String = when (fecha) {
    hoy -> resources.getString(R.string.progreso_fecha_hoy)
    hoy.minusDays(1) -> resources.getString(R.string.progreso_fecha_ayer)
    else -> fecha.format(FECHA_CON_DIA).replaceFirstChar { it.uppercase(LOCALE_AR) }
}

/** "30 oct". */
internal fun fechaCorta(fecha: LocalDate): String = fecha.format(FECHA_CORTA)

/** "lun 26 oct": el día dentro de una frase ("el lun 26 oct"). */
internal fun fechaConDia(fecha: LocalDate): String = fecha.format(FECHA_CON_DIA)

/** "30 de octubre de 2026". */
internal fun fechaLarga(fecha: LocalDate): String = fecha.format(FECHA_LARGA)

/** Cuánto cambió el peso: "Bajaste 1,5 kg desde el inicio". [decimas] es negativo si bajó. */
internal fun Resources.variacionDesdeElInicio(decimas: Int): String = when {
    decimas < 0 -> getString(R.string.progreso_inicio_bajo, formatearKg(-decimas))
    decimas > 0 -> getString(R.string.progreso_inicio_subio, formatearKg(decimas))
    else -> getString(R.string.progreso_inicio_igual)
}

/** "0,5 kg menos que la última vez". [decimas] es negativo si bajó. */
internal fun Resources.variacionDesdeLaAnterior(decimas: Int): String = when {
    decimas < 0 -> getString(R.string.progreso_anterior_menos, formatearKg(-decimas))
    decimas > 0 -> getString(R.string.progreso_anterior_mas, formatearKg(decimas))
    else -> getString(R.string.progreso_anterior_igual)
}

/** "Registrado hoy", "Registrado ayer" o "Registrado el lun 26 oct". */
internal fun Resources.registradoEl(fecha: LocalDate, hoy: LocalDate): String = when (fecha) {
    hoy -> getString(R.string.progreso_registrado_hoy)
    hoy.minusDays(1) -> getString(R.string.progreso_registrado_ayer)
    else -> getString(R.string.progreso_registrado_el, fechaConDia(fecha))
}

/** El texto de la marca de envío de un peso, o `null` si ya está en el backend. */
internal fun Resources.marcaDelPeso(peso: RegistroDePeso): String? = when (peso.estado) {
    EstadoDePeso.ENVIADO -> null
    EstadoDePeso.PENDIENTE -> getString(R.string.progreso_marca_sin_enviar)
    EstadoDePeso.ERROR -> getString(R.string.progreso_marca_no_enviado)
}

/** El texto de la marca de envío de una foto, o `null` si ya está subida. */
internal fun Resources.marcaDeLaFoto(foto: FotoDeProgreso): String? = when (foto.estado) {
    EstadoDeFoto.SUBIDA -> null
    EstadoDeFoto.PENDIENTE_DE_SUBIDA -> getString(R.string.progreso_marca_sin_enviar)
    EstadoDeFoto.ERROR -> getString(R.string.progreso_marca_no_enviado)
}

/** El ícono de la marca de envío de una foto: una flecha mientras espera y una alerta si no se pudo enviar. */
internal fun iconoDeLaMarca(estado: EstadoDeFoto): Int? = when (estado) {
    EstadoDeFoto.SUBIDA -> null
    EstadoDeFoto.PENDIENTE_DE_SUBIDA -> R.drawable.ic_arrow_up
    EstadoDeFoto.ERROR -> R.drawable.ic_alert
}

/** Lo que lee TalkBack de una miniatura: "Foto del 30 de octubre de 2026, sin enviar". */
internal fun Resources.descripcionDeMiniatura(foto: FotoDeProgreso): String {
    val estado = when (foto.estado) {
        EstadoDeFoto.SUBIDA -> null
        EstadoDeFoto.PENDIENTE_DE_SUBIDA -> getString(R.string.progreso_marca_sin_enviar).lowercase(LOCALE_AR)
        EstadoDeFoto.ERROR -> getString(R.string.progreso_marca_no_enviado).lowercase(LOCALE_AR)
    }
    val fecha = fechaLarga(foto.fecha)
    return if (estado == null) getString(R.string.progreso_miniatura_cd, fecha) else getString(R.string.progreso_miniatura_cd_estado, fecha, estado)
}

/** La misma frase con la inicial en minúscula, para encadenarla dentro de otra ("Tu peso actual, 72 kilos, registrado hoy"). */
internal fun String.enMinuscula(): String = replaceFirstChar { it.lowercase(LOCALE_AR) }
