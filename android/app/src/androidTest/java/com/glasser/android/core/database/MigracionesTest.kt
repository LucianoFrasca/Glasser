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
import org.junit.Assert.assertTrue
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
    fun de3a4PasaLasFilasDelConsentimientoALaColaGenericaEnOrdenYSinPerderNinguna() = runTest {
        helper.createDatabase(nombreBase, 3).use { db ->
            // Insertadas al revés de su creación: la cola tiene que quedar por creadoEn.
            for ((id, creadoEn) in listOf("o-2" to 2_000L, "o-1" to 1_000L)) {
                db.insert(
                    "consentimiento_outbox",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("id", id)
                        put("alumnoId", "a")
                        put("creadoEn", creadoEn)
                    },
                )
            }
        }

        helper.runMigrationsAndValidate(nombreBase, 4, true, Migraciones.DE_3_A_4).use { db ->
            db.query(
                "SELECT id, alumnoId, tipoOperacion, entidad, entidadId, payload, creadoEn, intentos, ultimoError, " +
                    "estado FROM outbox ORDER BY seq",
            ).use { cursor ->
                assertEquals(2, cursor.count)
                for ((id, creadoEn) in listOf("o-1" to 1_000L, "o-2" to 2_000L)) {
                    cursor.moveToNext()
                    assertEquals(id, cursor.getString(0))
                    assertEquals("a", cursor.getString(1))
                    assertEquals("CONSENTIMIENTO_ACEPTADO", cursor.getString(2))
                    assertEquals("ALUMNO", cursor.getString(3))
                    assertEquals("a", cursor.getString(4))
                    assertEquals("""{"acepto":true}""", cursor.getString(5))
                    assertEquals(creadoEn, cursor.getLong(6))
                    assertEquals(0, cursor.getInt(7))
                    assertTrue(cursor.isNull(8))
                    assertEquals("PENDIENTE", cursor.getString(9))
                }
            }
            db.query("SELECT COUNT(*) FROM sqlite_master WHERE name = 'consentimiento_outbox'").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }
        }
    }

    @Test
    fun de3a4MarcaElConsentimientoLocalDeCadaAlumnoQueYaHabiaAceptado() = runTest {
        helper.createDatabase(nombreBase, 3).use { db ->
            for ((id, alumnoId, creadoEn) in listOf(
                Triple("o-2", "a", 2_000L),
                Triple("o-1", "a", 1_000L),
                Triple("o-3", "b", 3_000L),
            )) {
                db.insert(
                    "consentimiento_outbox",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("id", id)
                        put("alumnoId", alumnoId)
                        put("creadoEn", creadoEn)
                    },
                )
            }
        }

        helper.runMigrationsAndValidate(nombreBase, 4, true, Migraciones.DE_3_A_4).use { db ->
            // Una fila por alumno, con la fecha de su primera aceptación.
            db.query("SELECT alumnoId, aceptadoEn FROM consentimiento_local ORDER BY alumnoId").use { cursor ->
                assertEquals(2, cursor.count)
                for ((alumnoId, aceptadoEn) in listOf("a" to 1_000L, "b" to 3_000L)) {
                    cursor.moveToNext()
                    assertEquals(alumnoId, cursor.getString(0))
                    assertEquals(aceptadoEn, cursor.getLong(1))
                }
            }
        }
    }

    @Test
    fun de3a4SinConsentimientosPreviosDejaLaMarcaLocalVacia() = runTest {
        helper.createDatabase(nombreBase, 3).close()

        helper.runMigrationsAndValidate(nombreBase, 4, true, Migraciones.DE_3_A_4).use { db ->
            db.query("SELECT COUNT(*) FROM consentimiento_local").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }
        }
    }

    @Test
    fun de3a4ConservaLaRutinaCacheadaYAdmiteCoachNulo() = runTest {
        helper.createDatabase(nombreBase, 3).use { db ->
            db.insert(
                "rutina_vigente",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("alumnoId", "a")
                    put("coachId", "coach-1")
                    put("version", 3)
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
        }

        helper.runMigrationsAndValidate(nombreBase, 4, true, Migraciones.DE_3_A_4).use { db ->
            db.query("SELECT coachId, version FROM rutina_vigente WHERE alumnoId = 'a'").use { cursor ->
                cursor.moveToFirst()
                assertEquals("coach-1", cursor.getString(0))
                assertEquals(3, cursor.getInt(1))
            }
            // El día sigue apuntando a la tabla recreada y ninguna clave foránea quedó rota.
            db.query("PRAGMA foreign_key_check").use { cursor -> assertEquals(0, cursor.count) }
            db.execSQL("PRAGMA foreign_keys = ON")
            db.insert(
                "rutina_vigente",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("alumnoId", "b")
                    putNull("coachId")
                    put("version", 1)
                    put("fechaInicioMillis", 1_000L)
                },
            )
            db.insert(
                "dia_rutina_vigente",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "d-b")
                    put("alumnoId", "b")
                    put("orden", 0)
                    put("nombre", "Espalda")
                },
            )
            db.query("SELECT COUNT(*) FROM dia_rutina_vigente").use { cursor ->
                cursor.moveToFirst()
                assertEquals(2, cursor.getInt(0))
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
            assertNull(db.alumnoDao().observarPorId("inexistente", "coach-1").first())
            assertEquals(false, db.consentimientoLocalDao().observarAceptado("inexistente").first())
            assertNull(db.rutinaDao().observar("inexistente", "coach-1").first())
            assertNull(db.rutinaDao().observarPropia("inexistente").first())
            assertNull(db.outboxDao().primeraPendiente("inexistente"))
        } finally {
            db.close()
        }
    }
}
