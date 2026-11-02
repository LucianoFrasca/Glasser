package com.glasser.android.feature.nutricion.data

import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.FuenteDeAlimento
import com.glasser.android.feature.nutricion.domain.Macros
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/** DTO → Room → dominio del plan y de los alimentos, con los decimales exactos en centésimas. */
class NutricionMappersTest {

    private val json = Json { ignoreUnknownKeys = true }

    private val planJson = """
        {"versionId":"v-2","version":2,"fechaInicio":"2026-10-20T12:00:00Z","dias":[
          {"id":"d-lun","diaSemana":"LUNES","totales":{"kcal":575.00,"proteinas":67.72,"carbohidratos":45.33,"grasas":7.73},
           "comidas":[
             {"id":"c-desayuno","nombre":"Desayuno","alimentos":[
               {"id":"ap-barra","alimentoId":"a-barra","nombre":"Barra","marca":null,"porcionId":"p-barra",
                "porcionDescripcion":"1 barra (30 g)","porcionGramos":30.00,"cantidad":1.50,
                "macros":{"kcal":50.00,"proteinas":1.67,"carbohidratos":3.33,"grasas":0.08}}]},
             {"id":"c-almuerzo","nombre":"Almuerzo","alimentos":[
               {"id":"ap-pollo","alimentoId":"a-pollo","nombre":"Pechuga de pollo","marca":"Granja","porcionId":"p-pollo",
                "porcionDescripcion":"100 g","porcionGramos":100,"cantidad":2,
                "macros":{"kcal":330.00,"proteinas":62.00,"carbohidratos":0.00,"grasas":7.20},
                "macrosPorcion":{"kcal":165.00,"proteinas":31.00,"carbohidratos":0.00,"grasas":3.60}},
               {"id":"ap-arroz","alimentoId":"a-arroz","nombre":"Arroz","marca":null,"porcionId":"p-arroz",
                "porcionDescripcion":"100 g","porcionGramos":100.00,"cantidad":1.50,
                "macros":{"kcal":195.00,"proteinas":4.05,"carbohidratos":42.00,"grasas":0.45}}]}]},
          {"id":"d-dom","diaSemana":"DOMINGO","totales":{"kcal":0.00,"proteinas":0.00,"carbohidratos":0.00,"grasas":0.00},"comidas":[]}
        ]}
    """.trimIndent()

    @Test
    fun elPlanSeGuardaConElAlumnoDeLaSesionYLosDecimalesEnCentesimas() {
        val entidades = json.decodeFromString<PlanAlimentacionDto>(planJson).toEntidades("alumno-sesion")

        assertEquals(PlanAlimentacionEntity("alumno-sesion", "v-2", 2, 1_792_497_600_000L), entidades.plan)
        assertEquals(listOf("LUNES", "DOMINGO"), entidades.dias.map { it.diaSemana })
        assertEquals(57_500L, entidades.dias[0].kcalCentesimas)
        assertEquals(773L, entidades.dias[0].grasasCentesimas)
        assertEquals(listOf("c-desayuno" to 0, "c-almuerzo" to 1), entidades.comidas.map { it.id to it.orden })
        val arroz = entidades.alimentos.single { it.id == "ap-arroz" }
        assertEquals(1, arroz.orden)
        assertEquals(150L, arroz.cantidadCentesimas)
        assertEquals(10_000L, arroz.porcionGramosCentesimas)
        assertEquals(405L, arroz.proteinasCentesimas)
        assertEquals(setOf("alumno-sesion"), (entidades.dias.map { it.alumnoId } + entidades.alimentos.map { it.alumnoId }).toSet())
    }

    @Test
    fun losMacrosDeLaPorcionDelPlanLleganAlDominioYSinElCampoQuedanEnNull() {
        val entidades = json.decodeFromString<PlanAlimentacionDto>(planJson).toEntidades("a")

        val pollo = entidades.alimentos.single { it.id == "ap-pollo" }
        assertEquals(listOf(16_500L, 3_100L, 0L, 360L), listOf(pollo.porcionKcalCentesimas, pollo.porcionProteinasCentesimas, pollo.porcionCarbohidratosCentesimas, pollo.porcionGrasasCentesimas))
        assertEquals(Macros(16_500, 3_100, 0, 360), pollo.toDomain().macrosPorcion)
        // El arroz viene sin el campo, como de un backend anterior a D-106.
        assertNull(entidades.alimentos.single { it.id == "ap-arroz" }.toDomain().macrosPorcion)
        // La copia guardada con un registro conserva los macros de la porción.
        val copia = entidades.comidas.single { it.id == "c-almuerzo" }.toCopia(entidades.alimentos.filter { it.comidaId == "c-almuerzo" })
        assertEquals(Macros(16_500, 3_100, 0, 360), copia.alimentos.single { it.id == "ap-pollo" }.toDomain().macrosPorcion)
    }

    @Test
    fun unaCopiaDeComidaEscritaAntesDeLaV9SeLeeSinLosMacrosDeLaPorcion() {
        val vieja = """{"nombre":"Almuerzo","orden":0,"alimentos":[{"id":"ap","alimentoId":"a","nombre":"Pan","marca":null,""" +
            """"porcionId":"p","porcionDescripcion":"1 rebanada","porcionGramosCentesimas":3000,"cantidadCentesimas":200,""" +
            """"kcalCentesimas":10000,"proteinasCentesimas":0,"carbohidratosCentesimas":0,"grasasCentesimas":0}]}"""

        val copia = CopiaComidaConverter().desdeTexto(vieja)

        assertNull(copia.alimentos.single().toDomain().macrosPorcion)
        assertEquals(Macros(10_000, 0, 0, 0), copia.alimentos.single().toDomain().macros)
    }

