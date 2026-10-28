package com.glasser.android.feature.entrenamiento.domain

import com.glasser.android.testutil.ejercicioDeSesionDePrueba
import com.glasser.android.testutil.extraDePrueba
import com.glasser.android.testutil.serieRegistradaDePrueba
import com.glasser.android.testutil.ultimaVezDePrueba
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Precarga de Registrar serie (spec 6.3): qué valores salen de dónde y en qué orden de prioridad. */
class ValoresInicialesTest {

    private val ejercicio = ejercicioDeSesionDePrueba("er1", repeticionesMin = 8, repeticionesMax = 12, pideRir = true)

    @Test
    fun `sin nada previo el peso queda vacio y las repeticiones arrancan en el minimo del rango`() {
        val valores = valoresIniciales(ejercicio, emptyList(), ultimaVez = null)

        assertEquals(ValoresIniciales(pesoCentesimasKg = null, repeticiones = 8, rir = null), valores)
    }

    @Test
    fun `una carga sugerida en cero no precarga el peso porque cero tiene que ser una decision del alumno`() {
        val conCeroSugerido = ejercicio.copy(cargaSugeridaKg = 0.0)

        assertNull(valoresIniciales(conCeroSugerido, emptyList(), ultimaVez = null).pesoCentesimasKg)
    }

    @Test
    fun `la carga sugerida precarga el peso cuando no hay serie anterior ni ultima vez`() {
        val conCarga = ejercicio.copy(cargaSugeridaKg = 62.5)

        val valores = valoresIniciales(conCarga, emptyList(), ultimaVez = null)

        assertEquals(6_250, valores.pesoCentesimasKg)
        assertEquals(8, valores.repeticiones)
    }

    @Test
    fun `para la primera serie la ultima vez gana a la carga sugerida`() {
        val conCarga = ejercicio.copy(cargaSugeridaKg = 40.0)
        val ultimaVez = ultimaVezDePrueba("cat-er1", 5_000 to 12, 5_500 to 10)

        val valores = valoresIniciales(conCarga, emptyList(), ultimaVez)

        assertEquals(5_000, valores.pesoCentesimasKg)
        assertEquals(12, valores.repeticiones)
    }

    @Test
    fun `con series hechas hoy manda la anterior de esta sesion y no la ultima vez ni la carga sugerida`() {
        val conCarga = ejercicio.copy(cargaSugeridaKg = 40.0)
        val ultimaVez = ultimaVezDePrueba("cat-er1", 5_000 to 12, 5_500 to 10)
        val hechas = listOf(serieRegistradaDePrueba("s1", orden = 1, pesoCentesimasKg = 6_000, repeticiones = 9))

        val valores = valoresIniciales(conCarga, hechas, ultimaVez)

        assertEquals(6_000, valores.pesoCentesimasKg)
        assertEquals(9, valores.repeticiones)
    }

    @Test
    fun `la serie anterior es la de mayor orden y su peso en cero se respeta porque lo decidio el alumno`() {
        val hechas = listOf(
            serieRegistradaDePrueba("s2", orden = 2, pesoCentesimasKg = 0, repeticiones = 15),
            serieRegistradaDePrueba("s1", orden = 1, pesoCentesimasKg = 6_000, repeticiones = 10),
        )

        val valores = valoresIniciales(ejercicio, hechas, ultimaVez = null)

        assertEquals(0, valores.pesoCentesimasKg)
        assertEquals(15, valores.repeticiones)
    }

    @Test
    fun `el RIR se hereda de la serie anterior solo si el ejercicio lo pide`() {
        val hechas = listOf(serieRegistradaDePrueba("s1", orden = 1, rir = 2))

        assertEquals(2, valoresIniciales(ejercicio, hechas, null).rir)
        assertNull(valoresIniciales(ejercicio.copy(pideRir = false), hechas, null).rir)
    }

    @Test
    fun `sin RIR en la serie anterior queda sin elegir`() {
        val hechas = listOf(serieRegistradaDePrueba("s1", orden = 1, rir = null))

        assertNull(valoresIniciales(ejercicio, hechas, null).rir)
    }

    @Test
    fun `al deshacer la ultima serie los valores vuelven a los de antes`() {
        val primera = serieRegistradaDePrueba("s1", orden = 1, pesoCentesimasKg = 6_000, repeticiones = 10, rir = 2)
        val segunda = serieRegistradaDePrueba("s2", orden = 2, pesoCentesimasKg = 6_500, repeticiones = 8, rir = 0)

        val conLaSegunda = valoresIniciales(ejercicio, listOf(primera, segunda), null)
        val sinLaSegunda = valoresIniciales(ejercicio, listOf(primera), null)

        assertEquals(ValoresIniciales(6_500, 8, 0), conLaSegunda)
        assertEquals(ValoresIniciales(6_000, 10, 2), sinLaSegunda)
    }

    @Test
    fun `al deshacer la primera serie vuelve la precarga de la ultima vez`() {
        val ultimaVez = ultimaVezDePrueba("cat-er1", 5_000 to 12)
        val primera = serieRegistradaDePrueba("s1", orden = 1, pesoCentesimasKg = 7_000, repeticiones = 6)

        assertEquals(7_000, valoresIniciales(ejercicio, listOf(primera), ultimaVez).pesoCentesimasKg)
        assertEquals(5_000, valoresIniciales(ejercicio, emptyList(), ultimaVez).pesoCentesimasKg)
    }

    @Test
    fun `un extra que nunca hizo arranca vacio, sin rango, carga sugerida ni RIR`() {
        val valores = valoresIniciales(extraDePrueba("x", ejercicioId = "cat-remo"), emptyList(), ultimaVez = null)

        assertEquals(ValoresIniciales(pesoCentesimasKg = null, repeticiones = null, rir = null), valores)
    }

    @Test
    fun `un extra que ya hizo otra vez arranca con la ultima vez`() {
        val ultimaVez = ultimaVezDePrueba("cat-remo", 4_000 to 12)

        val valores = valoresIniciales(extraDePrueba("x", ejercicioId = "cat-remo"), emptyList(), ultimaVez)

        assertEquals(ValoresIniciales(pesoCentesimasKg = 4_000, repeticiones = 12, rir = null), valores)
    }
}
