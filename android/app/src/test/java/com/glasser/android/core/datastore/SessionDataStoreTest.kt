package com.glasser.android.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.cash.turbine.test
import com.glasser.android.testutil.ID_OTRO_USUARIO
import com.glasser.android.testutil.claveDePrueba
import com.glasser.android.testutil.crearSessionDataStore
import com.glasser.android.testutil.sesionGuardada
import com.glasser.android.testutil.usuarioGuardado
import java.io.File
import java.security.GeneralSecurityException
import java.security.ProviderException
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
class SessionDataStoreTest {

    @get:Rule
    val carpeta = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()
    private val scope = CoroutineScope(dispatcher + Job())
    private val archivo by lazy { File(carpeta.root, "sesion.preferences_pb") }
    private val sesionLocal by lazy { crearSessionDataStore(archivo, scope, dispatcher) }

    @After
    fun cerrar() {
        scope.cancel()
    }

    @Test
    fun `sin nada guardado no hay sesion`() = runTest(dispatcher) {
        assertNull(sesionLocal.leer())
    }

    @Test
    fun `emite la sesion al guardarla y null al borrarla`() = runTest(dispatcher) {
        sesionLocal.sesion.test {
            assertNull(awaitItem())

            sesionLocal.guardar(sesionGuardada())
            assertEquals(sesionGuardada(), awaitItem())

            sesionLocal.borrar()
            assertNull(awaitItem())
        }
    }

    @Test
    fun `leer devuelve lo ultimo guardado`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))
        sesionLocal.guardar(sesionGuardada(access = "a2", refresh = "r2"))

        assertEquals(sesionGuardada(access = "a2", refresh = "r2"), sesionLocal.leer())
    }

    @Test
    fun `en disco no quedan los tokens ni los datos del usuario en claro`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "access-en-claro", refresh = "refresh-en-claro"))

        val contenido = archivo.readBytes().decodeToString()
        assertTrue(contenido.isNotEmpty())
        assertFalse(contenido.contains("access-en-claro"))
        assertFalse(contenido.contains("refresh-en-claro"))
        assertFalse(contenido.contains("lucia@ejemplo.com"))
    }

    @Test
    fun `una sesion cifrada con otra clave se lee como sin sesion`() = runTest(dispatcher) {
        val dataStore = PreferenceDataStoreFactory.create(scope = scope, produceFile = { archivo })
        val conClaveA = SessionDataStore(dataStore, CifradorAesGcm { claveDePrueba() }, dispatcher)
        val conClaveB = SessionDataStore(dataStore, CifradorAesGcm { claveDePrueba() }, dispatcher)

        conClaveA.guardar(sesionGuardada())

        assertNull(conClaveB.leer())
    }

    @Test
    fun `reemplazarSiVigente cambia la sesion si el refresh coincide`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))

        val reemplazada = sesionLocal.reemplazarSiVigente("r1", sesionGuardada(access = "a2", refresh = "r2"))

        assertTrue(reemplazada)
        assertEquals(sesionGuardada(access = "a2", refresh = "r2"), sesionLocal.leer())
    }

    @Test
    fun `reemplazarSiVigente no toca la sesion si el refresh ya cambio`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a2", refresh = "r2"))

        val reemplazada = sesionLocal.reemplazarSiVigente("r1", sesionGuardada(access = "a3", refresh = "r3"))

        assertFalse(reemplazada)
        assertEquals(sesionGuardada(access = "a2", refresh = "r2"), sesionLocal.leer())
    }

    @Test
    fun `reemplazarSiVigente no revive una sesion borrada`() = runTest(dispatcher) {
        val reemplazada = sesionLocal.reemplazarSiVigente("r1", sesionGuardada(access = "a2", refresh = "r2"))

        assertFalse(reemplazada)
        assertNull(sesionLocal.leer())
    }

    @Test
    fun `reemplazarSiVigente con null borra la sesion`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(refresh = "r1"))

        assertTrue(sesionLocal.reemplazarSiVigente("r1", nueva = null))
        assertNull(sesionLocal.leer())
    }

    @Test
    fun `actualizarUsuario conserva los tokens`() = runTest(dispatcher) {
        sesionLocal.guardar(sesionGuardada(access = "a1", refresh = "r1"))

        sesionLocal.actualizarUsuario(usuarioGuardado(nombre = "Lucía P."))

        val guardada = sesionLocal.leer()
        assertEquals("Lucía P.", guardada?.usuario?.nombre)
        assertEquals("a1", guardada?.accessToken)
        assertEquals("r1", guardada?.refreshToken)
    }

    @Test
    fun `actualizarUsuario sin sesion no crea una`() = runTest(dispatcher) {
        assertFalse(sesionLocal.actualizarUsuario(usuarioGuardado()))

        assertNull(sesionLocal.leer())
    }

    @Test
    fun `actualizarUsuario no pisa la sesion de otro usuario`() = runTest(dispatcher) {
        val deOtro = sesionGuardada(access = "b1", refresh = "rb1", usuario = usuarioGuardado(id = ID_OTRO_USUARIO))
        sesionLocal.guardar(deOtro)

        val actualizada = sesionLocal.actualizarUsuario(usuarioGuardado(nombre = "Lucía P."))

        assertFalse(actualizada)
        assertEquals(deOtro, sesionLocal.leer())
    }

    @Test
    fun `un archivo corrupto se lee como sin sesion en vez de fallar`() = runTest(dispatcher) {
        archivo.writeBytes(byteArrayOf(0x7f, 0x00, 0x13, 0x37, 0x42))

        assertNull(sesionLocal.leer())
        sesionLocal.sesion.test {
            assertNull(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `si el Keystore falla al leer se trata como sin sesion`() = runTest(dispatcher) {
        val dataStore = PreferenceDataStoreFactory.create(scope = scope, produceFile = { archivo })
        val clave = claveDePrueba()
        SessionDataStore(dataStore, CifradorAesGcm { clave }, dispatcher).guardar(sesionGuardada())
        val keystoreRoto = SessionDataStore(dataStore, CifradorAesGcm { throw ProviderException("keystore") }, dispatcher)

        assertNull(keystoreRoto.leer())
    }

    @Test(expected = GeneralSecurityException::class)
    fun `si el Keystore falla al guardar lanza GeneralSecurityException`() = runTest(dispatcher) {
        val dataStore = PreferenceDataStoreFactory.create(scope = scope, produceFile = { archivo })
        val keystoreRoto = SessionDataStore(dataStore, CifradorAesGcm { throw ProviderException("keystore") }, dispatcher)

        keystoreRoto.guardar(sesionGuardada())
    }

    @Test
    fun `toString no muestra los tokens`() {
        val texto = sesionGuardada(access = "access-secreto", refresh = "refresh-secreto").toString()

        assertFalse(texto.contains("access-secreto"))
        assertFalse(texto.contains("refresh-secreto"))
    }
}
