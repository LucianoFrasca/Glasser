package com.glasser.android.feature.engagement.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.glasser.android.BuildConfig
import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.network.ClienteAutenticado
import com.glasser.android.core.sync.AlVaciarLaCola
import com.glasser.android.feature.engagement.domain.EngagementAlumnoRepository
import com.glasser.android.feature.engagement.domain.EngagementCoachRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create

@Module
@InstallIn(SingletonComponent::class)
abstract class EngagementDataModule {

    @Binds
    @Singleton
    abstract fun engagementAlumnoRepository(impl: EngagementAlumnoRepositoryImpl): EngagementAlumnoRepository

    @Binds
    @Singleton
    abstract fun engagementCoachRepository(impl: EngagementCoachRepositoryImpl): EngagementCoachRepository

    @Binds
    @IntoSet
    abstract fun refrescarRachaAlVaciarLaCola(impl: RefrescarRachaAlVaciarLaCola): AlVaciarLaCola

    companion object {

        @Provides
        @Singleton
        fun engagementApi(@ClienteAutenticado cliente: OkHttpClient, json: Json): EngagementApi = Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(cliente)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create()

        /** Un archivo propio, separado del de la sesión, que queda encapsulado en [ZonasInformadas] (D-169). */
        @Provides
        @Singleton
        fun zonasInformadas(
            @ApplicationContext contexto: Context,
            @IoDispatcher io: CoroutineDispatcher,
        ): ZonasInformadas = ZonasInformadasDataStore(
            PreferenceDataStoreFactory.create(
                // Un archivo corrupto se reemplaza por uno vacío: lo peor es informar la zona otra vez.
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                scope = CoroutineScope(io + SupervisorJob()),
                produceFile = { contexto.preferencesDataStoreFile(ARCHIVO_ZONAS) },
            ),
        )

        @Provides
        fun zonaDelDispositivo(): ZonaDelDispositivo = ZonaDelDispositivo { TimeZone.getDefault().id }

        private const val ARCHIVO_ZONAS = "engagement"
    }
}

/** Vuelve a pedir la racha cuando la cola se vacía: lo que se acaba de enviar puede haberla movido (D-170). */
class RefrescarRachaAlVaciarLaCola @Inject constructor(
    private val repositorio: EngagementAlumnoRepository,
) : AlVaciarLaCola {

    override suspend fun colaVacia() {
        // Sin sesión de alumno o sin red devuelve un fallo y no toca nada: se reintenta al abrir Hoy.
        repositorio.refrescarRacha()
    }
}
