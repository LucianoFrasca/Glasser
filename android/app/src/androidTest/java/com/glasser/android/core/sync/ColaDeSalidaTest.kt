package com.glasser.android.core.sync

import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.database.GlasserDatabase
import com.glasser.android.core.datastore.CifradorAesGcm
import com.glasser.android.feature.alumnos.data.ConsentimientoLocalEntity
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.time.Instant
import javax.crypto.KeyGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cifrado de la columna `payload` (D-74) contra una base Room real en memoria. Usa una clave AES común
 * y no la del Android Keystore, como los tests locales. Corre con emulador.
 */
@RunWith(AndroidJUnit4::class)
class ColaDeSalidaTest {

    private lateinit var db: GlasserDatabase
    private val clave = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val cifrador = CifradorDeCola(CifradorAesGcm { clave })

    private val alumno = "alumno-1"
    private val enClaro = """{"pesoKg":82.5,"repeticiones":8,"nota":"molestia en el hombro"}"""

    private fun fila() = OutboxEntity.nueva(
        alumnoId = alumno,
        tipoOperacion = "OPERACION_DE_PRUEBA",
        entidad = "PRUEBA",
        entidadId = "e-1",
        payload = enClaro,
        creadoEn = Instant.ofEpochMilli(1_000L),
    )

    @Before
    fun crear() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            GlasserDatabase::class.java,
        ).build()
    }

    @After
    fun cerrar() {
        db.close()
    }

    private fun payloadGuardado(): String =
        db.openHelper.readableDatabase.query("SELECT payload FROM outbox").use { cursor ->
            cursor.moveToFirst()
            cursor.getString(0)
        }

    @Test
    fun laColumnaGuardaElPayloadCifradoYLaFilaLeidaSeDescifra() = runTest {
        val cola = ColaDeSalida(db.outboxDao(), cifrador)

        db.withTransaction { cola.encolar(fila()) }

        val guardado = payloadGuardado()
        assertTrue(guardado.startsWith(CifradorDeCola.PREFIJO_V1))
        assertFalse(guardado.contains(enClaro))
        assertFalse(guardado.contains("hombro"))
        assertFalse(guardado.contains("82.5"))
        val leida = db.outboxDao().primeraPendiente(alumno)!!
        assertEquals(enClaro, cifrador.descifrar(leida))
    }

    @Test
    fun siElKeystoreNoPuedeCifrarSeRevierteTodaLaTransaccion() = runTest {
        val keystoreRoto = CifradorDeCola(CifradorAesGcm { throw ProviderException("keystore") })
        val cola = ColaDeSalida(db.outboxDao(), keystoreRoto)

        try {
            db.withTransaction {
                db.consentimientoLocalDao().insertarSiNoExiste(ConsentimientoLocalEntity(alumno, 1_000L))
                cola.encolar(fila())
            }
            fail("Se esperaba GeneralSecurityException")
        } catch (_: GeneralSecurityException) {
            // Esperado: nunca se guarda en claro.
        }

        assertNull(db.outboxDao().primeraPendiente(alumno))
        assertFalse(db.consentimientoLocalDao().observarAceptado(alumno).first())
    }
}
