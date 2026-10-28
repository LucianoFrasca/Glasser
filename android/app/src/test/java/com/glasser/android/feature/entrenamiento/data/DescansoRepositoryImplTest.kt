package com.glasser.android.feature.entrenamiento.data

import app.cash.turbine.test
import com.glasser.android.feature.entrenamiento.domain.Descanso
import com.glasser.android.feature.entrenamiento.domain.ErrorDeDescanso
import com.glasser.android.feature.entrenamiento.domain.FaseDeDescanso
import com.glasser.android.feature.entrenamiento.domain.estadoEn
import com.glasser.android.testutil.FakeAlarmaDeDescanso
import com.glasser.android.testutil.FakeDescansoDao
import com.glasser.android.testutil.FakeEntrenamientoDao
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_OTRO_ALUMNO
import com.glasser.android.testutil.TransaccionRegistrada
import com.glasser.android.testutil.serieParaDescanso
import com.glasser.android.testutil.sesionParaDescanso
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DescansoRepositoryImplTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val entrenamientoDao = FakeEntrenamientoDao(FakeOutboxDao())
    private val descansoDao = FakeDescansoDao(entrenamientoDao)
    private val transaccion = TransaccionRegistrada()
    private val alarma = FakeAlarmaDeDescanso()
    private val sesion = FakeSesionActual(alumnoId = ID_ALUMNO)
    private val inicio = Instant.parse("2026-10-27T18:00:00.250Z")
    private var ahora = inicio

    /** Llamadas a la alarma con una transacción abierta: siempre tiene que quedar vacía. */
    private val alarmaDentro = mutableListOf<String>()

    private val repositorio = DescansoRepositoryImpl(
        dao = DescansoDaoQueExigeTransaccion(descansoDao, transaccion),
        entrenamientoDao = entrenamientoDao,
        transaccion = transaccion,
        alarma = alarma,
        sesion = sesion,
        reloj = { ahora },
        io = dispatcher,
    )

    @Before
    fun preparar() = runBlocking {
        alarma.alLlamar = { if (transaccion.abiertas > 0) alarmaDentro += "dentro" }
        entrenamientoDao.insertarEntrenamiento(sesionParaDescanso("e1", ID_ALUMNO))
        entrenamientoDao.insertarEntrenamiento(sesionParaDescanso("e-otro", ID_OTRO_ALUMNO))
    }

    private suspend fun registrar(id: String, ejercicio: String, orden: Int, entrenamientoId: String = "e1", alumnoId: String = ID_ALUMNO) {
        entrenamientoDao.insertarSerie(serieParaDescanso(id, entrenamientoId, alumnoId, ejercicio, orden))
    }

    private suspend fun iniciado(): Descanso {
        registrar("s1", "er-press", orden = 1)
        return requireNotNull(repositorio.iniciar("s1").getOrThrow())
    }

    // ---- iniciar ----

    @Test
    fun `iniciar guarda el instante absoluto de fin y programa el aviso al terminar la transaccion`() = runTest(dispatcher) {
        val descanso = iniciado()

        assertEquals(Descanso("e1", "s1", inicio.plusSeconds(90), Duration.ofSeconds(90), avisoDado = false), descanso)
        assertEquals(
            DescansoEntity("e1", ID_ALUMNO, "s1", inicio.plusSeconds(90).toEpochMilli(), totalSegundos = 90, avisado = false),
            descansoDao.filas().single(),
        )
        assertEquals(inicio.plusSeconds(90), alarma.programadaPara)
        assertTrue(alarmaDentro.isEmpty())
    }

    @Test
    fun `iniciar otra vez reemplaza el descanso de la sesion`() = runTest(dispatcher) {
        iniciado()
        registrar("s2", "er-press", orden = 2)
        ahora = inicio.plusSeconds(100)

        // s2 completa el press y queda el remo: hay descanso de 90 s.
        val segundo = requireNotNull(repositorio.iniciar("s2").getOrThrow())

        assertEquals("s2", descansoDao.filas().single().serieId)
        assertEquals(ahora.plusSeconds(90), segundo.finEn)
        assertEquals(ahora.plusSeconds(90), alarma.programadaPara)
    }

    @Test
    fun `sin descanso configurado no hay cronometro y se corta el anterior`() = runTest(dispatcher) {
        iniciado()
        registrar("s2", "er-remo", orden = 2)

        assertNull(repositorio.iniciar("s2").getOrThrow())

        assertTrue(descansoDao.filas().isEmpty())
        assertNull(alarma.programadaPara)
        assertEquals(FakeAlarmaDeDescanso.CANCELAR, alarma.llamadas.last())
    }

    @Test
    fun `despues de la ultima serie del dia no hay cronometro`() = runTest(dispatcher) {
        registrar("s1", "er-press", orden = 1)
        registrar("s2", "er-remo", orden = 2)
        registrar("s3", "er-press", orden = 3)

        assertNull(repositorio.iniciar("s3").getOrThrow())

        assertTrue(descansoDao.filas().isEmpty())
        assertEquals(listOf(FakeAlarmaDeDescanso.CANCELAR), alarma.llamadas)
    }

    @Test
    fun `iniciar con una serie que no es la ultima no hace nada`() = runTest(dispatcher) {
        registrar("s1", "er-press", orden = 1)
        registrar("s2", "er-press", orden = 2)

        assertTrue(repositorio.iniciar("s1").exceptionOrNull() is ErrorDeDescanso.SerieNoEncontrada)

        assertTrue(descansoDao.filas().isEmpty())
        assertTrue(alarma.llamadas.isEmpty())
    }

    @Test
    fun `iniciar con una serie de otro alumno o inexistente no hace nada`() = runTest(dispatcher) {
        registrar("s-otro", "er-press", orden = 1, entrenamientoId = "e-otro", alumnoId = ID_OTRO_ALUMNO)

        assertTrue(repositorio.iniciar("s-otro").exceptionOrNull() is ErrorDeDescanso.SerieNoEncontrada)
        assertTrue(repositorio.iniciar("no-existe").exceptionOrNull() is ErrorDeDescanso.SerieNoEncontrada)

        assertTrue(descansoDao.filas().isEmpty())
        assertTrue(alarma.llamadas.isEmpty())
    }

    @Test
    fun `iniciar sobre una sesion finalizada no hace nada`() = runTest(dispatcher) {
        entrenamientoDao.insertarEntrenamiento(sesionParaDescanso("e-vieja", ID_ALUMNO, estado = EstadoEntrenamiento.FINALIZADO))
        registrar("s-vieja", "er-press", orden = 1, entrenamientoId = "e-vieja")

        assertTrue(repositorio.iniciar("s-vieja").exceptionOrNull() is ErrorDeDescanso.SerieNoEncontrada)
        assertTrue(descansoDao.filas().isEmpty())
    }

    @Test
    fun `sin sesion de alumno no escribe nada`() = runTest(dispatcher) {
        registrar("s1", "er-press", orden = 1)
        sesion.establecer(alumnoId = null)

        assertTrue(repositorio.iniciar("s1").exceptionOrNull() is ErrorDeDescanso.SinSesion)
        assertTrue(repositorio.sumar30s().exceptionOrNull() is ErrorDeDescanso.SinSesion)
        assertTrue(repositorio.omitir().exceptionOrNull() is ErrorDeDescanso.SinSesion)

        assertTrue(descansoDao.filas().isEmpty())
        assertTrue(alarma.llamadas.isEmpty())
        assertNull(repositorio.reabrir())
    }

    // ---- +30 s y omitir ----

    @Test
    fun `+30 s corre el fin y el total y reprograma el aviso`() = runTest(dispatcher) {
        iniciado()
        ahora = inicio.plusSeconds(60)

        val extendido = repositorio.sumar30s().getOrThrow()

        assertEquals(inicio.plusSeconds(120), extendido.finEn)
        assertEquals(Duration.ofSeconds(120), extendido.total)
        assertEquals(120, descansoDao.filas().single().totalSegundos)
        assertEquals(inicio.plusSeconds(120), alarma.programadaPara)
        assertTrue(alarmaDentro.isEmpty())
    }

    @Test
    fun `+30 s sobre un descanso terminado y avisado vuelve a correr y a esperar el aviso`() = runTest(dispatcher) {
        iniciado()
        ahora = inicio.plusSeconds(200)
        descansoDao.marcarAvisado(ID_ALUMNO, ahora.toEpochMilli())

        val extendido = repositorio.sumar30s().getOrThrow()

        assertEquals(FaseDeDescanso.CORRIENDO, extendido.estadoEn(ahora).fase)
        assertFalse(descansoDao.filas().single().avisado)
        assertEquals(ahora.plusSeconds(30), alarma.programadaPara)
    }

    @Test
    fun `con 9_30 o mas +30 s falla y no cambia nada`() = runTest(dispatcher) {
        registrar("s1", "er-press", orden = 1)
        descansoDao.guardar(DescansoEntity("e1", ID_ALUMNO, "s1", inicio.plusSeconds(580).toEpochMilli(), 600, false))

        assertTrue(repositorio.sumar30s().exceptionOrNull() is ErrorDeDescanso.NoSePuedeSumar)

        assertEquals(inicio.plusSeconds(580).toEpochMilli(), descansoDao.filas().single().finEnMillis)
        assertTrue(alarma.llamadas.isEmpty())
    }

    @Test
    fun `+30 s sin descanso falla`() = runTest(dispatcher) {
        assertTrue(repositorio.sumar30s().exceptionOrNull() is ErrorDeDescanso.SinDescanso)
        assertTrue(alarma.llamadas.isEmpty())
    }

    @Test
    fun `omitir borra el descanso y cancela el aviso, y sin descanso termina bien`() = runTest(dispatcher) {
        iniciado()

        assertTrue(repositorio.omitir().isSuccess)
        assertTrue(descansoDao.filas().isEmpty())
        assertNull(alarma.programadaPara)

        assertTrue(repositorio.omitir().isSuccess)
        assertTrue(alarmaDentro.isEmpty())
    }

    @Test
    fun `omitir no toca el descanso de otro alumno`() = runTest(dispatcher) {
        registrar("s-otro", "er-press", orden = 1, entrenamientoId = "e-otro", alumnoId = ID_OTRO_ALUMNO)
        descansoDao.guardar(DescansoEntity("e-otro", ID_OTRO_ALUMNO, "s-otro", inicio.plusSeconds(90).toEpochMilli(), 90, false))

        repositorio.omitir().getOrThrow()

        assertEquals(1, descansoDao.filas().size)
    }

    // ---- lectura ----

    @Test
    fun `observar emite el descanso del alumno de la sesion y null para otro`() = runTest(dispatcher) {
        repositorio.observar().test {
            assertNull(awaitItem())
            val descanso = iniciado()
            assertEquals(descanso, awaitItem())

            sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
            assertNull(awaitItem())
        }
    }

    @Test
    fun `al finalizar la sesion el descanso deja de verse`() = runTest(dispatcher) {
        iniciado()

        entrenamientoDao.finalizar("e1", ID_ALUMNO, finalizadoEnMillis = 2_000L)

        assertNull(repositorio.reabrir())
    }

    @Test
    fun `reabrir con el descanso corriendo reprograma el aviso por si se perdio`() = runTest(dispatcher) {
        iniciado()
        alarma.cancelar()
        alarma.llamadas.clear()
        ahora = inicio.plusSeconds(30)

        val descanso = requireNotNull(repositorio.reabrir())

        assertEquals(FaseDeDescanso.CORRIENDO, descanso.estadoEn(ahora).fase)
        assertEquals(Duration.ofSeconds(60), descanso.estadoEn(ahora).restante)
        assertEquals(inicio.plusSeconds(90), alarma.programadaPara)
    }

    @Test
    fun `si termino con la app cerrada al reabrir figura terminado y no se vuelve a avisar`() = runTest(dispatcher) {
        iniciado()
        alarma.llamadas.clear()
        ahora = inicio.plusSeconds(600)

        val descanso = requireNotNull(repositorio.reabrir())

        assertEquals(FaseDeDescanso.TERMINADO, descanso.estadoEn(ahora).fase)
        assertTrue(descanso.avisoDado)
        assertTrue(descansoDao.filas().single().avisado)
        // La alarma pendiente se quita: el receptor ya no avisaría (está avisado), pero no hace falta.
        assertEquals(listOf(FakeAlarmaDeDescanso.CANCELAR), alarma.llamadas)

        // Reabrir otra vez no repite nada.
        assertTrue(requireNotNull(repositorio.reabrir()).avisoDado)
        assertEquals(listOf(FakeAlarmaDeDescanso.CANCELAR), alarma.llamadas)
    }

    /** [FakeDescansoDao] que falla si se escribe fuera de una transacción (salvo en reabrir, que es una sola sentencia). */
    private class DescansoDaoQueExigeTransaccion(
        private val real: FakeDescansoDao,
        private val transaccion: TransaccionRegistrada,
    ) : DescansoDao by real {
        private fun exigir() = check(transaccion.abiertas > 0) { "Escritura fuera de una transacción" }

        override suspend fun guardar(descanso: DescansoEntity) = exigir().also { real.guardar(descanso) }
        override suspend fun borrar(alumnoId: String): Int = exigir().let { real.borrar(alumnoId) }
    }

    // ---- reemplazos y extras (D-96) ----

    private fun cambio(id: String, ejercicioId: String, ejercicioRutinaId: String?, orden: Int, series: Int?, descanso: Int) =
        EjercicioDeSesionEntity(
            id = id, entrenamientoId = "e1", alumnoId = ID_ALUMNO, ejercicioId = ejercicioId, nombre = "Otro",
            grupoMuscular = "Espalda", ejercicioRutinaId = ejercicioRutinaId, orden = orden, seriesObjetivo = series,
            descansoSegundos = descanso,
        )

    @Test
    fun `un extra descansa lo suyo aunque el dia ya este completo`() = runTest(dispatcher) {
        entrenamientoDao.insertarEjercicioDeSesion(cambio("x", "ej-curl", null, orden = 2, series = null, descanso = 90))
        registrar("s1", "er-press", orden = 1)
        registrar("s2", "er-remo", orden = 2)
        registrar("s3", "er-press", orden = 3)
        entrenamientoDao.insertarSerie(
            serieParaDescanso("s4", "e1", ID_ALUMNO, "er-press", orden = 4).copy(ejercicioId = "ej-curl", ejercicioRutinaId = null),
        )

        val descanso = requireNotNull(repositorio.iniciar("s4").getOrThrow())

        assertEquals(Duration.ofSeconds(90), descanso.total)
        assertEquals(inicio.plusSeconds(90), alarma.programadaPara)
    }

    @Test
    fun `un reemplazo descansa lo que guardo su fila, no lo del ejercicio de la copia`() = runTest(dispatcher) {
        // El remo de la copia no tiene descanso; su reemplazo guardó 60 s.
        entrenamientoDao.insertarEjercicioDeSesion(cambio("r", "ej-otro", "er-remo", orden = 1, series = 1, descanso = 60))
        registrar("s1", "er-press", orden = 1)
        entrenamientoDao.insertarSerie(serieParaDescanso("s2", "e1", ID_ALUMNO, "er-remo", orden = 2).copy(ejercicioId = "ej-otro"))

        val descanso = requireNotNull(repositorio.iniciar("s2").getOrThrow())

        assertEquals(Duration.ofSeconds(60), descanso.total)
    }
}
