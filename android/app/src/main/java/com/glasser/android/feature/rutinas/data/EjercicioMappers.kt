package com.glasser.android.feature.rutinas.data

import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import java.util.Locale

// Mappers explícitos entre las tres representaciones del catálogo: DTO de red, entidad de Room y
// modelo de dominio. Ninguna se reutiliza como otra.

private const val CON_ACENTO = "áéíóúüñ"
private const val SIN_ACENTO = "aeiouun"

/**
 * La misma regla que `normalizar_busqueda` del backend (D-31): minúsculas y sin las vocales con
 * tilde, la diéresis ni la ñ. Se aplica al nombre al guardarlo y al texto que busca el usuario, así
 * "BÍCEPS" y "biceps" encuentran "Curl de bíceps".
 */
fun normalizarBusqueda(texto: String): String =
    texto.lowercase(Locale.ROOT).map { c ->
        val i = CON_ACENTO.indexOf(c)
        if (i >= 0) SIN_ACENTO[i] else c
    }.joinToString("")

fun GrupoMuscularDto.toEntity(): GrupoMuscularEntity = GrupoMuscularEntity(id = id, nombre = nombre)

fun EjercicioDto.toEntity(): EjercicioEntity = EjercicioEntity(
    id = id,
    nombre = nombre,
    nombreBusqueda = normalizarBusqueda(nombre),
    grupoMuscularId = grupoMuscular.id,
)

fun GrupoMuscularEntity.toDomain(): GrupoMuscular = GrupoMuscular(id = id, nombre = nombre)

fun EjercicioConGrupoFila.toDomain(): Ejercicio = Ejercicio(
    id = id,
    nombre = nombre,
    grupoMuscular = GrupoMuscular(id = grupoMuscularId, nombre = grupoMuscularNombre),
)
