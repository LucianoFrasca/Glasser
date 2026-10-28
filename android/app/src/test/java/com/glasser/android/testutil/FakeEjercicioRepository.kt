package com.glasser.android.testutil

import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.EjercicioRepository
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * [EjercicioRepository] en memoria para tests de ViewModels. Filtra por subcadena del nombre en
 * minúsculas y por grupo, y registra cada consulta de [buscar] para verificar el debounce.
 */
class FakeEjercicioRepository : EjercicioRepository {

    private val grupos = MutableStateFlow<List<GrupoMuscular>>(emptyList())
    private val ejercicios = MutableStateFlow<List<Ejercicio>>(emptyList())

    /** Resultado de [sincronizar]; por defecto éxito inmediato. */
    var alSincronizar: suspend () -> Result<Unit> = { Result.success(Unit) }

    var sincronizacionesSolicitadas = 0
        private set

    /** Textos con los que se pidió [buscar], en orden. */
    val textosBuscados = mutableListOf<String>()

    fun ponerCatalogo(grupos: List<GrupoMuscular>, ejercicios: List<Ejercicio>) {
        this.grupos.value = grupos
        this.ejercicios.value = ejercicios
    }

    override fun gruposMusculares(): Flow<List<GrupoMuscular>> = grupos

    override fun buscar(texto: String, grupoMuscularId: String?): Flow<List<Ejercicio>> {
        textosBuscados += texto
        return ejercicios.map { lista ->
            lista
                .filter { texto.isBlank() || it.nombre.lowercase().contains(texto.trim().lowercase()) }
                .filter { grupoMuscularId == null || it.grupoMuscular.id == grupoMuscularId }
                .sortedBy { it.nombre }
        }
    }

    override suspend fun ejercicio(id: String): Ejercicio? = ejercicios.value.singleOrNull { it.id == id }

    override suspend fun sincronizar(): Result<Unit> {
        sincronizacionesSolicitadas++
        return alSincronizar()
    }
}

val PECHO = GrupoMuscular("g-pecho", "Pecho")
val ESPALDA = GrupoMuscular("g-espalda", "Espalda")

val PRESS_BANCA = Ejercicio("e-press", "Press de banca plano con barra", PECHO)
val APERTURAS = Ejercicio("e-aperturas", "Aperturas planas con mancuernas", PECHO)
val REMO = Ejercicio("e-remo", "Remo con barra", ESPALDA)
