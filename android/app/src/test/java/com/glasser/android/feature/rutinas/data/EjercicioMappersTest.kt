package com.glasser.android.feature.rutinas.data

import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class EjercicioMappersTest {

    @Test
    fun `normalizarBusqueda pasa a minusculas y saca tildes, dieresis y enie como el backend`() {
        assertEquals("aeiouun aeiouun", normalizarBusqueda("áéíóúüñ ÁÉÍÓÚÜÑ"))
        assertEquals("curl de biceps", normalizarBusqueda("Curl de BÍCEPS"))
        assertEquals("press 100% _x", normalizarBusqueda("PRESS 100% _x"))
    }

    @Test
    fun `el dto de ejercicio pasa a entidad con el nombre de busqueda y el id del grupo`() {
        val dto = EjercicioDto("e-1", "Extensión de tríceps", GrupoMuscularDto("g-1", "Tríceps"))

        assertEquals(EjercicioEntity("e-1", "Extensión de tríceps", "extension de triceps", "g-1"), dto.toEntity())
    }

    @Test
    fun `el dto de grupo pasa a entidad y la entidad a dominio sin perder datos`() {
        val entidad = GrupoMuscularDto("g-1", "Glúteos").toEntity()

        assertEquals(GrupoMuscularEntity("g-1", "Glúteos"), entidad)
        assertEquals(GrupoMuscular("g-1", "Glúteos"), entidad.toDomain())
    }

    @Test
    fun `la fila de la consulta pasa a dominio con su grupo`() {
        val fila = EjercicioConGrupoFila("e-1", "Sentadilla", "g-1", "Piernas")

        assertEquals(Ejercicio("e-1", "Sentadilla", GrupoMuscular("g-1", "Piernas")), fila.toDomain())
    }

    @Test
    fun `la pagina del backend se deserializa con los nombres del contrato`() {
        val json = """
            {"contenido":[{"id":"e-1","nombre":"Curl martillo","grupoMuscular":{"id":"g-1","nombre":"Bíceps"}}],
             "pagina":0,"tamanio":50,"totalElementos":1,"totalPaginas":1}
        """.trimIndent()

        val pagina = Json.decodeFromString<EjerciciosPaginaDto>(json)

        assertEquals(
            EjerciciosPaginaDto(
                contenido = listOf(EjercicioDto("e-1", "Curl martillo", GrupoMuscularDto("g-1", "Bíceps"))),
                pagina = 0,
                tamanio = 50,
                totalElementos = 1,
                totalPaginas = 1,
            ),
            pagina,
        )
    }
}
