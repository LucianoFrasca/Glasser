package com.glasser.android.testutil

import com.glasser.android.feature.entrenamiento.data.DescansoDao
import com.glasser.android.feature.entrenamiento.data.DescansoEntity
import com.glasser.android.feature.entrenamiento.data.EntrenamientoEntity
import com.glasser.android.feature.entrenamiento.data.EstadoEntrenamiento
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * [DescansoDao] en memoria con las reglas del esquema: clave primaria `entrenamientoId` (guardar
 * reemplaza) y clave foránea a la sesión (sin su sesión no entra). Como la consulta real, las lecturas
 * hacen join con las sesiones de [entrenamientoDao] y solo devuelven el descanso de una sesión en curso.
 * Las consultas reales se prueban en `DescansoDaoTest`.
 */
class FakeDescansoDao(private val entrenamientoDao: FakeEntrenamientoDao) : DescansoDao {

    private val tabla = MutableStateFlow<List<DescansoEntity>>(emptyList())

    fun filas(): List<DescansoEntity> = tabla.value

    override suspend fun guardar(descanso: DescansoEntity) {
        require(entrenamientoDao.entrenamientos().any { it.id == descanso.entrenamientoId }) { "FOREIGN KEY constraint failed" }
        tabla.value = tabla.value.filterNot { it.entrenamientoId == descanso.entrenamientoId } + descanso
    }

    override fun observar(alumnoId: String): Flow<DescansoEntity?> =
        combine(tabla, entrenamientoDao.observarEntrenamientos()) { filas, sesiones -> actualDe(filas, sesiones, alumnoId) }
            .distinctUntilChanged()

    override suspend fun actual(alumnoId: String): DescansoEntity? =
        actualDe(tabla.value, entrenamientoDao.entrenamientos(), alumnoId)

    override suspend fun marcarAvisado(alumnoId: String, ahoraMillis: Long): Int {
        val objetivo = tabla.value.filter { it.alumnoId == alumnoId && !it.avisado && it.finEnMillis <= ahoraMillis }
        tabla.value = tabla.value.map { if (it in objetivo) it.copy(avisado = true) else it }
        return objetivo.size
    }

    override suspend fun borrar(alumnoId: String): Int = borrarDonde { it.alumnoId == alumnoId }

    override suspend fun borrarDeSerie(serieId: String, alumnoId: String): Int =
        borrarDonde { it.serieId == serieId && it.alumnoId == alumnoId }

    override suspend fun borrarTodos() {
        tabla.value = emptyList()
    }

    private fun borrarDonde(condicion: (DescansoEntity) -> Boolean): Int {
        val borradas = tabla.value.filter(condicion)
        tabla.value = tabla.value - borradas.toSet()
        return borradas.size
    }

    private fun actualDe(filas: List<DescansoEntity>, sesiones: List<EntrenamientoEntity>, alumnoId: String): DescansoEntity? =
        filas.firstOrNull { fila ->
            fila.alumnoId == alumnoId && sesiones.any {
                it.id == fila.entrenamientoId && it.alumnoId == alumnoId && it.estado == EstadoEntrenamiento.EN_CURSO
            }
        }
}
