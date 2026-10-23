package com.glasser.android.core.database

import android.content.Context
import androidx.room.Room
import com.glasser.android.feature.alumnos.data.AlumnoDao
import com.glasser.android.feature.alumnos.data.ConsentimientoOutboxDao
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
        fun consentimientoOutboxDao(db: GlasserDatabase): ConsentimientoOutboxDao = db.consentimientoOutboxDao()

        @Provides
        fun ejercicioDao(db: GlasserDatabase): EjercicioDao = db.ejercicioDao()

        @Provides
        fun rutinaDao(db: GlasserDatabase): RutinaDao = db.rutinaDao()
    }
}
