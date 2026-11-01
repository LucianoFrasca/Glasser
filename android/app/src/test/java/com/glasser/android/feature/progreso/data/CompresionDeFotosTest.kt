package com.glasser.android.feature.progreso.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Las cuentas de la compresión (D-130), sin `Bitmap`: muestreo, escala, corrección de la orientación EXIF y
 * calidad dentro del tope. La compresión con imágenes reales está en `CompresorDeFotosAndroidTest`.
 */
class CompresionDeFotosTest {

    @Test
    fun elMuestreoDecodificaLoJustoParaNoBajarDe1600() {
        assertEquals(1, factorDeMuestreo(1600, 1200, 1600))
        assertEquals(1, factorDeMuestreo(3199, 2000, 1600))
        assertEquals(2, factorDeMuestreo(3200, 2400, 1600))
        assertEquals(2, factorDeMuestreo(3000, 4000, 1600))
        assertEquals(4, factorDeMuestreo(8000, 6000, 1600))
        assertEquals(1, factorDeMuestreo(800, 600, 1600))
    }

    @Test
    fun laEscalaLlevaElLadoMayorA1600YNuncaAgranda() {
        assertEquals(0.5f, escalaFinal(3200, 2000, 1600))
        assertEquals(0.8f, escalaFinal(1500, 2000, 1600))
        assertEquals(1f, escalaFinal(1600, 900, 1600))
        assertEquals(1f, escalaFinal(800, 600, 1600))
    }

    @Test
    fun cadaOrientacionExifTieneSuGiroYEspejo() {
        // Valores de la etiqueta EXIF (1 a 8), con la misma corrección que `Matrix` (giro y después espejo).
        val esperado = mapOf(
            1 to TransformacionExif(0, false),
            2 to TransformacionExif(0, true),
            3 to TransformacionExif(180, false),
            4 to TransformacionExif(180, true),
            5 to TransformacionExif(90, true),
            6 to TransformacionExif(90, false),
            7 to TransformacionExif(270, true),
            8 to TransformacionExif(270, false),
        )
        for ((orientacion, transformacion) in esperado) {
            assertEquals("Orientación $orientacion", transformacion, transformacionExif(orientacion))
        }
        // Sin etiqueta (0) o con un valor desconocido, no se toca.
        assertEquals(TransformacionExif(0, false), transformacionExif(0))
        assertEquals(TransformacionExif(0, false), transformacionExif(42))
    }

    @Test
    fun usaLaPrimeraCalidadQueEntraEnElTope() {
        val pedidas = mutableListOf<Int>()

        val resultado = codificarDentroDelTope(listOf(85, 75, 60), tope = 10) { calidad ->
            pedidas += calidad
            ByteArray(if (calidad > 75) 11 else 10)
        }

        assertEquals(listOf(85, 75), pedidas)
        assertTrue(resultado is FotoPreparada.Lista)
        assertArrayEquals(ByteArray(10), (resultado as FotoPreparada.Lista).jpeg)
    }

    @Test
    fun siNingunaCalidadEntraEsDemasiadoGrande() {
        assertEquals(FotoPreparada.DemasiadoGrande, codificarDentroDelTope(listOf(85, 45), tope = 10) { ByteArray(11) })
    }
}
