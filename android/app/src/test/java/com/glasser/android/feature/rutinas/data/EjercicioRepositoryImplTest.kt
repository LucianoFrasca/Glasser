package com.glasser.android.feature.rutinas.data

import app.cash.turbine.test
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.ErrorDeCatalogo
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import com.glasser.android.testutil.FakeEjercicioApi
import com.glasser.android.testutil.FakeEjercicioDao
import com.glasser.android.testutil.GRUPO_BICEPS
import com.glasser.android.testutil.GRUPO_PECHO
import com.glasser.android.testutil.TransaccionDirecta
import com.glasser.android.testutil.ejercicioDto
import com.glasser.android.testutil.errorHttp
import com.glasser.android.testutil.paginar
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EjercicioRepositoryImplTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val api = FakeEjercicioApi()
    private val dao = FakeEjercicioDao()

    private val repositorio = EjercicioRepositoryImpl(
        api = api,
        dao = dao,
        transaccion = TransaccionDirecta(),
        io = dispatcher,
    )

    private val curl = ejercicioDto("e-curl", "Curl de bíceps parado con barra", GRUPO_BICEPS)
    private val press = ejercicioDto("e-press", "Press de banca plano", GRUPO_PECHO)

    @Test
    fun `sincronizar recorre todas las paginas con el tamanio maximo y guarda el catalogo`() = runTest(dispatcher) {
        val catalogo = (1..120).map { ejercicioDto("e-$it", "Ejercicio $it") }
        api.alPedirGrupos = { listOf(GRUPO_PECHO) }
        api.alPedirPagina = paginar(catalogo)

        val resultado = repositorio.sincronizar()

        assertTrue(resultado.isSuccess)
        assertEquals(listOf(0, 1, 2), api.paginasPedidas.map { it.page })
        assertTrue(api.paginasPedidas.all { it.size == EjercicioApi.TAMANIO_MAXIMO && it.q == null && it.grupoMuscularId == null })
        assertEquals(120, dao.ejercicios().size)
        assertEquals(listOf("g-pecho"), dao.grupos().map { it.id })
    }

    @Test
    fun `sincronizar con catalogo vacio pide una sola pagina y vacia la copia local`() = runTest(dispatcher) {
        api.alPedirGrupos = { listOf(GRUPO_PECHO) }
        api.alPedirPagina = paginar(listOf(press))
        repositorio.sincronizar()
        api.paginasPedidas.clear()
        api.alPedirGrupos = { emptyList() }
        api.alPedirPagina = paginar(emptyList())

        val resultado = repositorio.sincronizar()

        assertTrue(resultado.isSuccess)
        assertEquals(listOf(0), api.paginasPedidas.map { it.page })
        assertTrue(dao.ejercicios().isEmpty())
        assertTrue(dao.grupos().isEmpty())
    }

    @Test
    fun `sincronizar reemplaza la copia local entera`() = runTest(dispatcher) {
        api.alPedirGrupos = { listOf(GRUPO_PECHO, GRUPO_BICEPS) }
        api.alPedirPagina = paginar(listOf(curl, press))
        repositorio.sincronizar()
        api.alPedirGrupos = { listOf(GRUPO_PECHO) }
        api.alPedirPagina = paginar(listOf(press))

        repositorio.sincronizar()

        assertEquals(listOf("e-press"), dao.ejercicios().map { it.id })
        assertEquals(listOf("g-pecho"), dao.grupos().map { it.id })
    }

    @Test
    fun `sincronizar completa los grupos con los que vienen dentro de los ejercicios`() = runTest(dispatcher) {
        // El catálogo cambió entre las dos llamadas: el grupo de curl no vino en la lista de grupos.
        api.alPedirGrupos = { listOf(GRUPO_PECHO) }
        api.alPedirPagina = paginar(listOf(curl, press))

        val resultado = repositorio.sincronizar()

        assertTrue(resultado.isSuccess)
        assertEquals(setOf("g-pecho", "g-biceps"), dao.grupos().map { it.id }.toSet())
    }

    @Test
    fun `sincronizar no repite un ejercicio que aparece en dos paginas`() = runTest(dispatcher) {
        api.alPedirGrupos = { listOf(GRUPO_PECHO) }
        api.alPedirPagina = { pedido ->
            EjerciciosPaginaDto(
                contenido = listOf(press),
                pagina = pedido.page,
                tamanio = pedido.size,
                totalElementos = 2,
                totalPaginas = 2,
            )
        }

        repositorio.sincronizar()

        assertEquals(listOf("e-press"), dao.ejercicios().map { it.id })
    }

    @Test
    fun `sincronizar nunca pide una pagina mayor a la maxima del backend`() = runTest(dispatcher) {
        api.alPedirGrupos = { listOf(GRUPO_PECHO) }
        api.alPedirPagina = { pedido ->
            EjerciciosPaginaDto(
                contenido = listOf(ejercicioDto("e-${pedido.page}", "Ejercicio ${pedido.page}")),
                pagina = pedido.page,
                tamanio = pedido.size,
                totalElementos = Long.MAX_VALUE,
                totalPaginas = Int.MAX_VALUE,
            )
        }

        repositorio.sincronizar()

        assertEquals(EjercicioApi.PAGINA_MAXIMA, api.paginasPedidas.maxOf { it.page })
    }

    @Test
    fun `sincronizar sin red da SinConexion y conserva la copia local`() = runTest(dispatcher) {
        api.alPedirGrupos = { listOf(GRUPO_PECHO) }
        api.alPedirPagina = paginar(listOf(press))
        repositorio.sincronizar()
        api.alPedirPagina = { throw IOException("sin red") }

        val error = repositorio.sincronizar().exceptionOrNull()

        assertTrue(error is ErrorDeCatalogo.SinConexion)
        assertEquals(listOf("e-press"), dao.ejercicios().map { it.id })
    }

    @Test
    fun `sincronizar con error del servidor da Inesperado y conserva la copia local`() = runTest(dispatcher) {
        api.alPedirGrupos = { listOf(GRUPO_PECHO) }
        api.alPedirPagina = paginar(listOf(press))
        repositorio.sincronizar()
        // Falla la segunda página: no se guarda nada a medias.
        val primeraPagina = paginar(List(60) { ejercicioDto("n-$it", "Nuevo $it") })
        api.alPedirPagina = { pedido -> if (pedido.page == 0) primeraPagina(pedido) else throw errorHttp(500) }

        val error = repositorio.sincronizar().exceptionOrNull()

        assertTrue(error is ErrorDeCatalogo.Inesperado)
        assertEquals(listOf("e-press"), dao.ejercicios().map { it.id })
    }

    @Test
    fun `sincronizar con respuesta ilegible da Inesperado`() = runTest(dispatcher) {
        api.alPedirGrupos = { throw SerializationException("json roto") }

        val error = repositorio.sincronizar().exceptionOrNull()

        assertTrue(error is ErrorDeCatalogo.Inesperado)
    }

    @Test
    fun `buscar normaliza el texto antes de consultar Room`() = runTest(dispatcher) {
        api.alPedirGrupos = { listOf(GRUPO_PECHO, GRUPO_BICEPS) }
        api.alPedirPagina = paginar(listOf(curl, press))
        repositorio.sincronizar()

        val resultado = repositorio.buscar("  BÍCEPS ", grupoMuscularId = null).first()

        assertEquals("biceps", dao.terminosBuscados.last())
        assertEquals(
            listOf(Ejercicio("e-curl", "Curl de bíceps parado con barra", GrupoMuscular("g-biceps", "Bíceps"))),
            resultado,
        )
    }

    @Test
    fun `buscar filtra por grupo y emite de nuevo cuando llega el catalogo`() = runTest(dispatcher) {
        repositorio.buscar("", grupoMuscularId = "g-pecho").test {
            assertEquals(emptyList<Ejercicio>(), awaitItem())

            api.alPedirGrupos = { listOf(GRUPO_PECHO, GRUPO_BICEPS) }
            api.alPedirPagina = paginar(listOf(curl, press))
            repositorio.sincronizar()

            assertEquals(listOf("e-press"), expectMostRecentItem().map { it.id })
        }
    }

    @Test
    fun `ejercicio lee uno del catalogo local por id con su grupo, sin ir a la red`() = runTest(dispatcher) {
        api.alPedirGrupos = { listOf(GRUPO_PECHO, GRUPO_BICEPS) }
        api.alPedirPagina = paginar(listOf(curl, press))
        repositorio.sincronizar()
        val paginasAntes = api.paginasPedidas.size

        assertEquals(Ejercicio("e-press", "Press de banca plano", GrupoMuscular("g-pecho", "Pecho")), repositorio.ejercicio("e-press"))
        assertNull(repositorio.ejercicio("no-esta"))
        assertEquals(paginasAntes, api.paginasPedidas.size)
        assertTrue(dao.terminosBuscados.isEmpty())
    }

    @Test
    fun `gruposMusculares lee de Room ordenados por nombre`() = runTest(dispatcher) {
        api.alPedirGrupos = { listOf(GRUPO_PECHO, GRUPO_BICEPS) }
        api.alPedirPagina = paginar(emptyList())
        repositorio.sincronizar()

        assertEquals(
            listOf(GrupoMuscular("g-biceps", "Bíceps"), GrupoMuscular("g-pecho", "Pecho")),
            repositorio.gruposMusculares().first(),
        )
    }
}
