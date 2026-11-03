package com.glasser.android.feature.engagement.ui

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

private val LOCALE_AR: Locale = Locale.forLanguageTag("es-AR")
private val DIA_Y_MES = DateTimeFormatter.ofPattern("d MMM", LOCALE_AR)
private val DIA_Y_MES_LARGO = DateTimeFormatter.ofPattern("d 'de' MMMM", LOCALE_AR)
private val DIA_DE_LA_SEMANA_Y_MES = DateTimeFormatter.ofPattern("EEE d MMM", LOCALE_AR)
private val HORA = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

/** "26 oct". */
internal fun diaYMes(fecha: LocalDate): String = DIA_Y_MES.format(fecha)

/** "26 de octubre", para TalkBack. */
internal fun diaYMesLargo(fecha: LocalDate): String = DIA_Y_MES_LARGO.format(fecha)

/** "lun 2 nov". */
internal fun diaDeLaSemanaYMes(fecha: LocalDate): String = DIA_DE_LA_SEMANA_Y_MES.format(fecha)

/** "08:14", en 24 h. */
internal fun horaDelDia(hora: java.time.LocalTime): String = HORA.format(hora)

/** "0,8" para 80 y "12,25" para 1225: valor absoluto, coma decimal y sin ceros de más. */
internal fun formatearCentesimas(centesimas: Long): String {
    val valor = BigDecimal.valueOf(abs(centesimas), 2).stripTrailingZeros()
    return valor.toPlainString().replace('.', ',')
}

/** "12.450" para 1.245.000 centésimas de kg: kilos enteros, redondeados, con punto de miles. */
internal fun formatearVolumen(centesimasKg: Long): String {
    val kilos = BigDecimal.valueOf(centesimasKg, 2).setScale(0, RoundingMode.HALF_UP).toLong()
    return NumberFormat.getIntegerInstance(LOCALE_AR).format(kilos)
}

/** Cuántas semanas atrás está [semana] de la semana en curso (la última cerrada es 1). */
internal fun semanasAtras(ultimaCerrada: LocalDate, semana: LocalDate): Long =
    ChronoUnit.WEEKS.between(semana, ultimaCerrada) + 1
