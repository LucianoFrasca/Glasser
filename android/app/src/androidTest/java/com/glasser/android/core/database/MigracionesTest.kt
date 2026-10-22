package com.glasser.android.core.database

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Migraciones contra los esquemas exportados en `app/schemas` (D-27). Corre con emulador:
 * `connectedDebugAndroidTest`. `runMigrationsAndValidate` falla si el esquema que deja la migración
 * no es exactamente el que Room exportó para esa versión.
 */
@RunWith(AndroidJUnit4::class)
class MigracionesTest {

    private val nombreBase = "migraciones-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        GlasserDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @Test
    fun de1a2CreaElCatalogoYConservaLosDatosDeV1() = runTest {
        helper.createDatabase(nombreBase, 1).use { db ->
            db.insert(
                "alumno",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "a")
                    put("coachId", "coach-1")
                    put("nombre", "Ana")
                    put("email", "ana@ejemplo.com")
                    put("estado", "ACTIVO")
                    putNull("restriccionesSalud")
                    putNull("consentimientoEn")
                    put("creadoEn", 1_000L)
                },
            )
            db.insert(
                "consentimiento_outbox",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "o-1")
                    put("alumnoId", "a")
                    put("creadoEn", 2_000L)
                },
            )
        }

        helper.runMigrationsAndValidate(nombreBase, 2, true, Migraciones.DE_1_A_2).use { db ->
            db.query("SELECT nombre FROM alumno WHERE id = 'a'").use { cursor ->
                cursor.moveToFirst()
                assertEquals("Ana", cursor.getString(0))
            }
            db.query("SELECT COUNT(*) FROM consentimiento_outbox").use { cursor ->
                cursor.moveToFirst()
                assertEquals(1, cursor.getInt(0))
            }
            db.query("SELECT COUNT(*) FROM ejercicio").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }
        }
    }

    @Test
    fun laBaseAbreConTodasLasMigracionesRegistradas() = runTest {
        helper.createDatabase(nombreBase, 1).close()

        val db = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(),
            GlasserDatabase::class.java,
            nombreBase,
        ).addMigrations(*Migraciones.TODAS).build()
        try {
            assertEquals(emptyList<Any>(), db.ejercicioDao().observarGrupos().first())
            assertNull(db.alumnoDao().obtenerPorId("inexistente"))
        } finally {
            db.close()
        }
    }
}
