package com.glasser.android.feature.engagement.data

import app.cash.turbine.test
import com.glasser.android.feature.engagement.domain.DescargaDeResumen
import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import com.glasser.android.testutil.FakeEngagementApi
import com.glasser.android.testutil.FakeRachaDao
import com.glasser.android.testutil.FakeResumenSemanalDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.FakeZonasInformadas
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_OTRO_ALUMNO
import com.glasser.android.testutil.TransaccionRegistrada
import com.glasser.android.testutil.errorHttp
import com.glasser.android.testutil.rachaDto
import com.glasser.android.testutil.resumenDto
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

/**
 * Racha, zona horaria y resumen del alumno (D-165 a D-170): la UI lee de Room, la red solo escribe Room, un
 * fallo no toca la copia local, el `204` es "sin resumen" y la zona se informa solo cuando cambió.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EngagementAlumnoRepositoryImplTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val api = FakeEngagementApi()
    private val rachaDao = FakeRachaDao()
    private val resumenDao = FakeResumenSemanalDao()
    private val transaccion = TransaccionRegistrada()
    private val sesion = FakeSesionActual(alumnoId = ID_ALUMNO)
    private val zonas = FakeZonasInformadas()
    private var zonaDelCelular = "America/Argentina/Buenos_Aires"
    private val ahora = Instant.parse("2026-11-03T12:00:00Z")

    private val repositorio = EngagementAlumnoRepositoryImpl(
        api = api,
        rachaDao = rachaDao,
        resumenDao = resumenDao,
        transaccion = transaccion,
        sesion = sesion,
        zonasInformadas = zonas,
        zonaDelDispositivo = { zonaDelCelular },
        json = Json { ignoreUnknownKeys = true },
        reloj = { ahora },
        io = dispatcher,
    )

    // ---- Racha ----

    @Test
    fun laRachaSeLeeDeRoomYElRefrescoLaGuardaConSuHoraDeDescarga() = runTest(dispatcher) {
        repositorio.observarRacha().test {
            assertNull(awaitItem())

            assertTrue(repositorio.refrescarRacha().isSuccess)

            val racha = awaitItem()!!
            assertEquals(4, racha.actual)
            assertEquals(9, racha.maxima)
            assertEquals(LocalDate.parse("2026-11-01"), racha.ultimaActividad)
            assertTrue(racha.enRiesgoHoy)
            assertEquals(ahora, racha.actualizadaEn)
        }
        assertEquals(1, transaccion.cantidad)
    }

    @Test
    fun sinRedElRefrescoFallaSinConexionYConservaLaRachaCacheada() = runTest(dispatcher) {
        repositorio.refrescarRacha()
        api.alPedirRacha = { throw IOException("sin red") }

        val resultado = repositorio.refrescarRacha()

        assertTrue(resultado.exceptionOrNull() is ErrorDeEngagement.SinConexion)
        assertEquals(4, rachaDao.filas().single().rachaActual)
    }

    @Test
    fun unErrorDelServidorEsInesperadoYUn404EsNoEncontrado() = runTest(dispatcher) {
        api.alPedirRacha = { throw errorHttp(500) }
        assertTrue(repositorio.refrescarRacha().exceptionOrNull() is ErrorDeEngagement.Inesperado)

        api.alPedirRacha = { throw errorHttp(404, "NO_ENCONTRADO") }
        assertTrue(repositorio.refrescarRacha().exceptionOrNull() is ErrorDeEngagement.NoEncontrado)

        assertTrue(rachaDao.filas().isEmpty())
    }

    @Test
    fun unaRespuestaInvalidaNoSeGuarda() = runTest(dispatcher) {
        api.alPedirRacha = { rachaDto(rachaActual = 5, rachaMaxima = 2) }

        assertTrue(repositorio.refrescarRacha().exceptionOrNull() is ErrorDeEngagement.Inesperado)
        assertTrue(rachaDao.filas().isEmpty())
    }

    @Test
    fun siLaSesionCambiaMientrasRespondeNoSeEscribeNada() = runTest(dispatcher) {
        api.alPedirRacha = {
            sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
            rachaDto()
        }

        assertTrue(repositorio.refrescarRacha().exceptionOrNull() is ErrorDeEngagement.SinSesion)
        assertTrue(rachaDao.filas().isEmpty())
    }

    @Test
    fun sinSesionDeAlumnoNoVaALaRed() = runTest(dispatcher) {
        sesion.establecer(coachId = "coach")

        assertTrue(repositorio.refrescarRacha().exceptionOrNull() is ErrorDeEngagement.SinSesion)
        assertEquals(0, api.llamadas)
    }

    // ---- Zona horaria ----

    @Test
    fun laZonaSeInformaUnaVezYSeVuelveAInformarSiCambia() = runTest(dispatcher) {
        repositorio.informarZonaHoraria().getOrThrow()
        repositorio.informarZonaHoraria().getOrThrow()
        zonaDelCelular = "America/Santiago"
        repositorio.informarZonaHoraria().getOrThrow()

        assertEquals(listOf("America/Argentina/Buenos_Aires", "America/Santiago"), api.zonasEnviadas)
        assertEquals("America/Santiago", zonas.zonas[ID_ALUMNO])
    }

    @Test
    fun siInformarLaZonaFallaNoSeAnotaYSeReintentaLaProximaVez() = runTest(dispatcher) {
        api.alCambiarZona = { throw IOException("sin red") }
        assertTrue(repositorio.informarZonaHoraria().exceptionOrNull() is ErrorDeEngagement.SinConexion)
        assertNull(zonas.zonas[ID_ALUMNO])

        api.alCambiarZona = {}
        repositorio.informarZonaHoraria().getOrThrow()

        assertEquals(2, api.zonasEnviadas.size)
        assertEquals("America/Argentina/Buenos_Aires", zonas.zonas[ID_ALUMNO])
    }

    @Test
    fun siNoSePuedeAnotarLaZonaInformadaIgualTerminaBien() = runTest(dispatcher) {
        zonas.fallarAlGuardar = true

        assertTrue(repositorio.informarZonaHoraria().isSuccess)
        assertEquals(1, api.zonasEnviadas.size)
    }

    @Test
    fun laZonaInformadaEsPorAlumno() = runTest(dispatcher) {
        repositorio.informarZonaHoraria().getOrThrow()
        sesion.establecer(alumnoId = ID_OTRO_ALUMNO)
        repositorio.informarZonaHoraria().getOrThrow()

        assertEquals(2, api.zonasEnviadas.size)
    }

    // ---- Resumen semanal ----

    @Test
    fun elResumenDeUnaSemanaSeGuardaYSeLeeConCualquierDiaDeEsaSemana() = runTest(dispatcher) {
        val miercoles = LocalDate.parse("2026-10-28")

        val descarga = repositorio.refrescarResumen(miercoles).getOrThrow()

        assertEquals(DescargaDeResumen.Disponible(LocalDate.parse("2026-10-26")), descarga)
        assertEquals(listOf<String?>("2026-10-26"), api.semanasPedidas)
        repositorio.observarResumen(LocalDate.parse("2026-11-01")).test {
            val resumen = awaitItem()!!
            assertEquals(1_234_550L, resumen.volumenCentesimasKg)
            assertEquals(-80L, resumen.variacionPesoCentesimasKg)
            assertEquals(81L, resumen.adherenciaCentesimas)
            assertEquals(Instant.parse("2026-11-02T08:14:00Z"), resumen.calculadoEn)
            assertEquals(ahora, resumen.actualizadoEn)
        }
    }

    @Test
    fun sinSemanaPideLaUltimaCerradaYGuardaLaQueDevuelve() = runTest(dispatcher) {
        api.alPedirResumenPropio = { Response.success(resumenDto("2026-10-26")) }

        val descarga = repositorio.refrescarResumen(null).getOrThrow()

        assertEquals(listOf<String?>(null), api.semanasPedidas)
        assertEquals(DescargaDeResumen.Disponible(LocalDate.parse("2026-10-26")), descarga)
        assertEquals("2026-10-26", resumenDao.filas().single().semanaInicio)
    }

    @Test
    fun un204EsSinResumenYBorraLaCopiaDeEsaSemana() = runTest(dispatcher) {
        val semana = LocalDate.parse("2026-10-26")
        repositorio.refrescarResumen(semana).getOrThrow()
        api.alPedirResumenPropio = { Response.success<ResumenSemanalResponseDto>(204, null) }

        val descarga = repositorio.refrescarResumen(semana).getOrThrow()

        assertEquals(DescargaDeResumen.SinResumen, descarga)
        assertTrue(resumenDao.filas().isEmpty())
    }

    @Test
    fun un204SinSemanaNoBorraNada() = runTest(dispatcher) {
        repositorio.refrescarResumen(LocalDate.parse("2026-10-26")).getOrThrow()
        api.alPedirResumenPropio = { Response.success<ResumenSemanalResponseDto>(204, null) }

        assertEquals(DescargaDeResumen.SinResumen, repositorio.refrescarResumen(null).getOrThrow())
        assertEquals(1, resumenDao.filas().size)
    }

    @Test
    fun sinConsentimientoFallaYBorraLosResumenesPropiosCacheados() = runTest(dispatcher) {
        // Uno bajado antes de revocar el consentimiento: lleva la variación de peso.
        repositorio.refrescarResumen(LocalDate.parse("2026-10-19")).getOrThrow()
        api.alPedirResumenPropio = {
            Response.error(
                409,
                """{"codigo":"CONSENTIMIENTO_REQUERIDO","mensaje":"m","detalles":[]}""".toResponseBody(),
            )
        }

        val resultado = repositorio.refrescarResumen(LocalDate.parse("2026-10-26"))

        assertTrue(resultado.exceptionOrNull() is ErrorDeEngagement.SinConsentimiento)
        assertTrue(resumenDao.filas().isEmpty())
    }

    @Test
    fun unResumenDeOtraSemanaQueLaPedidaNoSeGuarda() = runTest(dispatcher) {
        api.alPedirResumenPropio = { Response.success(resumenDto("2026-10-19")) }

        val resultado = repositorio.refrescarResumen(LocalDate.parse("2026-10-26"))

        assertTrue(resultado.exceptionOrNull() is ErrorDeEngagement.Inesperado)
        assertTrue(resumenDao.filas().isEmpty())
    }
}
