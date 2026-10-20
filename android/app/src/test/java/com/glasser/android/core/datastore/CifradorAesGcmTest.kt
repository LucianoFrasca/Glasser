package com.glasser.android.core.datastore

import com.glasser.android.testutil.claveDePrueba
import java.security.GeneralSecurityException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class CifradorAesGcmTest {

    private val clave = claveDePrueba()
    private val cifrador = CifradorAesGcm { clave }
    private val texto = "token-secreto".encodeToByteArray()
    private val datosAsociados = "sesion".encodeToByteArray()

    @Test
    fun `descifra lo que cifro`() {
        val cifrado = cifrador.cifrar(texto, datosAsociados)

        assertArrayEquals(texto, cifrador.descifrar(cifrado, datosAsociados))
    }

    @Test
    fun `el mismo texto da un cifrado distinto cada vez porque el IV es aleatorio`() {
        val primero = cifrador.cifrar(texto, datosAsociados)
        val segundo = cifrador.cifrar(texto, datosAsociados)

        assertFalse(primero.contentEquals(segundo))
    }

    @Test
    fun `rechaza un cifrado alterado`() {
        val cifrado = cifrador.cifrar(texto, datosAsociados)
        cifrado[cifrado.size - 1] = (cifrado.last() + 1).toByte()

        assertThrows(GeneralSecurityException::class.java) { cifrador.descifrar(cifrado, datosAsociados) }
    }

    @Test
    fun `rechaza un cifrado con otros datos asociados`() {
        val cifrado = cifrador.cifrar(texto, datosAsociados)

        assertThrows(GeneralSecurityException::class.java) {
            cifrador.descifrar(cifrado, "otra-clave".encodeToByteArray())
        }
    }

    @Test
    fun `rechaza un cifrado hecho con otra clave`() {
        val cifrado = CifradorAesGcm { claveDePrueba() }.cifrar(texto, datosAsociados)

        assertThrows(GeneralSecurityException::class.java) { cifrador.descifrar(cifrado, datosAsociados) }
    }

    @Test
    fun `rechaza un cifrado incompleto`() {
        assertThrows(GeneralSecurityException::class.java) { cifrador.descifrar(ByteArray(10), datosAsociados) }
    }
}
