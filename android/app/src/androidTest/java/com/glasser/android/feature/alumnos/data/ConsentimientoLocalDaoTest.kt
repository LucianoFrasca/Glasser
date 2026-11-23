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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Marca local del consentimiento (D-63) contra una base Room real en memoria. Corre con emulador. */
@RunWith(AndroidJUnit4::class)
class ConsentimientoLocalDaoTest {

    private lateinit var db: GlasserDatabase
    private lateinit var dao: ConsentimientoLocalDao

    @Before
    fun crear() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            GlasserDatabase::class.java,
        ).build()
        dao = db.consentimientoLocalDao()
    }

    @After
    fun cerrar() {
        db.close()
    }

    @Test
    fun observarAceptadoEmiteTrueAlInsertarYSoloParaEseAlumno() = runTest {
        dao.observarAceptado("a").test {
            assertFalse(awaitItem())

            dao.insertarSiNoExiste(ConsentimientoLocalEntity("b", 1_000L))
            // Room vuelve a emitir ante cualquier cambio de la tabla: "b" no cuenta para "a".
            assertFalse(awaitItem())

            dao.insertarSiNoExiste(ConsentimientoLocalEntity("a", 2_000L))
            assertTrue(awaitItem())
        }
    }

    @Test
    fun insertarSiNoExisteNoPisaLaFechaDeLaPrimeraAceptacion() = runTest {
        dao.insertarSiNoExiste(ConsentimientoLocalEntity("a", 1_000L))
        dao.insertarSiNoExiste(ConsentimientoLocalEntity("a", 2_000L))

        val sql = "SELECT aceptadoEn FROM consentimiento_local WHERE alumnoId = 'a'"
        db.openHelper.readableDatabase.query(sql).use { cursor ->
            assertEquals(1, cursor.count)
            cursor.moveToFirst()
            assertEquals(1_000L, cursor.getLong(0))
        }
    }

    @Test
    fun borrarQuitaSoloLaMarcaDeEseAlumno() = runTest {
        dao.insertarSiNoExiste(ConsentimientoLocalEntity("a", 1_000L))
        dao.insertarSiNoExiste(ConsentimientoLocalEntity("b", 1_000L))

        dao.borrar("a")

        assertFalse(dao.observarAceptado("a").first())
        assertTrue(dao.observarAceptado("b").first())
    }
}
