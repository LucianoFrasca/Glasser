package com.glasser.android.feature.engagement.data

import com.glasser.android.feature.engagement.domain.EstadoDeAlerta
import com.glasser.android.feature.engagement.domain.TipoDeAlerta
import com.glasser.android.testutil.ID_ALERTA
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_COACH
import com.glasser.android.testutil.ID_OTRO_COACH
import com.glasser.android.testutil.alertaDto
import com.glasser.android.testutil.filaTableroDto
import com.glasser.android.testutil.rachaDto
import com.glasser.android.testutil.resumenDto
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** DTO → entidad → dominio del engagement: decimales exactos en centésimas, validación y aislamiento por coach. */
class EngagementMappersTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val ahora = Instant.parse("2026-11-03T12:00:00Z")

    @Test
    fun elResumenSeLeeDelJsonEnCentesimasSinPasarPorDouble() {
        val dto = json.decodeFromString<ResumenSemanalResponseDto>(
            """{"semanaInicio":"2026-10-26","semanaFin":"2026-11-01","entrenamientos":4,"series":52,
            "volumenKg":12345.5,"comidasRegistradas":17,"comidasAsignadas":21,"adherenciaAlimentaria":0.81,
            "rachaAlCierre":6,"variacionPesoKg":-0.8,"calculadoEn":"2026-11-02T08:14:00.123456Z"}""",
        )

        val resumen = dto.toEntity(ID_ALUMNO, ahora).toDomain()

        assertEquals(1_234_550L, resumen.volumenCentesimasKg)
        assertEquals(81L, resumen.adherenciaCentesimas)
        assertEquals(-80L, resumen.variacionPesoCentesimasKg)
        assertEquals(LocalDate.parse("2026-11-01"), resumen.semanaFin)
        assertEquals(Instant.parse("2026-11-02T08:14:00.123Z"), resumen.calculadoEn)
    }

    @Test
    fun losNullsDelResumenSiguenSiendoNull() {
        val dto = json.decodeFromString<ResumenSemanalResponseDto>(
            """{"semanaInicio":"2026-10-26","semanaFin":"2026-11-01","entrenamientos":0,"series":0,"volumenKg":0,
            "comidasRegistradas":0,"comidasAsignadas":0,"adherenciaAlimentaria":null,"rachaAlCierre":0,
            "variacionPesoKg":null,"calculadoEn":"2026-11-02T08:14:00Z"}""",
        )

        val resumen = dto.toEntity(ID_ALUMNO, ahora).toDomain()

        assertNull(resumen.adherenciaCentesimas)
        assertNull(resumen.variacionPesoCentesimasKg)
        assertEquals(0L, resumen.volumenCentesimasKg)
    }

    @Test
    fun unaAdherenciaConMasDeDosDecimalesNoSeRedondeaEnSilencio() {
        assertThrows(SerializationException::class.java) {
            json.decodeFromString<AlumnoTableroResponseDto>(
                """{"alumnoId":"$ID_ALUMNO","nombre":"Ana","entrenamientosSemana":1,"adherenciaAlimentaria":0.333,
                "rachaActual":1,"ultimaActividad":null,"inactivo":false,"alertas":[]}""",
            )
        }
    }

    @Test
    fun unaAdherenciaFueraDeRangoOUnaSemanaQueNoVaDeLunesADomingoSeRechazan() {
        assertThrows(IllegalArgumentException::class.java) {
            filaTableroDto(adherencia = 101).toEntity(ID_COACH, 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            resumenDto().copy(semanaFin = "2026-10-31").toEntity(ID_ALUMNO, ahora)
        }
    }

    @Test
    fun laRachaSeValidaYGuardaLaHoraDeDescarga() {
        val racha = rachaDto(ultimaActividad = null).toEntity(ID_ALUMNO, ahora).toDomain()

        assertNull(racha.ultimaActividad)
        assertEquals(ahora, racha.actualizadaEn)
        assertThrows(IllegalArgumentException::class.java) { rachaDto(diasActivosEstaSemana = 8).toEntity(ID_ALUMNO, ahora) }
        assertThrows(DateTimeParseException::class.java) { rachaDto(ultimaActividad = "01/11/2026").toEntity(ID_ALUMNO, ahora) }
    }

    @Test
    fun unaAlertaSeValidaContraSuEstado() {
        val vista = alertaDto(estado = "VISTA", vistaEn = "2026-11-01T10:00:00Z", tipo = "RACHA_PERDIDA", valor = 5)
            .toEntity(ID_COACH, ID_ALUMNO, 0).toDomain()

        assertEquals(TipoDeAlerta.RACHA_PERDIDA, vista.tipo)
        assertEquals(EstadoDeAlerta.VISTA, vista.estado)
        assertEquals(5, vista.valor)
        // Vista sin vistaEn, abierta con vistaEn, un estado desconocido o un id que no es UUID: se rechazan.
        assertThrows(IllegalArgumentException::class.java) { alertaDto(estado = "VISTA").toEntity(ID_COACH, ID_ALUMNO, 0) }
        assertThrows(IllegalArgumentException::class.java) {
            alertaDto(vistaEn = "2026-11-01T10:00:00Z").toEntity(ID_COACH, ID_ALUMNO, 0)
        }
        assertThrows(IllegalArgumentException::class.java) { alertaDto(estado = "CERRADA").toEntity(ID_COACH, ID_ALUMNO, 0) }
        assertThrows(IllegalArgumentException::class.java) { alertaDto(id = "1").toEntity(ID_COACH, ID_ALUMNO, 0) }
    }

    @Test
    fun lasAlertasDeOtroCoachNoEntranAlTableroNiALaLista() {
        val propia = alertaDto(ID_ALERTA).toTableroEntity(ID_COACH, ID_ALUMNO, 0)
        val ajena = propia.copy(coachId = ID_OTRO_COACH, id = "otra")
        val fila = TableroConAlumnosFila(
            TableroCoachEntity(ID_COACH, 1_000L),
            listOf(
                TableroAlumnoConAlertasFila(
                    filaTableroDto().toEntity(ID_COACH, 0),
                    listOf(ajena, propia),
                ),
            ),
        )
        val lista = AlertasDescargadasFila(
            AlertasDescargadasEntity(ID_COACH, ID_ALUMNO, 1_000L),
            listOf(
                alertaDto(ID_ALERTA).toEntity(ID_OTRO_COACH, ID_ALUMNO, 0),
                alertaDto(ID_ALERTA).toEntity(ID_COACH, ID_ALUMNO, 1),
            ),
        )

        assertEquals(listOf(ID_ALERTA), fila.toDomain().alumnos.single().alertasAbiertas.map { it.id })
        assertEquals(1, lista.toDomain().alertas.size)
    }
}
