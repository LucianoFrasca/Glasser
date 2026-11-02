package com.glasser.android.feature.progreso.data

import java.io.ByteArrayInputStream
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Los archivos de las fotos (D-130, D-134): nombre por UUID, escritura atómica, tope y barrido. */
class AlmacenDeFotosTest {

    @get:Rule
    val carpeta = TemporaryFolder()

    private val directorio: File get() = File(carpeta.root, "progreso")
    private val almacen by lazy { AlmacenDeFotos(directorio) }

    @Test
    fun cadaFotoSeGuardaComoSuUuidPuntoJpgYDevuelveElTamano() {
        val bytes = almacen.guardar(ID, byteArrayOf(1, 2, 3))

        assertEquals(3L, bytes)
        assertEquals(File(directorio, "$ID.jpg"), almacen.archivo(ID))
        assertArrayEquals(byteArrayOf(1, 2, 3), almacen.archivo(ID).readBytes())
        // No queda ningún temporal.
        assertEquals(listOf("$ID.jpg"), directorio.list()!!.toList())
    }

    @Test
    fun unIdQueNoEsUuidNoArmaUnaRuta() {
        assertThrows(IllegalArgumentException::class.java) { almacen.archivo("../otra-app") }
    }

    @Test
    fun copiarDesdeUnStreamRespetaElTopeSinDejarNadaGuardado() {
        assertEquals(4L, almacen.guardar(ID, ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)), tope = 4))

        assertThrows(ArchivoDemasiadoGrande::class.java) {
            almacen.guardar(OTRO_ID, ByteArrayInputStream(ByteArray(20_000)), tope = 10_000)
        }
        assertFalse(almacen.archivo(OTRO_ID).exists())
        assertEquals(listOf("$ID.jpg"), directorio.list()!!.toList())
    }

    @Test
    fun conservarSoloBorraLasFotosQueNoEstanYLosTemporales() {
        almacen.guardar(ID, byteArrayOf(1))
        almacen.guardar(OTRO_ID, byteArrayOf(2))
        File(directorio, "foto-123.tmp").writeBytes(byteArrayOf(3))

        almacen.conservarSolo(listOf(ID))

        assertEquals(listOf("$ID.jpg"), directorio.list()!!.toList())
    }

    @Test
    fun conservarSoloYBorrarNoFallanSinDirectorio() {
        almacen.conservarSolo(emptyList())
        almacen.borrar(ID)

        assertFalse(directorio.exists())
    }

    private companion object {
        const val ID = "0b1c2d3e-4f50-4a6b-8c7d-9e0f1a2b3c4d"
        const val OTRO_ID = "1c2d3e4f-5061-4b7c-9d8e-0f1a2b3c4d5e"
    }
}
