package com.glasser.android.feature.rutinas.data

import com.glasser.android.feature.rutinas.domain.BorradorRutina
import com.glasser.android.feature.rutinas.domain.DiaDeRutina
import com.glasser.android.feature.rutinas.domain.EjercicioDeRutina
import com.glasser.android.feature.rutinas.domain.Rutina
import com.glasser.android.feature.rutinas.domain.notaNormalizada
import java.time.Instant
import kotlin.math.roundToLong

// Mappers explícitos entre las tres representaciones de la rutina: DTO de red, entidades de Room y
// modelo de dominio. Ninguna se reutiliza como otra.

/** Las filas de las tres tablas que representan la versión vigente de un alumno. */
data class RutinaVigenteEntidades(
    val rutina: RutinaVigenteEntity,
    val dias: List<DiaRutinaVigenteEntity>,
    val ejercicios: List<EjercicioRutinaVigenteEntity>,
)

/**
 * El borrador como request. Los nombres de día y las notas viajan sin los espacios de los extremos
 * (las cotas de largo del backend se aplican sobre el texto recibido) y la nota en blanco viaja como
 * `null` (D-39). La carga se redondea a 2 decimales para que un `Double` como 0.30000000000000004 no
 * llegue con más decimales de los que acepta el backend.
 */
fun BorradorRutina.toRequestDto(): GuardarRutinaRequestDto = GuardarRutinaRequestDto(
    dias = dias.map { dia ->
        DiaRutinaRequestDto(
            nombre = dia.nombre.trim(),
            ejercicios = dia.ejercicios.map { e ->
                EjercicioRutinaRequestDto(
                    ejercicioId = e.ejercicio.id,
                    series = e.series,
                    repeticionesMin = e.repeticionesMin,
                    repeticionesMax = e.repeticionesMax,
                    descansoSegundos = e.descansoSegundos,
                    cargaSugeridaKg = e.cargaSugeridaKg?.let { kg -> (kg * 100).roundToLong() / 100.0 },
                    pideRir = e.pideRir,
                    nota = notaNormalizada(e.nota),
                )
            },
        )
    },
)

/**
 * La respuesta como filas de Room del alumno [alumnoId], traída por el coach [coachId] (`null` si la
 * trajo el propio alumno, D-58). El orden de las listas pasa a la columna `orden`. Tira
 * `DateTimeParseException` si [RutinaDto.fechaInicio] no es ISO-8601.
 */
fun RutinaDto.toEntidades(alumnoId: String, coachId: String?): RutinaVigenteEntidades =
    RutinaVigenteEntidades(
        rutina = RutinaVigenteEntity(
            alumnoId = alumnoId,
            coachId = coachId,
            version = version,
            fechaInicioMillis = Instant.parse(fechaInicio).toEpochMilli(),
        ),
        dias = dias.mapIndexed { orden, dia ->
            DiaRutinaVigenteEntity(id = dia.id, alumnoId = alumnoId, orden = orden, nombre = dia.nombre)
        },
        ejercicios = dias.flatMap { dia ->
            dia.ejercicios.mapIndexed { orden, e ->
                EjercicioRutinaVigenteEntity(
                    id = e.id,
                    diaId = dia.id,
                    alumnoId = alumnoId,
                    orden = orden,
                    ejercicioId = e.ejercicioId,
                    nombre = e.nombre,
                    grupoMuscular = e.grupoMuscular,
                    series = e.series,
                    repeticionesMin = e.repeticionesMin,
                    repeticionesMax = e.repeticionesMax,
                    descansoSegundos = e.descansoSegundos,
                    cargaSugeridaKg = e.cargaSugeridaKg,
                    pideRir = e.pideRir,
                    nota = e.nota,
                )
            }
        },
    )

fun RutinaVigenteFila.toDomain(): Rutina = RutinaVigenteEntidades(
    rutina = rutina,
    dias = dias.map { it.dia },
    ejercicios = dias.flatMap { it.ejercicios },
).toDomain()

/** Días y ejercicios ordenados por `orden`: Room no garantiza el orden de las relaciones. */
fun RutinaVigenteEntidades.toDomain(): Rutina {
    val ejerciciosPorDia = ejercicios.groupBy { it.diaId }
    return Rutina(
        version = rutina.version,
        fechaInicio = Instant.ofEpochMilli(rutina.fechaInicioMillis),
        dias = dias.sortedBy { it.orden }.map { dia ->
            DiaDeRutina(
                id = dia.id,
                nombre = dia.nombre,
                ejercicios = ejerciciosPorDia[dia.id].orEmpty().sortedBy { it.orden }.map { it.toDomain() },
            )
        },
    )
}

private fun EjercicioRutinaVigenteEntity.toDomain(): EjercicioDeRutina = EjercicioDeRutina(
    id = id,
    ejercicioId = ejercicioId,
    nombre = nombre,
    grupoMuscular = grupoMuscular,
    series = series,
    repeticionesMin = repeticionesMin,
    repeticionesMax = repeticionesMax,
    descansoSegundos = descansoSegundos,
    cargaSugeridaKg = cargaSugeridaKg,
    pideRir = pideRir,
    nota = nota,
)
