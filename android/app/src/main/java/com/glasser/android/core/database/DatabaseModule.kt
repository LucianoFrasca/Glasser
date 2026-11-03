package com.glasser.android.core.database

import android.content.Context
import androidx.room.Room
import com.glasser.android.core.sync.OutboxDao
import com.glasser.android.feature.alumnos.data.AlumnoDao
import com.glasser.android.feature.alumnos.data.ConsentimientoLocalDao
import com.glasser.android.feature.entrenamiento.data.DescansoDao
import com.glasser.android.feature.entrenamiento.data.EntrenamientoDao
import com.glasser.android.feature.engagement.data.RachaDao
import com.glasser.android.feature.engagement.data.ResumenSemanalDao
import com.glasser.android.feature.engagement.data.TableroDao
import com.glasser.android.feature.nutricion.data.AlimentoDao
import com.glasser.android.feature.nutricion.data.PlanAlimentacionDao
import com.glasser.android.feature.nutricion.data.RegistroComidaDao
import com.glasser.android.feature.progreso.data.FotoProgresoDao
import com.glasser.android.feature.progreso.data.RegistroPesoDao
import com.glasser.android.feature.rutinas.data.EjercicioDao
import com.glasser.android.feature.rutinas.data.RutinaDao
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DatabaseModule {

    @Binds
    abstract fun transactionRunner(impl: RoomTransactionRunner): TransactionRunner

    @Binds
    abstract fun datosLocalesDeUsuario(impl: DatosLocalesDeUsuarioRoom): DatosLocalesDeUsuario

    companion object {

        @Provides
        @Singleton
        fun glasserDatabase(@ApplicationContext context: Context): GlasserDatabase =
            Room.databaseBuilder(context, GlasserDatabase::class.java, GlasserDatabase.NOMBRE)
                .addMigrations(*Migraciones.TODAS)
                .build()

        @Provides
        fun alumnoDao(db: GlasserDatabase): AlumnoDao = db.alumnoDao()

        @Provides
        fun outboxDao(db: GlasserDatabase): OutboxDao = db.outboxDao()

        @Provides
        fun consentimientoLocalDao(db: GlasserDatabase): ConsentimientoLocalDao = db.consentimientoLocalDao()

        @Provides
        fun ejercicioDao(db: GlasserDatabase): EjercicioDao = db.ejercicioDao()

        @Provides
        fun rutinaDao(db: GlasserDatabase): RutinaDao = db.rutinaDao()

        @Provides
        fun entrenamientoDao(db: GlasserDatabase): EntrenamientoDao = db.entrenamientoDao()

        @Provides
        fun descansoDao(db: GlasserDatabase): DescansoDao = db.descansoDao()

        @Provides
        fun planAlimentacionDao(db: GlasserDatabase): PlanAlimentacionDao = db.planAlimentacionDao()

        @Provides
        fun alimentoDao(db: GlasserDatabase): AlimentoDao = db.alimentoDao()

        @Provides
        fun registroComidaDao(db: GlasserDatabase): RegistroComidaDao = db.registroComidaDao()

        @Provides
        fun registroPesoDao(db: GlasserDatabase): RegistroPesoDao = db.registroPesoDao()

        @Provides
        fun fotoProgresoDao(db: GlasserDatabase): FotoProgresoDao = db.fotoProgresoDao()

        @Provides
        fun rachaDao(db: GlasserDatabase): RachaDao = db.rachaDao()

        @Provides
        fun tableroDao(db: GlasserDatabase): TableroDao = db.tableroDao()

        @Provides
        fun resumenSemanalDao(db: GlasserDatabase): ResumenSemanalDao = db.resumenSemanalDao()
    }
}
