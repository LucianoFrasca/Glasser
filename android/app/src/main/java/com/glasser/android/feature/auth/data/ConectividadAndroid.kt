package com.glasser.android.feature.auth.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.glasser.android.feature.auth.domain.Conectividad
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Consulta la red activa con [ConnectivityManager] (D-62). Cuenta como conexión una red con
 * `INTERNET` y `VALIDATED`: Android ya comprobó que llega a internet, así que un Wi-Fi sin salida o
 * con portal cautivo cuenta como sin conexión. Necesita `ACCESS_NETWORK_STATE`.
 */
class ConectividadAndroid @Inject constructor(
    @ApplicationContext private val contexto: Context,
) : Conectividad {

    override fun hayConexion(): Boolean {
        val manager = contexto.getSystemService(ConnectivityManager::class.java) ?: return false
        val capacidades = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return capacidades.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capacidades.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
