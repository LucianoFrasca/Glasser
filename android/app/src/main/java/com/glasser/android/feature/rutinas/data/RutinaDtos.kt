package com.glasser.android.feature.rutinas.data

import kotlinx.serialization.Serializable

// DTOs del contrato de rutinas del backend (com.glasser.domain.rutina.dto). Son la representación
// de red: distinta de la entidad de Room y del modelo de dominio. Los mappers están en
// [RutinaMappers]. Los ids son UUID y viajan como texto; las cargas (`BigDecimal` en el backend)
// viajan como número JSON.

/** `GuardarRutinaRequest`: la rutina completa. El orden de las listas es el orden de ejecución. */
@Serializable
data class GuardarRutinaRequestDto(
    val dias: List<DiaRutinaRequestDto>,
)

/** `DiaRutinaRequest`. */
@Serializable
data class DiaRutinaRequestDto(
    val nombre: String,
    val ejercicios: List<EjercicioRutinaRequestDto>,
)

/**
 * `EjercicioRutinaRequest`. [cargaSugeridaKg] y [nota] viajan como `null` explícito cuando no hay
 * valor (`null` y 0 no significan lo mismo, D-39).
 */
@Serializable
data class EjercicioRutinaRequestDto(
    val ejercicioId: String,
    val series: Int,
    val repeticionesMin: Int,
    val repeticionesMax: Int,
    val descansoSegundos: Int,
    val cargaSugeridaKg: Double?,
    val pideRir: Boolean,
    val nota: String?,
)

/**
 * `RutinaResponse`: una versión con sus días y ejercicios. [fechaInicio] llega como texto ISO-8601
 * (`Instant` del backend) y se parsea en el mapper, como en [com.glasser.android.feature.alumnos.data.AlumnoDto].
 */
@Serializable
data class RutinaDto(
    val version: Int,
    val fechaInicio: String,
    val dias: List<DiaRutinaDto>,
)

/** `DiaRutinaResponse`. */
@Serializable
data class DiaRutinaDto(
    val id: String,
    val nombre: String,
    val ejercicios: List<EjercicioRutinaDto>,
)

/** `EjercicioRutinaResponse`. [grupoMuscular] es el nombre del grupo, sin su id. */
@Serializable
data class EjercicioRutinaDto(
    val id: String,
    val ejercicioId: String,
    val nombre: String,
    val grupoMuscular: String,
    val series: Int,
    val repeticionesMin: Int,
    val repeticionesMax: Int,
    val descansoSegundos: Int,
    val cargaSugeridaKg: Double? = null,
    val pideRir: Boolean,
    val nota: String? = null,
)
