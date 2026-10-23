package com.glasser.android.feature.rutinas.data

import com.glasser.android.core.network.ApiErrorDto
import com.glasser.android.core.network.DetalleCampoDto
import com.glasser.android.feature.rutinas.domain.CampoEjercicio
import com.glasser.android.feature.rutinas.domain.DetalleDeValidacion
import com.glasser.android.feature.rutinas.domain.ErrorDeRutina

/** Código del `ApiError` de un `400` con reglas de la rutina (D-39, D-42). */
internal const val CODIGO_VALIDACION = "VALIDACION"

/**
 * Traduce una respuesta no exitosa de los endpoints de rutina. Se decide por código HTTP; el cuerpo
 * solo se usa en el `400` `VALIDACION`, para mostrar el mensaje del backend y ubicar cada detalle
 * (D-47). Un `400` de otro código (por ejemplo `JSON_INVALIDO`) es un bug del cliente, igual que el
 * `413` (la rutina más grande pesa unos 55 KB, D-43): los dos son [ErrorDeRutina.Inesperado].
 */
internal fun errorDeRutina(codigoHttp: Int, apiError: ApiErrorDto?): ErrorDeRutina = when (codigoHttp) {
    400 -> if (apiError?.codigo == CODIGO_VALIDACION) {
        ErrorDeRutina.Validacion(apiError.mensaje, apiError.detalles.map { it.toDomain() })
    } else {
        ErrorDeRutina.Inesperado()
    }
    404 -> ErrorDeRutina.AlumnoNoEncontrado()
    409 -> ErrorDeRutina.ConflictoDeConcurrencia()
    else -> ErrorDeRutina.Inesperado()
}

/**
 * Ruta de campo de Spring en el request: `dias[0]`, `dias[0].nombre`, `dias[0].ejercicios`,
 * `dias[0].ejercicios[2].series`. Se busca como prefijo; `dias` solo (la cantidad de días) no tiene
 * índice y no matchea.
 */
private val RUTA_DE_CAMPO = Regex("""^dias\[(\d+)](?:\.ejercicios\[(\d+)](?:\.(\w+))?)?""")

/**
 * Ubica el detalle en el borrador: día y ejercicio por sus índices y, si es un parámetro del
 * ejercicio, el [CampoEjercicio]. Lo que no se puede ubicar queda en `null` y el mensaje se conserva.
 */
internal fun DetalleCampoDto.toDomain(): DetalleDeValidacion {
    val grupos = RUTA_DE_CAMPO.find(campo)?.groupValues
    val dia = grupos?.get(1)?.toIntOrNull()
    val ejercicio = grupos?.get(2)?.toIntOrNull()
    val campoEjercicio = if (ejercicio == null) null else campoEjercicio(grupos[3])
    return DetalleDeValidacion(dia = dia, ejercicio = ejercicio, campo = campoEjercicio, mensaje = mensaje)
}

/** Nombres de `EjercicioRutinaRequest`. `ejercicioId` y `pideRir` no tienen campo propio en la UI. */
private fun campoEjercicio(nombre: String): CampoEjercicio? = when (nombre) {
    "series" -> CampoEjercicio.SERIES
    "repeticionesMin" -> CampoEjercicio.REPETICIONES_MIN
    "repeticionesMax" -> CampoEjercicio.REPETICIONES_MAX
    "descansoSegundos" -> CampoEjercicio.DESCANSO
    "cargaSugeridaKg" -> CampoEjercicio.CARGA_SUGERIDA
    "nota" -> CampoEjercicio.NOTA
    else -> null
}
