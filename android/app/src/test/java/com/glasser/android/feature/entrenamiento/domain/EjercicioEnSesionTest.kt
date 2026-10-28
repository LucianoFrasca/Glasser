package com.glasser.android.feature.entrenamiento.domain

import com.glasser.android.testutil.extraGuardado
import com.glasser.android.testutil.planificado
import com.glasser.android.testutil.reemplazo
import com.glasser.android.testutil.serieDeExtra
import com.glasser.android.testutil.serieRegistradaDePrueba
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los ejercicios de una sesión con sus reemplazos y extras (D-37, D-96). */
class EjercicioEnSesionTest {

    private val dia = listOf(planificado("er1", series = 4), planificado("er2", series = 2, descansoSegundos = 60))

    @Test
    fun `sin cambios son los del dia en su orden, con todos los parametros del coach`() {
        val ejercicios = ejerciciosDeLaSesion(dia, emptyList())

        assertEquals(listOf("er1", "er2"), ejercicios.map { it.id })
        val primero = ejercicios.first()
        assertEquals(OrigenDeEjercicio.PLANIFICADO, primero.origen)
        assertEquals("cat-er1", primero.ejercicioId)
        assertEquals("er1", primero.ejercicioRutinaId)
        assertEquals(ObjetivoDeEjercicio(series = 4, repeticionesMin = 8, repeticionesMax = 12), primero.objetivo)
        assertEquals(60.0, primero.cargaSugeridaKg)
        assertEquals("Pausa abajo", primero.nota)
        assertTrue(primero.pideRir)
        assertNull(primero.reemplazaA)
    }

    @Test
    fun `un reemplazo ocupa el lugar del planificado con su id y hereda series, descanso, rango y RIR`() {
        val ejercicios = ejerciciosDeLaSesion(
            dia,
            listOf(reemplazo("er2", ejercicioId = "cat-remo", seriesObjetivo = 2, descansoSegundos = 60, orden = 1)),
        )

        assertEquals(listOf("er1", "er2"), ejercicios.map { it.id })
        val cambiado = ejercicios[1]
        assertEquals(OrigenDeEjercicio.REEMPLAZO, cambiado.origen)
        assertEquals("cat-remo", cambiado.ejercicioId)
        assertEquals("Reemplazo cat-remo", cambiado.nombre)
        assertEquals("Espalda", cambiado.grupoMuscular)
        assertEquals("er2", cambiado.ejercicioRutinaId)
        assertEquals("Ejercicio er2", cambiado.reemplazaA)
        assertEquals(ObjetivoDeEjercicio(series = 2, repeticionesMin = 8, repeticionesMax = 12), cambiado.objetivo)
        assertEquals(60, cambiado.descansoSegundos)
        assertTrue(cambiado.pideRir)
    }

    @Test
    fun `un reemplazo no hereda la carga sugerida ni la nota del planificado`() {
        val cambiado = ejerciciosDeLaSesion(dia, listOf(reemplazo("er1", ejercicioId = "cat-remo"))).first()

        assertNull(cambiado.cargaSugeridaKg)
        assertNull(cambiado.nota)
    }

    @Test
    fun `los extras van despues de los del dia, por su orden, sin objetivo ni parametros del coach`() {
        val ejercicios = ejerciciosDeLaSesion(
            dia,
            listOf(extraGuardado("x2", "cat-dominadas", orden = 3), extraGuardado("x1", "cat-curl", orden = 2)),
        )

        assertEquals(listOf("er1", "er2", "x1", "x2"), ejercicios.map { it.id })
        val extra = ejercicios[2]
        assertEquals(OrigenDeEjercicio.EXTRA, extra.origen)
        assertEquals("cat-curl", extra.ejercicioId)
        assertNull(extra.ejercicioRutinaId)
        assertNull(extra.objetivo)
        assertEquals(DESCANSO_DE_UN_EXTRA, extra.descansoSegundos)
        assertNull(extra.cargaSugeridaKg)
        assertNull(extra.nota)
        assertFalse(extra.pideRir)
    }

    @Test
    fun `un reemplazo de un planificado que no esta en la copia se ignora`() {
        val ejercicios = ejerciciosDeLaSesion(dia, listOf(reemplazo("er9", ejercicioId = "cat-remo")))

        assertEquals(ejerciciosDeLaSesion(dia, emptyList()), ejercicios)
    }

    @Test
    fun `cada serie es del planificado que ocupa o, sin planificado, del extra de su ejercicio`() {
        val ejercicios = ejerciciosDeLaSesion(
            dia,
            listOf(reemplazo("er1", ejercicioId = "cat-remo"), extraGuardado("x1", "cat-curl", orden = 2)),
        )
        val deReemplazo = serieRegistradaDePrueba("s1", "er1").copy(ejercicioId = "cat-remo")
        val deExtra = serieDeExtra("s2", ejercicioId = "cat-curl")
        val deOtroExtra = serieDeExtra("s3", ejercicioId = "cat-press")

        assertEquals("er1", ejercicios.deLaSerie(deReemplazo)?.id)
        assertEquals("x1", ejercicios.deLaSerie(deExtra)?.id)
        assertNull(ejercicios.deLaSerie(deOtroExtra))
    }
}
