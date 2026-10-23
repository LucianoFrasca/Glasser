package com.glasser.android.feature.alumnos.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ConsentimientoLocalDao {

    /** Guarda la marca si el alumno no tiene una: la fecha de la primera aceptación no se pisa. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertarSiNoExiste(fila: ConsentimientoLocalEntity)

    /** Si el alumno [alumnoId] ya aceptó en este dispositivo. Emite de nuevo ante cualquier cambio. */
    @Query("SELECT EXISTS(SELECT 1 FROM consentimiento_local WHERE alumnoId = :alumnoId)")
    fun observarAceptado(alumnoId: String): Flow<Boolean>
}
