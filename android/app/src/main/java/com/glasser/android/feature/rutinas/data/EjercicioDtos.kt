package com.glasser.android.feature.rutinas.data

import kotlinx.serialization.Serializable

// DTOs del contrato del catálogo del backend (com.glasser.domain.ejercicio.dto). Son la
// representación de red: distinta de la entidad de Room y del modelo de dominio. Los mappers están
// en [EjercicioMappers]. Los ids son UUID del backend y viajan como texto.

/** `GrupoMuscularResponse`. */
@Serializable
data class GrupoMuscularDto(
    val id: String,
    val nombre: String,
)

/** `EjercicioResponse`. */
@Serializable
data class EjercicioDto(
    val id: String,
    val nombre: String,
    val grupoMuscular: GrupoMuscularDto,
)

/** `EjerciciosPaginaResponse`: página ordenada por nombre (D-32). [pagina] arranca en 0. */
@Serializable
data class EjerciciosPaginaDto(
    val contenido: List<EjercicioDto>,
    val pagina: Int,
    val tamanio: Int,
    val totalElementos: Long,
    val totalPaginas: Int,
)
