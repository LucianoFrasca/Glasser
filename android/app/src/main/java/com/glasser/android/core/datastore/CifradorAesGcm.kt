package com.glasser.android.core.datastore

import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Cifra con AES-256-GCM (cifrado autenticado: detecta cualquier alteración del texto cifrado).
 *
 * La clave la da [obtenerClave]. En la app es una clave del Android Keystore ([ClaveKeystore]),
 * que no se puede exportar: las operaciones corren dentro del Keystore y el material de la clave
 * nunca pasa por la memoria de la app. En los tests es una clave AES común de la JVM.
 *
 * El IV lo genera el proveedor en cada cifrado (el Keystore no deja elegirlo) y se guarda
 * adelante del texto cifrado: `IV (12 bytes) || texto cifrado || tag (16 bytes)`.
 */
class CifradorAesGcm(obtenerClave: () -> SecretKey) {

    private val clave by lazy(obtenerClave)

    fun cifrar(textoPlano: ByteArray, datosAsociados: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMACION)
        cipher.init(Cipher.ENCRYPT_MODE, clave)
        cipher.updateAAD(datosAsociados)
        val iv = cipher.iv
        if (iv.size != LARGO_IV) throw GeneralSecurityException("IV inesperado")
        return iv + cipher.doFinal(textoPlano)
    }

    /** @throws GeneralSecurityException si el dato está alterado o se cifró con otra clave. */
    fun descifrar(cifrado: ByteArray, datosAsociados: ByteArray): ByteArray {
        if (cifrado.size < LARGO_IV + LARGO_TAG_BYTES) throw GeneralSecurityException("Dato cifrado incompleto")
        val cipher = Cipher.getInstance(TRANSFORMACION)
        cipher.init(Cipher.DECRYPT_MODE, clave, GCMParameterSpec(LARGO_TAG_BYTES * 8, cifrado, 0, LARGO_IV))
        cipher.updateAAD(datosAsociados)
        return cipher.doFinal(cifrado, LARGO_IV, cifrado.size - LARGO_IV)
    }

    private companion object {
        const val TRANSFORMACION = "AES/GCM/NoPadding"
        const val LARGO_IV = 12
        const val LARGO_TAG_BYTES = 16
    }
}
