package com.glasser.android.feature.engagement.ui

import com.glasser.android.R
import com.glasser.android.feature.engagement.domain.TipoDeAlerta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class IconoDelTipoDeAlertaTest {

    @Test
    fun cadaTipoDeAlertaTieneSuPropioIcono() {
        val iconos = TipoDeAlerta.entries.map(::iconoDelTipo)

        assertEquals(TipoDeAlerta.entries.size, iconos.toSet().size)
    }

    @Test
    fun sinEntrenarSeDistingueDeLaInactividad() {
        assertNotEquals(iconoDelTipo(TipoDeAlerta.INACTIVIDAD), iconoDelTipo(TipoDeAlerta.SIN_ENTRENAR))
        assertEquals(R.drawable.ic_dumbbell, iconoDelTipo(TipoDeAlerta.SIN_ENTRENAR))
    }
}
