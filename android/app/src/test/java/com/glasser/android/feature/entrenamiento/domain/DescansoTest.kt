package com.glasser.android.feature.entrenamiento.domain

import com.glasser.android.testutil.ejercicioDeSesionDePrueba
import com.glasser.android.testutil.extraDePrueba
import com.glasser.android.testutil.serieDeExtra
import com.glasser.android.testutil.serieRegistradaDePrueba
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Estado derivado del cronómetro, "+30 s" y cuándo no hay cronómetro (spec 7.6, D-82). */
class DescansoTest {

    private val inicio = Instant.parse("2026-10-27T18:00:00Z")

    private fun descanso(segundos: Long = 90, total: Long = segundos, avisoDado: Boolean = false) = Descanso(
        entrenamientoId = "e1",
        serieId = "s1",
        finEn = inicio.plusSeconds(segundos),
        total = Duration.ofSeconds(total),
        avisoDado = avisoDado,
    )

    private fun Descanso.estadoTras(millis: Long) = estadoEn(inicio.plusMillis(millis))

    // ---- estado ----

    @Test
    fun `al empezar corre con el restante completo y sin progreso`() {
        val estado = descanso(90).estadoTras(0)

        assertEquals(FaseDeDescanso.CORRIENDO, estado.fase)
        assertEquals(Duration.ofSeconds(90), estado.restante)
        assertEquals(0f, estado.progreso)
        assertTrue(estado.puedeSumar30s)
    }

    @Test
    fun `la cuenta atras sale del instante de fin y no de un contador`() {
        val estado = descanso(90).estadoTras(60_000)

        assertEquals(Duration.ofSeconds(30), estado.restante)
        assertEquals(2f / 3f, estado.progreso, 0.0001f)
    }

    @Test
    fun `el restante redondea hacia arriba asi 00_00 es solo el fin`() {
        assertEquals(Duration.ofSeconds(1), descanso(90).estadoTras(89_600).restante)
        assertEquals(Duration.ofSeconds(31), descanso(90).estadoTras(59_001).restante)
    }

    @Test
    fun `con mas de 10 s corre y con 10 s o menos esta por terminar`() {
        assertEquals(FaseDeDescanso.CORRIENDO, descanso(90).estadoTras(79_999).fase)
        assertEquals(FaseDeDescanso.POR_TERMINAR, descanso(90).estadoTras(80_000).fase)
        assertEquals(FaseDeDescanso.POR_TERMINAR, descanso(90).estadoTras(89_999).fase)
    }

    @Test
    fun `al llegar al fin o despues esta terminado en 00_00 con la barra llena`() {
        for (millis in listOf(90_000L, 3_600_000L)) {
            val estado = descanso(90).estadoTras(millis)
            assertEquals(FaseDeDescanso.TERMINADO, estado.fase)
            assertEquals(Duration.ZERO, estado.restante)
            assertEquals(1f, estado.progreso)
        }
    }

    @Test
    fun `el restante nunca pasa de 10 minutos ni del total aunque el reloj se atrase`() {
        // El reloj volvió una hora atrás: el fin queda lejísimos.
        val atrasado = descanso(90).estadoEn(inicio.minus(Duration.ofHours(1)))
        assertEquals(Duration.ofSeconds(90), atrasado.restante)
        assertEquals(0f, atrasado.progreso)

        val largo = descanso(segundos = 3_600, total = 3_600).estadoTras(0)
        assertEquals(Duration.ofSeconds(600), largo.restante)
        assertFalse(largo.puedeSumar30s)
    }

    @Test
    fun `con 9_30 o mas +30 s queda deshabilitado`() {
        assertTrue(descanso(600).estadoTras(31_000).puedeSumar30s) // 9:29
        assertFalse(descanso(600).estadoTras(30_001).puedeSumar30s) // 9:29,999 se muestra 9:30
        assertFalse(descanso(570).estadoTras(0).puedeSumar30s)
    }

    // ---- +30 s ----

    @Test
    fun `+30 s corre el fin y el total 30 s y deja el aviso pendiente`() {
        val ahora = inicio.plusSeconds(60)

        val extendido = requireNotNull(descanso(90, avisoDado = true).sumar30s(ahora))

        assertEquals(inicio.plusSeconds(120), extendido.finEn)
        assertEquals(Duration.ofSeconds(120), extendido.total)
        assertFalse(extendido.avisoDado)
        assertEquals(Duration.ofSeconds(60), extendido.estadoEn(ahora).restante)
        assertEquals(FaseDeDescanso.CORRIENDO, extendido.estadoEn(ahora).fase)
    }

    @Test
    fun `+30 s sobre un descanso terminado vuelve a correr con 30 s`() {
        val ahora = inicio.plusSeconds(200)

        val extendido = requireNotNull(descanso(90).sumar30s(ahora))

        assertEquals(ahora.plusSeconds(30), extendido.finEn)
        assertEquals(FaseDeDescanso.CORRIENDO, extendido.estadoEn(ahora).fase)
        assertEquals(Duration.ofSeconds(30), extendido.estadoEn(ahora).restante)
    }

    @Test
    fun `+30 s deshabilitado no cambia nada`() {
        assertNull(descanso(600).sumar30s(inicio))
    }

