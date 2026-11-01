package com.glasser.android.feature.progreso.domain

import java.math.BigDecimal
import java.time.LocalDate

/** Límites del progreso, los mismos que `LimitesProgreso` del backend (D-114 a D-116). */
object LimitesProgreso {
    /** 20 kg en décimas. */
    const val DECIMAS_KG_MIN = 200

    /** 500 kg en décimas. */
    const val DECIMAS_KG_MAX = 5_000

    /** Un peso puede ser de hoy o de hasta 7 días atrás (D-115). */
    const val DIAS_HACIA_ATRAS_PESO = 7L

    /** Días de peso que trae cada refresco, como la ventana por defecto del backend (D-114). */
    const val DIAS_DE_HISTORIAL = 90L

    /** Lado mayor de la foto comprimida en el celular (D-130). */
    const val LADO_MAYOR_FOTO_PX = 1_600

    /** Tope de una foto, igual que el del backend (D-113). */
    const val FOTO_BYTES_MAX = 5L * 1024 * 1024

    /** Fotos por alumno (D-116). */
    const val FOTOS_MAX = 100

    /** Piso de las fechas del backend. */
    val FECHA_MINIMA: LocalDate = LocalDate.of(2020, 1, 1)
}

/**
 * Los kg como décimas enteras, o el error si no se pueden guardar: fuera de 20 a 500 o con más de un decimal
 * (72,50 vale; 72,55 no).
 */
fun decimasDeKg(kg: BigDecimal): Result<Int> {
    if (kg.stripTrailingZeros().scale() > 1) return Result.failure(ErrorDeProgreso.PesoConDemasiadosDecimales())
    val decimas = kg.movePointRight(1)
    if (decimas < BigDecimal(LimitesProgreso.DECIMAS_KG_MIN) || decimas > BigDecimal(LimitesProgreso.DECIMAS_KG_MAX)) {
        return Result.failure(ErrorDeProgreso.PesoFueraDeRango())
    }
    return Result.success(decimas.intValueExact())
}

/**
 * Si [fecha] sirve para un peso (D-115). [hoyLocal] es la fecha del celular y [hoyUtc], la del backend. No
 * puede pasar de hoy en el celular, y no puede ser de más de 7 días atrás ni en el celular ni en UTC: el
 * backend mide la ventana en UTC y una fecha que va a rechazar no tiene que entrar a la cola. Un celular al
 * este de UTC que ya está en el día siguiente igual recibe `400` (D-115) y esa fila queda en ERROR.
 */
fun validarFechaDePeso(fecha: LocalDate, hoyLocal: LocalDate, hoyUtc: LocalDate): ErrorDeProgreso? {
    val desde = maxOf(hoyLocal, hoyUtc).minusDays(LimitesProgreso.DIAS_HACIA_ATRAS_PESO)
    return if (fecha.isAfter(hoyLocal) || fecha.isBefore(desde)) ErrorDeProgreso.FechaFueraDeRango() else null
}

/** Si [fecha] sirve para una foto: de 2020 a hoy en el celular. */
fun validarFechaDeFoto(fecha: LocalDate, hoyLocal: LocalDate): ErrorDeProgreso? =
    if (fecha.isAfter(hoyLocal) || fecha.isBefore(LimitesProgreso.FECHA_MINIMA)) ErrorDeProgreso.FechaFueraDeRango() else null

/** Arma [ProgresoDePeso] con los pesos del alumno, en cualquier orden. */
fun progresoDePeso(pesos: List<RegistroDePeso>): ProgresoDePeso {
    val historial = pesos.sortedByDescending { it.fecha }
    val actual = historial.firstOrNull()
    val conVariacion = historial.size >= 2 && actual != null
    return ProgresoDePeso(
        historial = historial,
        actual = actual,
        variacionDesdeInicioDecimas = if (conVariacion) actual.decimasKg - historial.last().decimasKg else null,
        variacionDesdeAnteriorDecimas = if (conVariacion) actual.decimasKg - historial[1].decimasKg else null,
    )
}
