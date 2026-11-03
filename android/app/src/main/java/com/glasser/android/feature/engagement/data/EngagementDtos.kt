package com.glasser.android.feature.engagement.data

import com.glasser.android.feature.nutricion.data.CentesimasSerializer
import kotlinx.serialization.Serializable

/*
 * DTOs de red del engagement, con los nombres de los records del backend (`domain/engagement/dto`). Los
 * decimales (`BigDecimal` en kg y la adherencia `Double` de 0 a 1 con 2 decimales) se leen como centésimas en
 * `Long` con [CentesimasSerializer], nunca a través de `Double`. Las fechas viajan como `AAAA-MM-DD`, los
 * instantes como ISO-8601 y los ids como UUID; los enums, como texto.
 */

/** `RachaResponse`. */
@Serializable
data class RachaResponseDto(
    val rachaActual: Int,
    val rachaMaxima: Int,
    val ultimaActividad: String? = null,
    val enRiesgoHoy: Boolean,
    val diasActivosEstaSemana: Int,
)

/** `ZonaHorariaRequest`: una zona IANA, por ejemplo `America/Argentina/Buenos_Aires`. */
@Serializable
data class ZonaHorariaRequestDto(val zona: String)

/** `AlertaResponse`. [tipo] es `INACTIVIDAD|SIN_ENTRENAR|RACHA_PERDIDA` y [estado], `ABIERTA|VISTA`. */
@Serializable
data class AlertaResponseDto(
    val id: String,
    val tipo: String,
    val estado: String,
    val semanaInicio: String,
    val creadaEn: String,
    val vistaEn: String? = null,
    val valor: Int? = null,
)

/** `AlumnoTableroResponse`: sin peso ni datos de salud. */
@Serializable
data class AlumnoTableroResponseDto(
    val alumnoId: String,
    val nombre: String,
    val entrenamientosSemana: Int,
    @Serializable(with = CentesimasSerializer::class) val adherenciaAlimentaria: Long? = null,
    val rachaActual: Int,
    val ultimaActividad: String? = null,
    val inactivo: Boolean,
    val alertas: List<AlertaResponseDto>,
)

/** `ResumenSemanalResponse`. */
@Serializable
data class ResumenSemanalResponseDto(
    val semanaInicio: String,
    val semanaFin: String,
    val entrenamientos: Int,
    val series: Int,
    @Serializable(with = CentesimasSerializer::class) val volumenKg: Long,
    val comidasRegistradas: Int,
    val comidasAsignadas: Int,
    @Serializable(with = CentesimasSerializer::class) val adherenciaAlimentaria: Long? = null,
    val rachaAlCierre: Int,
    @Serializable(with = CentesimasSerializer::class) val variacionPesoKg: Long? = null,
    val calculadoEn: String,
)
