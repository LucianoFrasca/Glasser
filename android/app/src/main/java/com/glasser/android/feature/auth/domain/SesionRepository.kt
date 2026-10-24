package com.glasser.android.feature.auth.domain

import kotlinx.coroutines.flow.Flow

/** Sesión del usuario. Los fallos de las funciones `suspend` son siempre un [ErrorDeSesion]. */
interface SesionRepository {

    /**
     * Sesión actual, o `null` si no hay. Es la fuente de verdad para navegar: cuando la sesión se
     * cierra (logout, o el backend rechazó el refresh) emite `null` y la UI vuelve a Login.
     */
    fun sesionActual(): Flow<Sesion?>

    /** Inicia sesión y la persiste. Fallos: [ErrorDeSesion.CredencialesInvalidas], [ErrorDeSesion.SinConexion], [ErrorDeSesion.Inesperado]. */
    suspend fun login(email: String, password: String): Result<Sesion>

    /**
     * Trae del servidor los datos del usuario y actualiza la sesión guardada. Si el access token
     * venció, lo renueva sola; si el backend rechaza la renovación, la sesión se cierra.
     * Fallos: [ErrorDeSesion.SesionVencida], [ErrorDeSesion.SinConexion], [ErrorDeSesion.Inesperado].
     */
    suspend fun sincronizarUsuario(): Result<Sesion>

    /**
     * Cierra la sesión: cancela las requests autenticadas en curso y la sincronización programada,
     * borra la sesión y los datos locales de usuario, y pide al backend que revoque el refresh token.
     * El borrado local no depende de la red. Los registros que el alumno todavía no sincronizó **no**
     * se borran: se envían cuando ese mismo alumno vuelva a iniciar sesión (D-57). Para avisarle antes
     * de salir, ver [registrosSinSincronizar].
     */
    suspend fun logout()

    /**
     * Registros del alumno de la sesión actual que todavía no llegaron al servidor, desde Room. Emite
     * [RegistrosSinSincronizar.NINGUNO] si no hay sesión o si es de coach, y de nuevo ante cada cambio
     * de la cola de salida o de la sesión.
     */
    fun registrosSinSincronizar(): Flow<RegistrosSinSincronizar>
}
