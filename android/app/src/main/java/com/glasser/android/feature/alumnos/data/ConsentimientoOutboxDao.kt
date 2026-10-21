package com.glasser.android.feature.alumnos.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface ConsentimientoOutboxDao {

    @Insert
    suspend fun insertar(fila: ConsentimientoOutboxEntity)

    @Query("DELETE FROM consentimiento_outbox WHERE id = :id")
    suspend fun borrarPorId(id: String)
}
