package com.glasser.android.core.sync

import com.glasser.android.core.datastore.CifradorAesGcm
import com.glasser.android.testutil.FakeOutboxDao
import com.glasser.android.testutil.ID_ALUMNO
import com.glasser.android.testutil.ID_OTRO_ALUMNO
import com.glasser.android.testutil.cifradorDeColaDePrueba
import com.glasser.android.testutil.claveDePrueba
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.KeyStoreException
import java.security.ProviderException
import java.time.Instant
import java.util.Base64
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CifradorDeColaTest {

    private val clave = claveDePrueba()
    private val cifrador = cifradorDeColaDePrueba(clave)
    private val enClaro = """{"pesoKg":82.5,"repeticiones":8}"""

    private fun fila(payload: String = enClaro, alumnoId: String = ID_ALUMNO) = OutboxEntity.nueva(
        alumnoId = alumnoId,
        tipoOperacion = "OPERACION_DE_PRUEBA",
        entidad = "PRUEBA",
        entidadId = "e-1",
        payload = payload,
        creadoEn = Instant.EPOCH,
    )

    @Test
    fun `cifra con el prefijo de version y sin el texto plano, y descifra lo mismo`() {
        val original = fila()

        val cifrada = cifrador.cifrar(original)

        assertTrue(cifrada.payload.startsWith(CifradorDeCola.PREFIJO_V1))
        assertFalse(cifrada.payload.contains("pesoKg"))
        assertFalse(cifrada.payload.contains("82.5"))
        // El resto de la fila no cambia.
        assertEquals(original.copy(payload = cifrada.payload), cifrada)
        assertEquals(enClaro, cifrador.descifrar(cifrada))
    }

    @Test
    fun `el mismo payload cifrado dos veces da textos distintos`() {
        val original = fila()

        assertNotEquals(cifrador.cifrar(original).payload, cifrador.cifrar(original).payload)
    }

    @Test
    fun `el payload cifrado copiado a una fila con otro id no se descifra`() {
        val cifrada = cifrador.cifrar(fila())
        val otraFila = fila().copy(payload = cifrada.payload)

        assertNotEquals(cifrada.id, otraFila.id)
        assertNull(cifrador.descifrar(otraFila))
    }

    @Test
    fun `el payload cifrado copiado a una fila de otro alumno no se descifra`() {
        val cifrada = cifrador.cifrar(fila())

        assertNull(cifrador.descifrar(cifrada.copy(alumnoId = ID_OTRO_ALUMNO)))
    }

    @Test
    fun `con otra clave, base64 roto o dato alterado no se descifra`() {
        val cifrada = cifrador.cifrar(fila())
        val bytes = Base64.getDecoder().decode(cifrada.payload.removePrefix(CifradorDeCola.PREFIJO_V1))
        bytes[20] = (bytes[20].toInt() xor 1).toByte() // un bit del texto cifrado, después del IV
        val alterado = CifradorDeCola.PREFIJO_V1 + Base64.getEncoder().encodeToString(bytes)

        assertNull(cifradorDeColaDePrueba(claveDePrueba()).descifrar(cifrada))
        assertNull(cifrador.descifrar(cifrada.copy(payload = "${CifradorDeCola.PREFIJO_V1}no es base64!")))
        assertNull(cifrador.descifrar(cifrada.copy(payload = CifradorDeCola.PREFIJO_V1)))
        assertNull(cifrador.descifrar(cifrada.copy(payload = alterado)))
    }

    @Test
    fun `una fila sin prefijo no se lee, ni siquiera como texto plano`() {
        val sinCifrar = fila(payload = """{"acepto":true}""")

        assertNull(cifrador.descifrar(sinCifrar))
    }

    @Test
    fun `una falla pasajera del Keystore al descifrar lanza ClaveDeColaNoDisponible en vez de descartar la fila`() {
        val cifrada = cifrador.cifrar(fila())
        val fallas = listOf(
            ProviderException("keystore"),
            KeyStoreException("keystore"),
            InvalidKeyException("clave"),
        )

        for (falla in fallas) {
            val keystoreRoto = CifradorDeCola(CifradorAesGcm { throw falla })

            assertThrows(falla.toString(), ClaveDeColaNoDisponible::class.java) { keystoreRoto.descifrar(cifrada) }
        }
    }

    @Test
    fun `si el Keystore falla al cifrar lanza GeneralSecurityException y no devuelve nada en claro`() {
        val keystoreRoto = CifradorDeCola(CifradorAesGcm { throw ProviderException("keystore") })

        assertThrows(GeneralSecurityException::class.java) { keystoreRoto.cifrar(fila()) }
    }

    @Test
    fun `ColaDeSalida escribe la fila con el payload cifrado`() = runTest {
        val dao = FakeOutboxDao()
        val original = fila()

        ColaDeSalida(dao, cifrador).encolar(original)

        val guardada = dao.filas().single()
        assertEquals(original.id, guardada.id)
        assertTrue(guardada.payload.startsWith(CifradorDeCola.PREFIJO_V1))
        assertEquals(enClaro, cifrador.descifrar(guardada))
    }

    @Test
    fun `ColaDeSalida no escribe nada si el Keystore no puede cifrar`() = runTest {
        val dao = FakeOutboxDao()
        val cola = ColaDeSalida(dao, CifradorDeCola(CifradorAesGcm { throw ProviderException("keystore") }))

        val error = runCatching { cola.encolar(fila()) }.exceptionOrNull()

        assertTrue(error is GeneralSecurityException)
        assertTrue(dao.filas().isEmpty())
    }
}
