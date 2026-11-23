package com.glasser.android.testutil

import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.feature.entrenamiento.data.EjercicioDeSesionEntity
import com.glasser.android.feature.entrenamiento.data.EntrenamientoDao
import com.glasser.android.feature.entrenamiento.data.EntrenamientoEntity
import com.glasser.android.feature.entrenamiento.data.EstadoEntrenamiento
import com.glasser.android.feature.entrenamiento.data.SerieAnteriorFila
import com.glasser.android.feature.entrenamiento.data.SerieConEnvioFila
import com.glasser.android.feature.entrenamiento.data.SerieEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * [EntrenamientoDao] en memoria con las mismas restricciones que el esquema: claves primarias únicas,
 * `(entrenamientoId, orden)` único, `(entrenamientoId, ejercicioRutinaId)` único en `ejercicio_de_sesion` y las
 * claves foráneas sin cascada (una serie o un reemplazo sin su sesión no entra y una sesión con series o
 * reemplazos no se borra). El estado de envío y la limpieza del logout miran las
 * filas de [outboxDao], como el join real con `outbox`. Las consultas reales se prueban en
 * `EntrenamientoDaoTest`.
 */
class FakeEntrenamientoDao(private val outboxDao: FakeOutboxDao) : EntrenamientoDao {

    private data class Tablas(
        val entrenamientos: List<EntrenamientoEntity> = emptyList(),
        val series: List<SerieEntity> = emptyList(),
        val ejerciciosDeSesion: List<EjercicioDeSesionEntity> = emptyList(),
    )

    private val tablas = MutableStateFlow(Tablas())

    fun entrenamientos(): List<EntrenamientoEntity> = tablas.value.entrenamientos
    fun series(): List<SerieEntity> = tablas.value.series
    fun ejerciciosDeSesion(): List<EjercicioDeSesionEntity> = tablas.value.ejerciciosDeSesion

    /** Las sesiones como flujo, para los fakes que hacen join con `entrenamiento` (`FakeDescansoDao`). */
    fun observarEntrenamientos(): Flow<List<EntrenamientoEntity>> = tablas.map { it.entrenamientos }

    override suspend fun insertarEntrenamiento(entrenamiento: EntrenamientoEntity) {
        val t = tablas.value
        require(t.entrenamientos.none { it.id == entrenamiento.id }) { "UNIQUE constraint failed: entrenamiento.id" }
        tablas.value = t.copy(entrenamientos = t.entrenamientos + entrenamiento)
    }

    override suspend fun insertarSerie(serie: SerieEntity) {
        val t = tablas.value
        require(t.entrenamientos.any { it.id == serie.entrenamientoId }) { "FOREIGN KEY constraint failed" }
        require(t.series.none { it.id == serie.id }) { "UNIQUE constraint failed: serie.id" }
        require(t.series.none { it.entrenamientoId == serie.entrenamientoId && it.orden == serie.orden }) {
            "UNIQUE constraint failed: serie.entrenamientoId, serie.orden"
        }
        tablas.value = t.copy(series = t.series + serie)
    }

    override fun observarEnCurso(alumnoId: String): Flow<EntrenamientoEntity?> =
        tablas.map { enCursoDe(it, alumnoId) }.distinctUntilChanged()

    override suspend fun enCurso(alumnoId: String): EntrenamientoEntity? = enCursoDe(tablas.value, alumnoId)

    override suspend fun entrenamiento(id: String, alumnoId: String): EntrenamientoEntity? =
        tablas.value.entrenamientos.singleOrNull { it.id == id && it.alumnoId == alumnoId }

    override fun observarPorId(id: String, alumnoId: String): Flow<EntrenamientoEntity?> =
        tablas.map { t -> t.entrenamientos.singleOrNull { it.id == id && it.alumnoId == alumnoId } }.distinctUntilChanged()

    override suspend fun serie(id: String, alumnoId: String): SerieEntity? =
        tablas.value.series.singleOrNull { it.id == id && it.alumnoId == alumnoId }

    override fun observarSeriesConEnvio(entrenamientoId: String, alumnoId: String): Flow<List<SerieConEnvioFila>> =
        combine(tablas, outboxDao.observarFilas()) { t, cola -> seriesConEnvioDe(t, cola, entrenamientoId, alumnoId) }
            .distinctUntilChanged()

    override suspend fun seriesConEnvio(entrenamientoId: String, alumnoId: String): List<SerieConEnvioFila> =
        seriesConEnvioDe(tablas.value, outboxDao.filas(), entrenamientoId, alumnoId)

    private fun seriesConEnvioDe(
        t: Tablas,
        cola: List<OutboxEntity>,
        entrenamientoId: String,
        alumnoId: String,
    ): List<SerieConEnvioFila> =
        t.series.filter { it.entrenamientoId == entrenamientoId && it.alumnoId == alumnoId }
            .sortedBy { it.orden }
            .map { serie ->
                val estados = cola.filter { it.alumnoId == serie.alumnoId && it.entidadId == serie.id }.map { it.estado }
                val estado = if (EstadoOutbox.ERROR in estados) EstadoOutbox.ERROR else estados.firstOrNull()
                SerieConEnvioFila(serie, estado)
            }

