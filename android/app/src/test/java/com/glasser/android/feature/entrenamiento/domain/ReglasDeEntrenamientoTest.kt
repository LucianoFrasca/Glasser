package com.glasser.android.feature.entrenamiento.domain

import com.glasser.android.feature.rutinas.domain.DiaDeRutina
import com.glasser.android.feature.rutinas.domain.Rutina
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglasDeEntrenamientoTest {

    private val t0 = Instant.parse("2026-10-24T10:00:00Z")

    private fun rutina(dias: Int) = Rutina(
        version = 2,
        fechaInicio = t0,
        dias = List(dias) { DiaDeRutina(id = "d-$it", nombre = "", ejercicios = emptyList()) },
    )

    // ---- día sugerido (spec 3.3) ----

    @Test
    fun `sin historial toca el Dia 1`() {
        assertEquals("d-0", diaSugerido(rutina(3), posicionDelUltimoFinalizado = null)?.id)
    }

    @Test
    fun `toca el dia siguiente al ultimo finalizado y despues del ultimo vuelve al Dia 1`() {
        assertEquals("d-1", diaSugerido(rutina(3), 0)?.id)
        assertEquals("d-2", diaSugerido(rutina(3), 1)?.id)
        assertEquals("d-0", diaSugerido(rutina(3), 2)?.id)
    }

    @Test
    fun `con una version vigente distinta se usa la posicion del ultimo y si no existe toca el Dia 1`() {
        // El último fue el día en la posición 1 de una versión de 5 días; la vigente tiene 3.
        assertEquals("d-2", diaSugerido(rutina(3), 1)?.id)
        // El último fue el día en la posición 4 de esa versión: en la vigente no existe la 5.
        assertEquals("d-0", diaSugerido(rutina(3), 4)?.id)
    }

    @Test
    fun `una rutina de un solo dia siempre sugiere ese dia`() {
        assertEquals("d-0", diaSugerido(rutina(1), 0)?.id)
    }

    @Test
    fun `sin rutina o sin dias no hay dia sugerido`() {
        assertNull(diaSugerido(null, null))
        assertNull(diaSugerido(rutina(0), 3))
    }

    // ---- "La última vez" (spec 5.8 y 6.3) ----

    private fun anterior(sesion: String, ejercicio: String, orden: Int, inicio: Instant, peso: Int = 6_000, reps: Int = 10) =
        SerieAnterior(sesion, ejercicio, orden, peso, reps, rir = null, sesionIniciadaEn = inicio)

    @Test
    fun `sin historial no hay ultima vez`() {
        assertTrue(ultimaVezPorEjercicio(emptyList()).isEmpty())
    }

    @Test
    fun `por ejercicio toma las series de la ultima sesion en que lo hizo, ordenadas`() {
        val vieja = t0
        val nueva = t0.plus(Duration.ofDays(2))
        val series = listOf(
            anterior("vieja", "press", 1, vieja, peso = 5_000),
            anterior("nueva", "press", 7, nueva, peso = 6_250, reps = 8),
            anterior("nueva", "press", 5, nueva, peso = 6_000, reps = 10),
            // La sesión nueva no tuvo sentadilla: para ella vale la vieja.
            anterior("vieja", "sentadilla", 3, vieja, peso = 10_000),
            anterior("vieja", "sentadilla", 4, vieja, peso = 10_500),
        )

        val ultimaVez = ultimaVezPorEjercicio(series)

        val press = ultimaVez.getValue("press")
        assertEquals(listOf(5, 7), press.series.map { it.orden })
        assertEquals(6_000, press.primera.pesoCentesimasKg)
        assertEquals(10, press.primera.repeticiones)
        assertEquals(6_250, press.serieNumero(2)?.pesoCentesimasKg)
        assertNull(press.serieNumero(3))
        assertEquals(listOf("vieja", "vieja"), ultimaVez.getValue("sentadilla").series.map { it.entrenamientoId })
    }

    @Test
    fun `un ejercicio que nunca hizo no aparece`() {
        val ultimaVez = ultimaVezPorEjercicio(listOf(anterior("s-1", "press", 1, t0)))

        assertEquals(setOf("press"), ultimaVez.keys)
        assertNull(ultimaVez["remo"])
    }

    @Test
    fun `dos sesiones que empiezan a la misma hora se desempatan por id`() {
        val ultimaVez = ultimaVezPorEjercicio(listOf(anterior("a", "press", 1, t0), anterior("b", "press", 1, t0)))

        assertEquals("b", ultimaVez.getValue("press").primera.entrenamientoId)
    }

    // ---- cierre de una sesión abandonada (D-79) ----

    @Test
    fun `una sesion activa se cierra en este momento`() {
        val ultimaSerie = t0.plus(Duration.ofMinutes(50))
        val ahora = ultimaSerie.plus(Duration.ofMinutes(5))

        assertEquals(ahora, instanteDeCierre(t0, ultimaSerie, ahora))
    }

    @Test
    fun `justo 3 horas despues de la ultima serie todavia se cierra en este momento`() {
        val ultimaSerie = t0.plus(Duration.ofMinutes(20))
        val ahora = ultimaSerie.plus(Duration.ofHours(3))

        assertEquals(ahora, instanteDeCierre(t0, ultimaSerie, ahora))
    }

    @Test
    fun `con 3 horas y 1 ms desde la ultima serie se cierra en la hora de esa serie`() {
        val ultimaSerie = t0.plus(Duration.ofMinutes(20))
        val ahora = ultimaSerie.plus(Duration.ofHours(3)).plusMillis(1)

        assertEquals(ultimaSerie, instanteDeCierre(t0, ultimaSerie, ahora))
    }

    @Test
    fun `sin series la referencia es el inicio`() {
        assertEquals(t0, instanteDeCierre(t0, null, t0.plus(Duration.ofHours(3)).plusMillis(1)))
        val ahora = t0.plus(Duration.ofHours(3))
        assertEquals(ahora, instanteDeCierre(t0, null, ahora))
    }

    @Test
    fun `con el reloj vuelto atras nunca cierra antes del inicio ni de la ultima serie`() {
        val ultimaSerie = t0.plus(Duration.ofMinutes(10))

        assertEquals(ultimaSerie, instanteDeCierre(t0, ultimaSerie, t0.minus(Duration.ofMinutes(30))))
        assertEquals(t0, instanteDeCierre(t0, null, t0.minusSeconds(1)))
        // Una serie anotada con el reloj atrasado no lleva el cierre antes del inicio.
        assertEquals(t0, instanteDeCierre(t0, t0.minusSeconds(60), t0.minusSeconds(30)))
    }

    // ---- validación de la serie ----

    private fun nueva(peso: Int = 6_000, reps: Int = 10, rir: Int? = null) = NuevaSerie("er-1", peso, reps, rir)

    @Test
    fun `los bordes de los rangos son validos y el RIR null siempre vale`() {
        for (serie in listOf(nueva(peso = 0), nueva(peso = 99_999), nueva(reps = 1), nueva(reps = 100), nueva(rir = 0), nueva(rir = 5), nueva(rir = null))) {
            assertNull("$serie", validarSerie(serie))
        }
    }

    @Test
    fun `fuera de rango devuelve el error del campo`() {
        assertTrue(validarSerie(nueva(peso = -1)) is ErrorDeEntrenamiento.PesoFueraDeRango)
        assertTrue(validarSerie(nueva(peso = 100_000)) is ErrorDeEntrenamiento.PesoFueraDeRango)
        assertTrue(validarSerie(nueva(reps = 0)) is ErrorDeEntrenamiento.RepeticionesFueraDeRango)
        assertTrue(validarSerie(nueva(reps = 101)) is ErrorDeEntrenamiento.RepeticionesFueraDeRango)
        assertTrue(validarSerie(nueva(rir = -1)) is ErrorDeEntrenamiento.RirFueraDeRango)
        assertTrue(validarSerie(nueva(rir = 6)) is ErrorDeEntrenamiento.RirFueraDeRango)
    }

    // ---- estado de envío (spec 0.5) ----

    @Test
    fun `cuenta series pendientes y rechazadas aparte de las otras operaciones`() {
        val estado = estadoDeEnvio(
            listOf(
                ConteoEnCola(OperacionEnCola.SERIE, rechazada = false, cantidad = 3),
                ConteoEnCola(OperacionEnCola.SERIE, rechazada = true, cantidad = 2),
                ConteoEnCola(OperacionEnCola.OTRA, rechazada = false, cantidad = 1),
                ConteoEnCola(OperacionEnCola.OTRA, rechazada = true, cantidad = 4),
            ),
        )

        assertEquals(EstadoDeEnvio(seriesSinEnviar = 3, hayOtrasOperacionesSinEnviar = true, seriesRechazadas = 2), estado)
    }

    @Test
    fun `solo operaciones sin serie no suman series`() {
        val estado = estadoDeEnvio(listOf(ConteoEnCola(OperacionEnCola.OTRA, rechazada = false, cantidad = 2)))

        assertEquals(EstadoDeEnvio(0, hayOtrasOperacionesSinEnviar = true, seriesRechazadas = 0), estado)
    }

    @Test
    fun `una cola vacia o con otras operaciones rechazadas no tiene nada sin enviar`() {
        assertEquals(EstadoDeEnvio(0, false, 0), estadoDeEnvio(emptyList()))
        assertEquals(EstadoDeEnvio(0, false, 0), estadoDeEnvio(listOf(ConteoEnCola(OperacionEnCola.OTRA, true, 1))))
    }

    @Test
    fun `las comidas se cuentan aparte y las pendientes encienden hay datos sin enviar sin sumar series`() {
        val estado = estadoDeEnvio(
            listOf(
                ConteoEnCola(OperacionEnCola.COMIDA, rechazada = false, cantidad = 2),
                ConteoEnCola(OperacionEnCola.COMIDA, rechazada = true, cantidad = 1),
                ConteoEnCola(OperacionEnCola.SERIE, rechazada = true, cantidad = 4),
            ),
        )

        assertEquals(
            EstadoDeEnvio(
                seriesSinEnviar = 0,
                hayOtrasOperacionesSinEnviar = true,
                seriesRechazadas = 4,
                comidasSinEnviar = 2,
                comidasRechazadas = 1,
            ),
            estado,
        )
        // Una comida rechazada sola no deja nada sin enviar.
        assertEquals(
            EstadoDeEnvio(0, false, 0, comidasSinEnviar = 0, comidasRechazadas = 1),
            estadoDeEnvio(listOf(ConteoEnCola(OperacionEnCola.COMIDA, true, 1))),
        )
    }
}
