package com.glasser.android.testutil

import com.glasser.android.core.sync.ConteoPorTipoYEstado
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxDao
import com.glasser.android.core.sync.OutboxEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * [OutboxDao] en memoria con las mismas reglas que el esquema: `seq` autoincremental (nunca se
 * reutiliza) e `id` único. Como la consulta real, [primeraPendiente] no filtra por `elegibleDesde`.
 * Las consultas reales se prueban en `OutboxDaoTest`.
 */
class FakeOutboxDao : OutboxDao {

    private val tabla = MutableStateFlow<List<OutboxEntity>>(emptyList())
    private var ultimoSeq = 0L

    fun filas(): List<OutboxEntity> = tabla.value

    /** Las filas como flujo, para los fakes que hacen join con la cola (`FakeEntrenamientoDao`). */
    fun observarFilas(): Flow<List<OutboxEntity>> = tabla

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

    override fun observarConteoPorTipo(alumnoId: String): Flow<List<ConteoPorTipoYEstado>> = tabla.map { filas ->
        filas.filter { it.alumnoId == alumnoId }
            .groupingBy { it.tipoOperacion to it.estado }
            .eachCount()
            .map { (clave, cantidad) -> ConteoPorTipoYEstado(clave.first, clave.second, cantidad) }
    }

    override suspend fun borrarRetenida(
        alumnoId: String,
        entidadId: String,
        ahoraMillis: Long,
        margenMillis: Long,
        retencionMaximaMillis: Long,
    ): Int {
        val borradas = tabla.value.filter {
            val elegibleDesde = it.elegibleDesdeMillis
            it.alumnoId == alumnoId && it.entidadId == entidadId && it.estado == EstadoOutbox.PENDIENTE &&
                elegibleDesde != null && ahoraMillis < elegibleDesde - margenMillis &&
                elegibleDesde - ahoraMillis <= retencionMaximaMillis
        }
        tabla.value = tabla.value - borradas.toSet()
        return borradas.size
    }

    override suspend fun liberarRetencion(seq: Long): Int {
        if (tabla.value.none { it.seq == seq }) return 0
        actualizar(seq) { it.copy(elegibleDesdeMillis = null) }
        return 1
    }

    override suspend fun borrarDeEntidad(alumnoId: String, tipoOperacion: String, entidadId: String): Int {
        val borradas = tabla.value.filter { it.alumnoId == alumnoId && it.tipoOperacion == tipoOperacion && it.entidadId == entidadId }
        tabla.value = tabla.value - borradas.toSet()
        return borradas.size
    }

    override suspend fun borrarDelAlumno(alumnoId: String) {
        tabla.value = tabla.value.filterNot { it.alumnoId == alumnoId }
    }

    private fun actualizar(seq: Long, cambio: (OutboxEntity) -> OutboxEntity) {
        tabla.value = tabla.value.map { if (it.seq == seq) cambio(it) else it }
    }
}
