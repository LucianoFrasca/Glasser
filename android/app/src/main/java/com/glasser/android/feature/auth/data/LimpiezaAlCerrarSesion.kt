package com.glasser.android.feature.auth.data

import com.glasser.android.core.common.AlcanceDeApp
import com.glasser.android.core.database.DatosLocalesDeUsuario
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.SessionDataStore
import com.glasser.android.core.sync.ProgramadorSync
import com.glasser.android.feature.entrenamiento.data.AlarmaDeDescanso
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Lo que pasa en el dispositivo cuando una sesión termina, la cierre quien la cierre (D-65): el logout
 * explícito o el refresh que el backend rechaza, que borra la sesión sin pasar por el logout. Cancela
 * la sincronización programada y el aviso del descanso, y borra los datos de usuario de Room,
 * conservando la cola de salida y la marca del consentimiento (D-57).
 *
 * El logout la llama directamente, para que los datos ya no estén cuando termina; [observar] cubre
 * los demás cierres. Que corra dos veces para el mismo cierre no hace daño: la segunda no encuentra
 * nada que borrar ni que cancelar.
 */
class LimpiezaAlCerrarSesion @Inject constructor(
    private val sesionLocal: SessionDataStore,
    private val transaccion: TransactionRunner,
    private val datosLocales: DatosLocalesDeUsuario,
    private val programador: ProgramadorSync,
    private val alarmaDeDescanso: AlarmaDeDescanso,
    @AlcanceDeApp private val alcance: CoroutineScope,
) {

    /**
     * Limpia cada vez que la app queda sin sesión, también al arrancar sin sesión: así se completa una
     * limpieza que un cierre del proceso dejó a medias. Se llama una vez, al crear la aplicación.
     */
    fun observar(): Job = alcance.launch {
        sesionLocal.sesion
            .map { it == null }
            .distinctUntilChanged()
            .filter { sinSesion -> sinSesion }
            .collect {
                // Si mientras tanto entró otra cuenta, su sincronización no se toca.
                if (sesionLocal.leer() == null) programador.cancelar()
                borrarDatosSiNoHaySesion()
            }
    }

    /**
     * Borra los datos de usuario solo si sigue sin haber sesión. La verificación va dentro de la
     * transacción: una limpieza que llega tarde, cuando otra cuenta ya inició sesión y bajó sus datos,
     * no los borra. El login borra antes de guardar la sesión nueva, así que nunca quedan los del anterior.
     * Si borró, cancela también el aviso del descanso y su notificación (D-83): el descanso ya no existe.
     */
    suspend fun borrarDatosSiNoHaySesion() {
        val borro = transaccion {
            val sinSesion = sesionLocal.leer() == null
            if (sinSesion) datosLocales.borrar()
            sinSesion
        }
        if (borro) alarmaDeDescanso.cancelar()
    }
}