    @Test
    fun elDiaDelDominioOrdenaComidasYAlimentosYTraeLosTotalesDelBackend() {
        val entidades = json.decodeFromString<PlanAlimentacionDto>(planJson).toEntidades("a")
        // Como puede devolverlas Room: en otro orden.
        val fila = PlanConDiasFila(
            plan = entidades.plan,
            dias = entidades.dias.reversed().map { dia ->
                DiaConComidasFila(
                    dia,
                    entidades.comidas.filter { it.diaId == dia.id }.reversed().map { comida ->
                        ComidaConAlimentosFila(comida, entidades.alimentos.filter { it.comidaId == comida.id }.reversed())
                    },
                )
            },
        )

        val lunes = fila.toPlanDelDia(DiaDeLaSemana.LUNES)
        val martes = fila.toPlanDelDia(DiaDeLaSemana.MARTES)

        assertEquals("v-2", lunes.versionId)
        val dia = lunes.dia!!
        assertEquals(Macros(57_500, 6_772, 4_533, 773), dia.totales)
        assertEquals(listOf("Desayuno", "Almuerzo"), dia.comidas.map { it.nombre })
        assertEquals(listOf("ap-pollo", "ap-arroz"), dia.comidas[1].alimentos.map { it.id })
        assertEquals(Macros(52_500, 6_605, 4_200, 765), dia.comidas[1].asignado)
        assertEquals(emptyList<Any>(), fila.toPlanDelDia(DiaDeLaSemana.DOMINGO).dia!!.comidas)
        // Un día que la versión no incluye no es un día de descanso: no hay día.
        assertNull(martes.dia)
    }

    @Test
    fun unDiaDeLaSemanaDesconocidoORepetidoNoSeGuarda() {
        val desconocido = planJson.replace("\"DOMINGO\"", "\"FERIADO\"")
        val repetido = planJson.replace("\"DOMINGO\"", "\"LUNES\"")

        assertThrows(SerializationException::class.java) { json.decodeFromString<PlanAlimentacionDto>(desconocido).toEntidades("a") }
        assertThrows(SerializationException::class.java) { json.decodeFromString<PlanAlimentacionDto>(repetido).toEntidades("a") }
    }

    @Test
    fun unDecimalConMasDe2DecimalesONoNumericoNoSeLee() {
        assertThrows(SerializationException::class.java) {
            json.decodeFromString<MacrosDto>("""{"kcal":1.005,"proteinas":0,"carbohidratos":0,"grasas":0}""")
        }
        assertThrows(SerializationException::class.java) {
            json.decodeFromString<MacrosDto>("""{"kcal":"10.00","proteinas":0,"carbohidratos":0,"grasas":0}""")
        }
    }

    @Test
    fun elAlimentoSeGuardaPorAlumnoConNombreYMarcaNormalizadosYSusPorcionesEnOrden() {
        val dto = json.decodeFromString<AlimentoDto>(
            """
            {"id":"a-1","nombre":"Queso Crémoso","marca":"La Serenísima","codigoBarras":"7790742001234","fuente":"CURADURIA",
             "porciones":[
               {"id":"p-base","descripcion":"100 g","gramos":100.00,"kcal":250.00,"proteinas":10.50,"carbohidratos":30.00,"grasas":8.00,"base":true},
               {"id":"p-feta","descripcion":"1 feta","gramos":20,"kcal":50,"proteinas":2.10,"carbohidratos":6,"grasas":1.60,"base":false}]}
            """.trimIndent(),
        )

        val entidades = dto.toEntidades("alumno-sesion")
        val alimento = AlimentoConPorciones(entidades.alimento, entidades.porciones.reversed()).toDomain()

        assertEquals("queso cremoso la serenisima", entidades.alimento.nombreBusqueda)
        assertEquals(setOf("alumno-sesion"), (entidades.porciones.map { it.alumnoId } + entidades.alimento.alumnoId).toSet())
        assertEquals(FuenteDeAlimento.GLOBAL, alimento.fuente)
        assertEquals(listOf("p-base", "p-feta"), alimento.porciones.map { it.id })
        assertEquals(Macros(25_000, 1_050, 3_000, 800), alimento.porciones[0].macros)
        assertEquals(2_000L, alimento.porciones[1].gramosCentesimas)
    }

    @Test
    fun unAlimentoManualEsPrivadoYOpenFoodFactsEsGlobal() {
        fun fuente(texto: String) = AlimentoConPorciones(
            AlimentoEntity("a", "id", "Pan", null, "pan", null, texto),
            emptyList(),
        ).toDomain().fuente

        assertEquals(FuenteDeAlimento.MANUAL, fuente("MANUAL"))
        assertEquals(FuenteDeAlimento.GLOBAL, fuente("OPEN_FOOD_FACTS"))
        assertEquals(FuenteDeAlimento.GLOBAL, fuente("CURADURIA"))
    }
}
