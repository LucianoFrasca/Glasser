package com.glasser.android.feature.auth.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import app.cash.turbine.test
import com.glasser.android.core.database.DatosLocalesDeUsuarioRoom
import com.glasser.android.core.datastore.CifradorAesGcm
import com.glasser.android.core.datastore.SessionDataStore
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.feature.alumnos.data.toEntity
import com.glasser.android.feature.auth.domain.ErrorDeSesion
import com.glasser.android.feature.auth.domain.RegistrosSinSincronizar
import com.glasser.android.feature.auth.domain.Rol
import com.glasser.android.feature.auth.domain.Sesion
import com.glasser.android.feature.rutinas.data.toEntidades
import com.glasser.android.testutil.FakeAlumnoDao
import com.glasser.android.testutil.FakeAuthApi
import com.glasser.android.testutil.FakeMeApi
import com.glasser.android.testutil.FakeEntrenamientoDao
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.FakeProgramadorSync
import com.glasser.android.testutil.FakeRutinaDao
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_COACH
import com.glasser.android.testutil.ID_OTRO_ALUMNO
import com.glasser.android.testutil.ID_OTRO_USUARIO
import com.glasser.android.testutil.ID_USUARIO
import com.glasser.android.testutil.TransaccionDirecta
import com.glasser.android.testutil.alumnoDto
import com.glasser.android.testutil.authResponse
import com.glasser.android.testutil.claveDePrueba
import com.glasser.android.testutil.crearSessionDataStore
import com.glasser.android.testutil.errorHttp
import com.glasser.android.testutil.rutinaDto
import com.glasser.android.testutil.sesionGuardada
import com.glasser.android.testutil.usuarioDto
import com.glasser.android.testutil.usuarioGuardado
import java.io.File
import java.io.IOException
import java.security.ProviderException
import java.time.Instant
import okhttp3.OkHttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SesionRepositoryImplTest {

    @get:Rule
    val carpeta = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()
    private val scope = CoroutineScope(dispatcher + Job())
    private val sesionLocal by lazy {
        crearSessionDataStore(File(carpeta.root, "sesion.preferences_pb"), scope, dispatcher)
    }
    private val authApi = FakeAuthApi()
    private val meApi = FakeMeApi()
    private val alumnoDao = FakeAlumnoDao()
    private val rutinaDao = FakeRutinaDao()
    private val outboxDao = FakeOutboxDao()
    private val programador = FakeProgramadorSync()
    private val repositorio by lazy { crearRepositorio(sesionLocal) }

    private fun crearRepositorio(sesionLocal: SessionDataStore): SesionRepositoryImpl {
        val datosLocales =
            DatosLocalesDeUsuarioRoom(TransaccionDirecta(), alumnoDao, rutinaDao, FakeEntrenamientoDao(outboxDao))
        return SesionRepositoryImpl(
            authApi = authApi,
            meApi = meApi,
            sesionLocal = sesionLocal,
            clienteAutenticado = OkHttpClient(),
            datosLocales = datosLocales,
            limpieza = LimpiezaAlCerrarSesion(sesionLocal, TransaccionDirecta(), datosLocales, programador, scope),
            outboxDao = outboxDao,
            programador = programador,
        )
    }

    private val usuarioAlumno = usuarioGuardado(rol = "ALUMNO").copy(coachId = null, alumnoId = ID_ALUMNO)

    /** Datos de usuario en Room: un alumno del coach y una rutina cacheada. */
    private suspend fun cargarDatosLocales() {
        alumnoDao.guardar(alumnoDto().toEntity(ID_COACH))
        val rutina = rutinaDto().toEntidades(ID_ALUMNO, coachId = null)
        rutinaDao.insertarRutina(rutina.rutina)
        rutinaDao.insertarDias(rutina.dias)
        rutinaDao.insertarEjercicios(rutina.ejercicios)
    }

    private fun encolar(alumnoId: String = ID_ALUMNO): OutboxEntity = outboxDao.agregar(
        OutboxEntity.nueva(alumnoId, "CONSENTIMIENTO_ACEPTADO", "ALUMNO", alumnoId, """{"acepto":true}""", Instant.EPOCH),
    )

    private fun assertSinDatosLocales() {
        assertTrue(alumnoDao.contenido().isEmpty())
        assertTrue(rutinaDao.rutinas().isEmpty())
        assertTrue(rutinaDao.dias().isEmpty())
        assertTrue(rutinaDao.ejercicios().isEmpty())
    }

    private val sesionEsperada = Sesion(
        id = ID_USUARIO,
        nombre = "Lucía Pérez",
        email = "lucia@ejemplo.com",
        rol = Rol.COACH,
        coachId = ID_COACH,
    )

    @After
    fun cerrar() {
        scope.cancel()
    }

    @Test
    fun `login exitoso devuelve la sesion y la guarda con los tokens`() = runTest(dispatcher) {
        authApi.alLogin = { authResponse(access = "a1", refresh = "r1") }

        val resultado = repositorio.login(" lucia@ejemplo.com ", "una-contraseña")

        assertEquals(sesionEsperada, resultado.getOrNull())
        assertEquals("lucia@ejemplo.com", authApi.loginsRecibidos.single().email)
        val guardada = sesionLocal.leer()
        assertEquals("a1", guardada?.accessToken)
        assertEquals("r1", guardada?.refreshToken)
    }

    @Test
    fun `sesionActual emite la sesion al hacer login y null al hacer logout`() = runTest(dispatcher) {
        authApi.alLogin = { authResponse(access = "a1", refresh = "r1") }

        repositorio.sesionActual().test {
            assertNull(awaitItem())

            repositorio.login("lucia@ejemplo.com", "una-contraseña")
            assertEquals(sesionEsperada, awaitItem())

            repositorio.logout()
            assertNull(awaitItem())
        }
        assertNull(sesionLocal.leer())
    }

    @Test
    fun `sesionActual no vuelve a emitir cuando solo rotan los tokens`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))

        repositorio.sesionActual().test {
            assertEquals(sesionEsperada, awaitItem())

            sesionLocal.guardar(sesionGuardada(access = "a2", refresh = "r2"))
            expectNoEvents()
        }
    }

    @Test
    fun `login con credenciales incorrectas da CredencialesInvalidas y no guarda nada`() = runTest(dispatcher) {
        authApi.alLogin = { throw errorHttp(401, "CREDENCIALES_INVALIDAS") }

        val error = repositorio.login("lucia@ejemplo.com", "otra").exceptionOrNull()

        assertTrue(error is ErrorDeSesion.CredencialesInvalidas)
        assertNull(sesionLocal.leer())
    }

    @Test
    fun `login con datos invalidos tambien da CredencialesInvalidas`() = runTest(dispatcher) {
        authApi.alLogin = { throw errorHttp(400, "VALIDACION") }

        val error = repositorio.login("no-es-un-email", "x").exceptionOrNull()

        assertTrue(error is ErrorDeSesion.CredencialesInvalidas)
    }

    @Test
    fun `login sin red da SinConexion`() = runTest(dispatcher) {
        authApi.alLogin = { throw IOException("sin red") }

        val error = repositorio.login("lucia@ejemplo.com", "una-contraseña").exceptionOrNull()

        assertTrue(error is ErrorDeSesion.SinConexion)
    }

    @Test
    fun `login con error del servidor da Inesperado`() = runTest(dispatcher) {
        authApi.alLogin = { throw errorHttp(500, "ERROR_INTERNO") }

        val error = repositorio.login("lucia@ejemplo.com", "una-contraseña").exceptionOrNull()

        assertTrue(error is ErrorDeSesion.Inesperado)
    }

    @Test
    fun `login con un rol desconocido da Inesperado y no guarda nada`() = runTest(dispatcher) {
        authApi.alLogin = { authResponse(access = "a1", refresh = "r1", usuario = usuarioDto(rol = "ADMIN")) }

        val error = repositorio.login("lucia@ejemplo.com", "una-contraseña").exceptionOrNull()

        assertTrue(error is ErrorDeSesion.Inesperado)
        assertNull(sesionLocal.leer())
    }

    @Test
    fun `el error no lleva mensaje ni causa del backend`() = runTest(dispatcher) {
        authApi.alLogin = { throw errorHttp(401, "CREDENCIALES_INVALIDAS") }

        val error = repositorio.login("lucia@ejemplo.com", "una-contraseña").exceptionOrNull()

        assertNull(error?.message)
        assertNull(error?.cause)
    }

    @Test
    fun `sincronizarUsuario actualiza los datos y conserva los tokens`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        meApi.alMe = { usuarioDto(nombre = "Lucía P.") }

        val resultado = repositorio.sincronizarUsuario()

        assertEquals(sesionEsperada.copy(nombre = "Lucía P."), resultado.getOrNull())
        val guardada = sesionLocal.leer()
        assertEquals("Lucía P.", guardada?.usuario?.nombre)
        assertEquals("a1", guardada?.accessToken)
        assertEquals("r1", guardada?.refreshToken)
    }

    @Test
    fun `sincronizarUsuario sin sesion da SesionVencida sin llamar a la red`() = runTest(dispatcher) {
        val error = repositorio.sincronizarUsuario().exceptionOrNull()

        assertTrue(error is ErrorDeSesion.SesionVencida)
        assertEquals(0, meApi.llamadas)
    }

    @Test
    fun `sincronizarUsuario con 401 y la sesion ya cerrada da SesionVencida`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada())
        meApi.alMe = {
            sesionLocal.borrar() // lo que hace el refresh automático cuando el backend lo rechaza
            throw errorHttp(401, "NO_AUTENTICADO")
        }

        val error = repositorio.sincronizarUsuario().exceptionOrNull()

        assertTrue(error is ErrorDeSesion.SesionVencida)
    }

    @Test
    fun `sincronizarUsuario con 401 y la sesion conservada da Inesperado`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada())
        meApi.alMe = { throw errorHttp(401, "NO_AUTENTICADO") }

        val error = repositorio.sincronizarUsuario().exceptionOrNull()

        assertTrue(error is ErrorDeSesion.Inesperado)
        assertEquals(sesionGuardada(), sesionLocal.leer())
    }

    @Test
    fun `sincronizarUsuario no pisa la sesion de otro usuario que entro durante la llamada`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        val deOtro = sesionGuardada(access = "b1", refresh = "rb1", usuario = usuarioGuardado(id = ID_OTRO_USUARIO))
        meApi.alMe = {
            sesionLocal.borrar() // logout y login de otra cuenta mientras /me estaba en vuelo
            sesionLocal.guardar(deOtro)
            usuarioDto(nombre = "Lucía P.")
        }

        val error = repositorio.sincronizarUsuario().exceptionOrNull()

        assertTrue(error is ErrorDeSesion.SesionVencida)
        assertEquals(deOtro, sesionLocal.leer())
    }

    @Test
    fun `logout borra la sesion y pide al backend revocar el refresh`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))

        repositorio.logout()

        assertNull(sesionLocal.leer())
        assertEquals(listOf("r1"), authApi.logoutsRecibidos)
    }

    @Test
    fun `logout sin red igual borra la sesion local`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        authApi.alLogout = { throw IOException("sin red") }

        repositorio.logout()

        assertNull(sesionLocal.leer())
    }

    @Test
    fun `logout con error del servidor igual borra la sesion local`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        authApi.alLogout = { throw errorHttp(500, "ERROR_INTERNO") }

        repositorio.logout()

        assertNull(sesionLocal.leer())
    }

    @Test
    fun `logout sin sesion no llama al backend`() = runTest(dispatcher) {
        repositorio.logout()

        assertTrue(authApi.logoutsRecibidos.isEmpty())
    }

    @Test
    fun `login con el Keystore roto da Inesperado en vez de fallar`() = runTest(dispatcher) {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(carpeta.root, "roto.preferences_pb") },
        )
        val keystoreRoto = SessionDataStore(dataStore, CifradorAesGcm { throw ProviderException("keystore") }, dispatcher)
        val conKeystoreRoto = crearRepositorio(keystoreRoto)
        authApi.alLogin = { authResponse(access = "a1", refresh = "r1") }

        val error = conKeystoreRoto.login("lucia@ejemplo.com", "una-contraseña").exceptionOrNull()

        assertTrue(error is ErrorDeSesion.Inesperado)
    }

    @Test
    fun `sincronizarUsuario sin red da SinConexion y conserva la sesion`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada())
        meApi.alMe = { throw IOException("sin red") }

        val error = repositorio.sincronizarUsuario().exceptionOrNull()

        assertTrue(error is ErrorDeSesion.SinConexion)
        assertEquals(sesionGuardada(), sesionLocal.leer())
    }

    // ---- datos locales, cola de salida y sincronización (D-57) ----

    @Test
    fun `login de alumno programa la sincronizacion y el de coach no`() = runTest(dispatcher) {
        authApi.alLogin = { authResponse(access = "a1", refresh = "r1") }
        repositorio.login("lucia@ejemplo.com", "una-contraseña")
        assertTrue(programador.llamadas.isEmpty())

        authApi.alLogin = {
            authResponse(access = "a2", refresh = "r2", usuario = usuarioDto(rol = "ALUMNO").copy(coachId = null, alumnoId = ID_ALUMNO))
        }
        repositorio.login("ana@ejemplo.com", "una-contraseña")

        assertEquals(listOf(FakeProgramadorSync.PROGRAMAR), programador.llamadas)
    }

    @Test
    fun `login borra los datos locales que dejo otra sesion pero conserva la cola`() = runTest(dispatcher) {
        cargarDatosLocales()
        val pendiente = encolar()
        authApi.alLogin = { authResponse(access = "a1", refresh = "r1") }

        repositorio.login("lucia@ejemplo.com", "una-contraseña")

        assertSinDatosLocales()
        assertEquals(listOf(pendiente), outboxDao.filas())
    }

    @Test
    fun `login fallido no borra los datos locales`() = runTest(dispatcher) {
        cargarDatosLocales()
        authApi.alLogin = { throw IOException("sin red") }

        repositorio.login("lucia@ejemplo.com", "una-contraseña")

        assertEquals(1, alumnoDao.contenido().size)
        assertEquals(1, rutinaDao.rutinas().size)
    }

    @Test
    fun `logout sin pendientes cancela la sincronizacion y borra los datos locales`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(usuario = usuarioAlumno))
        cargarDatosLocales()

        repositorio.logout()

        assertEquals(listOf(FakeProgramadorSync.CANCELAR), programador.llamadas)
        assertSinDatosLocales()
        assertTrue(outboxDao.filas().isEmpty())
        assertNull(sesionLocal.leer())
    }

    @Test
    fun `logout con pendientes conserva las filas de la cola, PENDIENTE y ERROR`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(usuario = usuarioAlumno))
        cargarDatosLocales()
        val pendiente = encolar()
        val conError = encolar()
        outboxDao.marcarError(conError.seq, "HTTP 400 VALIDACION")

        repositorio.logout()

        assertSinDatosLocales()
        assertEquals(listOf(pendiente.seq, conError.seq), outboxDao.filas().map { it.seq })
        assertEquals(listOf(EstadoOutbox.PENDIENTE, EstadoOutbox.ERROR), outboxDao.filas().map { it.estado })
    }

    @Test
    fun `logout sin red igual borra los datos locales`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(usuario = usuarioAlumno))
        cargarDatosLocales()
        authApi.alLogout = { throw IOException("sin red") }

        repositorio.logout()

        assertSinDatosLocales()
    }

    @Test
    fun `logout termina de limpiar aunque la pantalla que lo llamo se destruya al borrarse la sesion`() =
        runTest(dispatcher) {
            val dataStore = DataStoreConGancho(
                PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(carpeta.root, "gancho.preferences_pb") }),
            )
            val sesionLocal = SessionDataStore(dataStore, CifradorAesGcm { claveDePrueba() }, dispatcher)
            val repositorio = crearRepositorio(sesionLocal)
            sesionLocal.guardar(sesionGuardada(refresh = "r1", usuario = usuarioAlumno))
            cargarDatosLocales()
            // El viewModelScope de la pantalla: se cancela apenas se borra la sesión, porque la
            // navegación a Login destruye la pantalla antes de que el logout termine.
            val pantalla = Job()
            dataStore.despuesDeEscribir = { pantalla.cancel() }

            launch(pantalla) { repositorio.logout() }.join()

            assertTrue(pantalla.isCancelled)
            assertNull(sesionLocal.leer())
            assertSinDatosLocales()
            assertEquals(listOf("r1"), authApi.logoutsRecibidos)
        }

    /** DataStore que corre [despuesDeEscribir] cuando termina cada escritura. */
    private class DataStoreConGancho(private val real: DataStore<Preferences>) : DataStore<Preferences> {
        var despuesDeEscribir: () -> Unit = {}

        override val data: Flow<Preferences> get() = real.data

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            real.updateData(transform).also { despuesDeEscribir() }
    }

    @Test
    fun `registrosSinSincronizar cuenta pendientes y con error del alumno de la sesion`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(usuario = usuarioAlumno))
        encolar()
        encolar(alumnoId = ID_OTRO_ALUMNO)

        repositorio.registrosSinSincronizar().test {
            assertEquals(RegistrosSinSincronizar(pendientes = 1, conError = 0), awaitItem())

            val segunda = encolar()
            assertEquals(RegistrosSinSincronizar(pendientes = 2, conError = 0), awaitItem())

            outboxDao.marcarError(segunda.seq, "HTTP 400 VALIDACION")
            assertEquals(RegistrosSinSincronizar(pendientes = 1, conError = 1), awaitItem())

            // Al cerrar sesión ya no hay alumno: no se informan los registros de nadie.
            sesionLocal.borrar()
            assertEquals(RegistrosSinSincronizar.NINGUNO, awaitItem())
        }
    }

    @Test
    fun `registrosSinSincronizar con sesion de coach no informa nada`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada())
        encolar()

        repositorio.registrosSinSincronizar().test {
            assertEquals(RegistrosSinSincronizar.NINGUNO, awaitItem())
        }
    }
}
