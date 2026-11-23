package com.glasser.android.feature.entrenamiento.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.glasser.android.core.database.GlasserDatabase
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.testutil.COPIA_DIA_DE_PRUEBA
import com.glasser.android.testutil.ejercicioDeSesionDePrueba
import com.glasser.android.testutil.entrenamientoDePrueba
import com.glasser.android.testutil.serieDePrueba
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Sesiones y series contra una base Room real en memoria, con las claves foráneas activas. Corre con
 * emulador: `connectedDebugAndroidTest`.
 */
@RunWith(AndroidJUnit4::class)
class EntrenamientoDaoTest {

    private lateinit var db: GlasserDatabase
    private lateinit var dao: EntrenamientoDao

    private val alumno = "alumno-1"
    private val otroAlumno = "alumno-2"
    private val finalizado = EstadoEntrenamiento.FINALIZADO

    @Before
    fun crear() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            GlasserDatabase::class.java,
        ).build()
        dao = db.entrenamientoDao()
    }

    @After
    fun cerrar() {
        db.close()
    }

    private fun filaDeLaCola(alumnoId: String, entidadId: String, estado: String = EstadoOutbox.PENDIENTE) =
        OutboxEntity.nueva(
            alumnoId, "PRUEBA", "PRUEBA", entidadId, "{}", Instant.EPOCH,
            elegibleDesde = Instant.ofEpochMilli(11_000L),
        ).copy(estado = estado)

    @Test
    fun guardaYLeeLaSesionConSuCopiaDelDia() = runTest {
        val sesion = entrenamientoDePrueba("e-1", alumno, diaOrden = 2)

        dao.insertarEntrenamiento(sesion)

        val leida = dao.enCurso(alumno)
        assertEquals(sesion, leida)
        assertEquals(COPIA_DIA_DE_PRUEBA, leida?.copiaDia)
    }

    @Test
    fun laSesionEnCursoEsSoloDelAlumnoYNoIncluyeLasFinalizadas() = runTest {
        dao.insertarEntrenamiento(entrenamientoDePrueba("vieja", alumno, finalizado))
        dao.insertarEntrenamiento(entrenamientoDePrueba("de-otro", otroAlumno))

        dao.observarEnCurso(alumno).test {
            assertNull(awaitItem())

            dao.insertarEntrenamiento(entrenamientoDePrueba("actual", alumno, iniciadoEnMillis = 5_000L))
            assertEquals("actual", awaitItem()?.id)

            dao.finalizar("actual", alumno, finalizadoEnMillis = 6_000L)
            assertNull(awaitItem())
        }
        assertNull(dao.enCurso(alumno))
        assertEquals("de-otro", dao.enCurso(otroAlumno)?.id)
    }

    @Test
    fun finalizarSoloPasaUnaVezYSoloParaSuDueno() = runTest {
        dao.insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))

        assertEquals(0, dao.finalizar("e-1", otroAlumno, finalizadoEnMillis = 5_000L))
        assertEquals(1, dao.finalizar("e-1", alumno, finalizadoEnMillis = 6_000L))
        assertEquals(0, dao.finalizar("e-1", alumno, finalizadoEnMillis = 7_000L))
        assertEquals(0, dao.finalizar("inexistente", alumno, finalizadoEnMillis = 7_000L))

        val sesion = db.openHelper.readableDatabase
            .query("SELECT estado, finalizadoEn FROM entrenamiento WHERE id = 'e-1'")
            .use { cursor ->
                cursor.moveToFirst()
                cursor.getString(0) to cursor.getLong(1)
            }
        assertEquals(finalizado to 6_000L, sesion)
    }

    @Test
    fun entrenamientoYSeriePorIdSoloSonDelAlumno() = runTest {
        val sesion = entrenamientoDePrueba("e-1", alumno, finalizado)
        val serie = serieDePrueba("s-1", "e-1", alumno, orden = 1)
        dao.insertarEntrenamiento(sesion)
        dao.insertarSerie(serie)

        assertEquals(sesion, dao.entrenamiento("e-1", alumno))
        assertEquals(serie, dao.serie("s-1", alumno))
        assertNull(dao.entrenamiento("e-1", otroAlumno))
        assertNull(dao.serie("s-1", otroAlumno))
        assertNull(dao.entrenamiento("inexistente", alumno))
        assertNull(dao.serie("inexistente", alumno))
    }

    @Test
    fun laSesionPorIdSeSigueViendoAlFinalizarYSoloEsDelAlumno() = runTest {
        dao.insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))

        dao.observarPorId("e-1", alumno).test {
            assertEquals(EstadoEntrenamiento.EN_CURSO, awaitItem()?.estado)

            dao.finalizar("e-1", alumno, finalizadoEnMillis = 6_000L)
            val leida = awaitItem()
            assertEquals(finalizado, leida?.estado)
            assertEquals(6_000L, leida?.finalizadoEnMillis)
        }
        assertNull(dao.observarPorId("e-1", otroAlumno).first())
        assertNull(dao.observarPorId("inexistente", alumno).first())
    }

    @Test
    fun maximoOrdenYUltimaSerieSonDeLaSesionYDelAlumno() = runTest {
        dao.insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))
        assertNull(dao.maximoOrden("e-1", alumno))
        assertNull(dao.ultimaSerieEn("e-1", alumno))

        dao.insertarSerie(serieDePrueba("s-1", "e-1", alumno, orden = 1, realizadaEnMillis = 3_000L))
        dao.insertarSerie(serieDePrueba("s-3", "e-1", alumno, orden = 3, realizadaEnMillis = 9_000L))
        dao.insertarSerie(serieDePrueba("s-2", "e-1", alumno, orden = 2, realizadaEnMillis = 4_000L))

        assertEquals(3, dao.maximoOrden("e-1", alumno))
        assertEquals(9_000L, dao.ultimaSerieEn("e-1", alumno))
        assertNull(dao.maximoOrden("e-1", otroAlumno))
        assertNull(dao.ultimaSerieEn("e-1", otroAlumno))
    }

    @Test(expected = SQLiteConstraintException::class)
    fun elOrdenEsUnicoDentroDeLaSesion() = runTest {
        dao.insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))
        dao.insertarSerie(serieDePrueba("s-1", "e-1", alumno, orden = 1))

        dao.insertarSerie(serieDePrueba("s-2", "e-1", alumno, orden = 1))
    }

    @Test(expected = SQLiteConstraintException::class)
    fun unaSerieSinSuSesionNoEntra() = runTest {
        dao.insertarSerie(serieDePrueba("s-1", "inexistente", alumno, orden = 1))
    }

    @Test
    fun lasSeriesTraenSuEstadoDeEnvioDesdeLaCola() = runTest {
        dao.insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))
        dao.insertarSerie(serieDePrueba("enviada", "e-1", alumno, orden = 1))
        dao.insertarSerie(serieDePrueba("pendiente", "e-1", alumno, orden = 2))
        dao.insertarSerie(serieDePrueba("rechazada", "e-1", alumno, orden = 3))
        val cola = db.outboxDao()
        // Retenida para deshacer: cuenta como pendiente.
        cola.insertar(filaDeLaCola(alumno, "pendiente"))
        cola.insertar(filaDeLaCola(alumno, "rechazada", EstadoOutbox.ERROR))
        // Una fila de otro alumno con el mismo entidadId no cambia el estado.
        cola.insertar(filaDeLaCola(otroAlumno, "enviada", EstadoOutbox.ERROR))

        dao.observarSeriesConEnvio("e-1", alumno).test {
            assertEquals(
                listOf("enviada" to null, "pendiente" to EstadoOutbox.PENDIENTE, "rechazada" to EstadoOutbox.ERROR),
                awaitItem().map { it.serie.id to it.estadoEnvio },
            )

            // Cuando la cola envía la fila, la serie pasa a sincronizada.
            cola.borrar(cola.primeraPendiente(alumno)!!.seq)
            assertEquals(
                listOf("enviada" to null, "pendiente" to null, "rechazada" to EstadoOutbox.ERROR),
                awaitItem().map { it.serie.id to it.estadoEnvio },
            )
        }
        assertEquals(emptyList<SerieConEnvioFila>(), dao.observarSeriesConEnvio("e-1", otroAlumno).first())
    }

    @Test
    fun conUnaFilaPendienteYOtraEnErrorLaSerieFiguraRechazada() = runTest {
        dao.insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))
        dao.insertarSerie(serieDePrueba("s-1", "e-1", alumno, orden = 1))
        db.outboxDao().insertar(filaDeLaCola(alumno, "s-1", EstadoOutbox.PENDIENTE))
        db.outboxDao().insertar(filaDeLaCola(alumno, "s-1", EstadoOutbox.ERROR))

        assertEquals(EstadoOutbox.ERROR, dao.observarSeriesConEnvio("e-1", alumno).first().single().estadoEnvio)
    }

    @Test
    fun borrarSerieSoloBorraLaDelAlumno() = runTest {
        dao.insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))
        dao.insertarSerie(serieDePrueba("s-1", "e-1", alumno, orden = 1))
        dao.insertarSerie(serieDePrueba("s-2", "e-1", alumno, orden = 2))

        assertEquals(0, dao.borrarSerie("s-1", otroAlumno))
        assertEquals(1, dao.borrarSerie("s-1", alumno))
        assertEquals(0, dao.borrarSerie("s-1", alumno))

        assertEquals(listOf("s-2"), dao.observarSeriesConEnvio("e-1", alumno).first().map { it.serie.id })
    }

    @Test
    fun elDiaDelUltimoFinalizadoEsElDeFinalizacionMasReciente() = runTest {
        dao.observarDiaOrdenDelUltimoFinalizado(alumno).test {
            assertNull(awaitItem())

            dao.insertarEntrenamiento(
                entrenamientoDePrueba("e-1", alumno, finalizado, diaOrden = 0, iniciadoEnMillis = 1_000L, finalizadoEnMillis = 2_000L),
            )
            assertEquals(0, awaitItem())

            dao.insertarEntrenamiento(
                entrenamientoDePrueba("e-2", alumno, finalizado, diaOrden = 1, iniciadoEnMillis = 3_000L, finalizadoEnMillis = 4_000L),
            )
            assertEquals(1, awaitItem())
        }

        // La sesión en curso y las de otro alumno no cuentan.
        dao.insertarEntrenamiento(entrenamientoDePrueba("e-3", alumno, diaOrden = 2, iniciadoEnMillis = 5_000L))
        dao.insertarEntrenamiento(
            entrenamientoDePrueba("e-4", otroAlumno, finalizado, diaOrden = 3, iniciadoEnMillis = 6_000L, finalizadoEnMillis = 7_000L),
        )
        assertEquals(1, dao.observarDiaOrdenDelUltimoFinalizado(alumno).first())
        assertEquals(3, dao.observarDiaOrdenDelUltimoFinalizado(otroAlumno).first())
    }

    @Test
    fun laUltimaVezTraeLasSeriesDeLaUltimaSesionFinalizadaConCadaEjercicio() = runTest {
        // Sesión vieja: press y sentadilla.
        dao.insertarEntrenamiento(entrenamientoDePrueba("vieja", alumno, finalizado, iniciadoEnMillis = 1_000L))
        dao.insertarSerie(serieDePrueba("v-1", "vieja", alumno, orden = 1, ejercicioId = "press", pesoCentesimasKg = 5_000))
        dao.insertarSerie(
            serieDePrueba("v-2", "vieja", alumno, orden = 2, ejercicioId = "sentadilla", pesoCentesimasKg = 8_000, rir = 2),
        )
        // Sesión nueva: solo press, dos series.
        dao.insertarEntrenamiento(entrenamientoDePrueba("nueva", alumno, finalizado, iniciadoEnMillis = 10_000L))
        dao.insertarSerie(serieDePrueba("n-2", "nueva", alumno, orden = 2, ejercicioId = "press", pesoCentesimasKg = 6_250))
        dao.insertarSerie(serieDePrueba("n-1", "nueva", alumno, orden = 1, ejercicioId = "press", pesoCentesimasKg = 6_000))
        // No cuentan: la sesión en curso, otro alumno y un ejercicio que no se pide.
        dao.insertarEntrenamiento(entrenamientoDePrueba("en-curso", alumno, iniciadoEnMillis = 20_000L))
        dao.insertarSerie(serieDePrueba("c-1", "en-curso", alumno, orden = 1, ejercicioId = "press"))
        dao.insertarEntrenamiento(entrenamientoDePrueba("de-otro", otroAlumno, finalizado, iniciadoEnMillis = 30_000L))
        dao.insertarSerie(serieDePrueba("o-1", "de-otro", otroAlumno, orden = 1, ejercicioId = "press"))
        dao.insertarSerie(serieDePrueba("v-3", "vieja", alumno, orden = 3, ejercicioId = "remo"))

        val filas = dao.observarUltimaVez(alumno, listOf("press", "sentadilla", "nunca-hecho")).first()

        assertEquals(
            listOf(
                SerieAnteriorFila("nueva", "press", 1, 6_000, 10, null, 10_000L),
                SerieAnteriorFila("nueva", "press", 2, 6_250, 10, null, 10_000L),
                SerieAnteriorFila("vieja", "sentadilla", 2, 8_000, 10, 2, 1_000L),
            ),
            filas,
        )
    }

    // ---- reemplazos y extras (D-96) ----

    @Test
    fun losEjerciciosDeSesionSonSoloDeLaSesionYDelAlumnoPorOrden() = runTest {
        dao.insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))
        dao.insertarEntrenamiento(entrenamientoDePrueba("e-2", otroAlumno))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-2", "e-1", alumno, ejercicioId = "e-curl", orden = 3))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("r-1", "e-1", alumno, ejercicioRutinaId = "er-press", orden = 0))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-1", "e-1", alumno, orden = 2))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-ajeno", "e-2", otroAlumno))

        assertEquals(listOf("r-1", "x-1", "x-2"), dao.ejerciciosDeSesion("e-1", alumno).map { it.id })
        // Con el alumno equivocado no se ve nada, aunque el id de la sesión sea el correcto.
        assertEquals(emptyList<Any>(), dao.ejerciciosDeSesion("e-2", alumno))
        dao.observarEjerciciosDeSesion("e-1", alumno).test {
            assertEquals(3, awaitItem().size)
            dao.borrarReemplazo("e-1", alumno, "er-press")
            assertEquals(listOf("x-1", "x-2"), awaitItem().map { it.id })
        }
    }

    @Test(expected = SQLiteConstraintException::class)
    fun unSoloReemplazoPorPlanificadoAunqueHayaVariosExtras() = runTest {
        dao.insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))
        // Los extras no tienen planificado: SQLite no compara los NULL del índice único y entran todos.
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-1", "e-1", alumno))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-2", "e-1", alumno, ejercicioId = "e-curl"))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("r-1", "e-1", alumno, ejercicioRutinaId = "er-press"))

        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("r-2", "e-1", alumno, ejercicioRutinaId = "er-press"))
    }

    @Test(expected = SQLiteConstraintException::class)
    fun unEjercicioDeSesionSinSuSesionNoEntra() = runTest {
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-1", "inexistente", alumno))
    }

    @Test
    fun borrarUnReemplazoNoTocaElDeOtroAlumnoNiLosExtras() = runTest {
        dao.insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("r-1", "e-1", alumno, ejercicioRutinaId = "er-press"))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-1", "e-1", alumno))

        assertEquals(0, dao.borrarReemplazo("e-1", otroAlumno, "er-press"))
        assertEquals(1, dao.borrarReemplazo("e-1", alumno, "er-press"))
        assertEquals(listOf("x-1"), dao.ejerciciosDeSesion("e-1", alumno).map { it.id })
    }

    @Test
    fun borrarUnExtraSinSeriesSoloBorraElDeEseEjercicioSinSeriesDelAlumno() = runTest {
        dao.insertarEntrenamiento(entrenamientoDePrueba("e-1", alumno))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-remo", "e-1", alumno, ejercicioId = "e-remo"))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-curl", "e-1", alumno, ejercicioId = "e-curl"))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("r-remo", "e-1", alumno, ejercicioRutinaId = "er-press"))
        // El curl tiene una serie de extra (sin planificado); la del remo es del reemplazo y no cuenta para el extra.
        dao.insertarSerie(serieDePrueba("s-curl", "e-1", alumno, orden = 1, ejercicioId = "e-curl").copy(ejercicioRutinaId = null))
        dao.insertarSerie(serieDePrueba("s-remo", "e-1", alumno, orden = 2, ejercicioId = "e-remo"))

        assertEquals(0, dao.borrarExtraSinSeries("e-1", otroAlumno, "e-remo"))
        assertEquals(0, dao.borrarExtraSinSeries("e-1", alumno, "e-curl"))
        assertEquals(1, dao.borrarExtraSinSeries("e-1", alumno, "e-remo"))
        assertEquals(listOf("r-remo", "x-curl"), dao.ejerciciosDeSesion("e-1", alumno).map { it.id }.sorted())
    }

    @Test
    fun elLogoutBorraLosEjerciciosDeSesionSoloDeLasSesionesQueBorra() = runTest {
        dao.insertarEntrenamiento(entrenamientoDePrueba("enviada", alumno, finalizado))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-enviada", "enviada", alumno))
        dao.insertarEntrenamiento(entrenamientoDePrueba("con-cola", alumno, finalizado))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-con-cola", "con-cola", alumno))
        db.outboxDao().insertar(filaDeLaCola(alumno, "con-cola"))
        dao.insertarEntrenamiento(entrenamientoDePrueba("en-curso", alumno, iniciadoEnMillis = 9_000L))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-en-curso", "en-curso", alumno))

        dao.borrarSeriesDeSesionesFinalizadasEnviadas()
        dao.borrarEjerciciosDeSesionesFinalizadasEnviadas()
        dao.borrarSesionesFinalizadasEnviadas()

        assertEquals(emptyList<Any>(), dao.ejerciciosDeSesion("enviada", alumno))
        assertNull(dao.entrenamiento("enviada", alumno))
        assertEquals(listOf("x-con-cola"), dao.ejerciciosDeSesion("con-cola", alumno).map { it.id })
        assertEquals(listOf("x-en-curso"), dao.ejerciciosDeSesion("en-curso", alumno).map { it.id })
    }

    @Test
    fun borrarLoDelAlumnoBorraSusSesionesSeriesYEjerciciosTambienEnCursoYNoLosDeOtro() = runTest {
        dao.insertarEntrenamiento(entrenamientoDePrueba("en-curso", alumno))
        dao.insertarEntrenamiento(entrenamientoDePrueba("finalizada", alumno, finalizado, iniciadoEnMillis = 2_000L))
        dao.insertarEntrenamiento(entrenamientoDePrueba("de-otro", otroAlumno))
        dao.insertarSerie(serieDePrueba("s-1", "en-curso", alumno, orden = 1))
        dao.insertarSerie(serieDePrueba("s-2", "finalizada", alumno, orden = 1))
        dao.insertarSerie(serieDePrueba("s-3", "de-otro", otroAlumno, orden = 1))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-1", "en-curso", alumno))
        dao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-2", "de-otro", otroAlumno))

        // En este orden, por las claves foráneas sin cascada.
        dao.borrarSeriesDelAlumno(alumno)
        dao.borrarEjerciciosDeSesionDelAlumno(alumno)
        dao.borrarEntrenamientosDelAlumno(alumno)

        assertNull(dao.entrenamiento("en-curso", alumno))
        assertNull(dao.entrenamiento("finalizada", alumno))
        assertNull(dao.serie("s-1", alumno))
        assertEquals("de-otro", dao.enCurso(otroAlumno)?.id)
        assertEquals(serieDePrueba("s-3", "de-otro", otroAlumno, orden = 1), dao.serie("s-3", otroAlumno))
        assertEquals(listOf("x-2"), dao.ejerciciosDeSesion("de-otro", otroAlumno).map { it.id })
    }
}
