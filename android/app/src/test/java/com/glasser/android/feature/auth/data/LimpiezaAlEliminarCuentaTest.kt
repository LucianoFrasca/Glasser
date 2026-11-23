package com.glasser.android.feature.auth.data

import com.glasser.android.testutil.CelularConCuentaDeAlumno
import com.glasser.android.testutil.FakeAlarmaDeDescanso
import com.glasser.android.testutil.FakeProgramadorSync
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_OTRO_USUARIO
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class LimpiezaAlEliminarCuentaTest {

    @get:Rule
    val carpeta = TemporaryFolder()

    private val dispatcher = UnconfinedTestDispatcher()
    private val scope = CoroutineScope(dispatcher + Job())
    private val celular by lazy { CelularConCuentaDeAlumno(carpeta.root, scope, dispatcher) }

    @After
    fun cerrar() {
        scope.cancel()
    }

    @Test
    fun `borra la sesion, Room, la cola y el consentimiento del alumno, tambien lo que el logout conserva`() =
        runTest(dispatcher) {
            celular.cargar()

            celular.limpieza.limpiar(ID_ALUMNO)

            assertNull(celular.sesionLocal.leer())
            assertFalse(celular.quedaAlgoDelAlumno())
        }

    @Test
    fun `no toca las filas de la cola de otra cuenta`() = runTest(dispatcher) {
        celular.cargar()

        celular.limpieza.limpiar(ID_ALUMNO)

        assertEquals(listOf(ID_OTRO_USUARIO), celular.outboxDao.filas().map { it.alumnoId })
    }

    @Test
    fun `cancela la sincronizacion y el aviso del descanso y barre la camara`() =
        runTest(dispatcher) {
            celular.cargar()

            celular.limpieza.limpiar(ID_ALUMNO)

            assertEquals(listOf(FakeProgramadorSync.CANCELAR), celular.programador.llamadas)
            assertEquals(listOf(FakeAlarmaDeDescanso.CANCELAR), celular.alarma.llamadas)
            assertEquals(1, celular.limpiadorDeCamara.limpiezas)
        }

    @Test
    fun `es idempotente, una segunda pasada no falla ni deja nada`() = runTest(dispatcher) {
        celular.cargar()

        celular.limpieza.limpiar(ID_ALUMNO)
        celular.limpieza.limpiar(ID_ALUMNO)

        assertNull(celular.sesionLocal.leer())
        assertFalse(celular.quedaAlgoDelAlumno())
        assertEquals(1, celular.outboxDao.filas().size)
    }
}
