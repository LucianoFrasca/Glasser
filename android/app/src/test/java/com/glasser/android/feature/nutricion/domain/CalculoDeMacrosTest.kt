package com.glasser.android.feature.nutricion.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * La réplica de `CalculoDeMacros` del backend contra los ejemplos de
 * `PlanAlimentacionServiceTests.totalesPorDiaSumanCantidadPorMacrosDeLaPorcionConEscala2YHalfUp`, y el
 * consumido, los macros de la porción que el celular conoce y el comparativo del día (regla 5, D-73, D-101, D-106).
 */
class CalculoDeMacrosTest {

    // Porciones del test del backend: pollo 165 / 31 / 0 / 3,6; arroz 130 / 2,7 / 28 / 0,3; barra 33,33 / 1,11 / 2,22 / 0,05.
    private val pollo = Macros(16_500, 3_100, 0, 360)
    private val arroz = Macros(13_000, 270, 2_800, 30)
    private val barra = Macros(3_333, 111, 222, 5)

    @Test
    fun cantidadPorPorcionRedondeaConHalfUpA2Decimales() {
        assertEquals(Macros(33_000, 6_200, 0, 720), CalculoDeMacros.macrosDe(pollo, 200))
        assertEquals(Macros(19_500, 405, 4_200, 45), CalculoDeMacros.macrosDe(arroz, 150))
        // 33,33 × 1,5 = 49,995 → 50,00 y 0,05 × 1,5 = 0,075 → 0,08.
        assertEquals(Macros(5_000, 167, 333, 8), CalculoDeMacros.macrosDe(barra, 150))
    }

    @Test
    fun elTotalSumaLosValoresYaRedondeadosComoElBackend() {
        val total = CalculoDeMacros.sumar(
            listOf(CalculoDeMacros.macrosDe(pollo, 200), CalculoDeMacros.macrosDe(arroz, 150), CalculoDeMacros.macrosDe(barra, 150)),
        )

        // 575,00 / 67,72 / 45,33 / 7,73: los totales que el backend guarda para ese día.
        assertEquals(Macros(57_500, 6_772, 4_533, 773), total)
    }

    @Test
    fun laCantidadMaximaPorElMacroMaximoNoDesborda() {
        // 9999,99 porciones × 10.000 kcal = 99.999.900 kcal.
        assertEquals(9_999_990_000L, CalculoDeMacros.macrosDe(Macros(1_000_000, 0, 0, 0), 999_999).kcalCentesimas)
    }

    @Test
    fun unaComidaLibreNoTieneConsumidoYNoEsCero() {
        assertNull(consumidoDe(ModalidadDeComida.LIBRE, listOf(planificado("a", "p", 100, pollo)), emptyList()))
    }

    @Test
    fun planCompletoConsumeLoPlanificado() {
        val planificados = listOf(planificado("pollo", "p-pollo", 200, Macros(33_000, 6_200, 0, 720)), planificado("arroz", "p-arroz", 150, Macros(19_500, 405, 4_200, 45)))

        assertEquals(Macros(52_500, 6_605, 4_200, 765), consumidoDe(ModalidadDeComida.PLAN_COMPLETO, planificados, emptyList()))
    }

    @Test
    fun editadoUsaLoPlanificadoSiCoincideYLaPorcionSiCambiaLaCantidad() {
        val planificados = listOf(planificado("pollo", "p-pollo", 200, Macros(33_000, 6_200, 0, 720)), planificado("arroz", "p-arroz", 150, Macros(19_500, 405, 4_200, 45)))
        val consumos = listOf(
            // Igual al plan: no hace falta la porción.
            ConsumoConPorcion("pollo", "p-pollo", 200, macrosDeLaPorcion = null),
            // Menos arroz: 1 × 130 / 2,7 / 28 / 0,3.
            ConsumoConPorcion("arroz", "p-arroz", 100, arroz),
        )

        assertEquals(Macros(46_000, 6_470, 2_800, 750), consumidoDe(ModalidadDeComida.EDITADO, planificados, consumos))
    }

