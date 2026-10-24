package com.glasser.android.feature.auth.domain

/**
 * Si el celular tiene ahora una red con internet que funciona. Es una consulta en el momento, no una
 * señal en vivo: se pide al abrir el diálogo de cierre de sesión, para decidir si mostrar el párrafo
 * "Estás sin conexión..." (D-64).
 */
interface Conectividad {
    fun hayConexion(): Boolean
}
