package com.glasser.android.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Los ViewModels leen los argumentos de las rutas del entrenamiento por su nombre. Si alguien renombra una
 * propiedad de la ruta, estos tests avisan antes de que la pantalla se quede sin argumentos.
 */
class RutasDeEntrenamientoTest {

    @Test
    fun `la ruta de la sesion lleva el id del entrenamiento con el nombre que leen los ViewModels`() {
        val descriptor = AlumnoSesion.serializer().descriptor

        assertEquals(listOf(ARGUMENTO_ENTRENAMIENTO_ID), (0 until descriptor.elementsCount).map(descriptor::getElementName))
    }

    @Test
    fun `la ruta de Registrar serie lleva el entrenamiento y el ejercicio con los nombres que leen los ViewModels`() {
        val descriptor = AlumnoRegistrarSerie.serializer().descriptor

        assertEquals(
            listOf(ARGUMENTO_ENTRENAMIENTO_ID, ARGUMENTO_EJERCICIO_RUTINA_ID),
            (0 until descriptor.elementsCount).map(descriptor::getElementName),
        )
    }

    @Test
    fun `la ruta del resumen lleva el id del entrenamiento con el nombre que leen los ViewModels`() {
        val descriptor = AlumnoResumen.serializer().descriptor

        assertEquals(listOf(ARGUMENTO_ENTRENAMIENTO_ID), (0 until descriptor.elementsCount).map(descriptor::getElementName))
    }
}
