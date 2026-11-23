package com.glasser.android.core.sync

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.glasser.android.core.database.GlasserDatabase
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

/** Cola de salida contra una base Room real en memoria. Corre con emulador: `connectedDebugAndroidTest`. */
@RunWith(AndroidJUnit4::class)
class OutboxDaoTest {

    private lateinit var db: GlasserDatabase
    private lateinit var dao: OutboxDao

    private val alumno = "alumno-1"
    private val otroAlumno = "alumno-2"

    private fun fila(entidadId: String, alumnoId: String = alumno) = OutboxEntity.nueva(
        alumnoId = alumnoId,
        tipoOperacion = "CONSENTIMIENTO_ACEPTADO",
        entidad = "ALUMNO",
        entidadId = entidadId,
        payload = """{"acepto":true}""",
        creadoEn = Instant.ofEpochMilli(1_000L),
    )

    @Before
    fun crear() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            GlasserDatabase::class.java,
        ).build()
        dao = db.outboxDao()
    }

    @After
    fun cerrar() {
        db.close()
    }

    @Test
    fun primeraPendienteRespetaElOrdenDeInsercion() = runTest {
        dao.insertar(fila("padre"))
        dao.insertar(fila("hija"))

        val primera = dao.primeraPendiente(alumno)
        assertEquals("padre", primera?.entidadId)

        dao.borrar(primera!!.seq)
        assertEquals("hija", dao.primeraPendiente(alumno)?.entidadId)
    }

    @Test
    fun seqEsCrecienteYNoSeReutilizaTrasBorrar() = runTest {
        dao.insertar(fila("a"))
        val primera = dao.primeraPendiente(alumno)!!
        dao.borrar(primera.seq)

        dao.insertar(fila("b"))

        assertTrue(dao.primeraPendiente(alumno)!!.seq > primera.seq)
    }

    @Test
    fun primeraPendienteSoloDevuelveFilasDelAlumnoYPendientes() = runTest {
        dao.insertar(fila("de-otro", alumnoId = otroAlumno))
        dao.insertar(fila("rechazada"))
        dao.insertar(fila("pendiente"))
        dao.marcarError(dao.primeraPendiente(alumno)!!.seq, "HTTP 400 VALIDACION")

        assertEquals("pendiente", dao.primeraPendiente(alumno)?.entidadId)
        assertEquals("de-otro", dao.primeraPendiente(otroAlumno)?.entidadId)
    }

    @Test
    fun registrarFalloSumaIntentosYConservaElEstado() = runTest {
        dao.insertar(fila("a"))
        val seq = dao.primeraPendiente(alumno)!!.seq

        dao.registrarFallo(seq, "SIN_CONEXION")
        dao.registrarFallo(seq, "HTTP 503")

        val guardada = dao.primeraPendiente(alumno)!!
        assertEquals(2, guardada.intentos)
        assertEquals("HTTP 503", guardada.ultimoError)
        assertEquals(EstadoOutbox.PENDIENTE, guardada.estado)
    }

    @Test
    fun registrarEsperaGuardaElMotivoSinSumarIntentos() = runTest {
        dao.insertar(fila("a"))
        val seq = dao.primeraPendiente(alumno)!!.seq
        dao.registrarFallo(seq, "HTTP 503")

        dao.registrarEspera(seq, "SIN_CONEXION")

        val guardada = dao.primeraPendiente(alumno)!!
        assertEquals(1, guardada.intentos)
        assertEquals("SIN_CONEXION", guardada.ultimoError)
        assertEquals(EstadoOutbox.PENDIENTE, guardada.estado)
    }

    @Test
    fun marcarErrorLaSacaDeLasPendientesSinBorrarla() = runTest {
        dao.insertar(fila("a"))
        dao.marcarError(dao.primeraPendiente(alumno)!!.seq, "HTTP 404 NO_ENCONTRADO")

        assertNull(dao.primeraPendiente(alumno))
        assertEquals(
            listOf(ConteoPorTipoYEstado("CONSENTIMIENTO_ACEPTADO", EstadoOutbox.ERROR, 1)),
            dao.observarConteoPorTipo(alumno).first(),
        )
    }

    @Test
    fun guardaElegibleDesdeYPrimeraPendienteNoSalteaUnaFilaRetenida() = runTest {
        dao.insertar(fila("retenida").copy(elegibleDesdeMillis = 11_000L))
        dao.insertar(fila("siguiente"))

        val primera = dao.primeraPendiente(alumno)!!

        // FIFO: la retenida sigue primera aunque todavía no se pueda enviar.
        assertEquals("retenida", primera.entidadId)
        assertEquals(11_000L, primera.elegibleDesdeMillis)
        dao.borrar(primera.seq)
        assertNull(dao.primeraPendiente(alumno)!!.elegibleDesdeMillis)
    }

    @Test
    fun observarConteoPorTipoAgrupaPorTipoYEstadoSoloDelAlumno() = runTest {
        dao.insertar(fila("de-otro", alumnoId = otroAlumno))
        dao.insertar(fila("a").copy(tipoOperacion = "TIPO_A"))
        dao.insertar(fila("b").copy(tipoOperacion = "TIPO_A"))
        dao.insertar(fila("c").copy(tipoOperacion = "TIPO_A", estado = EstadoOutbox.ERROR))
        dao.insertar(fila("d").copy(tipoOperacion = "TIPO_B"))

        dao.observarConteoPorTipo(alumno).test {
            assertEquals(
                setOf(
                    ConteoPorTipoYEstado("TIPO_A", EstadoOutbox.PENDIENTE, 2),
                    ConteoPorTipoYEstado("TIPO_A", EstadoOutbox.ERROR, 1),
                    ConteoPorTipoYEstado("TIPO_B", EstadoOutbox.PENDIENTE, 1),
                ),
                awaitItem().toSet(),
            )

            dao.insertar(fila("e").copy(tipoOperacion = "TIPO_B"))
            assertEquals(
                ConteoPorTipoYEstado("TIPO_B", EstadoOutbox.PENDIENTE, 2),
                awaitItem().single { it.tipoOperacion == "TIPO_B" },
            )
        }
    }

    /** Fila retenida hasta [ELEGIBLE_DESDE], del registro [entidadId]. */
    private fun retenida(entidadId: String, alumnoId: String = alumno) =
        fila(entidadId, alumnoId).copy(elegibleDesdeMillis = ELEGIBLE_DESDE)

    private suspend fun deshacer(entidadId: String, ahoraMillis: Long, alumnoId: String = alumno): Int =
        dao.borrarRetenida(
            alumnoId = alumnoId,
            entidadId = entidadId,
            ahoraMillis = ahoraMillis,
            margenMillis = MARGEN_DESHACER.toMillis(),
            retencionMaximaMillis = RETENCION_MAXIMA.toMillis(),
        )

    private fun entidadesEnLaCola(): List<String> =
        db.openHelper.readableDatabase.query("SELECT entidadId FROM outbox ORDER BY seq")
            .use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

    @Test
    fun borrarRetenidaDentroDeLaVentanaBorraSoloEseRegistro() = runTest {
        dao.insertar(retenida("serie-1"))
        dao.insertar(retenida("serie-2"))

        val creadoEn = ELEGIBLE_DESDE - VENTANA_DESHACER.toMillis() - MARGEN_DESHACER.toMillis()
        assertEquals(1, deshacer("serie-1", ahoraMillis = creadoEn + 5_000L))

        assertEquals(listOf("serie-2"), entidadesEnLaCola())
    }

    @Test
    fun borrarRetenidaValeHastaUnMilisegundoAntesDelMargenYNoJustoEnElMargen() = runTest {
        dao.insertar(retenida("serie-1"))
        val finDeLaVentana = ELEGIBLE_DESDE - MARGEN_DESHACER.toMillis()

        assertEquals(0, deshacer("serie-1", ahoraMillis = finDeLaVentana))
        assertEquals(1, deshacer("serie-1", ahoraMillis = finDeLaVentana - 1))
    }

    @Test
    fun borrarRetenidaFueraDeLaVentanaNoBorra() = runTest {
        dao.insertar(retenida("serie-1"))

        assertEquals(0, deshacer("serie-1", ahoraMillis = ELEGIBLE_DESDE - 500L))
        assertEquals(0, deshacer("serie-1", ahoraMillis = ELEGIBLE_DESDE))
        assertEquals(0, deshacer("serie-1", ahoraMillis = ELEGIBLE_DESDE + 60_000L))

        assertEquals(listOf("serie-1"), entidadesEnLaCola())
    }

    @Test
    fun borrarRetenidaNoBorraUnaFilaEnErrorNiSinRetencionNiDeOtroAlumno() = runTest {
        dao.insertar(retenida("en-error").copy(estado = EstadoOutbox.ERROR))
        dao.insertar(fila("sin-retencion"))
        dao.insertar(retenida("de-otro", alumnoId = otroAlumno))
        val dentroDeLaVentana = ELEGIBLE_DESDE - 5_000L

        assertEquals(0, deshacer("en-error", dentroDeLaVentana))
        assertEquals(0, deshacer("sin-retencion", dentroDeLaVentana))
        assertEquals(0, deshacer("de-otro", dentroDeLaVentana))

        assertEquals(listOf("en-error", "sin-retencion", "de-otro"), entidadesEnLaCola())
    }

    @Test
    fun borrarRetenidaConElRelojRetrocedidoMasAllaDelTopeNoBorra() = runTest {
        dao.insertar(retenida("serie-1"))
        val tope = ELEGIBLE_DESDE - RETENCION_MAXIMA.toMillis()

        assertEquals(0, deshacer("serie-1", ahoraMillis = tope - 1))
        assertEquals(0, deshacer("serie-1", ahoraMillis = ELEGIBLE_DESDE - 86_400_000L))
        assertEquals(1, deshacer("serie-1", ahoraMillis = tope))
    }

    @Test
    fun liberarRetencionDejaLaFilaSinElegibleDesdeYYaNoSePuedeDeshacer() = runTest {
        dao.insertar(retenida("serie-1"))
        val seq = requireNotNull(dao.primeraPendiente(alumno)).seq
        val dentroDeLaVentana = ELEGIBLE_DESDE - 5_000L

        assertEquals(1, dao.liberarRetencion(seq))

        assertNull(requireNotNull(dao.primeraPendiente(alumno)).elegibleDesdeMillis)
        assertEquals(0, deshacer("serie-1", dentroDeLaVentana))
        assertEquals(listOf("serie-1"), entidadesEnLaCola())
    }

    @Test
    fun liberarRetencionDevuelveCeroSiLaFilaYaSeDeshizo() = runTest {
        dao.insertar(retenida("serie-1"))
        val seq = requireNotNull(dao.primeraPendiente(alumno)).seq
        assertEquals(1, deshacer("serie-1", ELEGIBLE_DESDE - 5_000L))

        assertEquals(0, dao.liberarRetencion(seq))
    }

    @Test(expected = SQLiteConstraintException::class)
    fun elIdDeLaFilaEsUnico() = runTest {
        val repetida = fila("a")
        dao.insertar(repetida)
        dao.insertar(repetida.copy(seq = 0))
    }

    @Test
    fun lasFilasDeUnRegistroSeBorranPorTipoYAlumnoEnCualquierEstado() = runTest {
        dao.insertar(fila("peso-1"))
        dao.insertar(fila("peso-1").copy(estado = EstadoOutbox.ERROR))
        dao.insertar(fila("peso-2"))
        dao.insertar(fila("peso-1", alumnoId = otroAlumno))
        dao.insertar(fila("peso-1").copy(tipoOperacion = "OTRO_TIPO"))

        // Borra la pendiente y la que está en ERROR.
        assertEquals(2, dao.borrarDeEntidad(alumno, "CONSENTIMIENTO_ACEPTADO", "peso-1"))

        // Las del otro registro, las del otro alumno y las de otro tipo quedan.
        assertEquals(0, dao.borrarDeEntidad(alumno, "CONSENTIMIENTO_ACEPTADO", "peso-1"))
        assertEquals(
            setOf(
                ConteoPorTipoYEstado("CONSENTIMIENTO_ACEPTADO", EstadoOutbox.PENDIENTE, 1),
                ConteoPorTipoYEstado("OTRO_TIPO", EstadoOutbox.PENDIENTE, 1),
            ),
            dao.observarConteoPorTipo(alumno).first().toSet(),
        )
        assertEquals(1, dao.borrarDeEntidad(otroAlumno, "CONSENTIMIENTO_ACEPTADO", "peso-1"))
    }

    @Test
    fun borrarDelAlumnoBorraTodasSusFilasEnCualquierEstadoYNoLasDeOtro() = runTest {
        dao.insertar(fila("serie-1"))
        dao.insertar(fila("serie-2").copy(estado = EstadoOutbox.ERROR))
        dao.insertar(retenida("serie-3"))
        dao.insertar(fila("serie-4", alumnoId = otroAlumno))

        dao.borrarDelAlumno(alumno)

        assertEquals(listOf("serie-4"), entidadesEnLaCola())
    }

    private companion object {
        /** Desde cuándo se pueden enviar las filas retenidas de estos tests, en epoch millis. */
        const val ELEGIBLE_DESDE = 1_000_000L
    }
}