    override suspend fun maximoOrden(entrenamientoId: String, alumnoId: String): Int? =
        seriesDe(entrenamientoId, alumnoId).maxOfOrNull { it.orden }

    override suspend fun ultimaSerieEn(entrenamientoId: String, alumnoId: String): Long? =
        seriesDe(entrenamientoId, alumnoId).maxOfOrNull { it.realizadaEnMillis }

    override suspend fun finalizar(id: String, alumnoId: String, finalizadoEnMillis: Long): Int {
        val t = tablas.value
        val objetivo = t.entrenamientos.singleOrNull {
            it.id == id && it.alumnoId == alumnoId && it.estado == EstadoEntrenamiento.EN_CURSO
        } ?: return 0
        val finalizado = objetivo.copy(estado = EstadoEntrenamiento.FINALIZADO, finalizadoEnMillis = finalizadoEnMillis)
        tablas.value = t.copy(entrenamientos = t.entrenamientos.map { if (it.id == id) finalizado else it })
        return 1
    }

    override suspend fun borrarSerie(id: String, alumnoId: String): Int {
        val t = tablas.value
        val borradas = t.series.filter { it.id == id && it.alumnoId == alumnoId }
        tablas.value = t.copy(series = t.series - borradas.toSet())
        return borradas.size
    }

    override suspend fun insertarEjercicioDeSesion(ejercicio: EjercicioDeSesionEntity) {
        val t = tablas.value
        require(t.entrenamientos.any { it.id == ejercicio.entrenamientoId }) { "FOREIGN KEY constraint failed" }
        require(t.ejerciciosDeSesion.none { it.id == ejercicio.id }) { "UNIQUE constraint failed: ejercicio_de_sesion.id" }
        // Como el índice único de SQLite: dos NULL no chocan, así que admite varios extras.
        require(
            ejercicio.ejercicioRutinaId == null ||
                t.ejerciciosDeSesion.none {
                    it.entrenamientoId == ejercicio.entrenamientoId && it.ejercicioRutinaId == ejercicio.ejercicioRutinaId
                },
        ) { "UNIQUE constraint failed: ejercicio_de_sesion.entrenamientoId, ejercicio_de_sesion.ejercicioRutinaId" }
        tablas.value = t.copy(ejerciciosDeSesion = t.ejerciciosDeSesion + ejercicio)
    }

    override fun observarEjerciciosDeSesion(entrenamientoId: String, alumnoId: String): Flow<List<EjercicioDeSesionEntity>> =
        tablas.map { ejerciciosDeSesionDe(it, entrenamientoId, alumnoId) }.distinctUntilChanged()

    override suspend fun ejerciciosDeSesion(entrenamientoId: String, alumnoId: String): List<EjercicioDeSesionEntity> =
        ejerciciosDeSesionDe(tablas.value, entrenamientoId, alumnoId)

    private fun ejerciciosDeSesionDe(t: Tablas, entrenamientoId: String, alumnoId: String) =
        t.ejerciciosDeSesion.filter { it.entrenamientoId == entrenamientoId && it.alumnoId == alumnoId }
            .sortedWith(compareBy({ it.orden }, { it.id }))

    override suspend fun borrarReemplazo(entrenamientoId: String, alumnoId: String, ejercicioRutinaId: String): Int {
        val t = tablas.value
        val borrados = t.ejerciciosDeSesion.filter {
            it.entrenamientoId == entrenamientoId && it.alumnoId == alumnoId && it.ejercicioRutinaId == ejercicioRutinaId
        }
        tablas.value = t.copy(ejerciciosDeSesion = t.ejerciciosDeSesion - borrados.toSet())
        return borrados.size
    }

    override suspend fun borrarExtraSinSeries(entrenamientoId: String, alumnoId: String, ejercicioId: String): Int {
        val t = tablas.value
        val conSeries = t.series.any {
            it.entrenamientoId == entrenamientoId && it.alumnoId == alumnoId && it.ejercicioId == ejercicioId &&
                it.ejercicioRutinaId == null
        }
        if (conSeries) return 0
        val borrados = t.ejerciciosDeSesion.filter {
            it.entrenamientoId == entrenamientoId && it.alumnoId == alumnoId && it.ejercicioId == ejercicioId &&
                it.ejercicioRutinaId == null
        }
        tablas.value = t.copy(ejerciciosDeSesion = t.ejerciciosDeSesion - borrados.toSet())
        return borrados.size
    }

    override fun observarDiaOrdenDelUltimoFinalizado(alumnoId: String): Flow<Int?> = tablas.map { t ->
        t.entrenamientos
            .filter { it.alumnoId == alumnoId && it.estado == EstadoEntrenamiento.FINALIZADO }
            .sortedWith(compareByDescending<EntrenamientoEntity> { it.finalizadoEnMillis }.thenByDescending { it.iniciadoEnMillis })
            .firstOrNull()
            ?.diaOrden
    }.distinctUntilChanged()

