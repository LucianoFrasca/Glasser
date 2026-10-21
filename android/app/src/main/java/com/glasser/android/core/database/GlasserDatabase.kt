package com.glasser.android.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.glasser.android.feature.alumnos.data.AlumnoDao
import com.glasser.android.feature.alumnos.data.AlumnoEntity
import com.glasser.android.feature.alumnos.data.ConsentimientoOutboxDao
import com.glasser.android.feature.alumnos.data.ConsentimientoOutboxEntity

/**
 * Base de datos local. Es la fuente única de verdad que lee la UI (CLAUDE.md, regla 1).
 *
 * Primera versión del esquema. Cuando cambie, se sube [version] y se agrega una `Migration`
 * explícita con su test: no se usa `fallbackToDestructiveMigration` porque borraría lo que el
 * alumno todavía no pudo sincronizar.
 */
@Database(
    entities = [
        AlumnoEntity::class,
        ConsentimientoOutboxEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class GlasserDatabase : RoomDatabase() {

    abstract fun alumnoDao(): AlumnoDao

    abstract fun consentimientoOutboxDao(): ConsentimientoOutboxDao

    companion object {
        const val NOMBRE = "glasser.db"
    }
}
