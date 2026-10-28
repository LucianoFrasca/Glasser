package com.glasser.android.feature.rutinas.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Catálogo local de grupos musculares y ejercicios. */
@Dao
interface EjercicioDao {

    @Query("SELECT * FROM grupo_muscular ORDER BY nombre COLLATE NOCASE")
    fun observarGrupos(): Flow<List<GrupoMuscularEntity>>

    /**
     * Ejercicios cuyo `nombreBusqueda` contiene [termino] y, si [grupoMuscularId] no es `null`, de ese
     * grupo. [termino] tiene que venir ya normalizado con [normalizarBusqueda]; vacío no filtra. Se
     * compara con `instr` y no con `LIKE`, así `%` y `_` se buscan literales, como en el backend
     * (D-31). Emite de nuevo ante cualquier cambio en las dos tablas.
     */
    @Query(
        """
        SELECT e.id, e.nombre, e.grupoMuscularId, g.nombre AS grupoMuscularNombre
        FROM ejercicio e
        INNER JOIN grupo_muscular g ON g.id = e.grupoMuscularId
        WHERE (:termino = '' OR instr(e.nombreBusqueda, :termino) > 0)
          AND (:grupoMuscularId IS NULL OR e.grupoMuscularId = :grupoMuscularId)
        ORDER BY e.nombreBusqueda, e.nombre
        """,
    )
    fun buscar(termino: String, grupoMuscularId: String?): Flow<List<EjercicioConGrupoFila>>

    /** El ejercicio [id] del catálogo local con el nombre de su grupo, o `null` si no está. */
    @Query(
        """
        SELECT e.id, e.nombre, e.grupoMuscularId, g.nombre AS grupoMuscularNombre
        FROM ejercicio e
        INNER JOIN grupo_muscular g ON g.id = e.grupoMuscularId
        WHERE e.id = :id
        """,
    )
    suspend fun ejercicio(id: String): EjercicioConGrupoFila?

    @Insert
    suspend fun insertarGrupos(grupos: List<GrupoMuscularEntity>)

    @Insert
    suspend fun insertarEjercicios(ejercicios: List<EjercicioEntity>)

    /** Se borra antes que [borrarGrupos]: `ejercicio` referencia a `grupo_muscular`. */
    @Query("DELETE FROM ejercicio")
    suspend fun borrarEjercicios()

    @Query("DELETE FROM grupo_muscular")
    suspend fun borrarGrupos()
}
