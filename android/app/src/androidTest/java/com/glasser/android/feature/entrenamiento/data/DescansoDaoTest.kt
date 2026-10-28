package com.glasser.android.feature.entrenamiento.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.glasser.android.core.database.GlasserDatabase
import com.glasser.android.testutil.entrenamientoDePrueba
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Descanso en curso (D-83) contra una base Room real en memoria, con las claves foráneas activas.
 * Corre con emulador: `connectedDebugAndroidTest`.
 */
@RunWith(AndroidJUnit4::class)
class DescansoDaoTest {

    private lateinit var db: GlasserDatabase
    private lateinit var dao: DescansoDao

    private val alumno = "alumno-1"
    private val otroAlumno = "alumno-2"

    @Before
    fun crear() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            GlasserDatabase::class.java,
        ).build()
        dao = db.descansoDao()
    }

    @After
    fun cerrar() {
        db.close()
    }

    private fun descanso(
        entrenamientoId: String = "e-1",
        alumnoId: String = alumno,
        serieId: String = "s-1",
        finEnMillis: Long = 100_000L,
        avisado: Boolean = false,
    ) = DescansoEntity(entrenamientoId, alumnoId, serieId, finEnMillis, totalSegundos = 90, avisado = avisado)

    @Test
    fun guardaYLeeElDescansoDeLaSesionEnCurso() = runTest {
        db.entrenamientoDao().insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))

        dao.guardar(descanso())

        assertEquals(descanso(), dao.actual(alumno))
    }

    @Test
    fun guardarDeNuevoReemplazaElDeEsaSesion() = runTest {
        db.entrenamientoDao().insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))
        dao.guardar(descanso())

        dao.guardar(descanso(serieId = "s-2", finEnMillis = 200_000L))

        assertEquals(descanso(serieId = "s-2", finEnMillis = 200_000L), dao.actual(alumno))
    }

    @Test
    fun sinSuSesionNoEntra() = runTest {
        val error = runCatching { dao.guardar(descanso(entrenamientoId = "inexistente")) }.exceptionOrNull()

        assertTrue(error is SQLiteConstraintException)
    }

    @Test
    fun soloSeVeElDelAlumnoYSiSuSesionSigueEnCurso() = runTest {
        val entrenamientos = db.entrenamientoDao()
        entrenamientos.insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))
        entrenamientos.insertarEntrenamiento(entrenamientoDePrueba("e-otro", otroAlumno))
        dao.guardar(descanso(entrenamientoId = "e-otro", alumnoId = otroAlumno))

        dao.observar(alumno).test {
            assertNull(awaitItem())

            dao.guardar(descanso())
            assertEquals(descanso(), awaitItem())

            entrenamientos.finalizar("e-1", alumno, finalizadoEnMillis = 5_000L)
            assertNull(awaitItem())
        }
        assertEquals("e-otro", dao.actual(otroAlumno)?.entrenamientoId)
    }

    @Test
    fun marcarAvisadoSoloCuandoTerminoYUnaSolaVez() = runTest {
        db.entrenamientoDao().insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))
        dao.guardar(descanso(finEnMillis = 100_000L))

        assertEquals(0, dao.marcarAvisado(alumno, ahoraMillis = 99_999L))
        assertEquals(0, dao.marcarAvisado(otroAlumno, ahoraMillis = 100_000L))
        assertEquals(1, dao.marcarAvisado(alumno, ahoraMillis = 100_000L))
        assertEquals(0, dao.marcarAvisado(alumno, ahoraMillis = 200_000L))
        assertTrue(dao.actual(alumno)!!.avisado)
    }

    @Test
    fun borrarFiltraPorAlumnoYPorSerie() = runTest {
        val entrenamientos = db.entrenamientoDao()
        entrenamientos.insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))
        entrenamientos.insertarEntrenamiento(entrenamientoDePrueba("e-otro", otroAlumno))
        dao.guardar(descanso())
        dao.guardar(descanso(entrenamientoId = "e-otro", alumnoId = otroAlumno, serieId = "s-1"))

        assertEquals(0, dao.borrarDeSerie("s-otra", alumno))
        assertEquals(1, dao.borrarDeSerie("s-1", alumno))
        assertNull(dao.actual(alumno))
        assertEquals(1, dao.borrar(otroAlumno))
        assertEquals(0, dao.borrar(otroAlumno))
    }

    @Test
    fun borrarTodosPermiteBorrarDespuesLaSesion() = runTest {
        val entrenamientos = db.entrenamientoDao()
        entrenamientos.insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno, EstadoEntrenamiento.FINALIZADO))
        dao.guardar(descanso())

        dao.borrarTodos()
        entrenamientos.borrarSesionesFinalizadasEnviadas()

        assertNull(entrenamientos.entrenamiento("e-1", alumno))
    }
}
