package com.glasser.android.feature.entrenamiento.ui

import app.cash.turbine.test
import com.glasser.android.feature.auth.domain.Rol
import com.glasser.android.feature.auth.domain.Sesion
import com.glasser.android.feature.entrenamiento.domain.ErrorDeEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.ErrorDeRutinaAlumno
import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.ErrorDeCatalogo
import com.glasser.android.testutil.FakeConectividad
import com.glasser.android.testutil.FakeEjercicioRepository
import com.glasser.android.testutil.FakeEngagementAlumnoRepository
import com.glasser.android.testutil.FakeEntrenamientoRepository
import com.glasser.android.testutil.FakeRutinaAlumnoRepository
import com.glasser.android.testutil.FakeSesionRepository
import com.glasser.android.testutil.MainDispatcherRule
import com.glasser.android.testutil.ejercicioDeSesionDePrueba
import com.glasser.android.testutil.rutinaDePrueba
import com.glasser.android.testutil.serieRegistradaDePrueba
import com.glasser.android.testutil.sesionDePrueba
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InicioAlumnoViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val rutinas = FakeRutinaAlumnoRepository()
    private val sesiones = FakeSesionRepository(
        sesionInicial = Sesion(
            id = "alumno-1",
            nombre = "Tomás Medina",
            email = "tomas@mail.com",
            rol = Rol.ALUMNO,
            coachId = "coach-1",
        ),
    )

    private val conectividad = FakeConectividad()
    private val entrenamientos = FakeEntrenamientoRepository()
    private val catalogo = FakeEjercicioRepository()

    private val rutina = rutinaDePrueba()

    // El ViewModel se crea dentro del runTest para que el dispatcher ya esté instalado.
    private val engagement = FakeEngagementAlumnoRepository()
    private fun crearViewModel() = InicioAlumnoViewModel(rutinas, entrenamientos, sesiones, conectividad, catalogo, engagement) {
        Instant.parse("2026-11-03T12:00:00Z")
    }

    @Test
    fun `hasta que Room responde no hay estado que pintar`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.alSincronizar = { awaitCancellation() }
        val viewModel = crearViewModel()

        assertEquals(EstadoRutinaAlumno.Inicializando, viewModel.uiState.value.rutina)

        runCurrent()
        assertEquals(EstadoRutinaAlumno.Cargando, viewModel.uiState.value.rutina)
    }

    @Test
    fun `al crearse refresca el catalogo en segundo plano sin bloquear Hoy aunque no termine o falle`() =
        runTest(mainDispatcherRule.dispatcher) {
            rutinas.ponerRutina(rutina)
            // Sin red la descarga del catálogo nunca responde, o responde con error: Hoy sigue igual.
            catalogo.alSincronizar = { awaitCancellation() }
            val viewModel = crearViewModel()
            runCurrent()

            assertEquals(1, catalogo.sincronizacionesSolicitadas)
            assertEquals(EstadoRutinaAlumno.ConRutina(rutina), viewModel.uiState.value.rutina)
            assertFalse(viewModel.uiState.value.revisando)

            catalogo.alSincronizar = { Result.failure(ErrorDeCatalogo.SinConexion()) }
            val otro = crearViewModel()
            runCurrent()

            assertEquals(2, catalogo.sincronizacionesSolicitadas)
            assertEquals(EstadoRutinaAlumno.ConRutina(rutina), otro.uiState.value.rutina)
        }

    @Test
    fun `con rutina en Room pasa de inicializando a contenido sin mostrar la espera`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutina)
        rutinas.alSincronizar = { awaitCancellation() }
        val viewModel = crearViewModel()

        viewModel.uiState.test {
            assertEquals(EstadoRutinaAlumno.Inicializando, awaitItem().rutina)
            runCurrent()
            assertEquals(EstadoRutinaAlumno.ConRutina(rutina), awaitItem().rutina)
            expectNoEvents()
        }
    }

    @Test
    fun `mientras baja la rutina por primera vez muestra la espera y no bloquea`() = runTest(mainDispatcherRule.dispatcher) {
        val respuesta = CompletableDeferred<Result<Unit>>()
        rutinas.alSincronizar = { respuesta.await() }
        val viewModel = crearViewModel()
        // runCurrent y no advanceUntilIdle: este último adelantaría el reloj virtual hasta el tope de 10 s.
        runCurrent()

        assertEquals(EstadoRutinaAlumno.Cargando, viewModel.uiState.value.rutina)
        assertFalse(viewModel.uiState.value.revisando)

        respuesta.complete(Result.success(Unit))
        advanceUntilIdle()

        assertEquals(EstadoRutinaAlumno.SinRutina, viewModel.uiState.value.rutina)
        assertEquals(1, rutinas.sincronizaciones)
    }

    @Test
    fun `con rutina en Room se muestra al instante aunque la descarga siga en curso`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutina)
        rutinas.alSincronizar = { awaitCancellation() }
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(EstadoRutinaAlumno.ConRutina(rutina), viewModel.uiState.value.rutina)
    }

    @Test
    fun `el dia sugerido sin historial es el primero`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutinaDePrueba(dias = listOf("Día 1" to emptyList(), "Espalda" to emptyList())))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        val estado = viewModel.uiState.value.rutina as EstadoRutinaAlumno.ConRutina
        assertEquals(0, estado.posicionDiaSugerido)
        assertEquals("Día 1", estado.diaSugerido.nombre)
    }

    @Test
    fun `el dia sugerido sale de Room y su posicion es la de ese dia en la rutina`() = runTest(mainDispatcherRule.dispatcher) {
        val conTresDias = rutinaDePrueba(dias = listOf("Día 1" to emptyList(), "Espalda" to emptyList(), "Piernas" to emptyList()))
        rutinas.ponerRutina(conTresDias)
        entrenamientos.ponerDiaSugerido(conTresDias.dias[2])
        val viewModel = crearViewModel()
        advanceUntilIdle()

        val estado = viewModel.uiState.value.rutina as EstadoRutinaAlumno.ConRutina
        assertEquals(2, estado.posicionDiaSugerido)
        assertEquals("Piernas", estado.diaSugerido.nombre)
    }

    @Test
    fun `un dia sugerido que no esta en la rutina vigente cae al Dia 1`() = runTest(mainDispatcherRule.dispatcher) {
        val rutinaVieja = rutinaDePrueba(dias = listOf("Día 1" to emptyList(), "Espalda" to emptyList()))
        rutinas.ponerRutina(rutinaDePrueba(version = 2, dias = listOf("Día 1" to emptyList())))
        entrenamientos.ponerDiaSugerido(rutinaVieja.dias[1])
        val viewModel = crearViewModel()
        advanceUntilIdle()

        val estado = viewModel.uiState.value.rutina as EstadoRutinaAlumno.ConRutina
        assertEquals(0, estado.posicionDiaSugerido)
    }

    @Test
    fun `sin sesion en curso Hoy y Entrenar no tienen entrenamiento`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutina)
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.entrenamiento)
        assertNull(viewModel.uiState.value.posicionDelDiaEnCurso)
        assertFalse(viewModel.uiState.value.empezando)
    }

    @Test
    fun `la sesion en curso trae su dia, su avance y la hora de inicio`() = runTest(mainDispatcherRule.dispatcher) {
        val inicio = Instant.parse("2026-10-26T18:32:00Z")
        rutinas.ponerRutina(rutina)
        entrenamientos.ponerSesion(
            sesionDePrueba(
                ejercicios = listOf(ejercicioDeSesionDePrueba("er1", series = 4), ejercicioDeSesionDePrueba("er2", series = 2)),
                posicionDelDia = 1,
                nombreDelDia = "Espalda",
                iniciadoEn = inicio,
            ),
        )
        entrenamientos.ponerSeries(List(3) { serieRegistradaDePrueba("s$it", orden = it + 1) })
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals(
            EntrenamientoEnCurso(
                id = "e1",
                versionRutina = 1,
                posicionDelDia = 1,
                nombreDelDia = "Espalda",
                seriesHechas = 3,
                seriesTotales = 6,
                horaDeInicio = LocalTime.ofInstant(inicio, ZoneId.systemDefault()),
            ),
            viewModel.uiState.value.entrenamiento,
        )
    }

    @Test
    fun `las series que se registran y las que se deshacen actualizan el avance`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutina)
        entrenamientos.ponerSesion(sesionDePrueba())
        val viewModel = crearViewModel()
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.entrenamiento?.seriesHechas)

        entrenamientos.ponerSeries(listOf(serieRegistradaDePrueba("s1", orden = 1), serieRegistradaDePrueba("s2", orden = 2)))
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.entrenamiento?.seriesHechas)

        entrenamientos.ponerSeries(listOf(serieRegistradaDePrueba("s1", orden = 1)))
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.entrenamiento?.seriesHechas)
    }

    @Test
    fun `Hoy muestra la sesion en curso aunque sea de una version anterior de la rutina`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutinaDePrueba(version = 3))
        entrenamientos.ponerSesion(sesionDePrueba(versionRutina = 2, nombreDelDia = "Pecho y tríceps"))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        val entrenamiento = viewModel.uiState.value.entrenamiento
        assertEquals(2, entrenamiento?.versionRutina)
        assertEquals("Pecho y tríceps", entrenamiento?.nombreDelDia)
    }

    @Test
    fun `Entrenar marca en curso el dia de la misma posicion solo si la version de la rutina coincide`() =
        runTest(mainDispatcherRule.dispatcher) {
            val dosDias = listOf<Pair<String, List<Ejercicio>>>("Día 1" to emptyList(), "Espalda" to emptyList())
            rutinas.ponerRutina(rutinaDePrueba(version = 2, dias = dosDias))
            entrenamientos.ponerSesion(sesionDePrueba(versionRutina = 2, posicionDelDia = 1))
            val viewModel = crearViewModel()
            advanceUntilIdle()

            assertEquals(1, viewModel.uiState.value.posicionDelDiaEnCurso)
        }

    @Test
    fun `si la version de la sesion difiere de la vigente ningun dia se marca en curso`() = runTest(mainDispatcherRule.dispatcher) {
        val dosDias = listOf<Pair<String, List<Ejercicio>>>("Día 1" to emptyList(), "Espalda" to emptyList())
        rutinas.ponerRutina(rutinaDePrueba(version = 3, dias = dosDias))
        entrenamientos.ponerSesion(sesionDePrueba(versionRutina = 2, posicionDelDia = 1))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.posicionDelDiaEnCurso)
        // Hoy sigue mostrando la sesión: la regla de versión solo afecta a Entrenar.
        assertEquals(1, viewModel.uiState.value.entrenamiento?.posicionDelDia)
    }

    @Test
    fun `si la posicion de la sesion ya no existe en la rutina ningun dia se marca en curso`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutinaDePrueba(version = 2, dias = listOf("Día 1" to emptyList())))
        entrenamientos.ponerSesion(sesionDePrueba(versionRutina = 2, posicionDelDia = 4))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.posicionDelDiaEnCurso)
    }

    @Test
    fun `empezar crea la sesion del dia y avisa para abrir Registrar serie del primer ejercicio`() =
        runTest(mainDispatcherRule.dispatcher) {
            rutinas.ponerRutina(rutina)
            entrenamientos.alIniciar = { Result.success("e-creada") }
            val viewModel = crearViewModel()
            advanceUntilIdle()

            viewModel.eventosDeInicio.test {
                viewModel.onEmpezar("d0")
                advanceUntilIdle()

                assertEquals(EventoDeInicio.SesionIniciada("e-creada", "d0-e0"), awaitItem())
                expectNoEvents()
            }
            assertEquals(listOf("d0"), entrenamientos.iniciadas)
            assertFalse(viewModel.uiState.value.empezando)
        }

    @Test
    fun `un segundo toque en empezar mientras se crea la sesion no crea otra`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutina)
        val respuesta = CompletableDeferred<Result<String>>()
        entrenamientos.alIniciar = { respuesta.await() }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onEmpezar("d0")
        viewModel.onEmpezar("d0")
        runCurrent()
        assertTrue(viewModel.uiState.value.empezando)
        viewModel.onEmpezar("d0")
        runCurrent()

        respuesta.complete(Result.success("e-creada"))
        advanceUntilIdle()

        assertEquals(1, entrenamientos.iniciadas.size)
        assertFalse(viewModel.uiState.value.empezando)
    }

    @Test
    fun `si ya hay una sesion en curso o falla al crearla avisa sin decir por que y no navega`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutina)
        val viewModel = crearViewModel()
        advanceUntilIdle()

        listOf(ErrorDeEntrenamiento.YaHayUnEntrenamientoEnCurso(), ErrorDeEntrenamiento.NoSePudoGuardar()).forEach { error ->
            entrenamientos.alIniciar = { Result.failure(error) }
            viewModel.eventosDeInicio.test {
                viewModel.onEmpezar("d0")
                advanceUntilIdle()

                assertEquals(EventoDeInicio.NoSePudoEmpezar, awaitItem())
                expectNoEvents()
            }
            // El botón vuelve a estar disponible.
            assertFalse(viewModel.uiState.value.empezando)
        }
        assertEquals(2, entrenamientos.iniciadas.size)
    }

    @Test
    fun `empezar un dia que no esta en la rutina avisa y no toca el repositorio`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutina)
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.eventosDeInicio.test {
            viewModel.onEmpezar("dia-que-no-existe")
            advanceUntilIdle()

            assertEquals(EventoDeInicio.NoSePudoEmpezar, awaitItem())
        }
        assertTrue(entrenamientos.iniciadas.isEmpty())
    }

    @Test
    fun `una rutina sin dias se trata como sin rutina`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutinaDePrueba(dias = emptyList()))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals(EstadoRutinaAlumno.SinRutina, viewModel.uiState.value.rutina)
    }

    @Test
    fun `sin conexion y sin rutina en el celular pide conectarse y marca el indicador`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.alSincronizar = { Result.failure(ErrorDeRutinaAlumno.SinConexion()) }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals(EstadoRutinaAlumno.NuncaDescargadaSinConexion, viewModel.uiState.value.rutina)
        assertTrue(viewModel.uiState.value.sinConexion)
    }

    @Test
    fun `un error del servidor o una cuenta no disponible sin rutina muestran el error de descarga`() =
        runTest(mainDispatcherRule.dispatcher) {
            listOf(ErrorDeRutinaAlumno.Inesperado(), ErrorDeRutinaAlumno.CuentaNoDisponible()).forEach { error ->
                rutinas.alSincronizar = { Result.failure(error) }
                val viewModel = crearViewModel()
                advanceUntilIdle()

                assertEquals(EstadoRutinaAlumno.ErrorDeDescarga, viewModel.uiState.value.rutina)
                assertFalse(viewModel.uiState.value.sinConexion)
            }
        }

    @Test
    fun `con rutina en Room un error de refresco no se muestra pero la falta de conexion si`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.ponerRutina(rutina)
        rutinas.alSincronizar = { Result.failure(ErrorDeRutinaAlumno.SinConexion()) }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals(EstadoRutinaAlumno.ConRutina(rutina), viewModel.uiState.value.rutina)
        assertTrue(viewModel.uiState.value.sinConexion)
    }

    @Test
    fun `si la primera descarga pasa de 10 segundos termina en error`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.alSincronizar = { awaitCancellation() }
        val viewModel = crearViewModel()
        runCurrent()

        advanceTimeBy(TOPE_DE_DESCARGA_MS - 1)
        assertEquals(EstadoRutinaAlumno.Cargando, viewModel.uiState.value.rutina)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(EstadoRutinaAlumno.ErrorDeDescarga, viewModel.uiState.value.rutina)
    }

    @Test
    fun `reintentar despues de un error trae la rutina`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.alSincronizar = { Result.failure(ErrorDeRutinaAlumno.Inesperado()) }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        rutinas.alSincronizar = {
            rutinas.ponerRutina(rutina)
            Result.success(Unit)
        }
        viewModel.onReintentar()
        advanceUntilIdle()

        assertEquals(EstadoRutinaAlumno.ConRutina(rutina), viewModel.uiState.value.rutina)
        assertEquals(2, rutinas.sincronizaciones)
    }

    @Test
    fun `volver a revisar sin conexion avisa una vez y sigue mostrando que no hay rutina`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()
        assertEquals(EstadoRutinaAlumno.SinRutina, viewModel.uiState.value.rutina)

        viewModel.sinConexionAlRevisar.test {
            rutinas.alSincronizar = { Result.failure(ErrorDeRutinaAlumno.SinConexion()) }
            viewModel.onReintentar()
            advanceUntilIdle()

            awaitItem()
            expectNoEvents()
        }
        assertEquals(EstadoRutinaAlumno.SinRutina, viewModel.uiState.value.rutina)
        assertTrue(viewModel.uiState.value.sinConexion)
    }

    @Test
    fun `el intento automatico sin conexion no muestra el aviso de reintento`() = runTest(mainDispatcherRule.dispatcher) {
        rutinas.alSincronizar = { Result.failure(ErrorDeRutinaAlumno.SinConexion()) }
        val viewModel = crearViewModel()

        viewModel.sinConexionAlRevisar.test {
            advanceUntilIdle()
            expectNoEvents()
        }
    }

    @Test
    fun `mientras revisa el boton queda deshabilitado y no se lanza otra descarga`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        val respuesta = CompletableDeferred<Result<Unit>>()
        rutinas.alSincronizar = { respuesta.await() }
        viewModel.onReintentar()
        viewModel.onReintentar()
        runCurrent()

        assertTrue(viewModel.uiState.value.revisando)
        assertEquals(2, rutinas.sincronizaciones)

        respuesta.complete(Result.success(Unit))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.revisando)
    }

    @Test
    fun `saluda por el primer nombre y sin sesion no hay nombre`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()
        assertEquals("Tomás", viewModel.uiState.value.nombre)

        sesiones.emitirSesion(null)
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.nombre)
    }

    @Test
    fun `un nombre vacio o en blanco no saluda`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        listOf("", "   ").forEach { nombre ->
            sesiones.emitirSesion(sesiones.sesionEnMemoria!!.copy(nombre = nombre))
            advanceUntilIdle()
            assertNull("nombre \"$nombre\"", viewModel.uiState.value.nombre)
        }

        sesiones.emitirSesion(sesiones.sesionEnMemoria!!.copy(nombre = "  Ana María "))
        advanceUntilIdle()
        assertEquals("Ana", viewModel.uiState.value.nombre)
    }

    private fun estadoDeEnvio(series: Int = 0, otras: Boolean = false, rechazadas: Int = 0) =
        EstadoDeEnvio(seriesSinEnviar = series, hayOtrasOperacionesSinEnviar = otras, seriesRechazadas = rechazadas)

    @Test
    fun `sin nada pendiente ni rechazado el indicador esta sincronizado`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        assertEquals(EstadoDeEnvio.TODO_ENVIADO, viewModel.uiState.value.envio)
        assertEquals(EstadoDeEnvio.TODO_ENVIADO, viewModel.uiState.value.indicadorDeEnvio)
    }

    @Test
    fun `lo que ya estaba pendiente al abrir la app se muestra al instante`() = runTest(mainDispatcherRule.dispatcher) {
        entrenamientos.ponerEstadoDeEnvio(estadoDeEnvio(series = 3, otras = true, rechazadas = 1))
        val viewModel = crearViewModel()
        runCurrent()

        assertEquals(estadoDeEnvio(series = 3, otras = true, rechazadas = 1), viewModel.uiState.value.indicadorDeEnvio)
    }

    @Test
    fun `una serie recien guardada no muestra la fila de pendiente hasta que pasa la retencion mas el antirrebote`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()
            advanceUntilIdle()

            entrenamientos.ponerEstadoDeEnvio(estadoDeEnvio(series = 1))
            runCurrent()

            // El estado real ya cuenta la serie (lo usa el diálogo de cierre de sesión); la fila de Hoy, todavía no.
            assertEquals(estadoDeEnvio(series = 1), viewModel.uiState.value.envio)
            assertEquals(EstadoDeEnvio.TODO_ENVIADO, viewModel.uiState.value.indicadorDeEnvio)

            advanceTimeBy(RETARDO_DE_PENDIENTE_EN_HOY.toMillis() - 1)
            runCurrent()
            assertEquals(EstadoDeEnvio.TODO_ENVIADO, viewModel.uiState.value.indicadorDeEnvio)

            advanceTimeBy(1)
            runCurrent()
            assertEquals(estadoDeEnvio(series = 1), viewModel.uiState.value.indicadorDeEnvio)
        }

    @Test
    fun `el retraso es de 11 segundos de retencion mas 5 de antirrebote`() {
        assertEquals(16_000L, RETARDO_DE_PENDIENTE_EN_HOY.toMillis())
    }

    @Test
    fun `una serie que sale antes de que pase el retraso nunca muestra la fila de pendiente`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()
            advanceUntilIdle()

            entrenamientos.ponerEstadoDeEnvio(estadoDeEnvio(series = 1))
            runCurrent()
            advanceTimeBy(11_500)
            runCurrent()
            assertEquals(EstadoDeEnvio.TODO_ENVIADO, viewModel.uiState.value.indicadorDeEnvio)

            // Salió dentro del plazo: no queda ningún retraso pendiente que la muestre después.
            entrenamientos.ponerEstadoDeEnvio(EstadoDeEnvio.TODO_ENVIADO)
            runCurrent()
            advanceTimeBy(RETARDO_DE_PENDIENTE_EN_HOY.toMillis())
            runCurrent()
            assertEquals(EstadoDeEnvio.TODO_ENVIADO, viewModel.uiState.value.indicadorDeEnvio)
        }

    @Test
    fun `con la fila ya visible los cambios de cantidad se ven al instante y al vaciarse se apaga`() =
        runTest(mainDispatcherRule.dispatcher) {
            entrenamientos.ponerEstadoDeEnvio(estadoDeEnvio(series = 1))
            val viewModel = crearViewModel()
            runCurrent()
            assertEquals(estadoDeEnvio(series = 1), viewModel.uiState.value.indicadorDeEnvio)

            entrenamientos.ponerEstadoDeEnvio(estadoDeEnvio(series = 2))
            runCurrent()
            assertEquals(estadoDeEnvio(series = 2), viewModel.uiState.value.indicadorDeEnvio)

            entrenamientos.ponerEstadoDeEnvio(EstadoDeEnvio.TODO_ENVIADO)
            runCurrent()
            assertEquals(EstadoDeEnvio.TODO_ENVIADO, viewModel.uiState.value.indicadorDeEnvio)
        }

    @Test
    fun `las operaciones de la sesion sin series tambien esperan el retraso`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        entrenamientos.ponerEstadoDeEnvio(estadoDeEnvio(otras = true))
        runCurrent()
        assertEquals(EstadoDeEnvio.TODO_ENVIADO, viewModel.uiState.value.indicadorDeEnvio)

        advanceTimeBy(RETARDO_DE_PENDIENTE_EN_HOY.toMillis())
        runCurrent()
        assertEquals(estadoDeEnvio(otras = true), viewModel.uiState.value.indicadorDeEnvio)
    }

    @Test
    fun `las series rechazadas se ven al instante, sin retraso`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        entrenamientos.ponerEstadoDeEnvio(estadoDeEnvio(rechazadas = 2))
        runCurrent()

        assertEquals(estadoDeEnvio(rechazadas = 2), viewModel.uiState.value.indicadorDeEnvio)
    }

    @Test
    fun `con rechazadas y pendientes la fila de pendiente espera pero el banner no`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        entrenamientos.ponerEstadoDeEnvio(estadoDeEnvio(series = 1, rechazadas = 1))
        runCurrent()

        assertEquals(estadoDeEnvio(rechazadas = 1), viewModel.uiState.value.indicadorDeEnvio)
        assertEquals(estadoDeEnvio(series = 1, rechazadas = 1), viewModel.uiState.value.envio)
    }

    @Test
    fun `cerrar sesion pregunta primero y cancelar no la cierra`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onCerrarSesion()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.confirmandoCierre)
        assertEquals(0, sesiones.llamadasLogout)

        viewModel.onCancelarCierreDeSesion()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.confirmandoCierre)
        assertEquals(0, sesiones.llamadasLogout)
    }

    @Test
    fun `confirmar cierra la sesion una sola vez aunque se toque dos veces`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onCerrarSesion()
        viewModel.onConfirmarCierreDeSesion()
        viewModel.onConfirmarCierreDeSesion()
        advanceUntilIdle()

        assertEquals(1, sesiones.llamadasLogout)
        assertFalse(viewModel.uiState.value.confirmandoCierre)
        assertTrue(viewModel.uiState.value.cerrandoSesion)
    }

    @Test
    fun `confirmar sin haber preguntado no cierra la sesion`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onConfirmarCierreDeSesion()
        advanceUntilIdle()

        assertEquals(0, sesiones.llamadasLogout)
    }

    @Test
    fun `cerrar sesion con registros sin enviar no se bloquea`() = runTest(mainDispatcherRule.dispatcher) {
        entrenamientos.ponerEstadoDeEnvio(estadoDeEnvio(series = 3))
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onCerrarSesion()
        viewModel.onConfirmarCierreDeSesion()
        advanceUntilIdle()

        assertEquals(1, sesiones.llamadasLogout)
    }

    @Test
    fun `el dialogo de cierre cuenta todo lo pendiente aunque la fila de Hoy todavia no lo muestre`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()
            advanceUntilIdle()

            entrenamientos.ponerEstadoDeEnvio(estadoDeEnvio(series = 2, rechazadas = 1))
            runCurrent()
            viewModel.onCerrarSesion()
            runCurrent()

            val estado = viewModel.uiState.value
            assertTrue(estado.confirmandoCierre)
            assertEquals(2, estado.envio.seriesSinEnviar)
            assertEquals(0, estado.indicadorDeEnvio.seriesSinEnviar)
        }

    @Test
    fun `el dialogo de cierre sabe si hay un entrenamiento en curso`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.entrenamiento)

        entrenamientos.ponerSesion(sesionDePrueba(id = "e1", ejercicios = listOf(ejercicioDeSesionDePrueba("er1"))))
        advanceUntilIdle()
        viewModel.onCerrarSesion()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.confirmandoCierre)
        assertEquals("e1", viewModel.uiState.value.entrenamiento?.id)
    }

    @Test
    fun `la conectividad se consulta al abrir el dialogo y no al crear el ViewModel`() = runTest(mainDispatcherRule.dispatcher) {
        conectividad.conectado = false
        val viewModel = crearViewModel()
        advanceUntilIdle()
        assertEquals(0, conectividad.consultas)
        assertFalse(viewModel.uiState.value.cierreSinConexion)

        viewModel.onCerrarSesion()
        advanceUntilIdle()

        assertEquals(1, conectividad.consultas)
        assertTrue(viewModel.uiState.value.confirmandoCierre)
        assertTrue(viewModel.uiState.value.cierreSinConexion)
    }

    @Test
    fun `el aviso de falta de conexion cambia si la conectividad cambia entre aperturas`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onCerrarSesion()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.cierreSinConexion)
        viewModel.onCancelarCierreDeSesion()

        conectividad.conectado = false
        viewModel.onCerrarSesion()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.cierreSinConexion)
        viewModel.onCancelarCierreDeSesion()

        conectividad.conectado = true
        viewModel.onCerrarSesion()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.cierreSinConexion)
        assertEquals(3, conectividad.consultas)
    }

    @Test
    fun `con el dialogo abierto un segundo pedido no vuelve a consultar ni cambia el aviso`() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.onCerrarSesion()
        conectividad.conectado = false
        viewModel.onCerrarSesion()
        advanceUntilIdle()

        assertEquals(1, conectividad.consultas)
        assertFalse(viewModel.uiState.value.cierreSinConexion)
    }

    @Test
    fun `si el logout falla el boton vuelve a estar disponible y se avisa`() = runTest(mainDispatcherRule.dispatcher) {
        sesiones.alLogout = { throw IllegalStateException("sin disco") }
        val viewModel = crearViewModel()
        advanceUntilIdle()

        viewModel.errorAlCerrarSesion.test {
            viewModel.onCerrarSesion()
            viewModel.onConfirmarCierreDeSesion()
            advanceUntilIdle()

            awaitItem()
            expectNoEvents()
        }
        assertFalse(viewModel.uiState.value.cerrandoSesion)
        assertFalse(viewModel.uiState.value.confirmandoCierre)

        // Se puede volver a intentar.
        sesiones.alLogout = {}
        viewModel.onCerrarSesion()
        viewModel.onConfirmarCierreDeSesion()
        advanceUntilIdle()
        assertEquals(2, sesiones.llamadasLogout)
        assertTrue(viewModel.uiState.value.cerrandoSesion)
    }

    @Test
    fun `el aviso de sin conexion sigue a la red en vivo y volver la red no repite una descarga que ya salio bien`() =
        runTest(mainDispatcherRule.dispatcher) {
            val viewModel = crearViewModel()
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.sinConexion)

            conectividad.conectado = false
            runCurrent()
            assertTrue(viewModel.uiState.value.sinConexion)

            conectividad.conectado = true
            advanceUntilIdle()
            assertFalse(viewModel.uiState.value.sinConexion)
            assertEquals(1, rutinas.sincronizaciones)
        }

    @Test
    fun `si el ultimo intento fallo por falta de conexion al volver la red se vuelve a sincronizar y el aviso se va`() =
        runTest(mainDispatcherRule.dispatcher) {
            conectividad.conectado = false
            rutinas.alSincronizar = { Result.failure(ErrorDeRutinaAlumno.SinConexion()) }
            val viewModel = crearViewModel()
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.sinConexion)
            assertEquals(1, rutinas.sincronizaciones)

            rutinas.alSincronizar = { Result.success(Unit) }
            conectividad.conectado = true
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.sinConexion)
            assertEquals(2, rutinas.sincronizaciones)
        }

    @Test
    fun `con red pero sin llegar al servidor el aviso sigue hasta que un intento sale bien`() =
        runTest(mainDispatcherRule.dispatcher) {
            rutinas.alSincronizar = { Result.failure(ErrorDeRutinaAlumno.SinConexion()) }
            val viewModel = crearViewModel()
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.sinConexion)

            rutinas.alSincronizar = { Result.success(Unit) }
            viewModel.onReintentar()
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.sinConexion)
        }

    @Test
    fun `un intento que arranco sin red se cancela y se reintenta cuando vuelve la red`() =
        runTest(mainDispatcherRule.dispatcher) {
            conectividad.conectado = false
            rutinas.alSincronizar = { awaitCancellation() }
            val viewModel = crearViewModel()
            runCurrent()
            assertTrue(viewModel.uiState.value.sinConexion)

            rutinas.alSincronizar = { Result.success(Unit) }
            conectividad.conectado = true
            advanceUntilIdle()

            assertFalse(viewModel.uiState.value.sinConexion)
            assertEquals(2, rutinas.sincronizaciones)
        }
}
