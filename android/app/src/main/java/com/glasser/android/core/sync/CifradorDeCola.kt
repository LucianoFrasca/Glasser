package com.glasser.android.core.sync

import com.glasser.android.core.datastore.CifradorAesGcm
import java.security.GeneralSecurityException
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
 *   formato más adelante sin migrar las filas viejas.
 * - Una fila sin prefijo es texto plano legado: solo existe en builds de desarrollo anteriores a la
 *   10b (el consentimiento `{"acepto":true}` que pasó la migración 3→4), y se lee tal cual.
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
     * El payload en claro de [fila], o `null` si no se puede leer: otra clave, otro `id` o
     * `alumnoId`, dato alterado o base64 inválido. Nunca expone el motivo ni el valor.
     */
    fun descifrar(fila: OutboxEntity): String? {
        if (!fila.payload.startsWith(PREFIJO_V1)) return fila.payload
        return try {
            val cifrado = Base64.getDecoder().decode(fila.payload.substring(PREFIJO_V1.length))
            cifrador.descifrar(cifrado, datosAsociados(fila)).decodeToString()
        } catch (_: Exception) {
            // GeneralSecurityException, ProviderException del Keystore o IllegalArgumentException del
            // base64: para la cola todos significan lo mismo, la fila no se puede enviar.
            null
        }
    }

    private fun datosAsociados(fila: OutboxEntity): ByteArray =
        "${fila.id}$SEPARADOR${fila.alumnoId}".encodeToByteArray()

    companion object {
        /** Prefijo del formato actual. Una fila sin él es texto plano legado. */
        const val PREFIJO_V1 = "v1:"

        // Los dos son UUID, que no contienen `|`: la concatenación no es ambigua.
        private const val SEPARADOR = "|"
    }
}
