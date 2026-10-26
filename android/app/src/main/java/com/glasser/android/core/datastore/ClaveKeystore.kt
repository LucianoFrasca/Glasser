package com.glasser.android.core.datastore

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.IOException
import java.security.KeyStore
import java.security.KeyStoreException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Claves AES-256 guardadas en el Android Keystore, una por alias. Cada una se crea la primera vez que
 * se pide y después se reutiliza. No se pueden exportar ni se copian en un backup: si se pierden
 * (reinstalación, restauración en otro equipo), lo cifrado con ellas deja de poder leerse.
 *
 * Cada uso tiene su propio alias, así una clave nunca cifra dos clases de datos:
 * - [ALIAS_SESION]: la sesión en DataStore (D-21). Si no se puede leer, la app la trata como "sin sesión".
 * - [ALIAS_COLA]: el `payload` de la cola de salida (D-74). Si no se puede leer, la fila pasa a ERROR.
 */
object ClaveKeystore {

    const val ALIAS_SESION = "glasser_sesion"
    const val ALIAS_COLA = "glasser_outbox"

    private const val PROVEEDOR = "AndroidKeyStore"

    @Synchronized
    fun obtenerOCrear(alias: String): SecretKey {
        val keyStore = KeyStore.getInstance(PROVEEDOR)
        try {
            keyStore.load(null)
        } catch (e: IOException) {
            // `load` declara IOException, que ningún llamador atrapa: se unifica con el resto de las fallas del Keystore.
            throw KeyStoreException(e)
        }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }

        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVEEDOR)
            .apply { init(spec) }
            .generateKey()
    }
}
