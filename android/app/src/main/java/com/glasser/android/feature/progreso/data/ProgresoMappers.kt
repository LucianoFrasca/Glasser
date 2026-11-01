package com.glasser.android.feature.progreso.data

import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.feature.progreso.domain.EstadoDeFoto
import com.glasser.android.feature.progreso.domain.EstadoDePeso
import com.glasser.android.feature.progreso.domain.FotoDeProgreso
import com.glasser.android.feature.progreso.domain.RegistroDePeso
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/*
 * Mappers explícitos del progreso: DTO de red → entidad de Room → modelo de dominio. Lo que llega del
 * backend se valida al mapear (id UUID, fecha ISO, instante ISO): un valor que no cumple tira
 * `IllegalArgumentException` o `DateTimeParseException` y el refresco entero se descarta.
 */

/** Sin fila en la cola es enviado; `ERROR` es rechazado; cualquier otra (pendiente) es sin enviar (D-128). */
fun RegistroPesoConEnvioFila.toDomain(): RegistroDePeso = RegistroDePeso(
    id = peso.id,
    fecha = LocalDate.parse(peso.fecha),
    decimasKg = peso.decimasKg,
    estado = when (estadoEnvio) {
        null -> EstadoDePeso.ENVIADO
        EstadoOutbox.ERROR -> EstadoDePeso.ERROR
        else -> EstadoDePeso.PENDIENTE
    },
)

/** Como el peso, con la ruta del archivo si está en el celular ([rutaDe] la arma desde el id). */
fun FotoProgresoConEnvioFila.toDomain(rutaDe: (String) -> String): FotoDeProgreso = FotoDeProgreso(
    id = foto.id,
    fecha = LocalDate.parse(foto.fecha),
    creadaEn = Instant.ofEpochMilli(foto.creadoEnMillis),
    rutaLocal = foto.bytesLocal?.let { rutaDe(foto.id) },
    estado = when (estadoEnvio) {
        null -> EstadoDeFoto.SUBIDA
        EstadoOutbox.ERROR -> EstadoDeFoto.ERROR
        else -> EstadoDeFoto.PENDIENTE_DE_SUBIDA
    },
)

/** Un peso del backend como fila de [alumnoId]. */
fun RegistroPesoResponseDto.toEntity(alumnoId: String): RegistroPesoEntity = RegistroPesoEntity(
    id = uuidCanonico(id),
    alumnoId = alumnoId,
    fecha = LocalDate.parse(fecha).toString(),
    decimasKg = kg,
)

/** Los metadatos de una foto del backend como fila de [alumnoId], todavía sin archivo en el celular. */
fun FotoProgresoResponseDto.toEntity(alumnoId: String): FotoProgresoEntity = FotoProgresoEntity(
    id = uuidCanonico(id),
    alumnoId = alumnoId,
    fecha = LocalDate.parse(fecha).toString(),
    creadoEnMillis = Instant.parse(creadoEn).toEpochMilli(),
    bytesLocal = null,
)

/**
 * El UUID en su forma canónica (minúsculas con guiones). El id de una foto es el nombre de su archivo, así
 * que un id del backend que no es UUID nunca llega a armar una ruta.
 */
internal fun uuidCanonico(id: String): String = UUID.fromString(id).toString().also {
    require(it.equals(id, ignoreCase = true)) { "El id no es un UUID canónico" }
}
