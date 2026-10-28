package com.glasser.android.feature.rutinas.data

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.EjercicioRepository
import com.glasser.android.feature.rutinas.domain.ErrorDeCatalogo
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException

/**
 * Catálogo de ejercicios con Room como fuente de verdad (CLAUDE.md, regla 1). La búsqueda y el
 * filtro corren contra la copia local, así que funcionan sin conexión y sin esperar a la red. La red
 * solo entra en [sincronizar], que reemplaza la copia local entera (D-46).
 */
class EjercicioRepositoryImpl @Inject constructor(
    private val api: EjercicioApi,
    private val dao: EjercicioDao,
    private val transaccion: TransactionRunner,
    @IoDispatcher private val io: CoroutineDispatcher,
) : EjercicioRepository {

    override fun gruposMusculares(): Flow<List<GrupoMuscular>> =
        dao.observarGrupos().map { filas -> filas.map { it.toDomain() } }

    override fun buscar(texto: String, grupoMuscularId: String?): Flow<List<Ejercicio>> =
        dao.buscar(normalizarBusqueda(texto.trim()), grupoMuscularId)
            .map { filas -> filas.map { it.toDomain() } }

    override suspend fun ejercicio(id: String): Ejercicio? = withContext(io) { dao.ejercicio(id)?.toDomain() }

    override suspend fun sincronizar(): Result<Unit> = withContext(io) {
        try {
            val grupos = api.gruposMusculares()
            val ejercicios = traerTodosLosEjercicios()
            // Los grupos se completan con los que vienen dentro de cada ejercicio: si el catálogo
            // cambió entre las dos llamadas, la clave foránea de `ejercicio` sigue cumpliéndose.
            val todosLosGrupos = (grupos + ejercicios.map { it.grupoMuscular }).distinctBy { it.id }
            transaccion {
                dao.borrarEjercicios()
                dao.borrarGrupos()
                dao.insertarGrupos(todosLosGrupos.map { it.toEntity() })
                dao.insertarEjercicios(ejercicios.map { it.toEntity() })
            }
            Result.success(Unit)
        } catch (_: IOException) {
            Result.failure(ErrorDeCatalogo.SinConexion())
        } catch (_: HttpException) {
            Result.failure(ErrorDeCatalogo.Inesperado())
        } catch (_: SerializationException) {
            Result.failure(ErrorDeCatalogo.Inesperado())
        }
    }

    /**
     * Recorre las páginas del catálogo con el tamaño máximo que acepta el backend. Corta en la última
     * página que informa el backend o en [EjercicioApi.PAGINA_MAXIMA], lo que llegue primero, para no
     * pedir nunca una página que respondería 400.
     */
    private suspend fun traerTodosLosEjercicios(): List<EjercicioDto> = buildList {
        var pagina = 0
        do {
            val respuesta = api.ejercicios(page = pagina, size = EjercicioApi.TAMANIO_MAXIMO)
            addAll(respuesta.contenido)
            pagina++
        } while (pagina < respuesta.totalPaginas && pagina <= EjercicioApi.PAGINA_MAXIMA)
    }.distinctBy { it.id }
}
