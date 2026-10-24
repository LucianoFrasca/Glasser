package com.glasser.android.core.datastore

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.glasser.android.core.common.IoDispatcher
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {

    /** El DataStore de la sesión queda encapsulado acá: nadie más lo recibe por inyección. */
    @Provides
    @Singleton
    fun sessionDataStore(
        @ApplicationContext context: Context,
        @IoDispatcher io: CoroutineDispatcher,
    ): SessionDataStore = SessionDataStore(
        dataStore = PreferenceDataStoreFactory.create(
            // Un archivo corrupto se reemplaza por uno vacío: equivale a "sin sesión", no a un crash.
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            scope = CoroutineScope(io + SupervisorJob()),
            produceFile = { context.preferencesDataStoreFile("sesion") },
        ),
        cifrador = CifradorAesGcm { ClaveKeystore.obtenerOCrear(ClaveKeystore.ALIAS_SESION) },
        io = io,
    )
}

@Module
@InstallIn(SingletonComponent::class)
abstract class SesionActualModule {

    @Binds
    abstract fun sesionActual(impl: SesionActualDataStore): SesionActual
}
