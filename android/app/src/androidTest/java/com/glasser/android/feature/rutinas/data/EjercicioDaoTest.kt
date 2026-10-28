package com.glasser.android.feature.rutinas.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.glasser.android.core.database.GlasserDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** DAO del catálogo contra una base Room real en memoria. Corre con emulador: `connectedDebugAndroidTest`. */
@RunWith(AndroidJUnit4::class)
class EjercicioDaoTest {

    private lateinit var db: GlasserDatabase
    private lateinit var dao: EjercicioDao

    private val biceps = GrupoMuscularEntity("g-biceps", "Bíceps")
    private val pecho = GrupoMuscularEntity("g-pecho", "Pecho")

    private fun ejercicio(id: String, nombre: String, grupo: GrupoMuscularEntity) =
        EjercicioEntity(id, nombre, normalizarBusqueda(nombre), grupo.id)

    @Before
    fun crear() = runTest {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            GlasserDatabase::class.java,
        ).build()
        dao = db.ejercicioDao()
        dao.insertarGrupos(listOf(pecho, biceps))
        dao.insertarEjercicios(
            listOf(
                ejercicio("e-press", "Press de banca plano", pecho),
                ejercicio("e-curl", "Curl de bíceps parado con barra", biceps),
                ejercicio("e-martillo", "Curl martillo", biceps),
            ),
        )
    }

    @After
    fun cerrar() {
        db.close()
    }

    @Test
    fun gruposOrdenadosPorNombre() = runTest {
        assertEquals(listOf("Bíceps", "Pecho"), dao.observarGrupos().first().map { it.nombre })
    }

    @Test
    fun sinTerminoNiGrupoDevuelveTodoOrdenadoYConElGrupo() = runTest {
        val todos = dao.buscar("", null).first()

        assertEquals(listOf("e-curl", "e-martillo", "e-press"), todos.map { it.id })
        assertEquals("Bíceps", todos.first().grupoMuscularNombre)
    }

    @Test
    fun unEjercicioPorIdTraeElNombreDeSuGrupoYUnoQueNoEstaEsNull() = runTest {
        assertEquals(EjercicioConGrupoFila("e-curl", "Curl de bíceps parado con barra", "g-biceps", "Bíceps"), dao.ejercicio("e-curl"))
        assertNull(dao.ejercicio("no-esta"))
    }

    @Test
    fun buscaPorSubcadenaNormalizada() = runTest {
        val resultado = dao.buscar(normalizarBusqueda("BÍCEPS"), null).first()

        assertEquals(listOf("e-curl"), resultado.map { it.id })
    }

    @Test
    fun losComodinesDeLikeSeBuscanLiterales() = runTest {
        assertEquals(emptyList<String>(), dao.buscar("%", null).first().map { it.id })
        assertEquals(emptyList<String>(), dao.buscar("_", null).first().map { it.id })
    }

    @Test
    fun filtraPorGrupoYCombinaConElTexto() = runTest {
        assertEquals(listOf("e-curl", "e-martillo"), dao.buscar("", biceps.id).first().map { it.id })
        assertEquals(listOf("e-martillo"), dao.buscar("martillo", biceps.id).first().map { it.id })
        assertEquals(emptyList<String>(), dao.buscar("martillo", pecho.id).first().map { it.id })
    }

    @Test
    fun laBusquedaEmiteDeNuevoAlReemplazarElCatalogo() = runTest {
        dao.buscar("curl", null).test {
            assertEquals(2, awaitItem().size)

            dao.borrarEjercicios()
            assertEquals(0, awaitItem().size)
        }
    }

    @Test
    fun noSePuedeGuardarUnEjercicioDeUnGrupoInexistente() = runTest {
        val error = runCatching {
            dao.insertarEjercicios(listOf(EjercicioEntity("e-x", "X", "x", "g-inexistente")))
        }.exceptionOrNull()

        assertTrue(error is SQLiteConstraintException)
    }

    @Test
    fun borrarEjerciciosYGruposVaciaElCatalogo() = runTest {
        dao.borrarEjercicios()
        dao.borrarGrupos()

        assertEquals(0, dao.buscar("", null).first().size)
        assertEquals(0, dao.observarGrupos().first().size)
    }
}
