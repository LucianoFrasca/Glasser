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
 * catálogo. Corre con emulador.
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

    @Test
    fun borraAlumnosYRutinasYConservaLaColaElConsentimientoLocalYElCatalogo() = runTest {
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

        DatosLocalesDeUsuarioRoom(RoomTransactionRunner(db), db.alumnoDao(), rutinaDao).borrar()

        assertNull(db.alumnoDao().observarPorId("a").first())
        // La marca del consentimiento sobrevive, como la cola (D-63).
        assertTrue(db.consentimientoLocalDao().observarAceptado("a").first())
        assertNull(rutinaDao.observarPropia("a").first())
        assertEquals(1, db.ejercicioDao().observarGrupos().first().size)
        assertEquals(listOf(ConteoPorEstado(EstadoOutbox.PENDIENTE, 1)), db.outboxDao().observarConteo("a").first())
    }
}
