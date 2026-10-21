package com.glasser.android.core.datastore

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Clave AES-256 de la sesión, guardada en el Android Keystore. Se crea la primera vez que se
 * pide y después se reutiliza. No se puede exportar ni se copia en un backup: si se pierde
 * (reinstalación, restauración en otro equipo), la sesión guardada deja de poder leerse y la
 * app la trata como "sin sesión".
 */
object ClaveKeystore {

    private const val PROVEEDOR = "AndroidKeyStore"
    private const val ALIAS = "glasser_sesion"

    @Synchronized
    fun obtenerOCrear(): SecretKey {
        val keyStore = KeyStore.getInstance(PROVEEDOR).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }

        val spec = KeyGenParameterSpec.Builder(
            ALIAS,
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
