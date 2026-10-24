package com.glasser.android.feature.alumnos.data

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

/** DAO contra una base Room real en memoria. Corre con emulador: `connectedDebugAndroidTest`. */
@RunWith(AndroidJUnit4::class)
class AlumnoDaoTest {

    private lateinit var db: GlasserDatabase
    private lateinit var dao: AlumnoDao

    private val coach = "coach-1"

    private fun alumno(id: String, nombre: String, coachId: String = coach) = AlumnoEntity(
        id = id,
        coachId = coachId,
        nombre = nombre,
        email = "$id@ejemplo.com",
        estado = "ACTIVO",
        restriccionesSalud = null,
        consentimientoEnMillis = null,
        creadoEnMillis = 1_000L,
    )

    @Before
    fun crear() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            GlasserDatabase::class.java,
        ).build()
        dao = db.alumnoDao()
    }

    @After
    fun cerrar() {
        db.close()
    }

    @Test
    fun guardarYListarPorCoachSoloDevuelveLosDelCoachOrdenados() = runTest {
        dao.guardarTodos(
            listOf(
                alumno("b", "Beto"),
                alumno("a", "Ana"),
                alumno("x", "Otro", coachId = "coach-2"),
            ),
        )

        val lista = dao.observarPorCoach(coach).first()

        assertEquals(listOf("a", "b"), lista.map { it.id })
    }

    @Test
    fun observarPorIdEmiteElCambioAlHacerUpsert() = runTest {
        dao.observarPorId("a", coach).test {
            assertNull(awaitItem())

            dao.guardar(alumno("a", "Ana"))
            assertEquals("Ana", awaitItem()?.nombre)

            dao.guardar(alumno("a", "Ana María"))
            assertEquals("Ana María", awaitItem()?.nombre)
        }
    }

    @Test
    fun upsertConservaPrecisionDeFechasYrestricciones() = runTest {
        val conFechas = alumno("a", "Ana").copy(
            restriccionesSalud = "Hernia L4-L5",
            consentimientoEnMillis = 1_737_366_000_123L,
            creadoEnMillis = 1_737_279_600_456L,
        )
        dao.guardar(conFechas)

        val leido = dao.observarPorId("a", coach).first()

        assertEquals(conFechas, leido)
    }

    @Test
    fun observarPorIdNoDevuelveElAlumnoDeOtroCoach() = runTest {
        dao.guardar(alumno("x", "Otro", coachId = "coach-2"))

        assertNull(dao.observarPorId("x", coach).first())
        assertEquals("Otro", dao.observarPorId("x", "coach-2").first()?.nombre)
    }

    @Test
    fun borrarPorCoachVaciaSoloEseCoach() = runTest {
        dao.guardarTodos(listOf(alumno("a", "Ana"), alumno("x", "Otro", coachId = "coach-2")))

        dao.borrarPorCoach(coach)

        assertEquals(listOf("x"), dao.observarPorCoach("coach-2").first().map { it.id })
        assertEquals(emptyList<String>(), dao.observarPorCoach(coach).first().map { it.id })
    }
}
