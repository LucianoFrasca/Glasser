package com.glasser.android.feature.progreso.data

import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.feature.progreso.domain.EstadoDeFoto
import com.glasser.android.feature.progreso.domain.EstadoDePeso
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** DTOs, payloads y mappers del progreso: kg exactos con 1 decimal, validación de lo que llega y estados. */
class ProgresoMappersTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun elPesoSeEscribeConUnDecimalExactoYElPayloadLlevaLaFecha() {
        assertEquals("""{"id":"$ID","kg":72.5}""", json.encodeToString(RegistrarPesoRequestDto(ID, 725)))
        assertEquals("""{"id":"$ID","kg":80.0}""", json.encodeToString(RegistrarPesoRequestDto(ID, 800)))
        assertEquals(
            """{"fecha":"2026-10-30","cuerpo":{"id":"$ID","kg":72.5}}""",
            json.encodeToString(PesoRegistradoPayload("2026-10-30", RegistrarPesoRequestDto(ID, 725))),
        )
        assertEquals("""{"id":"$ID","fecha":"2026-10-30"}""", json.encodeToString(FotoSubidaPayload(ID, "2026-10-30")))
    }

    @Test
    fun losKgDelBackendSeLeenSinPasarPorDouble() {
        fun leer(kg: String) = json.decodeFromString<RegistroPesoResponseDto>("""{"id":"$ID","fecha":"2026-10-30","kg":$kg}""").kg

        assertEquals(725, leer("72.5"))
        assertEquals(725, leer("72.50"))
        assertEquals(800, leer("80"))
        assertThrows(SerializationException::class.java) { leer("72.55") }
        assertThrows(SerializationException::class.java) { leer("\"72.5\"") }
    }

    @Test
    fun unPesoDelBackendPasaAFilaDelAlumnoDeLaSesion() {
        val fila = RegistroPesoResponseDto(ID.uppercase(), "2026-10-30", 725).toEntity("alumno-1")

        assertEquals(RegistroPesoEntity(ID, "alumno-1", "2026-10-30", 725), fila)
    }

    @Test
    fun unaFotoDelBackendPasaAFilaSinArchivo() {
        val fila = FotoProgresoResponseDto(ID, "2026-10-30", "2026-10-30T12:00:00.5Z").toEntity("alumno-1")

        assertEquals(FotoProgresoEntity(ID, "alumno-1", "2026-10-30", Instant.parse("2026-10-30T12:00:00.5Z").toEpochMilli(), null), fila)
    }

    @Test
    fun unIdQueNoEsUuidOUnaFechaInvalidaSeRechazan() {
        // El id de una foto es el nombre de su archivo: nada que no sea un UUID puede armar una ruta.
        assertThrows(IllegalArgumentException::class.java) { FotoProgresoResponseDto("../../x", "2026-10-30", "2026-10-30T12:00:00Z").toEntity("a") }
        assertThrows(IllegalArgumentException::class.java) { FotoProgresoResponseDto("1-1-1-1-1", "2026-10-30", "2026-10-30T12:00:00Z").toEntity("a") }
        assertThrows(DateTimeParseException::class.java) { RegistroPesoResponseDto(ID, "30/10/2026", 725).toEntity("a") }
        assertThrows(DateTimeParseException::class.java) { FotoProgresoResponseDto(ID, "2026-10-30", "ayer").toEntity("a") }
    }

    @Test
    fun elEstadoSaleDeLaFilaDeLaCola() {
        val peso = RegistroPesoEntity(ID, "a", "2026-10-30", 725)

        assertEquals(EstadoDePeso.ENVIADO, RegistroPesoConEnvioFila(peso, null).toDomain().estado)
        assertEquals(EstadoDePeso.PENDIENTE, RegistroPesoConEnvioFila(peso, EstadoOutbox.PENDIENTE).toDomain().estado)
        assertEquals(EstadoDePeso.ERROR, RegistroPesoConEnvioFila(peso, EstadoOutbox.ERROR).toDomain().estado)
        assertEquals(LocalDate.of(2026, 10, 30), RegistroPesoConEnvioFila(peso, null).toDomain().fecha)

        val foto = FotoProgresoEntity(ID, "a", "2026-10-30", 1_000L, bytesLocal = 10L)
        assertEquals(EstadoDeFoto.SUBIDA, FotoProgresoConEnvioFila(foto, null).toDomain { "ruta/$it" }.estado)
        assertEquals(EstadoDeFoto.PENDIENTE_DE_SUBIDA, FotoProgresoConEnvioFila(foto, EstadoOutbox.PENDIENTE).toDomain { "" }.estado)
        assertEquals(EstadoDeFoto.ERROR, FotoProgresoConEnvioFila(foto, EstadoOutbox.ERROR).toDomain { "" }.estado)
    }

    @Test
    fun laRutaSoloEstaSiElArchivoEstaEnElCelular() {
        val conArchivo = FotoProgresoEntity(ID, "a", "2026-10-30", 1_000L, bytesLocal = 10L)

        assertEquals("ruta/$ID", FotoProgresoConEnvioFila(conArchivo, null).toDomain { "ruta/$it" }.rutaLocal)
        assertNull(FotoProgresoConEnvioFila(conArchivo.copy(bytesLocal = null), null).toDomain { "ruta/$it" }.rutaLocal)
    }

    private companion object {
        const val ID = "0b1c2d3e-4f50-4a6b-8c7d-9e0f1a2b3c4d"
    }
}
