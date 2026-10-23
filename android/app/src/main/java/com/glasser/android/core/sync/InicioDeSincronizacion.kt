package com.glasser.android.core.sync

import com.glasser.android.core.common.AlcanceDeApp
import com.glasser.android.core.datastore.SesionActual
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Disparador "al abrir la app" (arquitectura §3). Lo llama `MainActivity` cuando el usuario abre la
 * app, no `Application`: WorkManager también levanta el proceso para correr un reintento, y
 * reemplazar ahí el trabajo pendiente reiniciaría su backoff (D-53). Con sesión de alumno programa el
 * envío y el trabajo periódico; con sesión de coach o sin sesión no hace nada.
 */
class InicioDeSincronizacion @Inject constructor(
    private val sesion: SesionActual,
    private val programador: ProgramadorSync,
    @AlcanceDeApp private val alcance: CoroutineScope,
) {

    fun alAbrirLaApp() {
        alcance.launch {
            if (sesion.alumnoId() != null) programador.programar()
        }
    }
}
