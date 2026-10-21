package com.glasser.android.feature.alumnos.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Alumno tal como se guarda en Room. Es la copia local que lee la UI (CLAUDE.md, regla 1): la red
 * nunca la expone directo, siempre pasa por acá. Es una representación distinta del DTO de red y del
 * modelo de dominio; los mappers están en [AlumnoMappers].
 *
 * [coachId] se guarda para que cada coach vea solo sus alumnos en local (RNF-11): aunque el backend
 * ya aísla por el JWT, si en el dispositivo entra otra cuenta de coach los datos no se mezclan.
 * Las fechas se guardan como epoch millis (UTC), que es con lo que trabaja Room sin un converter.
 */
@Entity(
    tableName = "alumno",
    indices = [Index("coachId")],
)
data class AlumnoEntity(
    @PrimaryKey val id: String,
    val coachId: String,
    val nombre: String,
    val email: String,
    val estado: String,
    val restriccionesSalud: String?,
    @ColumnInfo(name = "consentimientoEn") val consentimientoEnMillis: Long?,
    @ColumnInfo(name = "creadoEn") val creadoEnMillis: Long,
)
