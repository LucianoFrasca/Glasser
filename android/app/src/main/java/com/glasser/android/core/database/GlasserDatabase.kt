package com.glasser.android.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.glasser.android.feature.alumnos.data.AlumnoDao
import com.glasser.android.feature.alumnos.data.AlumnoEntity
import com.glasser.android.feature.alumnos.data.ConsentimientoOutboxDao
import com.glasser.android.feature.alumnos.data.ConsentimientoOutboxEntity
import com.glasser.android.feature.rutinas.data.EjercicioDao
import com.glasser.android.feature.rutinas.data.EjercicioEntity
import com.glasser.android.feature.rutinas.data.GrupoMuscularEntity

/**
 * Base de datos local. Es la fuente única de verdad que lee la UI (CLAUDE.md, regla 1).
 *
 * Cada cambio de esquema sube [version] y agrega una `Migration` explícita en [Migraciones], con su
 * test: no se usa `fallbackToDestructiveMigration` porque borraría lo que el alumno todavía no pudo
 * sincronizar (D-27). Historial: v1 alumnos y outbox del consentimiento; v2 catálogo de ejercicios
 * (D-44).
 */
@Database(
    entities = [
        AlumnoEntity::class,
        ConsentimientoOutboxEntity::class,
        GrupoMuscularEntity::class,
        EjercicioEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class GlasserDatabase : RoomDatabase() {

    abstract fun alumnoDao(): AlumnoDao

    abstract fun consentimientoOutboxDao(): ConsentimientoOutboxDao

    abstract fun ejercicioDao(): EjercicioDao

    companion object {
        const val NOMBRE = "glasser.db"
    }
}
