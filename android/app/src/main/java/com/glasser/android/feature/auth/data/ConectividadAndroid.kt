package com.glasser.android.feature.auth.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.glasser.android.feature.auth.domain.Conectividad
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Consulta la red activa con [ConnectivityManager] (D-64) y la sigue en vivo (D-186). Cuenta como conexión una
 * red con `INTERNET` y `VALIDATED`: Android ya comprobó que llega a internet, así que un Wi-Fi sin salida o
 * con portal cautivo cuenta como sin conexión. Necesita `ACCESS_NETWORK_STATE`.
 */
class ConectividadAndroid @Inject constructor(
    @ApplicationContext private val contexto: Context,
) : Conectividad {

    override fun hayConexion(): Boolean {
        val manager = contexto.getSystemService(ConnectivityManager::class.java) ?: return false
        return manager.getNetworkCapabilities(manager.activeNetwork).sirveParaInternet()
    }

    override fun observarConexion(): Flow<Boolean> = callbackFlow {
        val manager = contexto.getSystemService(ConnectivityManager::class.java)
        if (manager == null) {
            trySend(false)
            awaitClose()
            return@callbackFlow
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            // Una red nueva llega primero sin validar: lo que manda es lo que Android dice de sus capacidades.
            override fun onCapabilitiesChanged(network: Network, capacidades: NetworkCapabilities) {
                trySend(capacidades.sirveParaInternet())
            }

            // Solo se llama cuando no queda ninguna red por defecto: un cambio de Wi-Fi a datos no pasa por acá.
            override fun onLost(network: Network) {
                trySend(false)
            }
        }
        // Sin red por defecto el callback no dice nada al registrarse: el estado inicial se manda antes.
        trySend(hayConexion())
        manager.registerDefaultNetworkCallback(callback)
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }.distinctUntilChanged()

    private fun NetworkCapabilities?.sirveParaInternet(): Boolean =
        this != null &&
            hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
