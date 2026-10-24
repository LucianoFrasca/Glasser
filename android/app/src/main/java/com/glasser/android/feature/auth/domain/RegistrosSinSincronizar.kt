package com.glasser.android.feature.auth.domain

/**
 * Registros del alumno de la sesión actual que todavía no llegaron al servidor. Sirve para el
 * indicador de sincronización y para avisar antes de cerrar sesión (D-57).
 *
 * @property pendientes se van a enviar solos cuando haya red y sesión.
 * @property conError el servidor los rechazó: no se reenvían solos.
 */
data class RegistrosSinSincronizar(
    val pendientes: Int,
    val conError: Int,
) {
    val total: Int
        get() = pendientes + conError

    companion object {
        val NINGUNO = RegistrosSinSincronizar(pendientes = 0, conError = 0)
    }
}
