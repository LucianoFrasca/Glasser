package com.glasser.android.feature.engagement.data

import com.glasser.android.feature.engagement.domain.Alerta
import com.glasser.android.feature.engagement.domain.AlertasDeAlumno
import com.glasser.android.feature.engagement.domain.AlumnoEnTablero
import com.glasser.android.feature.engagement.domain.EstadoDeAlerta
import com.glasser.android.feature.engagement.domain.Racha
import com.glasser.android.feature.engagement.domain.ResumenSemanal
import com.glasser.android.feature.engagement.domain.Tablero
import com.glasser.android.feature.engagement.domain.TipoDeAlerta
import com.glasser.android.feature.progreso.data.uuidCanonico
import java.time.Instant
import java.time.LocalDate

/*
 * Mappers explícitos del engagement: DTO de red → entidad de Room → modelo de dominio. Lo que llega del backend
 * se valida al mapear (ids UUID sin repetir, fechas e instantes ISO, enums conocidos, conteos no negativos,
 * adherencia de 0 a 1): un valor que no cumple tira `IllegalArgumentException` o `DateTimeParseException` y la descarga entera
 * se descarta, sin tocar Room.
 */

/** La racha del backend como fila de [alumnoId], bajada en [ahora]. */
fun RachaResponseDto.toEntity(alumnoId: String, ahora: Instant): RachaAlumnoEntity {
    require(rachaActual >= 0 && rachaMaxima >= rachaActual) { "Racha inválida" }
    require(diasActivosEstaSemana in 0..DIAS_DE_LA_SEMANA) { "Días activos fuera de rango" }
    return RachaAlumnoEntity(
        alumnoId = alumnoId,
        rachaActual = rachaActual,
        rachaMaxima = rachaMaxima,
        ultimaActividad = ultimaActividad?.let(::fechaIso),
        enRiesgoHoy = enRiesgoHoy,
        diasActivosEstaSemana = diasActivosEstaSemana,
        actualizadaEnMillis = ahora.toEpochMilli(),
    )
}

fun RachaAlumnoEntity.toDomain(): Racha = Racha(
    actual = rachaActual,
    maxima = rachaMaxima,
    ultimaActividad = ultimaActividad?.let(LocalDate::parse),
    enRiesgoHoy = enRiesgoHoy,
    diasActivosEstaSemana = diasActivosEstaSemana,
    actualizadaEn = Instant.ofEpochMilli(actualizadaEnMillis),
)

/** Las filas del tablero y sus alertas abiertas, listas para reemplazar la copia local. */
data class TableroDescargado(val filas: List<TableroAlumnoEntity>, val alertas: List<TableroAlertaEntity>)

/**
 * El tablero de [coachId] en el orden de la respuesta. Un alumnoId o un id de alerta repetido descarta la descarga
 * antes de la transacción: Room lo rechazaría por clave duplicada.
 */
fun List<AlumnoTableroResponseDto>.toTableroDescargado(coachId: String): TableroDescargado {
    val filas = mapIndexed { orden, fila -> fila.toEntity(coachId, orden) }
    val alertas = zip(filas).flatMap { (fila, entidad) ->
        fila.alertas.mapIndexed { orden, alerta -> alerta.toTableroEntity(coachId, entidad.alumnoId, orden) }
    }
    exigirSinRepetidos(filas.map { it.alumnoId })
    exigirSinRepetidos(alertas.map { it.id })
    return TableroDescargado(filas, alertas)
}

/** Las alertas de [alumnoId] para [coachId] en el orden de la respuesta, sin ids repetidos. */
fun List<AlertaResponseDto>.toAlertasDeAlumno(coachId: String, alumnoId: String): List<AlertaAlumnoEntity> =
    mapIndexed { orden, alerta -> alerta.toEntity(coachId, alumnoId, orden) }
        .also { alertas -> exigirSinRepetidos(alertas.map { it.id }) }

/** Una fila del tablero de [coachId] en la posición [orden]. Sus alertas se mapean aparte. */
fun AlumnoTableroResponseDto.toEntity(coachId: String, orden: Int): TableroAlumnoEntity {
    require(entrenamientosSemana >= 0 && rachaActual >= 0) { "Conteo negativo" }
    return TableroAlumnoEntity(
        coachId = coachId,
        alumnoId = uuidCanonico(alumnoId),
        orden = orden,
        nombre = nombre,
        entrenamientosSemana = entrenamientosSemana,
        adherenciaCentesimas = adherenciaAlimentaria?.also(::exigirAdherencia),
        rachaActual = rachaActual,
        ultimaActividad = ultimaActividad?.let(::fechaIso),
        inactivo = inactivo,
    )
}