    @Test
    fun `sumando 30 s hasta el tope el restante nunca pasa de 10 minutos`() {
        var actual = descanso(500)
        var ahora = inicio
        while (true) {
            actual = actual.sumar30s(ahora) ?: break
            assertTrue(actual.estadoEn(ahora).restante <= LimitesDescanso.MAXIMO)
            ahora = ahora.plusMillis(1_500)
        }
        assertFalse(actual.estadoEn(ahora).puedeSumar30s)
    }

    // ---- cuándo hay cronómetro ----

    private val ejercicios = listOf(
        ejercicioDeSesionDePrueba("er1", series = 2, descansoSegundos = 90),
        ejercicioDeSesionDePrueba("er2", series = 1, descansoSegundos = 0),
        ejercicioDeSesionDePrueba("er3", series = 1, descansoSegundos = 900),
    )


    /** Lo que se pasa como serie recién registrada: la última de [series]. */
    private fun descansoTrasLaUltima(series: List<SerieRegistrada>, ejercicios: List<EjercicioEnSesion> = this.ejercicios) =
        descansoTrasSerie(ejercicios, series, series.last())

    @Test
    fun `despues de una serie con series pendientes descansa lo del ejercicio`() {
        val series = listOf(serieRegistradaDePrueba("a1", "er1", orden = 1))

        assertEquals(Duration.ofSeconds(90), descansoTrasLaUltima(series))
    }

    @Test
    fun `sin descanso configurado no hay cronometro`() {
        val series = listOf(serieRegistradaDePrueba("b1", "er2", orden = 1))

        assertNull(descansoTrasLaUltima(series))
    }

    @Test
    fun `despues de la ultima serie del dia no hay cronometro`() {
        val series = listOf(
            serieRegistradaDePrueba("a1", "er1", orden = 1),
            serieRegistradaDePrueba("a2", "er1", orden = 2),
            serieRegistradaDePrueba("b1", "er2", orden = 3),
            serieRegistradaDePrueba("c1", "er3", orden = 4),
        )

        assertNull(descansoTrasLaUltima(series))
    }

    @Test
    fun `completar un ejercicio con otro pendiente si descansa`() {
        val series = listOf(
            serieRegistradaDePrueba("a1", "er1", orden = 1),
            serieRegistradaDePrueba("a2", "er1", orden = 2),
        )

        assertEquals(Duration.ofSeconds(90), descansoTrasLaUltima(series))
    }

    @Test
    fun `un descanso cargado de mas de 10 minutos se acota a 10`() {
        val series = listOf(serieRegistradaDePrueba("c1", "er3", orden = 1))

        assertEquals(LimitesDescanso.MAXIMO, descansoTrasLaUltima(series))
    }

    @Test
    fun `un ejercicio que no esta en la sesion no abre cronometro`() {
        val fuera = serieRegistradaDePrueba("x1", "fuera", orden = 1)
        val sinPlanificado = fuera.copy(ejercicioRutinaId = null)

        assertNull(descansoTrasLaUltima(listOf(fuera)))
        // Sin planificado es de un extra, y no hay ningún extra con ese ejercicio.
        assertNull(descansoTrasLaUltima(listOf(sinPlanificado)))
    }

    @Test
    fun `un extra descansa lo suyo aunque el dia ya este completo`() {
        val conExtra = ejercicios + extraDePrueba("x", ejercicioId = "cat-remo")
        val series = listOf(
            serieRegistradaDePrueba("a1", "er1", orden = 1),
            serieRegistradaDePrueba("a2", "er1", orden = 2),
            serieRegistradaDePrueba("b1", "er2", orden = 3),
            serieRegistradaDePrueba("c1", "er3", orden = 4),
            serieDeExtra("x1", ejercicioId = "cat-remo", orden = 5),
        )

        assertEquals(Duration.ofSeconds(DESCANSO_DE_UN_EXTRA.toLong()), descansoTrasLaUltima(series, conExtra))
    }

    /** El día completo: er1 2 de 2, er2 1 de 1 y er3 1 de 1. */
    private val diaCompleto = listOf(
        serieRegistradaDePrueba("a1", "er1", orden = 1),
        serieRegistradaDePrueba("a2", "er1", orden = 2),
        serieRegistradaDePrueba("b1", "er2", orden = 3),
        serieRegistradaDePrueba("c1", "er3", orden = 4),
    )

    @Test
    fun `una serie por encima del objetivo de un planificado descansa lo suyo aunque el dia ya este completo`() {
        // Como una serie de extra (spec 13.5): no hay forma de saber si va a hacer otra.
        val series = diaCompleto + serieRegistradaDePrueba("a3", "er1", orden = 5)

        assertEquals(Duration.ofSeconds(90), descansoTrasLaUltima(series))
    }

    @Test
    fun `una serie por encima del objetivo de un ejercicio sin descanso no abre cronometro`() {
        val series = diaCompleto + serieRegistradaDePrueba("b2", "er2", orden = 5)

        assertNull(descansoTrasLaUltima(series))
    }

    @Test
    fun `un reemplazo descansa lo que heredo del planificado`() {
        val conReemplazo = listOf(
            ejercicioDeSesionDePrueba("er1", series = 2).copy(
                origen = OrigenDeEjercicio.REEMPLAZO,
                ejercicioId = "cat-otro",
                descansoSegundos = 120,
            ),
            ejercicioDeSesionDePrueba("er2", series = 1),
        )
        val series = listOf(serieRegistradaDePrueba("a1", "er1", orden = 1).copy(ejercicioId = "cat-otro"))

        assertEquals(Duration.ofSeconds(120), descansoTrasLaUltima(series, conReemplazo))
    }
}
