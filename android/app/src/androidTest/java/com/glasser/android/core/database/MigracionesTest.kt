package com.glasser.android.core.database

import android.content.ContentValues
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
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

    /** Inserta en `outbox` con el esquema v4 (sin `elegibleDesde`). */
    private fun insertarEnLaColaV4(
        db: SupportSQLiteDatabase,
        id: String,
        payload: String,
        intentos: Int,
        ultimoError: String?,
        estado: String,
    ) {
        db.insert(
            "outbox",
            SQLiteDatabase.CONFLICT_ABORT,
            ContentValues().apply {
                put("id", id)
                put("alumnoId", "a")
                put("tipoOperacion", "CONSENTIMIENTO_ACEPTADO")
                put("entidad", "ALUMNO")
                put("entidadId", "a")
                put("payload", payload)
                put("creadoEn", 1_000L)
                put("intentos", intentos)
                if (ultimoError == null) putNull("ultimoError") else put("ultimoError", ultimoError)
                put("estado", estado)
            },
        )
    }

    @Test
    fun de4a5ConservaLaColaConElegibleDesdeNuloYCreaLasTablasDelEntrenamiento() = runTest {
        helper.createDatabase(nombreBase, 4).use { db ->
            insertarEnLaColaV4(db, "o-1", payload = "v1:cifrado-1", intentos = 0, ultimoError = null, estado = "PENDIENTE")
            insertarEnLaColaV4(db, "o-2", payload = "v1:cifrado-2", intentos = 3, ultimoError = "HTTP 400", estado = "ERROR")
        }

        helper.runMigrationsAndValidate(nombreBase, 5, true, Migraciones.DE_4_A_5).use { db ->
            db.query(
                "SELECT seq, id, payload, intentos, ultimoError, estado, elegibleDesde FROM outbox ORDER BY seq",
            ).use { cursor ->
                assertEquals(2, cursor.count)
                cursor.moveToNext()
                assertEquals(1L, cursor.getLong(0))
                assertEquals("o-1", cursor.getString(1))
                assertEquals("v1:cifrado-1", cursor.getString(2))
                assertEquals(0, cursor.getInt(3))
                assertTrue(cursor.isNull(4))
                assertEquals("PENDIENTE", cursor.getString(5))
                assertTrue(cursor.isNull(6))
                cursor.moveToNext()
                assertEquals(2L, cursor.getLong(0))
                assertEquals("o-2", cursor.getString(1))
                assertEquals("v1:cifrado-2", cursor.getString(2))
                assertEquals(3, cursor.getInt(3))
                assertEquals("HTTP 400", cursor.getString(4))
                assertEquals("ERROR", cursor.getString(5))
                assertTrue(cursor.isNull(6))
            }
            db.query(
                "SELECT name FROM sqlite_master WHERE type = 'index' AND name IN ('index_outbox_entidadId', " +
                    "'index_entrenamiento_alumnoId_estado', 'index_serie_entrenamientoId_orden', 'index_serie_alumnoId')",
            ).use { cursor -> assertEquals(4, cursor.count) }
            db.query("SELECT COUNT(*) FROM entrenamiento").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }
            // La serie referencia a la sesión: sin su sesión no entra.
            db.execSQL("PRAGMA foreign_keys = ON")
            val serieSinSesion = ContentValues().apply {
                put("id", "s-1")
                put("entrenamientoId", "inexistente")
                put("alumnoId", "a")
                put("ejercicioId", "e-press")
                putNull("ejercicioRutinaId")
                put("orden", 1)
                put("pesoCentesimasKg", 6_050)
                put("repeticiones", 10)
                putNull("rir")
                put("realizadaEn", 2_000L)
            }
            assertThrows(SQLiteConstraintException::class.java) {
                db.insert("serie", SQLiteDatabase.CONFLICT_ABORT, serieSinSesion)
            }
        }
    }

    @Test
    fun de4a5LaColaMigradaSeLeeConRoomComoElegibleYa() = runTest {
        helper.createDatabase(nombreBase, 4).use { db ->
            insertarEnLaColaV4(db, "o-1", payload = "v1:cifrado-1", intentos = 2, ultimoError = "HTTP 503", estado = "PENDIENTE")
        }

        val db = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(),
            GlasserDatabase::class.java,
            nombreBase,
        ).addMigrations(*Migraciones.TODAS).build()
        try {
            val fila = db.outboxDao().primeraPendiente("a")!!
            assertEquals("o-1", fila.id)
            assertEquals("v1:cifrado-1", fila.payload)
            assertEquals(2, fila.intentos)
            assertNull(fila.elegibleDesdeMillis)
        } finally {
            db.close()
        }
    }

    @Test
    fun de5a6CreaElDescansoVacioYConservaLaSesionEnCursoYLaCola() = runTest {
        helper.createDatabase(nombreBase, 5).use { db ->
            db.insert(
                "entrenamiento",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "e-1")
                    put("alumnoId", "a")
                    put("diaRutinaId", "d")
                    put("versionRutina", 1)
                    put("diaOrden", 0)
                    put("diaNombre", "Pecho")
                    put("copiaDia", """{"ejercicios":[]}""")
                    put("estado", "EN_CURSO")
                    put("iniciadoEn", 1_000L)
                    putNull("finalizadoEn")
                },
            )
            insertarEnLaColaV4(db, "o-1", payload = "v1:cifrado-1", intentos = 0, ultimoError = null, estado = "PENDIENTE")
        }

        helper.runMigrationsAndValidate(nombreBase, 6, true, Migraciones.DE_5_A_6).use { db ->
            db.query("SELECT id, estado FROM entrenamiento").use { cursor ->
                assertEquals(1, cursor.count)
                cursor.moveToFirst()
                assertEquals("e-1", cursor.getString(0))
                assertEquals("EN_CURSO", cursor.getString(1))
            }
            db.query("SELECT id, payload FROM outbox").use { cursor ->
                cursor.moveToFirst()
                assertEquals("o-1", cursor.getString(0))
                assertEquals("v1:cifrado-1", cursor.getString(1))
            }
            db.query("SELECT COUNT(*) FROM descanso").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }
            // El descanso referencia a la sesión: con su sesión entra, sin ella no.
            db.execSQL("PRAGMA foreign_keys = ON")
            fun descanso(entrenamientoId: String) = ContentValues().apply {
                put("entrenamientoId", entrenamientoId)
                put("alumnoId", "a")
                put("serieId", "s-1")
                put("finEn", 91_000L)
                put("totalSegundos", 90)
                put("avisado", 0)
            }
            db.insert("descanso", SQLiteDatabase.CONFLICT_ABORT, descanso("e-1"))
            assertThrows(SQLiteConstraintException::class.java) {
                db.insert("descanso", SQLiteDatabase.CONFLICT_ABORT, descanso("inexistente"))
            }
        }
    }

    @Test
    fun de6a7CreaLosEjerciciosDeSesionVaciosYConservaLaSesionLasSeriesYLaCola() = runTest {
        helper.createDatabase(nombreBase, 6).use { db ->
            db.insert(
                "entrenamiento",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "e-1")
                    put("alumnoId", "a")
                    put("diaRutinaId", "d")
                    put("versionRutina", 1)
                    put("diaOrden", 0)
                    put("diaNombre", "Pecho")
                    put("copiaDia", """{"ejercicios":[]}""")
                    put("estado", "EN_CURSO")
                    put("iniciadoEn", 1_000L)
                    putNull("finalizadoEn")
                },
            )
            db.insert(
                "serie",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "s-1")
                    put("entrenamientoId", "e-1")
                    put("alumnoId", "a")
                    put("ejercicioId", "e-press")
                    put("ejercicioRutinaId", "er-press")
                    put("orden", 1)
                    put("pesoCentesimasKg", 6_000)
                    put("repeticiones", 10)
                    putNull("rir")
                    put("realizadaEn", 2_000L)
                },
            )
            insertarEnLaColaV4(db, "o-1", payload = "v1:cifrado-1", intentos = 0, ultimoError = null, estado = "PENDIENTE")
        }

        helper.runMigrationsAndValidate(nombreBase, 7, true, Migraciones.DE_6_A_7).use { db ->
            db.query("SELECT id FROM entrenamiento").use { cursor ->
                assertEquals(1, cursor.count)
            }
            db.query("SELECT id, ejercicioRutinaId FROM serie").use { cursor ->
                cursor.moveToFirst()
                assertEquals("s-1", cursor.getString(0))
                assertEquals("er-press", cursor.getString(1))
            }
            db.query("SELECT id, payload FROM outbox").use { cursor ->
                cursor.moveToFirst()
                assertEquals("o-1", cursor.getString(0))
                assertEquals("v1:cifrado-1", cursor.getString(1))
            }
            db.query("SELECT COUNT(*) FROM ejercicio_de_sesion").use { cursor ->
                cursor.moveToFirst()
                assertEquals(0, cursor.getInt(0))
            }
            db.execSQL("PRAGMA foreign_keys = ON")
            fun ejercicio(id: String, entrenamientoId: String, ejercicioRutinaId: String?) = ContentValues().apply {
                put("id", id)
                put("entrenamientoId", entrenamientoId)
                put("alumnoId", "a")
                put("ejercicioId", "e-remo")
                put("nombre", "Remo")
                put("grupoMuscular", "Espalda")
                if (ejercicioRutinaId == null) putNull("ejercicioRutinaId") else put("ejercicioRutinaId", ejercicioRutinaId)
                put("orden", 1)
                putNull("seriesObjetivo")
                put("descansoSegundos", 90)
            }
            // Varios extras (sin planificado) entran; dos reemplazos del mismo planificado, no.
            db.insert("ejercicio_de_sesion", SQLiteDatabase.CONFLICT_ABORT, ejercicio("x-1", "e-1", null))
            db.insert("ejercicio_de_sesion", SQLiteDatabase.CONFLICT_ABORT, ejercicio("x-2", "e-1", null))
            db.insert("ejercicio_de_sesion", SQLiteDatabase.CONFLICT_ABORT, ejercicio("r-1", "e-1", "er-press"))
            assertThrows(SQLiteConstraintException::class.java) {
                db.insert("ejercicio_de_sesion", SQLiteDatabase.CONFLICT_ABORT, ejercicio("r-2", "e-1", "er-press"))
            }
            // Referencia a la sesión: sin ella no entra.
            assertThrows(SQLiteConstraintException::class.java) {
                db.insert("ejercicio_de_sesion", SQLiteDatabase.CONFLICT_ABORT, ejercicio("x-3", "inexistente", null))
            }
        }
    }

    @Test
    fun de7a8CreaLasTablasDeLaNutricionVaciasYConservaLaSesionYLaCola() = runTest {
        helper.createDatabase(nombreBase, 7).use { db ->
            db.insert(
                "entrenamiento",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "e-1")
                    put("alumnoId", "a")
                    put("diaRutinaId", "d")
                    put("versionRutina", 1)
                    put("diaOrden", 0)
                    put("diaNombre", "Pecho")
                    put("copiaDia", """{"ejercicios":[]}""")
                    put("estado", "EN_CURSO")
                    put("iniciadoEn", 1_000L)
                    putNull("finalizadoEn")
                },
            )
            insertarEnLaColaV4(db, "o-1", payload = "v1:cifrado-1", intentos = 0, ultimoError = null, estado = "PENDIENTE")
        }

        helper.runMigrationsAndValidate(nombreBase, 8, true, Migraciones.DE_7_A_8).use { db ->
            db.query("SELECT id FROM entrenamiento").use { cursor ->
                assertEquals(1, cursor.count)
            }
            db.query("SELECT id, payload FROM outbox").use { cursor ->
                cursor.moveToFirst()
                assertEquals("o-1", cursor.getString(0))
                assertEquals("v1:cifrado-1", cursor.getString(1))
            }
            for (tabla in TABLAS_DE_LA_NUTRICION) {
                db.query("SELECT COUNT(*) FROM `$tabla`").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals("La tabla $tabla tiene que quedar vacía", 0, cursor.getInt(0))
                }
            }
            db.execSQL("PRAGMA foreign_keys = ON")
            fun registro(id: String, comidaId: String, fecha: String) = ContentValues().apply {
                put("id", id)
                put("alumnoId", "a")
                put("comidaPlanificadaId", comidaId)
                put("versionId", "v-1")
                put("fecha", fecha)
                put("modalidad", "PLAN_COMPLETO")
                putNull("descripcion")
                put("copiaComida", """{"nombre":"Almuerzo","orden":0,"alimentos":[]}""")
                put("creadoEnMillis", 1_000L)
            }
            // Una sola por alumno, comida y fecha (D-101).
            db.insert("registro_comida", SQLiteDatabase.CONFLICT_ABORT, registro("r-1", "c-1", "2026-10-26"))
            db.insert("registro_comida", SQLiteDatabase.CONFLICT_ABORT, registro("r-2", "c-1", "2026-11-02"))
            assertThrows(SQLiteConstraintException::class.java) {
                db.insert("registro_comida", SQLiteDatabase.CONFLICT_ABORT, registro("r-3", "c-1", "2026-10-26"))
            }
            // Una porción referencia a su alimento del mismo alumno: sin él no entra.
            assertThrows(SQLiteConstraintException::class.java) {
                db.insert(
                    "porcion_alimento",
                    SQLiteDatabase.CONFLICT_ABORT,
                    ContentValues().apply {
                        put("alumnoId", "a")
                        put("id", "p-1")
                        put("alimentoId", "inexistente")
                        put("orden", 0)
                        put("descripcion", "100 g")
                        put("gramosCentesimas", 10_000)
                        put("kcalCentesimas", 0)
                        put("proteinasCentesimas", 0)
                        put("carbohidratosCentesimas", 0)
                        put("grasasCentesimas", 0)
                        put("base", 1)
                    },
                )
            }
        }
    }

    @Test
    fun de8a9AgregaLosMacrosDeLaPorcionEnNullYConservaElPlanYLosRegistros() = runTest {
        helper.createDatabase(nombreBase, 8).use { db ->
            db.insert(
                "plan_alimentacion",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("alumnoId", "a")
                    put("versionId", "v-1")
                    put("numero", 1)
                    put("fechaInicioMillis", 1_000L)
                },
            )
            db.insert(
                "dia_plan",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "d-1")
                    put("alumnoId", "a")
                    put("diaSemana", "LUNES")
                    put("kcalCentesimas", 33_000)
                    put("proteinasCentesimas", 6_200)
                    put("carbohidratosCentesimas", 0)
                    put("grasasCentesimas", 720)
                },
            )
            db.insert(
                "comida_planificada",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "c-1")
                    put("diaId", "d-1")
                    put("alumnoId", "a")
                    put("nombre", "Almuerzo")
                    put("orden", 0)
                },
            )
            db.insert("alimento_planificado", SQLiteDatabase.CONFLICT_ABORT, alimentoPlanificadoV8())
            db.insert(
                "registro_comida",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "r-1")
                    put("alumnoId", "a")
                    put("comidaPlanificadaId", "c-1")
                    put("versionId", "v-1")
                    put("fecha", "2026-10-26")
                    put("modalidad", "PLAN_COMPLETO")
                    putNull("descripcion")
                    put("copiaComida", """{"nombre":"Almuerzo","orden":0,"alimentos":[]}""")
                    put("creadoEnMillis", 1_000L)
                },
            )
            insertarEnLaColaV4(db, "o-1", payload = "v1:cifrado-1", intentos = 0, ultimoError = null, estado = "PENDIENTE")
        }

        helper.runMigrationsAndValidate(nombreBase, 9, true, Migraciones.DE_8_A_9).use { db ->
            db.query(
                "SELECT id, cantidadCentesimas, kcalCentesimas, porcionKcalCentesimas, porcionProteinasCentesimas, " +
                    "porcionCarbohidratosCentesimas, porcionGrasasCentesimas FROM alimento_planificado",
            ).use { cursor ->
                assertEquals(1, cursor.count)
                cursor.moveToFirst()
                assertEquals("ap-1", cursor.getString(0))
                assertEquals(200L, cursor.getLong(1))
                assertEquals(33_000L, cursor.getLong(2))
                for (columna in 3..6) assertTrue("La columna $columna tiene que quedar en NULL", cursor.isNull(columna))
            }
            db.query("SELECT id FROM registro_comida").use { cursor -> assertEquals(1, cursor.count) }
            db.query("SELECT id, payload FROM outbox").use { cursor ->
                cursor.moveToFirst()
                assertEquals("o-1", cursor.getString(0))
                assertEquals("v1:cifrado-1", cursor.getString(1))
            }
        }
    }

    /** Un alimento planificado de la v8, sin los macros de la porción. */
    private fun alimentoPlanificadoV8() = ContentValues().apply {
        put("id", "ap-1")
        put("comidaId", "c-1")
        put("alumnoId", "a")
        put("orden", 0)
        put("alimentoId", "a-pollo")
        put("nombre", "Pollo")
        putNull("marca")
        put("porcionId", "p-pollo")
        put("porcionDescripcion", "100 g")
        put("porcionGramosCentesimas", 10_000)
        put("cantidadCentesimas", 200)
        put("kcalCentesimas", 33_000)
        put("proteinasCentesimas", 6_200)
        put("carbohidratosCentesimas", 0)
        put("grasasCentesimas", 720)
    }

    @Test
    fun de9a10CreaLasTablasDelProgresoVaciasYConservaLosRegistrosDeComidaYLaCola() = runTest {
        helper.createDatabase(nombreBase, 9).use { db ->
            db.insert(
                "registro_comida",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "r-1")
                    put("alumnoId", "a")
                    put("comidaPlanificadaId", "c-1")
                    put("versionId", "v-1")
                    put("fecha", "2026-10-26")
                    put("modalidad", "PLAN_COMPLETO")
                    putNull("descripcion")
                    put("copiaComida", """{"nombre":"Almuerzo","orden":0,"alimentos":[]}""")
                    put("creadoEnMillis", 1_000L)
                },
            )
            insertarEnLaColaV4(db, "o-1", payload = "v1:cifrado-1", intentos = 0, ultimoError = null, estado = "PENDIENTE")
        }

        helper.runMigrationsAndValidate(nombreBase, 10, true, Migraciones.DE_9_A_10).use { db ->
            db.query("SELECT id FROM registro_comida").use { cursor -> assertEquals(1, cursor.count) }
            db.query("SELECT id, payload FROM outbox").use { cursor ->
                cursor.moveToFirst()
                assertEquals("o-1", cursor.getString(0))
                assertEquals("v1:cifrado-1", cursor.getString(1))
            }
            for (tabla in listOf("registro_peso", "foto_progreso")) {
                db.query("SELECT COUNT(*) FROM `$tabla`").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals("La tabla $tabla tiene que quedar vacía", 0, cursor.getInt(0))
                }
            }
            fun peso(id: String, fecha: String) = ContentValues().apply {
                put("id", id)
                put("alumnoId", "a")
                put("fecha", fecha)
                put("decimasKg", 725)
            }
            // Un peso por alumno y fecha (D-114).
            db.insert("registro_peso", SQLiteDatabase.CONFLICT_ABORT, peso("p-1", "2026-10-26"))
            db.insert("registro_peso", SQLiteDatabase.CONFLICT_ABORT, peso("p-2", "2026-10-27"))
            assertThrows(SQLiteConstraintException::class.java) {
                db.insert("registro_peso", SQLiteDatabase.CONFLICT_ABORT, peso("p-3", "2026-10-26"))
            }
            // Una foto sin archivo en el celular tiene el tamaño en NULL.
            db.insert(
                "foto_progreso",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "f-1")
                    put("alumnoId", "a")
                    put("fecha", "2026-10-26")
                    put("creadoEnMillis", 1_000L)
                    putNull("bytesLocal")
                },
            )
            db.query("SELECT bytesLocal FROM foto_progreso").use { cursor ->
                cursor.moveToFirst()
                assertTrue(cursor.isNull(0))
            }
        }
    }

    @Test
    fun de10a11CreaLasTablasDelEngagementVaciasYConservaElProgresoYLaCola() = runTest {
        helper.createDatabase(nombreBase, 10).use { db ->
            db.insert(
                "registro_peso",
                SQLiteDatabase.CONFLICT_ABORT,
                ContentValues().apply {
                    put("id", "p-1")
                    put("alumnoId", "a")
                    put("fecha", "2026-10-26")
                    put("decimasKg", 725)
                },
            )
            insertarEnLaColaV4(db, "o-1", payload = "v1:cifrado-1", intentos = 0, ultimoError = null, estado = "PENDIENTE")
        }

        helper.runMigrationsAndValidate(nombreBase, 11, true, Migraciones.DE_10_A_11).use { db ->
            db.query("SELECT decimasKg FROM registro_peso").use { cursor ->
                cursor.moveToFirst()
                assertEquals(725, cursor.getInt(0))
            }
            db.query("SELECT id, payload FROM outbox").use { cursor ->
                cursor.moveToFirst()
                assertEquals("o-1", cursor.getString(0))
                assertEquals("v1:cifrado-1", cursor.getString(1))
            }
            for (tabla in TABLAS_DEL_ENGAGEMENT) {
                db.query("SELECT COUNT(*) FROM `$tabla`").use { cursor ->
                    cursor.moveToFirst()
                    assertEquals("La tabla $tabla tiene que quedar vacía", 0, cursor.getInt(0))
                }
            }
            fun resumen(alumnoId: String, semana: String) = ContentValues().apply {
                put("alumnoId", alumnoId)
                put("semanaInicio", semana)
                put("semanaFin", "2026-11-01")
                put("entrenamientos", 4)
                put("series", 52)
                put("volumenCentesimasKg", 1_234_550L)
                put("comidasRegistradas", 17)
                put("comidasAsignadas", 21)
                putNull("adherenciaCentesimas")
                put("rachaAlCierre", 6)
                putNull("variacionPesoCentesimasKg")
                put("calculadoEnMillis", 1_000L)
                put("actualizadoEnMillis", 2_000L)
            }
            // Un resumen por alumno y semana, con la adherencia y la variación de peso nulas.
            db.insert("resumen_semanal", SQLiteDatabase.CONFLICT_ABORT, resumen("a", "2026-10-26"))
            db.insert("resumen_semanal", SQLiteDatabase.CONFLICT_ABORT, resumen("b", "2026-10-26"))
            assertThrows(SQLiteConstraintException::class.java) {
                db.insert("resumen_semanal", SQLiteDatabase.CONFLICT_ABORT, resumen("a", "2026-10-26"))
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
            assertNull(db.entrenamientoDao().enCurso("inexistente"))
            assertEquals(emptyList<Any>(), db.entrenamientoDao().observarSeriesConEnvio("inexistente", "inexistente").first())
            assertNull(db.descansoDao().actual("inexistente"))
            assertEquals(emptyList<Any>(), db.entrenamientoDao().ejerciciosDeSesion("inexistente", "inexistente"))
            assertNull(db.planAlimentacionDao().observar("inexistente").first())
            assertEquals(emptyList<Any>(), db.alimentoDao().buscar("inexistente", "").first())
            assertEquals(emptyList<Any>(), db.registroComidaDao().observarDeLaFecha("inexistente", "2026-10-26").first())
            assertEquals(emptyList<Any>(), db.alimentoDao().observarDelPlan("inexistente", 10).first())
            assertEquals(emptyList<Any>(), db.alimentoDao().observarUsadosAntes("inexistente", 10).first())
            assertEquals(emptyList<Any>(), db.registroPesoDao().observar("inexistente").first())
            assertEquals(emptyList<Any>(), db.fotoProgresoDao().observar("inexistente").first())
            assertNull(db.rachaDao().observar("inexistente").first())
            assertNull(db.tableroDao().observarTablero("inexistente").first())
            assertNull(db.tableroDao().observarAlertas("inexistente", "inexistente").first())
            assertNull(db.resumenSemanalDao().observar("inexistente", "2026-10-26").first())
        } finally {
            db.close()
        }
    }

    private companion object {
        /** Las tablas que agrega la v11 (D-165). */
        val TABLAS_DEL_ENGAGEMENT = listOf(
            "racha_alumno",
            "tablero_coach",
            "tablero_alumno",
            "tablero_alerta",
            "alertas_descargadas",
            "alerta_alumno",
            "resumen_semanal",
        )

        /** Las tablas que agrega la v8 (D-102 a D-104). */
        val TABLAS_DE_LA_NUTRICION = listOf(
            "plan_alimentacion",
            "dia_plan",
            "comida_planificada",
            "alimento_planificado",
            "alimento",
            "porcion_alimento",
            "registro_comida",
            "alimento_consumido",
        )
    }
}