/** Una alerta abierta de la fila de [alumnoId] del tablero de [coachId]. */
fun AlertaResponseDto.toTableroEntity(coachId: String, alumnoId: String, orden: Int): TableroAlertaEntity {
    val alerta = validada()
    return TableroAlertaEntity(
        coachId = coachId,
        id = alerta.id,
        alumnoId = alumnoId,
        orden = orden,
        tipo = alerta.tipo,
        estado = alerta.estado,
        semanaInicio = alerta.semanaInicio,
        creadaEnMillis = alerta.creadaEnMillis,
        vistaEnMillis = alerta.vistaEnMillis,
        valor = valor,
    )
}

/** Una alerta de la lista de [alumnoId] para [coachId]. */
fun AlertaResponseDto.toEntity(coachId: String, alumnoId: String, orden: Int): AlertaAlumnoEntity {
    val alerta = validada()
    return AlertaAlumnoEntity(
        coachId = coachId,
        id = alerta.id,
        alumnoId = alumnoId,
        orden = orden,
        tipo = alerta.tipo,
        estado = alerta.estado,
        semanaInicio = alerta.semanaInicio,
        creadaEnMillis = alerta.creadaEnMillis,
        vistaEnMillis = alerta.vistaEnMillis,
        valor = valor,
    )
}

/** La alerta tal como la respondió el backend, ya validada, de [alumnoId]. */
fun AlertaResponseDto.toDomain(alumnoId: String): Alerta {
    val datos = validada()
    return alerta(datos.id, alumnoId, datos.tipo, datos.estado, datos.semanaInicio, datos.creadaEnMillis, datos.vistaEnMillis, valor)
}

fun TableroConAlumnosFila.toDomain(): Tablero = Tablero(
    alumnos = alumnos.sortedBy { it.alumno.orden }.map { fila ->
        val alumno = fila.alumno
        AlumnoEnTablero(
            alumnoId = alumno.alumnoId,
            nombre = alumno.nombre,
            entrenamientosSemana = alumno.entrenamientosSemana,
            adherenciaCentesimas = alumno.adherenciaCentesimas,
            rachaActual = alumno.rachaActual,
            ultimaActividad = alumno.ultimaActividad?.let(LocalDate::parse),
            inactivo = alumno.inactivo,
            // La relación es por alumnoId: se descartan las de otro coach (regla 3).
            alertasAbiertas = fila.alertas.filter { it.coachId == marca.coachId }.sortedBy { it.orden }.map { it.toDomain() },
        )
    },
    actualizadoEn = Instant.ofEpochMilli(marca.actualizadoEnMillis),
)

fun AlertasDescargadasFila.toDomain(): AlertasDeAlumno = AlertasDeAlumno(
    alertas = alertas.filter { it.coachId == marca.coachId }.sortedBy { it.orden }.map { it.toDomain() },
    actualizadasEn = Instant.ofEpochMilli(marca.actualizadoEnMillis),
)

fun TableroAlertaEntity.toDomain(): Alerta =
    alerta(id, alumnoId, tipo, estado, semanaInicio, creadaEnMillis, vistaEnMillis, valor)

fun AlertaAlumnoEntity.toDomain(): Alerta =
    alerta(id, alumnoId, tipo, estado, semanaInicio, creadaEnMillis, vistaEnMillis, valor)