    @Test
    fun elComparativoIgnoraLasLibresYLasCuenta() {
        val conMacros = registro("r-1", ModalidadDeComida.PLAN_COMPLETO, consumido = Macros(52_500, 6_605, 4_200, 765))
        val otro = registro("r-2", ModalidadDeComida.REEMPLAZADO, consumido = CalculoDeMacros.macrosDe(barra, 150))
        val libre = registro("r-3", ModalidadDeComida.LIBRE, consumido = null)
        val asignado = Macros(180_000, 12_000, 20_000, 6_000)

        val comparativo = comparativoDelDia(asignado, listOf(conMacros, libre, otro))

        assertEquals(asignado, comparativo.asignado)
        assertEquals(Macros(57_500, 6_772, 4_533, 773), comparativo.consumido)
        assertEquals(3, comparativo.comidasRegistradas)
        assertEquals(1, comparativo.comidasLibres)
    }

    @Test
    fun soloComidasLibresDejanElConsumidoEnCeroYElConteoDeLibres() {
        val comparativo = comparativoDelDia(null, listOf(registro("r-1", ModalidadDeComida.LIBRE, consumido = null)))

        assertNull(comparativo.asignado)
        assertEquals(Macros.CERO, comparativo.consumido)
        assertEquals(1, comparativo.comidasLibres)
    }

    @Test
    fun laPorcionSaleDeLaGuardadaODelPlanParaEseAlimentoYPorcionDeLaComida() {
        val planificados = listOf(
            planificado("pollo", "p-pollo", 200, Macros(33_000, 6_200, 0, 720), macrosPorcion = pollo),
            planificado("arroz", "p-arroz", 150, Macros(19_500, 405, 4_200, 45)),
        )

        // Del plan (D-106): mismo alimento y misma porción.
        assertEquals(pollo, macrosDeLaPorcion("pollo", "p-pollo", planificados, guardada = null))
        // La guardada manda; son los mismos valores en el backend.
        assertEquals(pollo, macrosDeLaPorcion("pollo", "p-pollo", planificados, guardada = pollo))
        // Otra porción del mismo alimento, o un plan que no trajo la porción: no se conoce.
        assertNull(macrosDeLaPorcion("pollo", "p-pollo-filete", planificados, guardada = null))
        assertNull(macrosDeLaPorcion("arroz", "p-arroz", planificados, guardada = null))
        // La porción de otro alimento no sirve.
        assertNull(macrosDeLaPorcion("arroz", "p-pollo", planificados, guardada = null))
    }

    @Test
    fun unEditadoConMasCantidadDeUnAlimentoDelPlanUsaLaPorcionDelPlan() {
        val planificados = listOf(planificado("pollo", "p-pollo", 200, Macros(33_000, 6_200, 0, 720), macrosPorcion = pollo))
        val consumos = listOf(
            ConsumoConPorcion("pollo", "p-pollo", 300, macrosDeLaPorcion("pollo", "p-pollo", planificados, guardada = null)),
        )

        assertEquals(Macros(49_500, 9_300, 0, 1_080), consumidoDe(ModalidadDeComida.EDITADO, planificados, consumos))
    }

    private fun planificado(alimentoId: String, porcionId: String, cantidad: Long, macros: Macros, macrosPorcion: Macros? = null) =
        AlimentoPlanificado(
            id = "ap-$alimentoId", alimentoId = alimentoId, nombre = alimentoId, marca = null, porcionId = porcionId,
            porcionDescripcion = "100 g", porcionGramosCentesimas = 10_000, cantidadCentesimas = cantidad, macros = macros,
            macrosPorcion = macrosPorcion,
        )

    private fun registro(id: String, modalidad: ModalidadDeComida, consumido: Macros?) = RegistroDeComida(
        id = id, comidaPlanificadaId = "c-$id", versionId = "v-1", comidaNombre = "Almuerzo",
        fecha = java.time.LocalDate.of(2026, 10, 26), modalidad = modalidad, descripcion = null,
        asignado = Macros.CERO, consumido = consumido, envio = EstadoDeEnvioDeRegistro.ENVIADO,
        creadoEn = java.time.Instant.EPOCH,
    )
}
