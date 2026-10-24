package com.glasser.android.testutil

import com.glasser.android.core.sync.ConteoPorEstado
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxDao
import com.glasser.android.core.sync.OutboxEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * [OutboxDao] en memoria con las mismas reglas que el esquema: `seq` autoincremental (nunca se
 * reutiliza) e `id` único. Las consultas reales se prueban en `OutboxDaoTest`.
 */
class FakeOutboxDao : OutboxDao {

    private val tabla = MutableStateFlow<List<OutboxEntity>>(emptyList())
    private var ultimoSeq = 0L

    fun filas(): List<OutboxEntity> = tabla.value

    fun fila(seq: Long): OutboxEntity = tabla.value.single { it.seq == seq }

    /** Inserta y devuelve la fila con el `seq` asignado. */
    fun agregar(fila: OutboxEntity): OutboxEntity {
        require(tabla.value.none { it.id == fila.id }) { "UNIQUE constraint failed: outbox.id" }
        val conSeq = fila.copy(seq = ++ultimoSeq)
        tabla.value = tabla.value + conSeq
        return conSeq
    }

    override suspend fun insertar(fila: OutboxEntity) {
        agregar(fila)
    }

    override suspend fun primeraPendiente(alumnoId: String): OutboxEntity? =
        tabla.value.filter { it.alumnoId == alumnoId && it.estado == EstadoOutbox.PENDIENTE }.minByOrNull { it.seq }

    override suspend fun borrar(seq: Long) {
        tabla.value = tabla.value.filterNot { it.seq == seq }
    }

    override suspend fun registrarFallo(seq: Long, motivo: String) {
        actualizar(seq) { it.copy(intentos = it.intentos + 1, ultimoError = motivo) }
    }

    override suspend fun registrarEspera(seq: Long, motivo: String) {
        actualizar(seq) { it.copy(ultimoError = motivo) }
    }

    override suspend fun marcarError(seq: Long, motivo: String) {
        actualizar(seq) { it.copy(intentos = it.intentos + 1, ultimoError = motivo, estado = EstadoOutbox.ERROR) }
    }

    override fun observarConteo(alumnoId: String): Flow<List<ConteoPorEstado>> = tabla.map { filas ->
        filas.filter { it.alumnoId == alumnoId }
            .groupingBy { it.estado }
            .eachCount()
            .map { (estado, cantidad) -> ConteoPorEstado(estado, cantidad) }
    }

    private fun actualizar(seq: Long, cambio: (OutboxEntity) -> OutboxEntity) {
        tabla.value = tabla.value.map { if (it.seq == seq) cambio(it) else it }
    }
}