/** El resumen del backend como fila de [alumnoId], bajado en [ahora]. */
fun ResumenSemanalResponseDto.toEntity(alumnoId: String, ahora: Instant): ResumenSemanalEntity {
    val inicio = LocalDate.parse(semanaInicio)
    val fin = LocalDate.parse(semanaFin)
    require(fin == inicio.plusDays((DIAS_DE_LA_SEMANA - 1).toLong())) { "La semana no va de lunes a domingo" }
    require(listOf(entrenamientos, series, comidasRegistradas, comidasAsignadas, rachaAlCierre).all { it >= 0 }) { "Conteo negativo" }
    require(volumenKg >= 0) { "Volumen negativo" }
    return ResumenSemanalEntity(
        alumnoId = alumnoId,
        semanaInicio = inicio.toString(),
        semanaFin = fin.toString(),
        entrenamientos = entrenamientos,
        series = series,
        volumenCentesimasKg = volumenKg,
        comidasRegistradas = comidasRegistradas,
        comidasAsignadas = comidasAsignadas,
        adherenciaCentesimas = adherenciaAlimentaria?.also(::exigirAdherencia),
        rachaAlCierre = rachaAlCierre,
        variacionPesoCentesimasKg = variacionPesoKg,
        calculadoEnMillis = Instant.parse(calculadoEn).toEpochMilli(),
        actualizadoEnMillis = ahora.toEpochMilli(),
    )
}

fun ResumenSemanalEntity.toDomain(): ResumenSemanal = ResumenSemanal(
    alumnoId = alumnoId,
    semanaInicio = LocalDate.parse(semanaInicio),
    semanaFin = LocalDate.parse(semanaFin),
    entrenamientos = entrenamientos,
    series = series,
    volumenCentesimasKg = volumenCentesimasKg,
    comidasRegistradas = comidasRegistradas,
    comidasAsignadas = comidasAsignadas,
    adherenciaCentesimas = adherenciaCentesimas,
    rachaAlCierre = rachaAlCierre,
    variacionPesoCentesimasKg = variacionPesoCentesimasKg,
    calculadoEn = Instant.ofEpochMilli(calculadoEnMillis),
    actualizadoEn = Instant.ofEpochMilli(actualizadoEnMillis),
)

/** Los campos de una alerta ya validados y normalizados, comunes a las dos tablas. */
private class AlertaValidada(
    val id: String,
    val tipo: String,
    val estado: String,
    val semanaInicio: String,
    val creadaEnMillis: Long,
    val vistaEnMillis: Long?,
)

private fun AlertaResponseDto.validada(): AlertaValidada {
    val estadoValido = EstadoDeAlerta.valueOf(estado)
    val vista = vistaEn?.let { Instant.parse(it).toEpochMilli() }
    // Como el CHECK del backend: vistaEn existe si y solo si la alerta está VISTA (D-158).
    require((estadoValido == EstadoDeAlerta.VISTA) == (vista != null)) { "Estado y vistaEn no coinciden" }
    require(valor == null || valor >= 0) { "Valor negativo" }
    return AlertaValidada(
        id = uuidCanonico(id),
        tipo = TipoDeAlerta.valueOf(tipo).name,
        estado = estadoValido.name,
        semanaInicio = fechaIso(semanaInicio),
        creadaEnMillis = Instant.parse(creadaEn).toEpochMilli(),
        vistaEnMillis = vista,
    )
}

private fun alerta(
    id: String,
    alumnoId: String,
    tipo: String,
    estado: String,
    semanaInicio: String,
    creadaEnMillis: Long,
    vistaEnMillis: Long?,
    valor: Int?,
) = Alerta(
    id = id,
    alumnoId = alumnoId,
    tipo = TipoDeAlerta.valueOf(tipo),
    estado = EstadoDeAlerta.valueOf(estado),
    semanaInicio = LocalDate.parse(semanaInicio),
    creadaEn = Instant.ofEpochMilli(creadaEnMillis),
    vistaEn = vistaEnMillis?.let(Instant::ofEpochMilli),
    valor = valor,
)

/** Ids ya canónicos: dos iguales serían la misma clave en Room. El mensaje no lleva los valores. */
private fun exigirSinRepetidos(ids: List<String>) {
    require(ids.size == ids.toSet().size) { "Ids repetidos en la respuesta" }
}

/** La fecha en forma canónica `AAAA-MM-DD`; tira `DateTimeParseException` si no lo es. */
private fun fechaIso(texto: String): String = LocalDate.parse(texto).toString()

/** La adherencia es una proporción de 0 a 1: en centésimas, de 0 a 100. */
private fun exigirAdherencia(centesimas: Long) {
    require(centesimas in 0..CENTESIMAS_DE_UNO) { "Adherencia fuera de rango" }
}

private const val DIAS_DE_LA_SEMANA = 7
private const val CENTESIMAS_DE_UNO = 100L
