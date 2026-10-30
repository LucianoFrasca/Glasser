package com.glasser.android.feature.nutricion.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.database.GlasserDatabase
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.testutil.alimentoConsumidoDePrueba
import com.glasser.android.testutil.alimentoGuardadoDePrueba
import com.glasser.android.testutil.alimentoPlanificadoDePrueba
import com.glasser.android.testutil.comidaDePrueba
import com.glasser.android.testutil.diaPlanDePrueba
import com.glasser.android.testutil.planDePrueba
import com.glasser.android.testutil.porcionDePrueba
import com.glasser.android.testutil.registroComidaDePrueba
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Las consultas de la nutrición (Room v8) contra una base real en memoria, con las claves foráneas
 * activas: plan, alimentos guardados por alumno y registros con su estado de envío. Corre con emulador.
 */
@RunWith(AndroidJUnit4::class)
class NutricionDaoTest {

    private lateinit var db: GlasserDatabase
    private lateinit var planDao: PlanAlimentacionDao
    private lateinit var alimentoDao: AlimentoDao
    private lateinit var registroDao: RegistroComidaDao

    private val alumno = "alumno-1"
    private val otroAlumno = "alumno-2"

    @Before
    fun crear() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GlasserDatabase::class.java).build()
        planDao = db.planAlimentacionDao()
        alimentoDao = db.alimentoDao()
        registroDao = db.registroComidaDao()
    }

    @After
    fun cerrar() {
        db.close()
    }

    private suspend fun guardarPlan(alumnoId: String, prefijo: String) {
        planDao.insertarPlan(planDePrueba(alumnoId, "${prefijo}v-1"))
        planDao.insertarDias(listOf(diaPlanDePrueba("${prefijo}d-1", alumnoId, "MIERCOLES")))
        planDao.insertarComidas(listOf(comidaDePrueba("${prefijo}c-1", "${prefijo}d-1", alumnoId)))
        planDao.insertarAlimentos(listOf(alimentoPlanificadoDePrueba("${prefijo}ap-1", "${prefijo}c-1", alumnoId)))
    }

    @Test
    fun elPlanSeLeeEnteroYSoloElDelAlumno() = runTest {
        guardarPlan(alumno, "")
        guardarPlan(otroAlumno, "otro-")

        val plan = planDao.observar(alumno).first()!!
        val comida = planDao.comida("c-1", alumno)!!

        assertEquals("v-1", plan.plan.versionId)
        assertEquals(listOf("ap-1"), plan.dias.single().comidas.single().alimentos.map { it.id })
        assertEquals("MIERCOLES", comida.diaSemana)
        assertEquals("v-1", comida.versionId)
        assertNull(planDao.comida("otro-c-1", alumno))
        assertEquals(emptyList<Any>(), planDao.alimentosDeComida("otro-c-1", alumno))
    }

    @Test
    fun unaComidaSinSuDiaNoEntraYElPlanSeBorraDeHijosAPadres() = runTest {
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { planDao.insertarComidas(listOf(comidaDePrueba("c-x", "inexistente", alumno))) }
        }
        guardarPlan(alumno, "")
        assertThrows(SQLiteConstraintException::class.java) { runBlocking { planDao.borrarDias(alumno) } }

        planDao.borrarAlimentos(alumno)
        planDao.borrarComidas(alumno)
        planDao.borrarDias(alumno)
        planDao.borrarPlan(alumno)

        assertNull(planDao.observar(alumno).first())
    }

    @Test
    fun laBusquedaEsPorAlumnoSinMayusculasYConPorcentajesLiterales() = runTest {
        alimentoDao.guardarAlimentos(
            listOf(
                alimentoGuardadoDePrueba("a-1", alumno, "Leche 100% entera"),
                alimentoGuardadoDePrueba("a-2", alumno, "Lechuga"),
                alimentoGuardadoDePrueba("a-3", otroAlumno, "Leche descremada"),
            ),
        )

        assertEquals(listOf("a-1", "a-2"), alimentoDao.buscar(alumno, "lech").first().map { it.id })
        assertEquals(listOf("a-1"), alimentoDao.buscar(alumno, "100%").first().map { it.id })
        assertEquals(emptyList<Any>(), alimentoDao.buscar(alumno, "1_0").first())
        assertEquals(listOf("a-1", "a-2"), alimentoDao.buscar(alumno, "").first().map { it.id })
    }

    @Test
    fun guardarDeNuevoActualizaSinBorrarLasPorcionesYElGlobalGanaPorCodigo() = runTest {
        alimentoDao.guardarAlimentos(listOf(alimentoGuardadoDePrueba("a-1", alumno, "Banana", codigoBarras = "12345678", fuente = "MANUAL")))
        alimentoDao.guardarPorciones(listOf(porcionDePrueba("p-1", "a-1", alumno)))

        alimentoDao.guardarAlimentos(listOf(alimentoGuardadoDePrueba("a-1", alumno, "Banana", codigoBarras = "12345678", fuente = "MANUAL")))
        alimentoDao.guardarAlimentos(listOf(alimentoGuardadoDePrueba("a-global", alumno, "Banana", codigoBarras = "12345678")))

        assertEquals(listOf("p-1"), alimentoDao.porcionesDe(alumno, listOf("a-1")).map { it.id })
        assertEquals("a-global", alimentoDao.porCodigoDeBarras(alumno, "12345678")!!.id)
        assertNull(alimentoDao.porCodigoDeBarras(otroAlumno, "12345678"))
        assertEquals(emptyList<Any>(), alimentoDao.porciones(otroAlumno, listOf("p-1")))
    }

    @Test
    fun unaComidaSeRegistraUnaSolaVezPorFechaYElEstadoDeEnvioSaleDeLaCola() = runTest {
        registroDao.insertarRegistro(registroComidaDePrueba("r-1", alumno, comidaPlanificadaId = "c-1"))
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { registroDao.insertarRegistro(registroComidaDePrueba("r-2", alumno, comidaPlanificadaId = "c-1")) }
        }
        // Otra fecha u otro alumno sí.
        registroDao.insertarRegistro(registroComidaDePrueba("r-3", alumno, comidaPlanificadaId = "c-1", fecha = "2026-11-02"))
        registroDao.insertarRegistro(registroComidaDePrueba("r-4", otroAlumno, comidaPlanificadaId = "c-1"))
        registroDao.insertarRegistro(registroComidaDePrueba("r-5", alumno, comidaPlanificadaId = "c-2", creadoEnMillis = 2_000L))
        db.outboxDao().insertar(OutboxEntity.nueva(alumno, "COMIDA_REGISTRADA", "COMIDA", "r-5", "{}", Instant.EPOCH))
        db.outboxDao().insertar(
            OutboxEntity.nueva(alumno, "COMIDA_REGISTRADA", "COMIDA", "r-1", "{}", Instant.EPOCH).copy(estado = EstadoOutbox.ERROR),
        )

        val delDia = registroDao.observarDeLaFecha(alumno, "2026-10-26").first()

        assertEquals(listOf("r-1" to EstadoOutbox.ERROR, "r-5" to EstadoOutbox.PENDIENTE), delDia.map { it.registro.id to it.estadoEnvio })
        assertNull(registroDao.observarDeLaFecha(alumno, "2026-11-02").first().single().estadoEnvio)
        assertTrue(registroDao.existe(alumno, "c-1", "2026-10-26"))
        assertFalse(registroDao.existe(alumno, "c-2", "2026-11-02"))
        assertEquals(2, registroDao.contarDeLaFecha(alumno, "2026-10-26"))
        // La copia de la comida vuelve igual.
        assertEquals(registroComidaDePrueba("r-1", alumno, comidaPlanificadaId = "c-1"), registroDao.registro("r-1", alumno))
        assertNull(registroDao.registro("r-1", otroAlumno))
    }

    @Test
    fun losAlimentosConsumidosReferencianSuRegistroYSeBorranAntes() = runTest {
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { registroDao.insertarConsumidos(listOf(alimentoConsumidoDePrueba("inexistente", alumno, "a-1", "p-1"))) }
        }
        registroDao.insertarRegistro(registroComidaDePrueba("r-1", alumno, modalidad = "EDITADO"))
        registroDao.insertarConsumidos(
            listOf(alimentoConsumidoDePrueba("r-1", alumno, "a-2", "p-2", orden = 1), alimentoConsumidoDePrueba("r-1", alumno, "a-1", "p-1", orden = 0)),
        )

        assertEquals(listOf(0, 1), registroDao.consumidosDe(alumno, listOf("r-1")).map { it.orden })
        assertEquals(emptyList<Any>(), registroDao.consumidosDe(otroAlumno, listOf("r-1")))
        assertThrows(SQLiteConstraintException::class.java) { runBlocking { registroDao.borrarRegistro("r-1", alumno) } }

        registroDao.borrarConsumidos("r-1", alumno)
        registroDao.borrarRegistro("r-1", alumno)

        assertNull(registroDao.registro("r-1", alumno))
    }
}
