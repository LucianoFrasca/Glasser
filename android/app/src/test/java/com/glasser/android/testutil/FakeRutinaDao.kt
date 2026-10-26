package com.glasser.android.testutil

import com.glasser.android.feature.rutinas.data.DiaConEjerciciosFila
import com.glasser.android.feature.rutinas.data.DiaRutinaVigenteEntity
import com.glasser.android.feature.rutinas.data.EjercicioRutinaVigenteEntity
import com.glasser.android.feature.rutinas.data.RutinaDao
import com.glasser.android.feature.rutinas.data.RutinaVigenteEntity
import com.glasser.android.feature.rutinas.data.RutinaVigenteFila
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * [RutinaDao] en memoria con las mismas restricciones que el esquema de Room: clave primaria única
 * y claves foráneas sin cascada (un hijo sin su padre no entra y un padre con hijos no se borra). Las
 * relaciones vuelven en un orden distinto del de inserción, como puede pasar en Room, para que los
 * tests cubran el orden que aplica el mapper. La consulta real se prueba en `RutinaDaoTest`.
 */
class FakeRutinaDao : RutinaDao {

    private data class Tablas(
        val rutinas: List<RutinaVigenteEntity> = emptyList(),
        val dias: List<DiaRutinaVigenteEntity> = emptyList(),
        val ejercicios: List<EjercicioRutinaVigenteEntity> = emptyList(),
    )

    private val tablas = MutableStateFlow(Tablas())

    fun rutinas(): List<RutinaVigenteEntity> = tablas.value.rutinas
    fun dias(): List<DiaRutinaVigenteEntity> = tablas.value.dias
    fun ejercicios(): List<EjercicioRutinaVigenteEntity> = tablas.value.ejercicios

    override fun observar(alumnoId: String, coachId: String): Flow<RutinaVigenteFila?> = tablas.map { t ->
        val rutina = t.rutinas.singleOrNull { it.alumnoId == alumnoId && it.coachId == coachId } ?: return@map null
        RutinaVigenteFila(
            rutina = rutina,
            dias = t.dias.filter { it.alumnoId == alumnoId }.reversed().map { dia ->
                DiaConEjerciciosFila(dia, t.ejercicios.filter { it.diaId == dia.id }.reversed())
            },
        )
    }.distinctUntilChanged()

    override fun observarPropia(alumnoId: String): Flow<RutinaVigenteFila?> =
        tablas.map { propiaEn(it, alumnoId) }.distinctUntilChanged()

    override suspend fun propia(alumnoId: String): RutinaVigenteFila? = propiaEn(tablas.value, alumnoId)

    private fun propiaEn(t: Tablas, alumnoId: String): RutinaVigenteFila? {
        val rutina = t.rutinas.singleOrNull { it.alumnoId == alumnoId && it.coachId == null } ?: return null
        return RutinaVigenteFila(
            rutina = rutina,
            dias = t.dias.filter { it.alumnoId == alumnoId }.reversed().map { dia ->
                DiaConEjerciciosFila(dia, t.ejercicios.filter { it.diaId == dia.id }.reversed())
            },
        )
    }

    override suspend fun insertarRutina(rutina: RutinaVigenteEntity) {
        val t = tablas.value
        require(t.rutinas.none { it.alumnoId == rutina.alumnoId }) { "UNIQUE constraint failed: rutina_vigente.alumnoId" }
        tablas.value = t.copy(rutinas = t.rutinas + rutina)
    }

    override suspend fun insertarDias(dias: List<DiaRutinaVigenteEntity>) {
        val t = tablas.value
        val alumnos = t.rutinas.map { it.alumnoId }.toSet()
        require(dias.all { it.alumnoId in alumnos }) { "FOREIGN KEY constraint failed" }
        require((t.dias + dias).map { it.id }.let { it.size == it.toSet().size }) { "UNIQUE constraint failed: dia_rutina_vigente.id" }
        tablas.value = t.copy(dias = t.dias + dias)
    }

    override suspend fun insertarEjercicios(ejercicios: List<EjercicioRutinaVigenteEntity>) {
        val t = tablas.value
        val idsDeDia = t.dias.map { it.id }.toSet()
        require(ejercicios.all { it.diaId in idsDeDia }) { "FOREIGN KEY constraint failed" }
        require((t.ejercicios + ejercicios).map { it.id }.let { it.size == it.toSet().size }) {
            "UNIQUE constraint failed: ejercicio_rutina_vigente.id"
        }
        tablas.value = t.copy(ejercicios = t.ejercicios + ejercicios)
    }

    override suspend fun borrarEjercicios(alumnoId: String) {
        val t = tablas.value
        tablas.value = t.copy(ejercicios = t.ejercicios.filterNot { it.alumnoId == alumnoId })
    }

    override suspend fun borrarDias(alumnoId: String) {
        val t = tablas.value
        val borrados = t.dias.filter { it.alumnoId == alumnoId }.map { it.id }.toSet()
        require(t.ejercicios.none { it.diaId in borrados }) { "FOREIGN KEY constraint failed" }
        tablas.value = t.copy(dias = t.dias.filterNot { it.id in borrados })
    }

    override suspend fun borrarRutina(alumnoId: String) {
        val t = tablas.value
        require(t.dias.none { it.alumnoId == alumnoId }) { "FOREIGN KEY constraint failed" }
        tablas.value = t.copy(rutinas = t.rutinas.filterNot { it.alumnoId == alumnoId })
    }

    override suspend fun borrarTodosLosEjercicios() {
        tablas.value = tablas.value.copy(ejercicios = emptyList())
    }

    override suspend fun borrarTodosLosDias() {
        val t = tablas.value
        require(t.ejercicios.isEmpty()) { "FOREIGN KEY constraint failed" }
        tablas.value = t.copy(dias = emptyList())
    }

    override suspend fun borrarTodasLasRutinas() {
        val t = tablas.value
        require(t.dias.isEmpty()) { "FOREIGN KEY constraint failed" }
        tablas.value = t.copy(rutinas = emptyList())
    }
}
