package com.glasser.android.feature.auth.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SesionTest {

    private fun sesion(nombre: String) = Sesion(
        id = "u1",
        nombre = nombre,
        email = "tomas@mail.com",
        rol = Rol.ALUMNO,
        coachId = null,
    )

    @Test
    fun `el primer nombre es la primera palabra del nombre`() {
        assertEquals("Tomás", sesion("Tomás Medina").primerNombre)
        assertEquals("Tomás", sesion("Tomás").primerNombre)
    }

    @Test
    fun `ignora los espacios de los costados`() {
        assertEquals("Ana", sesion("  Ana María ").primerNombre)
    }

    @Test
    fun `un nombre vacio o en blanco no tiene primer nombre`() {
        assertNull(sesion("").primerNombre)
        assertNull(sesion("   ").primerNombre)
    }
}
