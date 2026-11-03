package com.glasser.android.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.glasser.android.core.sync.OutboxDao
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.feature.alumnos.data.AlumnoDao
import com.glasser.android.feature.alumnos.data.AlumnoEntity
import com.glasser.android.feature.alumnos.data.ConsentimientoLocalDao
import com.glasser.android.feature.alumnos.data.ConsentimientoLocalEntity
import com.glasser.android.feature.entrenamiento.data.CopiaDiaConverter
import com.glasser.android.feature.entrenamiento.data.DescansoDao
import com.glasser.android.feature.entrenamiento.data.DescansoEntity
import com.glasser.android.feature.entrenamiento.data.EjercicioDeSesionEntity
import com.glasser.android.feature.entrenamiento.data.EntrenamientoDao
import com.glasser.android.feature.entrenamiento.data.EntrenamientoEntity
import com.glasser.android.feature.entrenamiento.data.SerieEntity
import com.glasser.android.feature.engagement.data.AlertaAlumnoEntity
import com.glasser.android.feature.engagement.data.AlertasDescargadasEntity
import com.glasser.android.feature.engagement.data.RachaAlumnoEntity
import com.glasser.android.feature.engagement.data.RachaDao
import com.glasser.android.feature.engagement.data.ResumenSemanalDao
import com.glasser.android.feature.engagement.data.ResumenSemanalEntity
import com.glasser.android.feature.engagement.data.TableroAlertaEntity
import com.glasser.android.feature.engagement.data.TableroAlumnoEntity
import com.glasser.android.feature.engagement.data.TableroCoachEntity
import com.glasser.android.feature.engagement.data.TableroDao
import com.glasser.android.feature.nutricion.data.AlimentoConsumidoEntity
import com.glasser.android.feature.nutricion.data.AlimentoDao
import com.glasser.android.feature.nutricion.data.AlimentoEntity
import com.glasser.android.feature.nutricion.data.AlimentoPlanificadoEntity
import com.glasser.android.feature.nutricion.data.ComidaPlanificadaEntity
import com.glasser.android.feature.nutricion.data.CopiaComidaConverter
import com.glasser.android.feature.nutricion.data.DiaPlanEntity
import com.glasser.android.feature.nutricion.data.PlanAlimentacionDao
import com.glasser.android.feature.nutricion.data.PlanAlimentacionEntity
import com.glasser.android.feature.nutricion.data.PorcionAlimentoEntity
import com.glasser.android.feature.nutricion.data.RegistroComidaDao
import com.glasser.android.feature.nutricion.data.RegistroComidaEntity
import com.glasser.android.feature.progreso.data.FotoProgresoDao
import com.glasser.android.feature.progreso.data.FotoProgresoEntity
import com.glasser.android.feature.progreso.data.RegistroPesoDao
import com.glasser.android.feature.progreso.data.RegistroPesoEntity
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
 * (D-46); v3 rutina vigente por alumno (D-47); v4 cola de salida genérica `outbox`, que reemplaza a la
 * del consentimiento (D-55, D-56), rutina vigente también para el propio alumno (D-58) y marca local
 * del consentimiento aceptado (D-63); v5 sesiones y series del entrenamiento (D-76) y retención de
 * filas de la cola para deshacer, con `outbox.elegibleDesde` (D-77); v6 descanso en curso entre series
 * (D-83); v7 reemplazos y extras de cada sesión (D-96); v8 nutrición del alumno: plan de alimentación vigente
 * (D-102), alimentos y porciones guardados (D-104) y registro de comidas (D-103); v9 macros de la porción en
 * cada alimento planificado (D-106, D-124); v10 peso corporal y fotos de progreso (D-128); v11 caché del engagement: racha, tablero, alertas y
 * resúmenes semanales (D-165).
 */
@Database(
    entities = [
        AlumnoEntity::class,
        OutboxEntity::class,
        ConsentimientoLocalEntity::class,
        GrupoMuscularEntity::class,
        EjercicioEntity::class,
        RutinaVigenteEntity::class,
        DiaRutinaVigenteEntity::class,
        EjercicioRutinaVigenteEntity::class,
        EntrenamientoEntity::class,
        SerieEntity::class,
        DescansoEntity::class,
        EjercicioDeSesionEntity::class,
        PlanAlimentacionEntity::class,
        DiaPlanEntity::class,
        ComidaPlanificadaEntity::class,
        AlimentoPlanificadoEntity::class,
        AlimentoEntity::class,
        PorcionAlimentoEntity::class,
        RegistroComidaEntity::class,
        AlimentoConsumidoEntity::class,
        RegistroPesoEntity::class,
        FotoProgresoEntity::class,
        RachaAlumnoEntity::class,
        TableroCoachEntity::class,
        TableroAlumnoEntity::class,
        TableroAlertaEntity::class,
        AlertasDescargadasEntity::class,
        AlertaAlumnoEntity::class,
        ResumenSemanalEntity::class,
    ],
    version = 11,
    exportSchema = true,
)
@TypeConverters(CopiaDiaConverter::class, CopiaComidaConverter::class)
abstract class GlasserDatabase : RoomDatabase() {

    abstract fun alumnoDao(): AlumnoDao

    abstract fun outboxDao(): OutboxDao

    abstract fun consentimientoLocalDao(): ConsentimientoLocalDao

    abstract fun ejercicioDao(): EjercicioDao

    abstract fun rutinaDao(): RutinaDao

    abstract fun entrenamientoDao(): EntrenamientoDao

    abstract fun descansoDao(): DescansoDao

    abstract fun planAlimentacionDao(): PlanAlimentacionDao

    abstract fun alimentoDao(): AlimentoDao

    abstract fun registroComidaDao(): RegistroComidaDao

    abstract fun registroPesoDao(): RegistroPesoDao

    abstract fun fotoProgresoDao(): FotoProgresoDao

    abstract fun rachaDao(): RachaDao

    abstract fun tableroDao(): TableroDao

    abstract fun resumenSemanalDao(): ResumenSemanalDao

    companion object {
        const val NOMBRE = "glasser.db"
    }
}
