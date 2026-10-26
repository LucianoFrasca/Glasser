package com.glasser.android.feature.entrenamiento.data

import java.math.BigDecimal
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Forma en JSON de los cuerpos del contrato de entrenamientos (D-78). */
class EntrenamientoDtosTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun serie(pesoCentesimasKg: Int, rir: Int? = 2, ejercicioRutinaId: String? = "er-1") = RegistrarSerieRequestDto(
        id = "s-1",
        ejercicioId = "ej-1",
        ejercicioRutinaId = ejercicioRutinaId,
        orden = 1,
        pesoCentesimasKg = pesoCentesimasKg,
        repeticiones = 10,
        rir = rir,
        realizadaEn = "2026-10-24T10:00:00Z",
    )

    @Test
    fun `cada peso de 0 a 999,99 kg viaja como el decimal exacto, con 3 enteros y 2 decimales como maximo`() {
        for (centesimas in 0..99_999) {
            val texto = json.encodeToString(serie(centesimas))

            val peso = json.parseToJsonElement(texto).jsonObject.getValue("pesoKg") as JsonPrimitive
            assertFalse("$centesimas viaja como texto", peso.isString)
            val decimal = BigDecimal(peso.content)
            // `equals` compara también la escala: 60.50 y 60.5 no son iguales.
            assertEquals("$centesimas", BigDecimal(centesimas).movePointLeft(2), decimal)
            assertTrue("$centesimas: ${peso.content}", decimal.precision() - decimal.scale() <= 3 && decimal.scale() <= 2)
            assertEquals("$centesimas", centesimas, json.decodeFromString<RegistrarSerieRequestDto>(texto).pesoCentesimasKg)
        }
    }

    @Test
    fun `el peso nunca sale en notacion cientifica ni con decimales de punto flotante`() {
        assertTrue(json.encodeToString(serie(1)).contains("\"pesoKg\":0.01,"))
        assertTrue(json.encodeToString(serie(10)).contains("\"pesoKg\":0.10,"))
        assertTrue(json.encodeToString(serie(0)).contains("\"pesoKg\":0.00,"))
        assertTrue(json.encodeToString(serie(99_999)).contains("\"pesoKg\":999.99,"))
    }

    @Test
    fun `rir y ejercicioRutinaId null se mandan explicitos`() {
        val cuerpo = json.parseToJsonElement(json.encodeToString(serie(6_000, rir = null, ejercicioRutinaId = null))).jsonObject

        assertEquals(JsonNull, cuerpo["rir"])
        assertEquals(JsonNull, cuerpo["ejercicioRutinaId"])
    }

    @Test
    fun `los campos son los del contrato y nada mas`() {
        val serie = json.parseToJsonElement(json.encodeToString(serie(6_000))).jsonObject
        val inicio = json.parseToJsonElement(json.encodeToString(IniciarEntrenamientoRequestDto("e-1", "d-1", "2026-10-24T10:00:00Z"))).jsonObject
        val fin = json.parseToJsonElement(json.encodeToString(FinalizarEntrenamientoRequestDto("2026-10-24T11:00:00Z"))).jsonObject

        assertEquals(setOf("id", "ejercicioId", "ejercicioRutinaId", "orden", "pesoKg", "repeticiones", "rir", "realizadaEn"), serie.keys)
        assertEquals(setOf("id", "diaRutinaId", "iniciadoEn"), inicio.keys)
        assertEquals(setOf("finalizadoEn"), fin.keys)
    }

    @Test
    fun `un peso guardado entre comillas o con mas de 2 decimales no se lee`() {
        val conComillas = json.encodeToString(serie(6_000)).replace("\"pesoKg\":60.00", "\"pesoKg\":\"60.00\"")
        val tresDecimales = json.encodeToString(serie(6_000)).replace("\"pesoKg\":60.00", "\"pesoKg\":60.005")

        assertThrows(SerializationException::class.java) { json.decodeFromString<RegistrarSerieRequestDto>(conComillas) }
        assertThrows(SerializationException::class.java) { json.decodeFromString<RegistrarSerieRequestDto>(tresDecimales) }
    }
}
