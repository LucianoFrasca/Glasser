package com.glasser.android.feature.auth.domain

import kotlinx.coroutines.flow.Flow

/**
 * Si el celular tiene una red con internet que funciona. [hayConexion] es la consulta en el momento: se pide
 * al abrir el diálogo de cierre de sesión, para decidir si mostrar el párrafo "Estás sin conexión..." (D-64).
 * [observarConexion] es la señal en vivo, para lo que tiene que cambiar solo cuando la red cambia (D-186).
 */
interface Conectividad {
    fun hayConexion(): Boolean

    /**
     * Emite el estado actual al empezar a recolectar y después cada vez que cambia. Nunca repite el mismo valor
     * seguido. Registra el callback de red solo mientras se recolecta.
     */
    fun observarConexion(): Flow<Boolean>
}
