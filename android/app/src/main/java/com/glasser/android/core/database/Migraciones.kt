package com.glasser.android.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migraciones explícitas de [GlasserDatabase] (D-27). El SQL de cada una es el mismo que Room
 * exporta en `app/schemas/.../<versión>.json`, y el test de migraciones lo valida contra ese
 * esquema. Una migración publicada no se edita: un cambio nuevo es una migración nueva.
 */
object Migraciones {

    /** v1 -> v2: catálogo de ejercicios en local (D-46). Solo agrega tablas; no toca datos. */
    val DE_1_A_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `grupo_muscular` (`id` TEXT NOT NULL, `nombre` TEXT NOT NULL, " +
                    "PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `ejercicio` (`id` TEXT NOT NULL, `nombre` TEXT NOT NULL, " +
                    "`nombreBusqueda` TEXT NOT NULL, `grupoMuscularId` TEXT NOT NULL, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`grupoMuscularId`) REFERENCES `grupo_muscular`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE NO ACTION )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ejercicio_grupoMuscularId` ON `ejercicio` (`grupoMuscularId`)",
            )
        }
    }

    /**
     * v2 -> v3: rutina vigente por alumno (D-47). Solo agrega tablas; no toca datos. Ninguna tabla
     * nueva referencia a `ejercicio`, así el reemplazo completo del catálogo (D-46) sigue funcionando.
     */
    val DE_2_A_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `rutina_vigente` (`alumnoId` TEXT NOT NULL, `coachId` TEXT NOT NULL, " +
                    "`version` INTEGER NOT NULL, `fechaInicioMillis` INTEGER NOT NULL, PRIMARY KEY(`alumnoId`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `dia_rutina_vigente` (`id` TEXT NOT NULL, `alumnoId` TEXT NOT NULL, " +
                    "`orden` INTEGER NOT NULL, `nombre` TEXT NOT NULL, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`alumnoId`) REFERENCES `rutina_vigente`(`alumnoId`) " +
                    "ON UPDATE NO ACTION ON DELETE NO ACTION )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_dia_rutina_vigente_alumnoId` ON `dia_rutina_vigente` (`alumnoId`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `ejercicio_rutina_vigente` (`id` TEXT NOT NULL, `diaId` TEXT NOT NULL, " +
                    "`alumnoId` TEXT NOT NULL, `orden` INTEGER NOT NULL, `ejercicioId` TEXT NOT NULL, " +
                    "`nombre` TEXT NOT NULL, `grupoMuscular` TEXT NOT NULL, `series` INTEGER NOT NULL, " +
                    "`repeticionesMin` INTEGER NOT NULL, `repeticionesMax` INTEGER NOT NULL, " +
                    "`descansoSegundos` INTEGER NOT NULL, `cargaSugeridaKg` REAL, `pideRir` INTEGER NOT NULL, " +
                    "`nota` TEXT, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`diaId`) REFERENCES `dia_rutina_vigente`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE NO ACTION )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ejercicio_rutina_vigente_diaId` ON `ejercicio_rutina_vigente` (`diaId`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ejercicio_rutina_vigente_alumnoId` " +
                    "ON `ejercicio_rutina_vigente` (`alumnoId`)",
            )
        }
    }

    /** Todas las migraciones, en orden, para registrarlas en el builder de la base. */
    val TODAS: Array<Migration> = arrayOf(DE_1_A_2, DE_2_A_3)
}
