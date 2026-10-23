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
    fun de2a3CreaLaRutinaVigenteYConservaLosDatosDeV2() = runTest {
        helper.createDatabase(nombreBase, 2).use { db ->
            db.insert(
                "grupo_muscular",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "g-pecho")
                    put("nombre", "Pecho")
                },
            )
            db.insert(
                "ejercicio",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "e-press")
                    put("nombre", "Press de banca plano")
                    put("nombreBusqueda", "press de banca plano")
                    put("grupoMuscularId", "g-pecho")
                },
            )
        }

        helper.runMigrationsAndValidate(nombreBase, 3, true, Migraciones.DE_2_A_3).use { db ->
            db.query("SELECT nombre FROM ejercicio WHERE id = 'e-press'").use { cursor ->
                cursor.moveToFirst()
                assertEquals("Press de banca plano", cursor.getString(0))
            }
            db.query("SELECT COUNT(*) FROM rutina_vigente").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }
            // Las tablas nuevas no referencian al catálogo: se puede vaciar aunque haya rutinas (D-46).
            db.execSQL("PRAGMA foreign_keys = ON")
            db.insert(
                "rutina_vigente",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("alumnoId", "a")
                    put("coachId", "coach-1")
                    put("version", 1)
                    put("fechaInicioMillis", 1_000L)
                },
            )
            db.insert(
                "dia_rutina_vigente",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "d")
                    put("alumnoId", "a")
                    put("orden", 0)
                    put("nombre", "Pecho")
                },
            )
            db.insert(
                "ejercicio_rutina_vigente",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "er")
                    put("diaId", "d")
                    put("alumnoId", "a")
                    put("orden", 0)
                    put("ejercicioId", "e-press")
                    put("nombre", "Press de banca plano")
                    put("grupoMuscular", "Pecho")
                    put("series", 4)
                    put("repeticionesMin", 8)
                    put("repeticionesMax", 12)
                    put("descansoSegundos", 90)
                    putNull("cargaSugeridaKg")
                    put("pideRir", 1)
                    putNull("nota")
                },
            )
            db.execSQL("DELETE FROM ejercicio")
            db.query("SELECT COUNT(*) FROM ejercicio_rutina_vigente").use { cursor ->
                cursor.moveToFirst()
                assertEquals(1, cursor.getInt(0))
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
            assertNull(db.rutinaDao().observar("inexistente", "coach-1").first())
        } finally {
            db.close()
        }
    }
}
