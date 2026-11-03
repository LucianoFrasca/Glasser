package com.glasser.android.feature.auth.data

import com.glasser.android.core.database.DatosLocalesDeUsuarioRoom
import com.glasser.android.core.network.auth.RenovadorDeSesion
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.feature.alumnos.data.ConsentimientoLocalEntity
import com.glasser.android.feature.alumnos.data.toEntity
import com.glasser.android.feature.rutinas.data.toEntidades
import com.glasser.android.testutil.FakeAlarmaDeDescanso
import com.glasser.android.testutil.FakeAlumnoDao
import com.glasser.android.testutil.FakeAuthApi
import com.glasser.android.testutil.FakeConsentimientoLocalDao
import com.glasser.android.testutil.FakeLimpiadorDeFotosEnCache
import com.glasser.android.testutil.FakeDescansoDao
import com.glasser.android.testutil.FakeAlimentoDao
import com.glasser.android.testutil.FakeRegistroComidaDao
import com.glasser.android.testutil.FakeRegistroPesoDao
import com.glasser.android.testutil.FakeFotoProgresoDao
import com.glasser.android.testutil.almacenDeFotosDePrueba
import com.glasser.android.testutil.FakePlanAlimentacionDao
import com.glasser.android.testutil.FakeEntrenamientoDao
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakeProgramadorSync
import com.glasser.android.testutil.FakeRutinaDao
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_COACH
import com.glasser.android.testutil.ID_OTRO_USUARIO
import com.glasser.android.testutil.TransaccionDirecta
import com.glasser.android.testutil.alumnoDto
import com.glasser.android.testutil.authResponse
import com.glasser.android.testutil.crearSessionDataStore
import com.glasser.android.testutil.errorHttp
import com.glasser.android.testutil.rutinaDto
import com.glasser.android.testutil.sesionGuardada
import com.glasser.android.testutil.usuarioGuardado
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class LimpiezaAlCerrarSesionTest {

    @get:Rule
    val carpeta = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()
    private val scope = CoroutineScope(dispatcher + Job())
    private val sesionLocal by lazy {
        crearSessionDataStore(File(carpeta.root, "sesion.preferences_pb"), scope, dispatcher)
    }
    private val alumnoDao = FakeAlumnoDao()
    private val rutinaDao = FakeRutinaDao()
    private val outboxDao = FakeOutboxDao()
    private val consentimientoLocalDao = FakeConsentimientoLocalDao()
    private val programador = FakeProgramadorSync()
    private val limpiadorDeCamara = FakeLimpiadorDeFotosEnCache()
    private val alarma = FakeAlarmaDeDescanso()
    private val entrenamientoDao = FakeEntrenamientoDao(outboxDao)
    private val limpieza by lazy {
        LimpiezaAlCerrarSesion(
            sesionLocal = sesionLocal,
            transaccion = TransaccionDirecta(),
            datosLocales = DatosLocalesDeUsuarioRoom(
                TransaccionDirecta(), alumnoDao, rutinaDao, entrenamientoDao, FakeDescansoDao(entrenamientoDao),
            FakePlanAlimentacionDao(), FakeRegistroComidaDao(), FakeAlimentoDao(),
            FakeRegistroPesoDao(), FakeFotoProgresoDao(), almacenDeFotosDePrueba(), limpiadorDeCamara,
            com.glasser.android.testutil.FakeRachaDao(), com.glasser.android.testutil.FakeTableroDao(), com.glasser.android.testutil.FakeResumenSemanalDao(), com.glasser.android.testutil.FakeZonasInformadas(),
            ),
            programador = programador,
            alarmaDeDescanso = alarma,
            alcance = scope,
        )
    }

    private val usuarioAlumno = usuarioGuardado(rol = "ALUMNO").copy(coachId = null, alumnoId = ID_ALUMNO)

    @After
    fun cerrar() {
        scope.cancel()
    }

    /** Datos de usuario en Room (un alumno del coach y una rutina) y lo que sobrevive al cierre. */
    private suspend fun cargarDatos() {
        alumnoDao.guardar(alumnoDto().toEntity(ID_COACH))
        val rutina = rutinaDto().toEntidades(ID_ALUMNO, coachId = null)
        rutinaDao.insertarRutina(rutina.rutina)
        rutinaDao.insertarDias(rutina.dias)
        rutinaDao.insertarEjercicios(rutina.ejercicios)
        outboxDao.agregar(
            OutboxEntity.nueva(ID_ALUMNO, "CONSENTIMIENTO_ACEPTADO", "ALUMNO", ID_ALUMNO, """{"acepto":true}""", Instant.EPOCH),
        )
        consentimientoLocalDao.insertarSiNoExiste(ConsentimientoLocalEntity(ID_ALUMNO, aceptadoEnMillis = 1_000L))
    }

    private fun hayDatosDeUsuario() = alumnoDao.contenido().isNotEmpty() || rutinaDao.rutinas().isNotEmpty() ||
        rutinaDao.dias().isNotEmpty() || rutinaDao.ejercicios().isNotEmpty()

    private fun assertConservaColaYConsentimiento() {
        assertEquals(1, outboxDao.filas().size)
        assertEquals(1, consentimientoLocalDao.contenido().size)
    }

    @Test
    fun `un refresh rechazado cancela la sincronizacion y borra los datos, conservando cola y consentimiento`() =
        runTest(dispatcher) {
            sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1", usuario = usuarioAlumno))
            cargarDatos()
            limpieza.observar()
            val authApi = FakeAuthApi().apply { alRefresh = { throw errorHttp(401, "SESION_INVALIDA") } }

            // Una request con a1 recibió 401 y el backend rechaza el refresh: la sesión se cierra sin
            // pasar por el logout.
            assertNull(RenovadorDeSesion(authApi, sesionLocal).tokenParaReintentar("a1"))

            assertNull(sesionLocal.leer())
            assertEquals(listOf(FakeProgramadorSync.CANCELAR), programador.llamadas)
            assertEquals(listOf(FakeAlarmaDeDescanso.CANCELAR), alarma.llamadas)
            assertFalse(hayDatosDeUsuario())
            assertConservaColaYConsentimiento()
        }

    @Test
    fun `al arrancar sin sesion completa una limpieza que quedo a medias`() = runTest(dispatcher) {
        cargarDatos()

        limpieza.observar()

        assertFalse(hayDatosDeUsuario())
        assertConservaColaYConsentimiento()
    }

    @Test
    fun `con sesion no borra nada, tampoco cuando rotan los tokens`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1", usuario = usuarioAlumno))
        cargarDatos()
        limpieza.observar()
        val authApi = FakeAuthApi().apply { alRefresh = { authResponse(access = "a2", refresh = "r2") } }

        RenovadorDeSesion(authApi, sesionLocal).tokenParaReintentar("a1")

        assertEquals("r2", sesionLocal.leer()?.refreshToken)
        assertTrue(programador.llamadas.isEmpty())
        assertTrue(alarma.llamadas.isEmpty())
        assertTrue(hayDatosDeUsuario())
    }

    @Test
    fun `una limpieza que llega tarde no borra los datos de la cuenta que entro despues`() = runTest(dispatcher) {
        // Otra cuenta ya inició sesión y bajó sus datos cuando llega la limpieza del cierre anterior.
        sesionLocal.guardar(sesionGuardada(usuario = usuarioGuardado(id = ID_OTRO_USUARIO)))
        cargarDatos()

        limpieza.borrarDatosSiNoHaySesion()

        assertTrue(hayDatosDeUsuario())
        // Tampoco le cancela el descanso.
        assertTrue(alarma.llamadas.isEmpty())
    }

    @Test
    fun `al cerrar la sesion tambien barre las fotos temporales de la camara y la cache de imagenes`() = runTest(dispatcher) {
        cargarDatos()

        limpieza.observar()

        assertEquals(1, limpiadorDeCamara.limpiezas)
    }

    @Test
    fun `con sesion no barre las fotos temporales`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1", usuario = usuarioAlumno))
        limpieza.observar()

        assertEquals(0, limpiadorDeCamara.limpiezas)
    }
}
