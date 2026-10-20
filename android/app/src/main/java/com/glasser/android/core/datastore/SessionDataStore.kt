package com.glasser.android.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.util.Base64
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Sesión persistida en Preferences DataStore, cifrada en reposo.
 *
 * Cómo se cifra: DataStore no cifra, así que la sesión entera (tokens + usuario) se serializa a
 * JSON, se cifra con AES-256-GCM usando una clave no exportable del Android Keystore
 * ([CifradorAesGcm] + [ClaveKeystore]) y se guarda como un único valor en base64. El nombre de la
 * preferencia va como dato asociado, así el texto cifrado no sirve en otra clave. Si el valor no
 * se puede descifrar (clave perdida, dato alterado) se trata como "sin sesión". Ver D-21.
 *
 * Todas las escrituras que dependen del valor actual se hacen dentro de un único `edit`, que
 * DataStore ejecuta de forma atómica.
 */
class SessionDataStore(
    private val dataStore: DataStore<Preferences>,
    private val cifrador: CifradorAesGcm,
    private val io: CoroutineDispatcher,
) {

    // Un error de disco al leer se trata como "sin sesión" en vez de cerrar la app en cada arranque.
    private val datos: Flow<Preferences> = dataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    /** Sesión actual, o `null` si no hay. Emite de nuevo cada vez que cambia. */
    val sesion: Flow<SesionGuardada?> = datos
        .map(::leerDe)
        .distinctUntilChanged()
        .flowOn(io)

    /** Lectura puntual y consistente: refleja toda escritura que ya haya terminado. */
    suspend fun leer(): SesionGuardada? = withContext(io) { leerDe(datos.first()) }

    /** @throws GeneralSecurityException si el Keystore no pudo cifrar; IOException si falló el disco. */
    suspend fun guardar(sesion: SesionGuardada) {
        withContext(io) {
            val cifrada = cifrar(sesion)
            dataStore.edit { it[CLAVE] = cifrada }
        }
    }

    /**
     * Reemplaza la sesión (o la borra si [nueva] es `null`) solo si la guardada todavía tiene
     * [refreshTokenAnterior]. Evita que un refresh que termina tarde pise un logout o un login
     * posterior.
     *
     * @return `true` si hizo el cambio.
     */
    suspend fun reemplazarSiVigente(refreshTokenAnterior: String, nueva: SesionGuardada?): Boolean =
        withContext(io) {
            val cifrada = nueva?.let(::cifrar)
            var reemplazada = false
            dataStore.edit { prefs ->
                if (leerDe(prefs)?.refreshToken == refreshTokenAnterior) {
                    if (cifrada == null) prefs.remove(CLAVE) else prefs[CLAVE] = cifrada
                    reemplazada = true
                }
            }
            reemplazada
        }

    /**
     * Actualiza los datos del usuario y conserva los tokens, solo si la sesión guardada es de ese
     * mismo usuario: una respuesta que llega tarde no pisa la sesión de otro que entró después.
     *
     * @return `true` si hizo el cambio.
     */
    suspend fun actualizarUsuario(usuario: UsuarioGuardado): Boolean = withContext(io) {
        var actualizada = false
        dataStore.edit { prefs ->
            val actual = leerDe(prefs) ?: return@edit
            if (actual.usuario.id != usuario.id) return@edit
            prefs[CLAVE] = cifrar(actual.copy(usuario = usuario))
            actualizada = true
        }
        actualizada
    }

    suspend fun borrar() {
        withContext(io) {
            dataStore.edit { it.remove(CLAVE) }
        }
    }

    private fun cifrar(sesion: SesionGuardada): String {
        val json = JSON.encodeToString(SesionGuardada.serializer(), sesion).encodeToByteArray()
        val cifrado = try {
            cifrador.cifrar(json, DATOS_ASOCIADOS)
        } catch (e: ProviderException) {
            // Algunos Keystore de fabricante fallan con una RuntimeException: se unifica el tipo.
            throw GeneralSecurityException(e)
        }
        return Base64.getEncoder().encodeToString(cifrado)
    }

    private fun leerDe(prefs: Preferences): SesionGuardada? {
        val guardada = prefs[CLAVE] ?: return null
        return try {
            val json = cifrador.descifrar(Base64.getDecoder().decode(guardada), DATOS_ASOCIADOS)
            JSON.decodeFromString(SesionGuardada.serializer(), json.decodeToString())
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: ProviderException) {
            null
        } catch (_: IllegalArgumentException) {
            // Base64 inválido o JSON que no corresponde a una sesión (SerializationException
            // hereda de IllegalArgumentException).
            null
        }
    }

    private companion object {
        const val NOMBRE_CLAVE = "sesion"
        val CLAVE = stringPreferencesKey(NOMBRE_CLAVE)
        val DATOS_ASOCIADOS = NOMBRE_CLAVE.encodeToByteArray()
        val JSON = Json { ignoreUnknownKeys = true }
    }
}
