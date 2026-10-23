package com.glasser.android.feature.rutinas.data

import com.glasser.android.feature.rutinas.domain.BorradorDia
import com.glasser.android.feature.rutinas.domain.BorradorEjercicio
import com.glasser.android.feature.rutinas.domain.BorradorRutina
import com.glasser.android.feature.rutinas.domain.aBorrador
import com.glasser.android.testutil.APERTURAS
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_COACH
import com.glasser.android.testutil.PRESS_BANCA
import com.glasser.android.testutil.REMO
import com.glasser.android.testutil.rutinaDto
import java.time.Instant
import java.time.format.DateTimeParseException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RutinaMappersTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val catalogo = listOf(PRESS_BANCA, APERTURAS, REMO).associateBy { it.id }

    private val borrador = BorradorRutina(
        dias = listOf(
            BorradorDia(
                nombre = "Pecho",
                ejercicios = listOf(
                    BorradorEjercicio(PRESS_BANCA, 4, 8, 12, 90, cargaSugeridaKg = 60.5, pideRir = true, nota = "Pausa abajo"),
                    BorradorEjercicio(APERTURAS, 3, 12, 12, 60, cargaSugeridaKg = null, pideRir = false, nota = null),
                ),
            ),
            BorradorDia(
                nombre = "Espalda",
                ejercicios = listOf(BorradorEjercicio(REMO, 5, 5, 5, 180, cargaSugeridaKg = 0.0, pideRir = false)),
            ),
        ),
    )

    /** Lo que respondería el backend al guardar [request]: los mismos datos con ids nuevos. */
    private fun respuestaDelBackend(request: GuardarRutinaRequestDto) = RutinaDto(
        version = 3,
        fechaInicio = "2026-10-21T12:00:00Z",
        dias = request.dias.mapIndexed { i, dia ->
            DiaRutinaDto(
                id = "d-$i",
                nombre = dia.nombre,
                ejercicios = dia.ejercicios.mapIndexed { j, e ->
                    val delCatalogo = catalogo.getValue(e.ejercicioId)
                    EjercicioRutinaDto(
                        id = "e-$i-$j",
                        ejercicioId = e.ejercicioId,
                        nombre = delCatalogo.nombre,
                        grupoMuscular = delCatalogo.grupoMuscular.nombre,
                        series = e.series,
                        repeticionesMin = e.repeticionesMin,
                        repeticionesMax = e.repeticionesMax,
                        descansoSegundos = e.descansoSegundos,
                        cargaSugeridaKg = e.cargaSugeridaKg,
                        pideRir = e.pideRir,
                        nota = e.nota,
                    )
                },
            )
        },
    )

    @Test
    fun `el borrador pasa al request con los dias y ejercicios en el mismo orden`() {
        val request = borrador.toRequestDto()

        assertEquals(listOf("Pecho", "Espalda"), request.dias.map { it.nombre })
        assertEquals(listOf("e-press", "e-aperturas"), request.dias[0].ejercicios.map { it.ejercicioId })
        assertEquals(
            EjercicioRutinaRequestDto("e-press", 4, 8, 12, 90, 60.5, true, "Pausa abajo"),
            request.dias[0].ejercicios[0],
        )
    }

    @Test
    fun `ida y vuelta borrador, request, respuesta, Room y dominio devuelve el mismo borrador`() {
        val request = borrador.toRequestDto()

        val rutina = respuestaDelBackend(request).toEntidades(ID_ALUMNO, ID_COACH).toDomain()

        assertEquals(borrador, rutina.aBorrador(catalogo))
        assertEquals(request, rutina.aBorrador(catalogo)?.toRequestDto())
    }

    @Test
    fun `la carga y la nota nulas viajan como null explicito y la carga 0 como 0`() {
        val cuerpo = json.encodeToJsonElement(GuardarRutinaRequestDto.serializer(), borrador.toRequestDto()).jsonObject
        fun ejercicio(dia: Int, indice: Int): JsonObject =
            cuerpo.getValue("dias").jsonArray[dia].jsonObject.getValue("ejercicios").jsonArray[indice].jsonObject

        assertEquals(JsonNull, ejercicio(0, 1)["cargaSugeridaKg"])
        assertEquals(JsonNull, ejercicio(0, 1)["nota"])
        assertEquals("0.0", ejercicio(1, 0)["cargaSugeridaKg"].toString())
        assertEquals(JsonNull, ejercicio(1, 0)["nota"])
    }

    @Test
    fun `el request recorta nombres y notas, manda la nota en blanco como null y redondea la carga`() {
        val sucio = BorradorRutina(
            listOf(
                BorradorDia(
                    nombre = "  Piernas \n",
                    ejercicios = listOf(
                        BorradorEjercicio(REMO, 3, 10, 10, 90, cargaSugeridaKg = 0.1 + 0.2, pideRir = false, nota = "  Lento  "),
                        BorradorEjercicio(PRESS_BANCA, 3, 10, 10, 90, cargaSugeridaKg = null, pideRir = false, nota = " \n "),
                    ),
                ),
            ),
        )

        val dia = sucio.toRequestDto().dias.single()

        assertEquals("Piernas", dia.nombre)
        assertEquals(0.3, dia.ejercicios[0].cargaSugeridaKg)
        assertEquals("Lento", dia.ejercicios[0].nota)
        assertNull(dia.ejercicios[1].nota)
    }

    @Test
    fun `la respuesta pasa a Room con el orden de las listas y el coach de la sesion`() {
        val entidades = rutinaDto(version = 2, prefijo = "v2").toEntidades(ID_ALUMNO, ID_COACH)

        assertEquals(RutinaVigenteEntity(ID_ALUMNO, ID_COACH, 2, Instant.parse("2026-10-21T12:00:00Z").toEpochMilli()), entidades.rutina)
        assertEquals(listOf("v2-d1" to 0, "v2-d2" to 1), entidades.dias.map { it.id to it.orden })
        assertEquals(
            listOf(Triple("v2-e1", "v2-d1", 0), Triple("v2-e2", "v2-d1", 1), Triple("v2-e3", "v2-d2", 0)),
            entidades.ejercicios.map { Triple(it.id, it.diaId, it.orden) },
        )
        assertTrue(entidades.dias.all { it.alumnoId == ID_ALUMNO } && entidades.ejercicios.all { it.alumnoId == ID_ALUMNO })
    }

    @Test
    fun `Room a dominio ordena por la columna orden aunque las filas vengan desordenadas`() {
        val entidades = rutinaDto().toEntidades(ID_ALUMNO, ID_COACH)
        val desordenadas = entidades.copy(dias = entidades.dias.reversed(), ejercicios = entidades.ejercicios.reversed())

        val rutina = desordenadas.toDomain()

        assertEquals(listOf("Pecho", "Espalda"), rutina.dias.map { it.nombre })
        assertEquals(listOf("v1-e1", "v1-e2"), rutina.dias[0].ejercicios.map { it.id })
    }

    @Test
    fun `la carga y la nota nulas de la respuesta llegan nulas al dominio`() {
        val aperturas = rutinaDto().toEntidades(ID_ALUMNO, ID_COACH).toDomain().dias[0].ejercicios[1]

        assertNull(aperturas.cargaSugeridaKg)
        assertEquals("Lento", aperturas.nota)
        val press = rutinaDto().toEntidades(ID_ALUMNO, ID_COACH).toDomain().dias[0].ejercicios[0]
        assertEquals(60.5, press.cargaSugeridaKg)
        assertNull(press.nota)
    }

    @Test
    fun `la respuesta sin carga ni nota se deserializa con null`() {
        val cuerpo = """
            {"version":1,"fechaInicio":"2026-10-21T12:00:00.123456Z","dias":[{"id":"d","nombre":"Día 1",
            "ejercicios":[{"id":"e","ejercicioId":"e-press","nombre":"Press","grupoMuscular":"Pecho","series":3,
            "repeticionesMin":8,"repeticionesMax":12,"descansoSegundos":90,"cargaSugeridaKg":null,"pideRir":false}]}]}
        """.trimIndent()

        val rutina = json.decodeFromString(RutinaDto.serializer(), cuerpo).toEntidades(ID_ALUMNO, ID_COACH).toDomain()

        val ejercicio = rutina.dias.single().ejercicios.single()
        assertNull(ejercicio.cargaSugeridaKg)
        assertNull(ejercicio.nota)
        assertEquals(Instant.parse("2026-10-21T12:00:00.123Z"), rutina.fechaInicio)
    }

    @Test(expected = DateTimeParseException::class)
    fun `una fecha de inicio que no es ISO-8601 tira DateTimeParseException`() {
        rutinaDto(fechaInicio = "21/10/2026").toEntidades(ID_ALUMNO, ID_COACH)
    }

    @Test
    fun `aBorrador devuelve null si un ejercicio no esta en el catalogo local`() {
        val rutina = rutinaDto().toEntidades(ID_ALUMNO, ID_COACH).toDomain()

        assertNull(rutina.aBorrador(catalogo - "e-remo"))
    }
}
