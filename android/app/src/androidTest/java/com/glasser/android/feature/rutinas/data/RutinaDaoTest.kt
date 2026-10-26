package com.glasser.android.feature.rutinas.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.glasser.android.core.database.GlasserDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** DAO de la rutina vigente contra una base Room real en memoria. Corre con emulador: `connectedDebugAndroidTest`. */
@RunWith(AndroidJUnit4::class)
class RutinaDaoTest {

    private lateinit var db: GlasserDatabase
    private lateinit var dao: RutinaDao

    private val alumno = "alumno-1"
    private val coach = "coach-1"

    private fun ejercicio(id: String, diaId: String, orden: Int, alumnoId: String = alumno) = EjercicioRutinaVigenteEntity(
        id = id,
        diaId = diaId,
        alumnoId = alumnoId,
        orden = orden,
        ejercicioId = "e-press",
        nombre = "Press de banca plano con barra",
        grupoMuscular = "Pecho",
        series = 4,
        repeticionesMin = 8,
        repeticionesMax = 12,
        descansoSegundos = 90,
        cargaSugeridaKg = null,
        pideRir = true,
        nota = null,
    )

    private suspend fun insertar(alumnoId: String, coachId: String?, prefijo: String) {
        dao.insertarRutina(RutinaVigenteEntity(alumnoId, coachId, version = 1, fechaInicioMillis = 1_000L))
        dao.insertarDias(
            listOf(
                DiaRutinaVigenteEntity("$prefijo-d1", alumnoId, orden = 0, nombre = "Pecho"),
                DiaRutinaVigenteEntity("$prefijo-d2", alumnoId, orden = 1, nombre = "Espalda"),
            ),
        )
        dao.insertarEjercicios(
            listOf(
                ejercicio("$prefijo-e1", "$prefijo-d1", 0, alumnoId),
                ejercicio("$prefijo-e2", "$prefijo-d1", 1, alumnoId),
                ejercicio("$prefijo-e3", "$prefijo-d2", 0, alumnoId),
            ),
        )
    }

    @Before
    fun crear() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            GlasserDatabase::class.java,
        ).build()
        dao = db.rutinaDao()
    }

    @After
    fun cerrar() {
        db.close()
    }

    @Test
    fun observarDevuelveLaRutinaConSusDiasYEjercicios() = runTest {
        insertar(alumno, coach, "v1")

        val fila = dao.observar(alumno, coach).first()

        assertEquals(1, fila?.rutina?.version)
        val ejerciciosPorDia = fila?.dias?.associate { it.dia.id to it.ejercicios.map { e -> e.id }.toSet() }
        assertEquals(mapOf("v1-d1" to setOf("v1-e1", "v1-e2"), "v1-d2" to setOf("v1-e3")), ejerciciosPorDia)
    }

    @Test
    fun observarFiltraPorElCoachDeLaSesion() = runTest {
        insertar(alumno, coach, "v1")

        assertNull(dao.observar(alumno, "otro-coach").first())
        assertNull(dao.observar("otro-alumno", coach).first())
    }

    @Test
    fun observarPropiaSoloDevuelveLaQueTrajoElPropioAlumno() = runTest {
        insertar(alumno, coachId = null, prefijo = "p")
        insertar("alumno-2", coach, "c")

        val propia = dao.observarPropia(alumno).first()

        assertEquals(setOf("p-d1", "p-d2"), propia?.dias?.map { it.dia.id }?.toSet())
        assertNull(dao.observarPropia("alumno-2").first())
        assertNull(dao.observar(alumno, coach).first())
    }

    @Test
    fun propiaLeeUnaVezLaRutinaDelPropioAlumnoConSusEjercicios() = runTest {
        insertar(alumno, coachId = null, prefijo = "p")
        insertar("alumno-2", coach, "c")

        val propia = dao.propia(alumno)

        assertEquals(1, propia?.rutina?.version)
        val ejerciciosPorDia = propia?.dias?.associate { it.dia.id to it.ejercicios.map { e -> e.id }.toSet() }
        assertEquals(mapOf("p-d1" to setOf("p-e1", "p-e2"), "p-d2" to setOf("p-e3")), ejerciciosPorDia)
        // La que cacheó un coach no es la propia del alumno.
        assertNull(dao.propia("alumno-2"))
    }

    @Test
    fun borrarTodoVaciaLasTresTablasDeTodosLosAlumnos() = runTest {
        insertar(alumno, coachId = null, prefijo = "p")
        insertar("alumno-2", coach, "c")

        dao.borrarTodosLosEjercicios()
        dao.borrarTodosLosDias()
        dao.borrarTodasLasRutinas()

        assertNull(dao.observarPropia(alumno).first())
        assertNull(dao.observar("alumno-2", coach).first())
    }

    @Test
    fun borrarSoloAfectaAlAlumnoIndicado() = runTest {
        insertar(alumno, coach, "v1")
        insertar("alumno-2", coach, "a2")

        dao.borrarEjercicios(alumno)
        dao.borrarDias(alumno)
        dao.borrarRutina(alumno)

        assertNull(dao.observar(alumno, coach).first())
        assertEquals(3, dao.observar("alumno-2", coach).first()?.dias?.sumOf { it.ejercicios.size })
    }

    @Test
    fun observarEmiteDeNuevoAnteCambiosEnLasTablasHijas() = runTest {
        insertar(alumno, coach, "v1")

        dao.observar(alumno, coach).test {
            assertEquals(3, awaitItem()?.dias?.sumOf { it.ejercicios.size })

            dao.borrarEjercicios(alumno)

            assertEquals(0, awaitItem()?.dias?.sumOf { it.ejercicios.size })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test(expected = SQLiteConstraintException::class)
    fun unDiaSinSuRutinaNoEntra() = runTest {
        dao.insertarDias(listOf(DiaRutinaVigenteEntity("d", alumno, 0, "Pecho")))
    }

    @Test(expected = SQLiteConstraintException::class)
    fun unaRutinaConDiasNoSePuedeBorrarAntesQueSusHijos() = runTest {
        insertar(alumno, coach, "v1")

        dao.borrarRutina(alumno)
    }
}
