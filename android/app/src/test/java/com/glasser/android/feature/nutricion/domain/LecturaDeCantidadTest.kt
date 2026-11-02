package com.glasser.android.feature.nutricion.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** Cantidad del plan en formato es-AR (spec 7.4): coma decimal, hasta 2 decimales, mayor que 0 y hasta 9999,99. */
class LecturaDeCantidadTest {

    @Test
    fun conComaDecimalYHastaDosDecimalesEsValida() {
        assertEquals(LecturaDeCantidad.Valida(150), leerCantidad("1,5"))
        assertEquals(LecturaDeCantidad.Valida(125), leerCantidad(" 1,25 "))
        assertEquals(LecturaDeCantidad.Valida(200), leerCantidad("2"))
        assertEquals(LecturaDeCantidad.Valida(1), leerCantidad("0,01"))
        assertEquals(LecturaDeCantidad.Valida(999_999), leerCantidad("9999,99"))
        assertEquals(LecturaDeCantidad.Valida(1_200), leerCantidad("0012"))
    }

    @Test
    fun vacioCeroYMaximo() {
        assertEquals(LecturaDeCantidad.Vacia, leerCantidad(""))
        assertEquals(LecturaDeCantidad.Vacia, leerCantidad("   "))
        assertEquals(LecturaDeCantidad.Cero, leerCantidad("0"))
        assertEquals(LecturaDeCantidad.Cero, leerCantidad("0,00"))
        assertEquals(LecturaDeCantidad.ExcedeMaximo, leerCantidad("10000"))
        assertEquals(LecturaDeCantidad.ExcedeMaximo, leerCantidad("99999999999999999999999"))
    }

    @Test
    fun elPuntoYLoQueNoEsUnNumeroConComaSonFormatoInvalido() {
        listOf("1.5", "1.500", "1,555", "1,", ",5", "-1", "1,5,0", "abc", "1 5", "١").forEach { texto ->
            assertEquals(texto, LecturaDeCantidad.FormatoInvalido, leerCantidad(texto))
        }
    }
}
