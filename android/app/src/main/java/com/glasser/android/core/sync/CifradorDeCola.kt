package com.glasser.android.core.sync

import android.security.keystore.KeyPermanentlyInvalidatedException
import com.glasser.android.core.datastore.CifradorAesGcm
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.KeyStoreException
import java.security.ProviderException
import java.util.Base64

/**
 * Cifra la columna `payload` de la cola de salida (D-74). Los payloads pueden llevar datos de
 * entrenamiento o de salud y quedan en el dispositivo incluso después del logout (D-57).
 *
 * - AES-256-GCM con una clave propia del Android Keystore ([com.glasser.android.core.datastore.ClaveKeystore.ALIAS_COLA]).
 * - Datos asociados: `id` y `alumnoId` de la fila. Un payload cifrado copiado a otra fila (o a la de
 *   otro alumno) no se descifra.
 * - Se guarda como `v1:` + base64 de `IV || texto cifrado || tag`. El prefijo permite cambiar el
 *   formato más adelante sin migrar las filas viejas. Una fila sin prefijo no se lee: si se aceptara
 *   texto plano, quien pueda escribir la base podría inyectar operaciones que se envían con el token
 *   del alumno (D-80).
 */
class CifradorDeCola(private val cifrador: CifradorAesGcm) {

    /**
     * La misma fila con el payload cifrado.
     *
     * @throws GeneralSecurityException si el Keystore no pudo cifrar. Nunca se guarda en claro.
     */
    fun cifrar(fila: OutboxEntity): OutboxEntity {
        val cifrado = try {
            cifrador.cifrar(fila.payload.encodeToByteArray(), datosAsociados(fila))
        } catch (e: ProviderException) {
            // Algunos Keystore de fabricante fallan con una RuntimeException: se unifica el tipo.
            throw GeneralSecurityException(e)
        }
        return fila.copy(payload = PREFIJO_V1 + Base64.getEncoder().encodeToString(cifrado))
    }

    /**
     * El payload en claro de [fila], o `null` si no se puede leer **nunca**: sin prefijo de formato, otra
     * clave, otro `id` o `alumnoId`, dato alterado o base64 inválido. Nunca expone el motivo ni el valor.
     *
     * @throws ClaveDeColaNoDisponible si el Keystore falló de forma que puede ser pasajera: la fila
     *   puede ser perfectamente legible más tarde, así que no se la debe descartar (D-80).
     */
    fun descifrar(fila: OutboxEntity): String? {
        if (!fila.payload.startsWith(PREFIJO_V1)) return null
        return try {
            val cifrado = Base64.getDecoder().decode(fila.payload.substring(PREFIJO_V1.length))
            cifrador.descifrar(cifrado, datosAsociados(fila)).decodeToString()
        } catch (_: KeyPermanentlyInvalidatedException) {
            null // La clave se invalidó para siempre: lo cifrado con ella no se recupera.
        } catch (e: InvalidKeyException) {
            throw ClaveDeColaNoDisponible(e)
        } catch (e: KeyStoreException) {
            throw ClaveDeColaNoDisponible(e)
        } catch (e: ProviderException) {
            throw ClaveDeColaNoDisponible(e)
        } catch (_: GeneralSecurityException) {
            null // Etiqueta GCM inválida (dato alterado, otra clave u otros datos asociados) o dato incompleto.
        } catch (_: IllegalArgumentException) {
            null // Base64 inválido.
        }
    }

    private fun datosAsociados(fila: OutboxEntity): ByteArray =
        "${fila.id}$SEPARADOR${fila.alumnoId}".encodeToByteArray()

    companion object {
        /** Prefijo del formato actual. */
        const val PREFIJO_V1 = "v1:"

        // Los dos son UUID, que no contienen `|`: la concatenación no es ambigua.
        private const val SEPARADOR = "|"
    }
}

/**
 * El Keystore no pudo usar la clave de la cola ahora. No dice nada sobre el contenido de la fila: la
 * cola espera y reintenta sin descartarla (D-80).
 */
class ClaveDeColaNoDisponible(causa: Throwable) : Exception(causa)
