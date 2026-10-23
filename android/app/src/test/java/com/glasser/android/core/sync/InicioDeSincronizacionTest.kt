package com.glasser.android.core.sync

import com.glasser.android.testutil.FakeProgramadorSync
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_COACH
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InicioDeSincronizacionTest {

    private val alcance = TestScope(UnconfinedTestDispatcher())
    private val programador = FakeProgramadorSync()

    @Test
    fun `al abrir la app con sesion de alumno programa el envio y el periodico`() {
        val inicio = InicioDeSincronizacion(FakeSesionActual(alumnoId = ID_ALUMNO), programador, alcance)

        inicio.alAbrirLaApp()

        assertEquals(listOf(FakeProgramadorSync.PROGRAMAR), programador.llamadas)
    }

    @Test
    fun `al abrir la app con sesion de coach o sin sesion no programa nada`() {
        InicioDeSincronizacion(FakeSesionActual(coachId = ID_COACH), programador, alcance).alAbrirLaApp()
        InicioDeSincronizacion(FakeSesionActual(), programador, alcance).alAbrirLaApp()

        assertTrue(programador.llamadas.isEmpty())
    }
}
