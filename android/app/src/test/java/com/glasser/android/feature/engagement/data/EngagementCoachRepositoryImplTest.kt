package com.glasser.android.feature.engagement.data

import app.cash.turbine.test
import com.glasser.android.feature.engagement.domain.DescargaDeResumen
import com.glasser.android.feature.engagement.domain.ErrorDeEngagement
import com.glasser.android.feature.engagement.domain.EstadoDeAlerta
import com.glasser.android.feature.engagement.domain.TipoDeAlerta
import com.glasser.android.testutil.FakeConectividad
import com.glasser.android.testutil.FakeEngagementApi
import com.glasser.android.testutil.FakeResumenSemanalDao
import com.glasser.android.testutil.FakeSesionActual
import com.glasser.android.testutil.FakeTableroDao
import com.glasser.android.testutil.ID_ALERTA
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_COACH
import com.glasser.android.testutil.ID_OTRA_ALERTA
import com.glasser.android.testutil.ID_OTRO_ALUMNO
import com.glasser.android.testutil.ID_OTRO_COACH
import com.glasser.android.testutil.TransaccionRegistrada
import com.glasser.android.testutil.alertaDto
import com.glasser.android.testutil.errorHttp
import com.glasser.android.testutil.filaTableroDto
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

/**
 * Tablero, alertas y resúmenes del coach (D-165 a D-167): caché en Room por coachId, reemplazo entero en cada
 * refresco, marcar vista en línea que toca Room solo con éxito y limpieza de lo cacheado ante un `404`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EngagementCoachRepositoryImplTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val api = FakeEngagementApi()
    private val tableroDao = FakeTableroDao()
    private val resumenDao = FakeResumenSemanalDao(tableroDao)
    private val transaccion = TransaccionRegistrada()
    private val sesion = FakeSesionActual(coachId = ID_COACH)
    private val conectividad = FakeConectividad()
    private var ahora = Instant.parse("2026-11-03T12:00:00Z")

    private val repositorio = EngagementCoachRepositoryImpl(
        api = api,
        tableroDao = tableroDao,
        resumenDao = resumenDao,
        transaccion = transaccion,
        sesion = sesion,
        conectividad = conectividad,
        json = Json { ignoreUnknownKeys = true },
        reloj = { ahora },
        io = dispatcher,
    )

    private val semana = LocalDate.parse("2026-10-26")

    // ---- Tablero ----

    @Test
    fun unTableroNuncaBajadoEsNullYUnoSinAlumnosEsUnaListaVacia() = runTest(dispatcher) {
        repositorio.observarTablero().test {
            assertNull(awaitItem())

            repositorio.refrescarTablero().getOrThrow()

            val tablero = awaitItem()!!
            assertTrue(tablero.alumnos.isEmpty())
            assertEquals(ahora, tablero.actualizadoEn)
        }
    }

    @Test
    fun elTableroConservaElOrdenDeLaApiYSusAlertasAbiertas() = runTest(dispatcher) {
        api.alPedirTablero = {
            listOf(
                filaTableroDto(ID_OTRO_ALUMNO, "Ana", alertas = listOf(alertaDto(ID_ALERTA), alertaDto(ID_OTRA_ALERTA, tipo = "SIN_ENTRENAR", valor = null))),
                filaTableroDto(ID_ALUMNO, "Bruno", adherencia = null),
            )
        }

        repositorio.refrescarTablero().getOrThrow()

        val tablero = repositorio.observarTablero().first()!!
        assertEquals(listOf("Ana", "Bruno"), tablero.alumnos.map { it.nombre })
        val ana = tablero.alumnos[0]
        assertEquals(67L, ana.adherenciaCentesimas)
        assertEquals(listOf(ID_ALERTA, ID_OTRA_ALERTA), ana.alertasAbiertas.map { it.id })
        assertEquals(TipoDeAlerta.SIN_ENTRENAR, ana.alertasAbiertas[1].tipo)
        assertNull(tablero.alumnos[1].adherenciaCentesimas)
        assertTrue(tablero.alumnos[1].alertasAbiertas.isEmpty())
    }

    @Test
    fun cadaRefrescoReemplazaElTableroEntero() = runTest(dispatcher) {
        api.alPedirTablero = { listOf(filaTableroDto(ID_ALUMNO, alertas = listOf(alertaDto()))) }
        repositorio.refrescarTablero().getOrThrow()
        api.alPedirTablero = { listOf(filaTableroDto(ID_OTRO_ALUMNO)) }
        ahora = ahora.plusSeconds(60)

        repositorio.refrescarTablero().getOrThrow()

        val tablero = repositorio.observarTablero().first()!!
        assertEquals(listOf(ID_OTRO_ALUMNO), tablero.alumnos.map { it.alumnoId })
        assertTrue(tableroDao.estado.value.alertasDelTablero.isEmpty())
        assertEquals(ahora, tablero.actualizadoEn)
    }

    @Test
    fun unFalloAlRefrescarConservaLaCopiaLocal() = runTest(dispatcher) {
        api.alPedirTablero = { listOf(filaTableroDto()) }
        repositorio.refrescarTablero().getOrThrow()

        api.alPedirTablero = { throw IOException("sin red") }
        assertTrue(repositorio.refrescarTablero().exceptionOrNull() is ErrorDeEngagement.SinConexion)
        api.alPedirTablero = { throw errorHttp(503) }
        assertTrue(repositorio.refrescarTablero().exceptionOrNull() is ErrorDeEngagement.Inesperado)
        // Una alerta con un tipo desconocido descarta la descarga entera.
        api.alPedirTablero = { listOf(filaTableroDto(alertas = listOf(alertaDto(tipo = "OTRO")))) }
        assertTrue(repositorio.refrescarTablero().exceptionOrNull() is ErrorDeEngagement.Inesperado)

        assertEquals(1, repositorio.observarTablero().first()!!.alumnos.size)
    }

    @Test
    fun elTableroDeOtroCoachNoSeVe() = runTest(dispatcher) {
        api.alPedirTablero = { listOf(filaTableroDto()) }
        repositorio.refrescarTablero().getOrThrow()

        sesion.establecer(coachId = ID_OTRO_COACH)

        assertNull(repositorio.observarTablero().first())
    }

    @Test
    fun siLaSesionCambiaMientrasRespondeElTableroNoSeEscribe() = runTest(dispatcher) {
        api.alPedirTablero = {
            sesion.establecer(coachId = null)
            listOf(filaTableroDto())
        }

        assertTrue(repositorio.refrescarTablero().exceptionOrNull() is ErrorDeEngagement.SinSesion)
        assertEquals(FakeTableroDao.Estado(), tableroDao.estado.value)
    }

    @Test
    fun unAlumnoQueSaleDelTableroPierdeSusAlertasYResumenesCacheados() = runTest(dispatcher) {
        api.alPedirTablero = { listOf(filaTableroDto(ID_ALUMNO, "Ana"), filaTableroDto(ID_OTRO_ALUMNO, "Bruno")) }
        api.alPedirAlertas = { listOf(alertaDto()) }
        repositorio.refrescarTablero().getOrThrow()
        repositorio.refrescarAlertas(ID_ALUMNO).getOrThrow()
        repositorio.refrescarAlertas(ID_OTRO_ALUMNO).getOrThrow()
        repositorio.refrescarResumen(ID_ALUMNO, semana).getOrThrow()
        repositorio.refrescarResumen(ID_OTRO_ALUMNO, semana).getOrThrow()

        // Ana revocó el consentimiento: deja de venir en el tablero.
        api.alPedirTablero = { listOf(filaTableroDto(ID_OTRO_ALUMNO, "Bruno")) }
        repositorio.refrescarTablero().getOrThrow()

        assertNull(repositorio.observarAlertas(ID_ALUMNO).first())
        assertNull(repositorio.observarResumen(ID_ALUMNO, semana).first())
        assertEquals(listOf(ID_OTRO_ALUMNO), resumenDao.filas().map { it.alumnoId })
        assertTrue(tableroDao.estado.value.alertas.none { it.alumnoId == ID_ALUMNO })
        assertTrue(tableroDao.estado.value.marcasDeAlertas.none { it.alumnoId == ID_ALUMNO })
        assertEquals(1, repositorio.observarAlertas(ID_OTRO_ALUMNO).first()!!.alertas.size)
        assertEquals(semana, repositorio.observarResumen(ID_OTRO_ALUMNO, semana).first()!!.semanaInicio)
    }

    @Test
    fun elResumenDeUnAlumnoFueraDelTableroNoSeObserva() = runTest(dispatcher) {
        api.alPedirTablero = { listOf(filaTableroDto(ID_OTRO_ALUMNO)) }
        repositorio.refrescarTablero().getOrThrow()
        repositorio.refrescarResumen(ID_ALUMNO, semana).getOrThrow()

        assertNull(repositorio.observarResumen(ID_ALUMNO, semana).first())

        // Que esté en el tablero de otro coach tampoco alcanza: cuenta el coach de la sesión.
        tableroDao.insertarFilasDelTablero(listOf(filaTableroDto(ID_ALUMNO).toEntity(ID_OTRO_COACH, 0)))
        assertNull(repositorio.observarResumen(ID_ALUMNO, semana).first())

        api.alPedirTablero = { listOf(filaTableroDto(ID_OTRO_ALUMNO), filaTableroDto(ID_ALUMNO)) }
        repositorio.refrescarTablero().getOrThrow()
        repositorio.refrescarResumen(ID_ALUMNO, semana).getOrThrow()
        assertEquals(semana, repositorio.observarResumen(ID_ALUMNO, semana).first()!!.semanaInicio)
    }

    @Test
    fun unTableroConIdsRepetidosEsInesperadoYNoTocaRoom() = runTest(dispatcher) {
        api.alPedirTablero = { listOf(filaTableroDto()) }
        repositorio.refrescarTablero().getOrThrow()
        val antes = tableroDao.estado.value

        // El mismo alumno dos veces, aunque cambien las mayúsculas del UUID.
        api.alPedirTablero = { listOf(filaTableroDto(ID_OTRO_ALUMNO), filaTableroDto(ID_OTRO_ALUMNO.uppercase())) }
        assertTrue(repositorio.refrescarTablero().exceptionOrNull() is ErrorDeEngagement.Inesperado)
        // La misma alerta en dos filas.
        api.alPedirTablero = {
            listOf(filaTableroDto(ID_ALUMNO, alertas = listOf(alertaDto())), filaTableroDto(ID_OTRO_ALUMNO, alertas = listOf(alertaDto())))
        }
        assertTrue(repositorio.refrescarTablero().exceptionOrNull() is ErrorDeEngagement.Inesperado)

        assertEquals(antes, tableroDao.estado.value)
    }

    // ---- Alertas ----

    @Test
    fun lasAlertasSeBajanYSeLeenEnElOrdenDeLaApi() = runTest(dispatcher) {
        api.alPedirAlertas = {
            listOf(alertaDto(ID_ALERTA), alertaDto(ID_OTRA_ALERTA, estado = "VISTA", vistaEn = "2026-10-31T09:00:00Z"))
        }

        repositorio.observarAlertas(ID_ALUMNO).test {
            assertNull(awaitItem())
            repositorio.refrescarAlertas(ID_ALUMNO).getOrThrow()
            // El DAO falso emite en cada paso de la transacción; Room emite una vez al confirmarla.
            val alertas = expectMostRecentItem()!!
            assertEquals(listOf(EstadoDeAlerta.ABIERTA, EstadoDeAlerta.VISTA), alertas.alertas.map { it.estado })
            assertEquals(Instant.parse("2026-10-31T09:00:00Z"), alertas.alertas[1].vistaEn)
        }
    }

    @Test
    fun unAlumnoNoDisponibleBorraSusAlertasYResumenesCacheados() = runTest(dispatcher) {
        api.alPedirAlertas = { listOf(alertaDto()) }
        repositorio.refrescarAlertas(ID_ALUMNO).getOrThrow()
        repositorio.refrescarResumen(ID_ALUMNO, semana).getOrThrow()
        repositorio.refrescarResumen(ID_OTRO_ALUMNO, semana).getOrThrow()

        api.alPedirAlertas = { throw errorHttp(404, "NO_ENCONTRADO") }
        val resultado = repositorio.refrescarAlertas(ID_ALUMNO)

        assertTrue(resultado.exceptionOrNull() is ErrorDeEngagement.NoEncontrado)
        assertNull(repositorio.observarAlertas(ID_ALUMNO).first())
        assertEquals(listOf(ID_OTRO_ALUMNO), resumenDao.filas().map { it.alumnoId })
    }

    @Test
    fun unasAlertasConIdsRepetidosSonInesperadoYNoTocanRoom() = runTest(dispatcher) {
        api.alPedirAlertas = { listOf(alertaDto(ID_ALERTA)) }
        repositorio.refrescarAlertas(ID_ALUMNO).getOrThrow()
        val antes = tableroDao.estado.value

        api.alPedirAlertas = { listOf(alertaDto(ID_OTRA_ALERTA), alertaDto(ID_OTRA_ALERTA.uppercase(), estado = "VISTA", vistaEn = "2026-10-31T09:00:00Z")) }

        assertTrue(repositorio.refrescarAlertas(ID_ALUMNO).exceptionOrNull() is ErrorDeEngagement.Inesperado)
        assertEquals(antes, tableroDao.estado.value)
    }

    @Test
    fun unIdQueNoEsUuidNoLlegaALaRed() = runTest(dispatcher) {
        assertTrue(repositorio.refrescarAlertas("../coach/tablero").exceptionOrNull() is ErrorDeEngagement.NoEncontrado)
        assertTrue(repositorio.marcarVista(ID_ALUMNO, "x").exceptionOrNull() is ErrorDeEngagement.NoEncontrado)
        assertEquals(0, api.llamadas)
    }

    // ---- Marcar vista ----

    @Test
    fun marcarVistaActualizaLaListaYSacaLaAlertaDelTablero() = runTest(dispatcher) {
        api.alPedirTablero = { listOf(filaTableroDto(ID_ALUMNO, alertas = listOf(alertaDto(ID_ALERTA)))) }
        api.alPedirAlertas = { listOf(alertaDto(ID_ALERTA)) }
        repositorio.refrescarTablero().getOrThrow()
        repositorio.refrescarAlertas(ID_ALUMNO).getOrThrow()

        val vista = repositorio.marcarVista(ID_ALUMNO, ID_ALERTA).getOrThrow()

        assertEquals(EstadoDeAlerta.VISTA, vista.estado)
        assertEquals(Instant.parse("2026-11-02T12:00:00Z"), vista.vistaEn)
        assertEquals(listOf(ID_ALUMNO to ID_ALERTA), api.vistasMarcadas)
        val lista = repositorio.observarAlertas(ID_ALUMNO).first()!!.alertas.single()
        assertEquals(EstadoDeAlerta.VISTA, lista.estado)
        assertTrue(repositorio.observarTablero().first()!!.alumnos.single().alertasAbiertas.isEmpty())
    }

    @Test
    fun sinRedMarcarVistaFallaAlInstanteSinTocarRoom() = runTest(dispatcher) {
        api.alPedirAlertas = { listOf(alertaDto(ID_ALERTA)) }
        repositorio.refrescarAlertas(ID_ALUMNO).getOrThrow()
        val antes = tableroDao.estado.value
        conectividad.conectado = false

        val resultado = repositorio.marcarVista(ID_ALUMNO, ID_ALERTA)

        assertTrue(resultado.exceptionOrNull() is ErrorDeEngagement.SinConexion)
        assertTrue(api.vistasMarcadas.isEmpty())
        assertEquals(antes, tableroDao.estado.value)
    }

    @Test
    fun siMarcarVistaFallaRoomNoCambia() = runTest(dispatcher) {
        api.alPedirAlertas = { listOf(alertaDto(ID_ALERTA)) }
        repositorio.refrescarAlertas(ID_ALUMNO).getOrThrow()
        val antes = tableroDao.estado.value

        api.alMarcarVista = { _, _ -> throw errorHttp(404, "NO_ENCONTRADO") }
        assertTrue(repositorio.marcarVista(ID_ALUMNO, ID_ALERTA).exceptionOrNull() is ErrorDeEngagement.NoEncontrado)
        api.alMarcarVista = { _, _ -> throw IOException("se cortó") }
        assertTrue(repositorio.marcarVista(ID_ALUMNO, ID_ALERTA).exceptionOrNull() is ErrorDeEngagement.SinConexion)
        api.alMarcarVista = { _, _ -> alertaDto(ID_OTRA_ALERTA, estado = "VISTA", vistaEn = "2026-11-02T12:00:00Z") }
        assertTrue(repositorio.marcarVista(ID_ALUMNO, ID_ALERTA).exceptionOrNull() is ErrorDeEngagement.Inesperado)

        assertEquals(antes, tableroDao.estado.value)
    }

    @Test
    fun marcarVistaDosVecesEsIdempotente() = runTest(dispatcher) {
        api.alPedirAlertas = { listOf(alertaDto(ID_ALERTA)) }
        repositorio.refrescarAlertas(ID_ALUMNO).getOrThrow()

        val primera = repositorio.marcarVista(ID_ALUMNO, ID_ALERTA).getOrThrow()
        val segunda = repositorio.marcarVista(ID_ALUMNO, ID_ALERTA).getOrThrow()

        assertEquals(primera, segunda)
        assertEquals(1, tableroDao.estado.value.alertas.size)
    }

    // ---- Resumen del alumno ----

    @Test
    fun elResumenDeUnAlumnoSeGuardaYUn204NoLoCachea() = runTest(dispatcher) {
        api.alPedirTablero = { listOf(filaTableroDto(ID_ALUMNO)) }
        repositorio.refrescarTablero().getOrThrow()

        assertEquals(DescargaDeResumen.Disponible(semana), repositorio.refrescarResumen(ID_ALUMNO, semana).getOrThrow())
        assertEquals(semana, repositorio.observarResumen(ID_ALUMNO, semana.plusDays(3)).first()!!.semanaInicio)

        api.alPedirResumenDeAlumno = { _, _ -> Response.success<ResumenSemanalResponseDto>(204, null) }
        val anterior = semana.minusWeeks(1)

        assertEquals(DescargaDeResumen.SinResumen, repositorio.refrescarResumen(ID_ALUMNO, anterior).getOrThrow())
        assertNull(repositorio.observarResumen(ID_ALUMNO, anterior).first())
        assertFalse(resumenDao.filas().any { it.semanaInicio == anterior.toString() })
    }

    @Test
    fun sinSesionDeCoachNoSeVeNingunResumen() = runTest(dispatcher) {
        repositorio.refrescarResumen(ID_ALUMNO, semana).getOrThrow()

        sesion.establecer(alumnoId = ID_ALUMNO)

        assertNull(repositorio.observarResumen(ID_ALUMNO, semana).first())
        assertTrue(repositorio.refrescarTablero().exceptionOrNull() is ErrorDeEngagement.SinSesion)
    }
}
