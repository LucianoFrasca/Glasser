package com.glasser.android.feature.rutinas.domain

import kotlinx.coroutines.flow.Flow

/**
 * Acceso al catálogo de ejercicios. Los `Flow` leen de la copia local (Room), que es la fuente de
 * verdad para la UI (CLAUDE.md, regla 1): la búsqueda y el filtro funcionan sin conexión una vez que
 * el catálogo se sincronizó. [sincronizar] trae el catálogo del backend y reemplaza la copia local.
 */
interface EjercicioRepository {

    /** Grupos musculares del catálogo local, ordenados por nombre. */
    fun gruposMusculares(): Flow<List<GrupoMuscular>>

    /**
     * Ejercicios del catálogo local cuyo nombre contiene [texto], sin distinguir mayúsculas ni
     * acentos (la misma regla que el backend, D-31), y del grupo [grupoMuscularId] si no es `null`.
     * Un [texto] en blanco no filtra. Ordenados por nombre. Emite de nuevo si el catálogo cambia.
     */
    fun buscar(texto: String, grupoMuscularId: String?): Flow<List<Ejercicio>>

    /** El ejercicio [id] del catálogo local, leído una vez, o `null` si no está (nunca va a la red). */
    suspend fun ejercicio(id: String): Ejercicio?

    /**
     * Trae del backend los grupos y todos los ejercicios y reemplaza la copia local en una sola
     * transacción. Si falla, la copia local queda como estaba. Fallos: [ErrorDeCatalogo].
     */
    suspend fun sincronizar(): Result<Unit>
}
