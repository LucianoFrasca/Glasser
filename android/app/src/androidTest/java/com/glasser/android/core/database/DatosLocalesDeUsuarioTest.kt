package com.glasser.android.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.sync.ConteoPorEstado
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.feature.alumnos.data.AlumnoEntity
import com.glasser.android.feature.alumnos.data.ConsentimientoLocalEntity
import com.glasser.android.feature.rutinas.data.DiaRutinaVigenteEntity
import com.glasser.android.feature.rutinas.data.EjercicioEntity
import com.glasser.android.feature.rutinas.data.EjercicioRutinaVigenteEntity
import com.glasser.android.feature.rutinas.data.GrupoMuscularEntity
import com.glasser.android.feature.rutinas.data.RutinaVigenteEntity
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La limpieza del logout (D-57) contra una base Room real, con las claves foráneas activas: borra los
 * datos de usuario y conserva la cola de salida, la marca local del consentimiento (D-63) y el
 * catálogo. Además verifica que toda tabla de la base esté clasificada (D-75). Corre con emulador.
 */
@RunWith(AndroidJUnit4::class)
class DatosLocalesDeUsuarioTest {

    private lateinit var db: GlasserDatabase

    @Before
    fun crear() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            GlasserDatabase::class.java,
        ).build()
    }

    @After
    fun cerrar() {
        db.close()
    }

    /** Una fila en cada tabla de [TABLAS_QUE_BORRA_EL_LOGOUT] y de [TABLAS_QUE_SE_CONSERVAN]. */
    private suspend fun poblarTodasLasTablas() {
        db.alumnoDao().guardar(
            AlumnoEntity("a", "coach-1", "Ana", "ana@ejemplo.com", "ACTIVO", "Hernia L4-L5", 1_000L, 1_000L),
        )
        val rutinaDao = db.rutinaDao()
        rutinaDao.insertarRutina(RutinaVigenteEntity("a", coachId = null, version = 1, fechaInicioMillis = 1_000L))
        rutinaDao.insertarDias(listOf(DiaRutinaVigenteEntity("d", "a", orden = 0, nombre = "Pecho")))
        rutinaDao.insertarEjercicios(
            listOf(
                EjercicioRutinaVigenteEntity(
                    id = "er", diaId = "d", alumnoId = "a", orden = 0, ejercicioId = "e-press",
                    nombre = "Press de banca plano", grupoMuscular = "Pecho", series = 4, repeticionesMin = 8,
                    repeticionesMax = 12, descansoSegundos = 90, cargaSugeridaKg = null, pideRir = true, nota = null,
                ),
            ),
        )
        db.ejercicioDao().insertarGrupos(listOf(GrupoMuscularEntity("g-pecho", "Pecho")))
        db.ejercicioDao().insertarEjercicios(
            listOf(EjercicioEntity("e-press", "Press de banca plano", "press de banca plano", "g-pecho")),
        )
        db.outboxDao().insertar(
            OutboxEntity.nueva("a", "CONSENTIMIENTO_ACEPTADO", "ALUMNO", "a", """{"acepto":true}""", Instant.EPOCH),
        )
        db.consentimientoLocalDao().insertarSiNoExiste(ConsentimientoLocalEntity("a", 1_000L))
    }

    private suspend fun borrarDatosDeUsuario() {
        DatosLocalesDeUsuarioRoom(RoomTransactionRunner(db), db.alumnoDao(), db.rutinaDao()).borrar()
    }

    private fun contarFilas(tabla: String): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM `$tabla`").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    @Test
    fun borraAlumnosYRutinasYConservaLaColaElConsentimientoLocalYElCatalogo() = runTest {
        poblarTodasLasTablas()

        borrarDatosDeUsuario()

        assertNull(db.alumnoDao().observarPorId("a", "coach-1").first())
        // La marca del consentimiento sobrevive, como la cola (D-63).
        assertTrue(db.consentimientoLocalDao().observarAceptado("a").first())
        assertNull(db.rutinaDao().observarPropia("a").first())
        assertEquals(1, db.ejercicioDao().observarGrupos().first().size)
        assertEquals(listOf(ConteoPorEstado(EstadoOutbox.PENDIENTE, 1)), db.outboxDao().observarConteo("a").first())
    }

    @Test
    fun cadaTablaQuedaVaciaOSeConservaSegunSuClasificacion() = runTest {
        poblarTodasLasTablas()
        for (tabla in TABLAS_QUE_BORRA_EL_LOGOUT + TABLAS_QUE_SE_CONSERVAN) {
            assertTrue("El test no llena la tabla $tabla: sumale una fila en poblarTodasLasTablas()", contarFilas(tabla) > 0)
        }

        borrarDatosDeUsuario()

        for (tabla in TABLAS_QUE_BORRA_EL_LOGOUT) {
            assertEquals(
                "La tabla $tabla está en TABLAS_QUE_BORRA_EL_LOGOUT pero DatosLocalesDeUsuarioRoom.borrar() no la vacía",
                0,
                contarFilas(tabla),
            )
        }
        for (tabla in TABLAS_QUE_SE_CONSERVAN) {
            assertTrue("El logout borró $tabla, que se tiene que conservar (D-57, D-63)", contarFilas(tabla) > 0)
        }
    }

    @Test
    fun todaTablaDeLaBaseEstaClasificadaParaElLogout() {
        val tablas = db.openHelper.readableDatabase
            .query("SELECT name FROM sqlite_master WHERE type = 'table'")
            .use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

        val sinClasificar = tablas.filterNot {
            it in TABLAS_QUE_BORRA_EL_LOGOUT || it in TABLAS_QUE_SE_CONSERVAN || esInterna(it)
        }

        assertTrue(
            "Tablas sin clasificar para el logout: $sinClasificar. Si guardan datos de usuario, borralas en " +
                "DatosLocalesDeUsuarioRoom.borrar() y sumalas a TABLAS_QUE_BORRA_EL_LOGOUT de este test (con una " +
                "fila en poblarTodasLasTablas()). Si tienen que sobrevivir al cierre de sesión, sumalas a " +
                "TABLAS_QUE_SE_CONSERVAN y registrá el motivo en docs/decisiones.md (D-57).",
            sinClasificar.isEmpty(),
        )
    }

    private companion object {
        /** Las que vacía [DatosLocalesDeUsuarioRoom] (D-57). */
        val TABLAS_QUE_BORRA_EL_LOGOUT = setOf(
            "alumno",
            "rutina_vigente",
            "dia_rutina_vigente",
            "ejercicio_rutina_vigente",
        )

        /** Las que sobreviven al logout: la cola (D-57), la marca del consentimiento (D-63) y el catálogo público. */
        val TABLAS_QUE_SE_CONSERVAN = setOf(
            "outbox",
            "consentimiento_local",
            "grupo_muscular",
            "ejercicio",
        )

        /** Internas de SQLite (`sqlite_sequence`, `sqlite_stat1`, ...), de Android y de Room. */
        fun esInterna(tabla: String): Boolean =
            tabla.startsWith("sqlite_") || tabla == "android_metadata" || tabla == "room_master_table"
    }
}