    override fun observarUltimaVez(alumnoId: String, ejercicioIds: List<String>): Flow<List<SerieAnteriorFila>> =
        tablas.map { t ->
            val finalizados = t.entrenamientos
                .filter { it.alumnoId == alumnoId && it.estado == EstadoEntrenamiento.FINALIZADO }
                .associateBy { it.id }
            val propias = t.series.filter { it.alumnoId == alumnoId && it.entrenamientoId in finalizados }
            ejercicioIds.distinct().sorted().flatMap { ejercicioId ->
                val delEjercicio = propias.filter { it.ejercicioId == ejercicioId }
                val ultima = delEjercicio
                    .map { finalizados.getValue(it.entrenamientoId) }
                    .sortedWith(compareByDescending<EntrenamientoEntity> { it.iniciadoEnMillis }.thenByDescending { it.id })
                    .firstOrNull() ?: return@flatMap emptyList()
                delEjercicio.filter { it.entrenamientoId == ultima.id }.sortedBy { it.orden }.map {
                    SerieAnteriorFila(
                        entrenamientoId = it.entrenamientoId,
                        ejercicioId = it.ejercicioId,
                        orden = it.orden,
                        pesoCentesimasKg = it.pesoCentesimasKg,
                        repeticiones = it.repeticiones,
                        rir = it.rir,
                        sesionIniciadaEnMillis = ultima.iniciadoEnMillis,
                    )
                }
            }
        }.distinctUntilChanged()

    override suspend fun borrarSeriesDeSesionesFinalizadasEnviadas() {
        val t = tablas.value
        val enviadas = t.entrenamientos.filter { it.estado == EstadoEntrenamiento.FINALIZADO && !tieneFilasEnLaCola(t, it.id) }
            .map { it.id }
            .toSet()
        tablas.value = t.copy(series = t.series.filterNot { it.entrenamientoId in enviadas })
    }

    override suspend fun borrarEjerciciosDeSesionesFinalizadasEnviadas() {
        val t = tablas.value
        val borrables = sesionesBorrables(t)
        tablas.value = t.copy(ejerciciosDeSesion = t.ejerciciosDeSesion.filterNot { it.entrenamientoId in borrables })
    }

    override suspend fun borrarSesionesFinalizadasEnviadas() {
        val t = tablas.value
        val borrables = sesionesBorrables(t)
        // La clave foránea sin cascada: una sesión con reemplazos o extras no se puede borrar antes que ellos.
        check(t.ejerciciosDeSesion.none { it.entrenamientoId in borrables }) { "FOREIGN KEY constraint failed" }
        tablas.value = t.copy(entrenamientos = t.entrenamientos.filterNot { it.id in borrables })
    }

    override suspend fun borrarSeriesDelAlumno(alumnoId: String) {
        val t = tablas.value
        tablas.value = t.copy(series = t.series.filterNot { it.alumnoId == alumnoId })
    }

    override suspend fun borrarEjerciciosDeSesionDelAlumno(alumnoId: String) {
        val t = tablas.value
        tablas.value = t.copy(ejerciciosDeSesion = t.ejerciciosDeSesion.filterNot { it.alumnoId == alumnoId })
    }

    override suspend fun borrarEntrenamientosDelAlumno(alumnoId: String) {
        val t = tablas.value
        val borrables = t.entrenamientos.filter { it.alumnoId == alumnoId }.map { it.id }.toSet()
        // Las claves foráneas sin cascada: ni series ni reemplazos o extras pueden quedar sin su sesión.
        check(t.series.none { it.entrenamientoId in borrables }) { "FOREIGN KEY constraint failed" }
        check(t.ejerciciosDeSesion.none { it.entrenamientoId in borrables }) { "FOREIGN KEY constraint failed" }
        tablas.value = t.copy(entrenamientos = t.entrenamientos.filterNot { it.id in borrables })
    }

    /** Las sesiones FINALIZADAS sin filas en la cola y sin series: las que borra el logout. */
    private fun sesionesBorrables(t: Tablas): Set<String> {
        val idsCola = outboxDao.filas().map { it.entidadId }.toSet()
        return t.entrenamientos.filter { e ->
            e.estado == EstadoEntrenamiento.FINALIZADO && e.id !in idsCola && t.series.none { it.entrenamientoId == e.id }
        }.map { it.id }.toSet()
    }

    private fun enCursoDe(t: Tablas, alumnoId: String): EntrenamientoEntity? =
        t.entrenamientos.filter { it.alumnoId == alumnoId && it.estado == EstadoEntrenamiento.EN_CURSO }
            .maxByOrNull { it.iniciadoEnMillis }

    private fun seriesDe(entrenamientoId: String, alumnoId: String): List<SerieEntity> =
        tablas.value.series.filter { it.entrenamientoId == entrenamientoId && it.alumnoId == alumnoId }

    /** Si la sesión, o alguna de sus series, tiene una fila en la cola, en cualquier estado. */
    private fun tieneFilasEnLaCola(t: Tablas, entrenamientoId: String): Boolean {
        val idsCola = outboxDao.filas().map { it.entidadId }.toSet()
        return entrenamientoId in idsCola ||
            t.series.any { it.entrenamientoId == entrenamientoId && it.id in idsCola }
    }
}
