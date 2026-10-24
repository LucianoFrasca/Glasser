package com.glasser.android.testutil

import com.glasser.android.feature.auth.domain.RegistrosSinSincronizar
import com.glasser.android.feature.auth.domain.Sesion
import com.glasser.android.feature.auth.domain.SesionRepository
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.MutableStateFlow

/** [SesionRepository] en memoria. Cada test define qué responde `login`/`sincronizarUsuario`; si no lo define, falla. */
class FakeSesionRepository(
    sesionInicial: Sesion? = null,
) : SesionRepository {

    private val sesion = MutableStateFlow(sesionInicial)

    var alLogin: suspend (String, String) -> Result<Sesion> = { _, _ -> error("login no configurado") }
    var alSincronizar: suspend () -> Result<Sesion> = { error("sincronizarUsuario no configurado") }

    /** Credenciales recibidas en cada llamada a [login], en orden. */
    val loginsRecibidos = CopyOnWriteArrayList<Pair<String, String>>()

    var llamadasLogout = 0
        private set

    /** Último valor emitido por [sesionActual], para asserts directos sin suscribirse al `Flow`. */
    val sesionEnMemoria: Sesion?
        get() = sesion.value

    override fun sesionActual() = sesion

    override suspend fun login(email: String, password: String): Result<Sesion> {
        loginsRecibidos += email to password
        return alLogin(email, password).onSuccess { sesion.value = it }
    }

    override suspend fun sincronizarUsuario(): Result<Sesion> = alSincronizar()

    /** Se ejecuta en `logout` antes de borrar la sesión; un test lo usa para simular que falla. */
    var alLogout: suspend () -> Unit = {}

    override suspend fun logout() {
        llamadasLogout++
        alLogout()
        sesion.value = null
    }

    /** Lo que emite [registrosSinSincronizar]; el test lo cambia directo. */
    val registros = MutableStateFlow(RegistrosSinSincronizar.NINGUNO)

    override fun registrosSinSincronizar() = registros

    /** Simula que el `Flow` de sesión emite un nuevo valor (login desde otro lugar, logout, sesión vencida, etc). */
    fun emitirSesion(nueva: Sesion?) {
        sesion.value = nueva
    }
}
