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

    /**
     * v3 -> v4:
     * 1. Crea la cola de salida genérica `outbox` (D-55) y le pasa las filas de `consentimiento_outbox`
     *    como `CONSENTIMIENTO_ACEPTADO` pendientes, en orden de creación, con el cuerpo del request como
     *    payload (D-56). Después borra la tabla vieja. No se pierde ninguna fila.
     * 2. Crea `consentimiento_local` (D-63) y la llena con una fila por alumno de `consentimiento_outbox`,
     *    con su primer `creadoEn`: ese alumno ya aceptó en este dispositivo y no tiene que volver a ver
     *    el consentimiento. Va antes de borrar la tabla vieja.
     * 3. `rutina_vigente.coachId` pasa a admitir `null` (rutina que trajo el propio alumno, D-58).
     *    SQLite no cambia un `NOT NULL` con `ALTER TABLE`: se recrea la tabla y se copian las filas. Las
     *    claves foráneas no se aplican durante la migración (Room las activa al abrir la base) y las
     *    tablas hijas siguen apuntando a `rutina_vigente` por nombre; al terminar, Room verifica que
     *    ninguna quedó rota.
     * Los textos de tipo, entidad y estado van literales: una migración publicada no puede cambiar si
     * después cambia una constante del código.
     */
    val DE_3_A_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `outbox` (`seq` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`id` TEXT NOT NULL, `alumnoId` TEXT NOT NULL, `tipoOperacion` TEXT NOT NULL, " +
                    "`entidad` TEXT NOT NULL, `entidadId` TEXT NOT NULL, `payload` TEXT NOT NULL, " +
                    "`creadoEn` INTEGER NOT NULL, `intentos` INTEGER NOT NULL, `ultimoError` TEXT, " +
                    "`estado` TEXT NOT NULL)",
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_outbox_id` ON `outbox` (`id`)")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_outbox_alumnoId_estado` ON `outbox` (`alumnoId`, `estado`)",
            )
            db.execSQL(
                "INSERT INTO `outbox` (`id`, `alumnoId`, `tipoOperacion`, `entidad`, `entidadId`, `payload`, " +
                    "`creadoEn`, `intentos`, `ultimoError`, `estado`) " +
                    "SELECT `id`, `alumnoId`, 'CONSENTIMIENTO_ACEPTADO', 'ALUMNO', `alumnoId`, " +
                    "'{\"acepto\":true}', `creadoEn`, 0, NULL, 'PENDIENTE' " +
                    "FROM `consentimiento_outbox` ORDER BY `creadoEn`, `id`",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `consentimiento_local` (`alumnoId` TEXT NOT NULL, " +
                    "`aceptadoEn` INTEGER NOT NULL, PRIMARY KEY(`alumnoId`))",
            )
            db.execSQL(
                "INSERT INTO `consentimiento_local` (`alumnoId`, `aceptadoEn`) " +
                    "SELECT `alumnoId`, MIN(`creadoEn`) FROM `consentimiento_outbox` GROUP BY `alumnoId`",
            )
            db.execSQL("DROP TABLE `consentimiento_outbox`")

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `_nueva_rutina_vigente` (`alumnoId` TEXT NOT NULL, `coachId` TEXT, " +
                    "`version` INTEGER NOT NULL, `fechaInicioMillis` INTEGER NOT NULL, PRIMARY KEY(`alumnoId`))",
            )
            db.execSQL(
                "INSERT INTO `_nueva_rutina_vigente` (`alumnoId`, `coachId`, `version`, `fechaInicioMillis`) " +
                    "SELECT `alumnoId`, `coachId`, `version`, `fechaInicioMillis` FROM `rutina_vigente`",
            )
            db.execSQL("DROP TABLE `rutina_vigente`")
            db.execSQL("ALTER TABLE `_nueva_rutina_vigente` RENAME TO `rutina_vigente`")
        }
    }

    /**
     * v4 -> v5:
     * 1. `outbox.elegibleDesde` (D-77), nullable y sin default: `NULL` significa "elegible ya", así que
     *    las filas existentes (pendientes, en error y cifradas, D-74) quedan como estaban. Se agrega con
     *    `ALTER TABLE`, sin recrear la tabla, para no tocar `seq` ni el orden de la cola.
     * 2. Índice por `outbox.entidadId`, que usan el estado de envío por serie y la limpieza del logout.
     * 3. Tablas `entrenamiento` y `serie` (D-76), vacías. `serie` referencia a `entrenamiento` sin
     *    cascada, como el resto de la base.
     */
    val DE_4_A_5: Migration = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `outbox` ADD COLUMN `elegibleDesde` INTEGER")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_outbox_entidadId` ON `outbox` (`entidadId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `entrenamiento` (`id` TEXT NOT NULL, `alumnoId` TEXT NOT NULL, " +
                    "`diaRutinaId` TEXT NOT NULL, `versionRutina` INTEGER NOT NULL, `diaOrden` INTEGER NOT NULL, " +
                    "`diaNombre` TEXT NOT NULL, `copiaDia` TEXT NOT NULL, `estado` TEXT NOT NULL, " +
                    "`iniciadoEn` INTEGER NOT NULL, `finalizadoEn` INTEGER, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_entrenamiento_alumnoId_estado` " +
                    "ON `entrenamiento` (`alumnoId`, `estado`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `serie` (`id` TEXT NOT NULL, `entrenamientoId` TEXT NOT NULL, " +
                    "`alumnoId` TEXT NOT NULL, `ejercicioId` TEXT NOT NULL, `ejercicioRutinaId` TEXT, " +
                    "`orden` INTEGER NOT NULL, `pesoCentesimasKg` INTEGER NOT NULL, `repeticiones` INTEGER NOT NULL, " +
                    "`rir` INTEGER, `realizadaEn` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`entrenamientoId`) REFERENCES `entrenamiento`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE NO ACTION )",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_serie_entrenamientoId_orden` " +
                    "ON `serie` (`entrenamientoId`, `orden`)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_serie_alumnoId` ON `serie` (`alumnoId`)")
        }
    }

    /**
     * v5 -> v6: tabla `descanso` (D-83), vacía. Solo agrega la tabla y no toca datos. Referencia a
     * `entrenamiento` sin cascada, como `serie`.
     */
    val DE_5_A_6: Migration = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `descanso` (`entrenamientoId` TEXT NOT NULL, `alumnoId` TEXT NOT NULL, " +
                    "`serieId` TEXT NOT NULL, `finEn` INTEGER NOT NULL, `totalSegundos` INTEGER NOT NULL, " +
                    "`avisado` INTEGER NOT NULL, PRIMARY KEY(`entrenamientoId`), " +
                    "FOREIGN KEY(`entrenamientoId`) REFERENCES `entrenamiento`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE NO ACTION )",
            )
        }
    }

    /**
     * v6 -> v7: tabla `ejercicio_de_sesion` (D-96), vacía, con los reemplazos y extras que el alumno hace en una
     * sesión. Solo agrega la tabla y su índice; no toca datos. Referencia a `entrenamiento` sin cascada, como
     * `serie`.
     */
    val DE_6_A_7: Migration = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `ejercicio_de_sesion` (`id` TEXT NOT NULL, `entrenamientoId` TEXT NOT NULL, " +
                    "`alumnoId` TEXT NOT NULL, `ejercicioId` TEXT NOT NULL, `nombre` TEXT NOT NULL, " +
                    "`grupoMuscular` TEXT NOT NULL, `ejercicioRutinaId` TEXT, `orden` INTEGER NOT NULL, " +
                    "`seriesObjetivo` INTEGER, `descansoSegundos` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`entrenamientoId`) REFERENCES `entrenamiento`(`id`) " +
                    "ON UPDATE NO ACTION ON DELETE NO ACTION )",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_ejercicio_de_sesion_entrenamientoId_ejercicioRutinaId` " +
                    "ON `ejercicio_de_sesion` (`entrenamientoId`, `ejercicioRutinaId`)",
            )
        }
    }

    /**
     * v7 -> v8: nutrición del alumno, con tablas vacías. Solo agrega tablas e índices; no toca datos.
     * 1. Copia del plan de alimentación vigente (D-102): `plan_alimentacion` → `dia_plan` →
     *    `comida_planificada` → `alimento_planificado`.
     * 2. Alimentos y porciones guardados, con el alumno en la clave (D-104): `alimento` y `porcion_alimento`.
     * 3. Registro de comidas (D-103): `registro_comida`, única por alumno, comida y fecha, y
     *    `alimento_consumido`.
     * Todas las claves foráneas son sin cascada, como el resto de la base.
     */
    val DE_7_A_8: Migration = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `plan_alimentacion` (`alumnoId` TEXT NOT NULL, `versionId` TEXT NOT NULL, " +
                    "`numero` INTEGER NOT NULL, `fechaInicioMillis` INTEGER NOT NULL, PRIMARY KEY(`alumnoId`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `dia_plan` (`id` TEXT NOT NULL, `alumnoId` TEXT NOT NULL, " +
                    "`diaSemana` TEXT NOT NULL, `kcalCentesimas` INTEGER NOT NULL, `proteinasCentesimas` INTEGER NOT NULL, " +
                    "`carbohidratosCentesimas` INTEGER NOT NULL, `grasasCentesimas` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`alumnoId`) REFERENCES `plan_alimentacion`(`alumnoId`) " +
                    "ON UPDATE NO ACTION ON DELETE NO ACTION )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_dia_plan_alumnoId` ON `dia_plan` (`alumnoId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `comida_planificada` (`id` TEXT NOT NULL, `diaId` TEXT NOT NULL, " +
                    "`alumnoId` TEXT NOT NULL, `nombre` TEXT NOT NULL, `orden` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`diaId`) REFERENCES `dia_plan`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_comida_planificada_diaId` ON `comida_planificada` (`diaId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_comida_planificada_alumnoId` ON `comida_planificada` (`alumnoId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `alimento_planificado` (`id` TEXT NOT NULL, `comidaId` TEXT NOT NULL, " +
                    "`alumnoId` TEXT NOT NULL, `orden` INTEGER NOT NULL, `alimentoId` TEXT NOT NULL, `nombre` TEXT NOT NULL, " +
                    "`marca` TEXT, `porcionId` TEXT NOT NULL, `porcionDescripcion` TEXT NOT NULL, " +
                    "`porcionGramosCentesimas` INTEGER NOT NULL, `cantidadCentesimas` INTEGER NOT NULL, " +
                    "`kcalCentesimas` INTEGER NOT NULL, `proteinasCentesimas` INTEGER NOT NULL, " +
                    "`carbohidratosCentesimas` INTEGER NOT NULL, `grasasCentesimas` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`comidaId`) REFERENCES `comida_planificada`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_alimento_planificado_comidaId` ON `alimento_planificado` (`comidaId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_alimento_planificado_alumnoId` ON `alimento_planificado` (`alumnoId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `alimento` (`alumnoId` TEXT NOT NULL, `id` TEXT NOT NULL, `nombre` TEXT NOT NULL, " +
                    "`marca` TEXT, `nombreBusqueda` TEXT NOT NULL, `codigoBarras` TEXT, `fuente` TEXT NOT NULL, " +
                    "PRIMARY KEY(`alumnoId`, `id`))",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_alimento_alumnoId_codigoBarras` ON `alimento` (`alumnoId`, `codigoBarras`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `porcion_alimento` (`alumnoId` TEXT NOT NULL, `id` TEXT NOT NULL, " +
                    "`alimentoId` TEXT NOT NULL, `orden` INTEGER NOT NULL, `descripcion` TEXT NOT NULL, " +
                    "`gramosCentesimas` INTEGER NOT NULL, `kcalCentesimas` INTEGER NOT NULL, " +
                    "`proteinasCentesimas` INTEGER NOT NULL, `carbohidratosCentesimas` INTEGER NOT NULL, " +
                    "`grasasCentesimas` INTEGER NOT NULL, `base` INTEGER NOT NULL, PRIMARY KEY(`alumnoId`, `id`), " +
                    "FOREIGN KEY(`alumnoId`, `alimentoId`) REFERENCES `alimento`(`alumnoId`, `id`) " +
                    "ON UPDATE NO ACTION ON DELETE NO ACTION )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_porcion_alimento_alumnoId_alimentoId` " +
                    "ON `porcion_alimento` (`alumnoId`, `alimentoId`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `registro_comida` (`id` TEXT NOT NULL, `alumnoId` TEXT NOT NULL, " +
                    "`comidaPlanificadaId` TEXT NOT NULL, `versionId` TEXT NOT NULL, `fecha` TEXT NOT NULL, " +
                    "`modalidad` TEXT NOT NULL, `descripcion` TEXT, `copiaComida` TEXT NOT NULL, " +
                    "`creadoEnMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_registro_comida_alumnoId_comidaPlanificadaId_fecha` " +
                    "ON `registro_comida` (`alumnoId`, `comidaPlanificadaId`, `fecha`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_registro_comida_alumnoId_fecha` ON `registro_comida` (`alumnoId`, `fecha`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `alimento_consumido` (`registroId` TEXT NOT NULL, `orden` INTEGER NOT NULL, " +
                    "`alumnoId` TEXT NOT NULL, `alimentoId` TEXT NOT NULL, `porcionId` TEXT NOT NULL, " +
                    "`cantidadCentesimas` INTEGER NOT NULL, PRIMARY KEY(`registroId`, `orden`), " +
                    "FOREIGN KEY(`registroId`) REFERENCES `registro_comida`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_alimento_consumido_registroId` ON `alimento_consumido` (`registroId`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_alimento_consumido_alumnoId` ON `alimento_consumido` (`alumnoId`)",
            )
        }
    }

    /**
     * v8 -> v9: macros de una porción entera en cada alimento planificado (D-106, D-124). Cuatro columnas
     * nullable con `ALTER TABLE`, sin recrear la tabla: las filas existentes quedan con `NULL` hasta la
     * próxima descarga del plan, que reemplaza la copia entera.
     */
    val DE_8_A_9: Migration = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `alimento_planificado` ADD COLUMN `porcionKcalCentesimas` INTEGER")
            db.execSQL("ALTER TABLE `alimento_planificado` ADD COLUMN `porcionProteinasCentesimas` INTEGER")
            db.execSQL("ALTER TABLE `alimento_planificado` ADD COLUMN `porcionCarbohidratosCentesimas` INTEGER")
            db.execSQL("ALTER TABLE `alimento_planificado` ADD COLUMN `porcionGrasasCentesimas` INTEGER")
        }
    }

    /**
     * v9 -> v10: progreso del alumno (D-128), con tablas vacías. Solo agrega tablas e índices; no toca datos.
     * `registro_peso` es única por alumno y fecha, como el `UNIQUE` del backend (D-114); `foto_progreso` no
     * guarda la ruta del archivo, solo su tamaño si está en el celular. Ninguna guarda el estado de envío: sale
     * de la cola.
     */
    val DE_9_A_10: Migration = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `registro_peso` (`id` TEXT NOT NULL, `alumnoId` TEXT NOT NULL, " +
                    "`fecha` TEXT NOT NULL, `decimasKg` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_registro_peso_alumnoId_fecha` ON `registro_peso` (`alumnoId`, `fecha`)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `foto_progreso` (`id` TEXT NOT NULL, `alumnoId` TEXT NOT NULL, " +
                    "`fecha` TEXT NOT NULL, `creadoEnMillis` INTEGER NOT NULL, `bytesLocal` INTEGER, PRIMARY KEY(`id`))",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_foto_progreso_alumnoId_fecha` ON `foto_progreso` (`alumnoId`, `fecha`)",
            )
        }
    }

    /**
     * v10 -> v11: caché del engagement (D-165), con tablas vacías. Solo agrega tablas e índices; no toca datos.
     * Cada tabla lleva el alumnoId o el coachId en la clave y guarda los decimales en centésimas. Ninguna tiene
     * filas en la cola: el logout las borra enteras (D-168).
     */
    val DE_10_A_11: Migration = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `racha_alumno` (`alumnoId` TEXT NOT NULL, `rachaActual` INTEGER NOT NULL, " +
                    "`rachaMaxima` INTEGER NOT NULL, `ultimaActividad` TEXT, `enRiesgoHoy` INTEGER NOT NULL, " +
                    "`diasActivosEstaSemana` INTEGER NOT NULL, `actualizadaEnMillis` INTEGER NOT NULL, PRIMARY KEY(`alumnoId`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `tablero_coach` (`coachId` TEXT NOT NULL, `actualizadoEnMillis` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`coachId`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `tablero_alumno` (`coachId` TEXT NOT NULL, `alumnoId` TEXT NOT NULL, " +
                    "`orden` INTEGER NOT NULL, `nombre` TEXT NOT NULL, `entrenamientosSemana` INTEGER NOT NULL, " +
                    "`adherenciaCentesimas` INTEGER, `rachaActual` INTEGER NOT NULL, `ultimaActividad` TEXT, " +
                    "`inactivo` INTEGER NOT NULL, PRIMARY KEY(`coachId`, `alumnoId`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `tablero_alerta` (`coachId` TEXT NOT NULL, `id` TEXT NOT NULL, " +
                    "`alumnoId` TEXT NOT NULL, `orden` INTEGER NOT NULL, `tipo` TEXT NOT NULL, `estado` TEXT NOT NULL, " +
                    "`semanaInicio` TEXT NOT NULL, `creadaEnMillis` INTEGER NOT NULL, `vistaEnMillis` INTEGER, " +
                    "`valor` INTEGER, PRIMARY KEY(`coachId`, `id`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_tablero_alerta_alumnoId` ON `tablero_alerta` (`alumnoId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `alertas_descargadas` (`coachId` TEXT NOT NULL, `alumnoId` TEXT NOT NULL, " +
                    "`actualizadoEnMillis` INTEGER NOT NULL, PRIMARY KEY(`coachId`, `alumnoId`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `alerta_alumno` (`coachId` TEXT NOT NULL, `id` TEXT NOT NULL, " +
                    "`alumnoId` TEXT NOT NULL, `orden` INTEGER NOT NULL, `tipo` TEXT NOT NULL, `estado` TEXT NOT NULL, " +
                    "`semanaInicio` TEXT NOT NULL, `creadaEnMillis` INTEGER NOT NULL, `vistaEnMillis` INTEGER, " +
                    "`valor` INTEGER, PRIMARY KEY(`coachId`, `id`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_alerta_alumno_alumnoId` ON `alerta_alumno` (`alumnoId`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `resumen_semanal` (`alumnoId` TEXT NOT NULL, `semanaInicio` TEXT NOT NULL, " +
                    "`semanaFin` TEXT NOT NULL, `entrenamientos` INTEGER NOT NULL, `series` INTEGER NOT NULL, " +
                    "`volumenCentesimasKg` INTEGER NOT NULL, `comidasRegistradas` INTEGER NOT NULL, " +
                    "`comidasAsignadas` INTEGER NOT NULL, `adherenciaCentesimas` INTEGER, `rachaAlCierre` INTEGER NOT NULL, " +
                    "`variacionPesoCentesimasKg` INTEGER, `calculadoEnMillis` INTEGER NOT NULL, " +
                    "`actualizadoEnMillis` INTEGER NOT NULL, PRIMARY KEY(`alumnoId`, `semanaInicio`))",
            )
        }
    }

    /** Todas las migraciones, en orden, para registrarlas en el builder de la base. */
    val TODAS: Array<Migration> =
        arrayOf(DE_1_A_2, DE_2_A_3, DE_3_A_4, DE_4_A_5, DE_5_A_6, DE_6_A_7, DE_7_A_8, DE_8_A_9, DE_9_A_10, DE_10_A_11)
}
