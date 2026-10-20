package com.glasser.android.core.network.auth

import com.glasser.android.core.datastore.SesionGuardada
import com.glasser.android.core.datastore.SessionDataStore
import com.glasser.android.core.network.auth.dto.RefreshRequestDto
import java.io.IOException
import java.security.GeneralSecurityException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import retrofit2.HttpException

/**
 * Decide con qué token reintentar una request que recibió 401 y, si hace falta, renueva la sesión.
 *
 * El refresh del backend es rotativo y detecta reuso (D-18): si dos refresh salieran con el mismo
 * token, el segundo revocaría todas las sesiones del usuario. Por eso un [Mutex] serializa las
 * renovaciones, y quien entra después de una renovación exitosa no vuelve a renovar: reintenta con
 * el token que dejó esa renovación. Es `@Singleton` para que el mutex sea uno solo.
 */
@Singleton
class RenovadorDeSesion @Inject constructor(
    private val authApi: AuthApi,
    private val sesionLocal: SessionDataStore,
) {

    private val mutex = Mutex()

    /**
     * Última rotación hecha acá: access token reemplazado -> access token nuevo. Solo se reintenta
     * con el token actual si viene de rotar el rechazado; si no, puede ser la sesión de otro
     * usuario que entró después de un logout, y la request no tiene que salir con su token.
     */
    private var ultimaRotacion: Pair<String, String>? = null

    /**
     * @param tokenRechazado access token con el que se mandó la request que recibió 401.
     * @return el access token con el que reintentar, o `null` si no hay que reintentar: no hay
     *   sesión, la sesión cambió, el backend la rechazó (y se borró) o el refresh no se pudo completar.
     */
    suspend fun tokenParaReintentar(tokenRechazado: String?): String? = mutex.withLock {
        val actual = sesionLocal.leer() ?: return@withLock null
        if (actual.accessToken != tokenRechazado) {
            val yaRenovadaPorOtra = ultimaRotacion == (tokenRechazado to actual.accessToken)
            return@withLock if (yaRenovadaPorOtra) actual.accessToken else null
        }
        renovar(actual)
    }

    private suspend fun renovar(actual: SesionGuardada): String? {
        val respuesta = try {
            authApi.refresh(RefreshRequestDto(actual.refreshToken))
        } catch (e: HttpException) {
            if (e.code() == 400 || e.code() == 401) {
                // 401 SESION_INVALIDA (vencido, revocado o reutilizado): la sesión no se puede
                // recuperar. Se borra y la UI, que observa la sesión, vuelve a Login.
                sesionLocal.reemplazarSiVigente(actual.refreshToken, nueva = null)
            }
            // Cualquier otro código (5xx, 429) no cierra la sesión: se reintenta en la próxima request.
            return null
        } catch (_: IOException) {
            // Sin red no se cierra la sesión: la app es offline first.
            return null
        } catch (_: SerializationException) {
            return null
        }
        val nueva = respuesta.toSesionGuardada()
        val guardada = try {
            sesionLocal.reemplazarSiVigente(actual.refreshToken, nueva)
        } catch (_: GeneralSecurityException) {
            return null
        } catch (_: IOException) {
            return null
        }
        // Si no se guardó es porque hubo un logout mientras tanto: no se reintenta.
        if (!guardada) return null
        ultimaRotacion = actual.accessToken to nueva.accessToken
        return nueva.accessToken
    }
}
