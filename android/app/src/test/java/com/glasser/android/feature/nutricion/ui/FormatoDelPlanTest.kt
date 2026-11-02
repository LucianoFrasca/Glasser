package com.glasser.android.feature.nutricion.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Los números del plan se muestran como los calcula `CalculoDeMacros`: es-AR, sin ceros finales y sin redondear más (spec 0.5). */
class FormatoDelPlanTest {

    @Test
    fun `los enteros llevan punto de miles y sin decimales`() {
        assertEquals("0", centesimasConMiles(0))
        assertEquals("310", centesimasConMiles(31_000))
        assertEquals("2.720", centesimasConMiles(272_000))
    }

    @Test
    fun `los decimales usan coma y no tienen ceros finales`() {
        assertEquals("22,5", centesimasConMiles(2_250))
        assertEquals("47,25", centesimasConMiles(4_725))
        assertEquals("0,05", centesimasConMiles(5))
        assertEquals("9.999,99", centesimasConMiles(999_999))
    }
}
