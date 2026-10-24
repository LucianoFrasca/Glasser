package com.glasser.android

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.glasser.android.feature.auth.data.LimpiezaAlCerrarSesion
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Inicializa WorkManager a demanda con la fábrica de Hilt, así los workers reciben sus dependencias
 * por inyección. El inicializador por defecto está desactivado en el manifiesto (D-54).
 *
 * También arranca la limpieza que corre cada vez que la app queda sin sesión (D-65): vive lo que el
 * proceso, porque una sesión se puede cerrar sin ninguna pantalla abierta (un refresh rechazado
 * durante la sincronización).
 */
@HiltAndroidApp
class GlasserApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var limpiezaAlCerrarSesion: LimpiezaAlCerrarSesion

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        limpiezaAlCerrarSesion.observar()
    }
}
