package com.glasser.android.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.glasser.android.feature.alumnos.data.AlumnoDao
import com.glasser.android.feature.alumnos.data.AlumnoEntity
import com.glasser.android.feature.alumnos.data.ConsentimientoOutboxDao
import com.glasser.android.feature.alumnos.data.ConsentimientoOutboxEntity
import com.glasser.android.feature.rutinas.data.DiaRutinaVigenteEntity
import com.glasser.android.feature.rutinas.data.EjercicioDao
import com.glasser.android.feature.rutinas.data.EjercicioEntity
import com.glasser.android.feature.rutinas.data.EjercicioRutinaVigenteEntity
import com.glasser.android.feature.rutinas.data.GrupoMuscularEntity
import com.glasser.android.feature.rutinas.data.RutinaDao
import com.glasser.android.feature.rutinas.data.RutinaVigenteEntity

/**
 * Base de datos local. Es la fuente única de verdad que lee la UI (CLAUDE.md, regla 1).
 *
 * Cada cambio de esquema sube [version] y agrega una `Migration` explícita en [Migraciones], con su
 * test: no se usa `fallbackToDestructiveMigration` porque borraría lo que el alumno todavía no pudo
 * sincronizar (D-27). Historial: v1 alumnos y outbox del consentimiento; v2 catálogo de ejercicios
 * (D-46); v3 rutina vigente por alumno (D-47).
 */
@Database(
    entities = [
        AlumnoEntity::class,
        ConsentimientoOutboxEntity::class,
        GrupoMuscularEntity::class,
        EjercicioEntity::class,
        RutinaVigenteEntity::class,
        DiaRutinaVigenteEntity::class,
        EjercicioRutinaVigenteEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class GlasserDatabase : RoomDatabase() {

    abstract fun alumnoDao(): AlumnoDao

    abstract fun consentimientoOutboxDao(): ConsentimientoOutboxDao

    abstract fun ejercicioDao(): EjercicioDao

    abstract fun rutinaDao(): RutinaDao

    companion object {
        const val NOMBRE = "glasser.db"
    }
}
