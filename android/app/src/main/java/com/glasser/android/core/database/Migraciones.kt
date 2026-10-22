package com.glasser.android.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migraciones explícitas de [GlasserDatabase] (D-27). El SQL de cada una es el mismo que Room
 * exporta en `app/schemas/.../<versión>.json`, y el test de migraciones lo valida contra ese
 * esquema. Una migración publicada no se edita: un cambio nuevo es una migración nueva.
 */
object Migraciones {

    /** v1 -> v2: catálogo de ejercicios en local (D-44). Solo agrega tablas; no toca datos. */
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

    /** Todas las migraciones, en orden, para registrarlas en el builder de la base. */
    val TODAS: Array<Migration> = arrayOf(DE_1_A_2)
}
