package com.glasser.android.feature.auth.domain

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Le avisa a Login que el alumno acaba de eliminar su cuenta (RNF-29). Al eliminarla la sesión se cierra y la
 * navegación vuelve a Login limpiando la pila: la pantalla de Perfil y su ViewModel ya no existen cuando termina el
 * pedido, así que el aviso queda acá, que vive lo que la app, hasta que Login lo muestre una sola vez.
 */
@Singleton
class AvisoDeCuentaEliminada @Inject constructor() {

    private val pendientes = Channel<Unit>(Channel.CONFLATED)

    /** Un elemento por cada cuenta eliminada que Login todavía no mostró. */
    val avisos: Flow<Unit> = pendientes.receiveAsFlow()

    fun avisar() {
        pendientes.trySend(Unit)
    }
}
