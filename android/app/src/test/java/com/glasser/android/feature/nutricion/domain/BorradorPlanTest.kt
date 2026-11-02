package com.glasser.android.feature.nutricion.domain

import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana.DOMINGO
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana.JUEVES
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana.LUNES
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana.MARTES
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana.MIERCOLES
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana.SABADO
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana.VIERNES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Operaciones, validación, "hay cambios" y totales del borrador del plan (spec 0.4, 0.5, 4.7, 8). */
class BorradorPlanTest {

    // ---- Datos de la spec (0.5) ----

    private fun porcion(id: String, descripcion: String, kcal: Long, p: Long, c: Long, g: Long) =
        Porcion(id, descripcion, 20_000, Macros(kcal * 100, p * 100, c * 100, g * 100), base = true)

    private fun alimento(id: String, nombre: String, vararg porciones: Porcion) =
        Alimento(id, nombre, null, null, FuenteDeAlimento.GLOBAL, porciones.toList())

    private val yogur = alimento(
        "a-yogur",
        "Yogur natural",
        porcion("p-pote", "Pote 200 g", 100, 10, 15, 0),
        Porcion("p-100", "100 g", 10_000, Macros(5_000, 500, 750, 0), base = false),
    )
    private val avena = alimento("a-avena", "Avena", porcion("p-avena", "40 g", 160, 6, 25, 4))
    private val arroz = alimento("a-arroz", "Arroz cocido", porcion("p-arroz", "150 g", 200, 4, 45, 0))
    private val pollo = alimento("a-pollo", "Pollo", porcion("p-pollo", "100 g", 170, 30, 0, 5))

    private fun BorradorPlan.ultimaComida(dia: DiaDeLaSemana) = dia(dia)!!.comidas.last().clave

    private fun BorradorPlan.con(dia: DiaDeLaSemana, comida: Long, alimento: Alimento, cantidad: Long = 100) =
        agregarAlimento(dia, comida, alimento, alimento.porciones.first(), cantidad)

    /** Lunes: Desayuno (yogur 1,5 + avena) y Almuerzo (arroz + pollo). */
    private fun conLunes(): BorradorPlan {
        var b = BorradorPlan().agregarDia(LUNES).agregarComida(LUNES, "Desayuno")
        val desayuno = b.ultimaComida(LUNES)
        b = b.con(LUNES, desayuno, yogur, 150).con(LUNES, desayuno, avena).agregarComida(LUNES, "Almuerzo")
        val almuerzo = b.ultimaComida(LUNES)
        return b.con(LUNES, almuerzo, arroz).con(LUNES, almuerzo, pollo)
    }

    private fun alimentoBorrador(clave: Long, alimento: Alimento = yogur, cantidad: Long = 100) =
        AlimentoBorrador.de(clave, alimento, alimento.porciones.first(), cantidad)

    private fun comida(clave: Long, nombre: String, vararg alimentos: AlimentoBorrador) = ComidaBorrador(clave, nombre, alimentos.toList())

    // ---- Totales ----

    @Test
    fun losTotalesSonCantidadPorLosMacrosDeLaPorcionYCoincidenConLaSpec() {
        val lunes = conLunes().dia(LUNES)!!
        val (desayuno, almuerzo) = lunes.comidas

        assertEquals(Macros(15_000, 1_500, 2_250, 0), desayuno.alimentos.first().macros)
        assertEquals(Macros(31_000, 2_100, 4_750, 400), desayuno.totales)
        assertEquals(Macros(37_000, 3_400, 4_500, 500), almuerzo.totales)
        assertEquals(Macros(68_000, 5_500, 9_250, 900), lunes.totales)
        assertEquals(Macros.CERO, DiaBorrador(MIERCOLES).totales)
    }

    @Test
    fun cuatroDesayunosYCuatroAlmuerzosYVeinteYogures() {
        val lunes = conLunes().dia(LUNES)!!
        val (desayuno, almuerzo) = lunes.comidas
        val ocho = DiaBorrador(JUEVES, List(4) { desayuno } + List(4) { almuerzo })
        val veinte = comida(1, "Colación", *Array(20) { alimentoBorrador(it + 2L) })

        assertEquals(Macros(272_000, 22_000, 37_000, 3_600), ocho.totales)
        assertEquals(Macros(200_000, 20_000, 30_000, 0), veinte.totales)
    }

    @Test
    fun reordenarNoCambiaLosTotalesPeroSiElOrden() {
        val borrador = conLunes()
        val (desayuno, almuerzo) = borrador.dia(LUNES)!!.comidas

        val movido = borrador.moverComida(LUNES, almuerzo.clave, 0)

        assertEquals(listOf(almuerzo.clave, desayuno.clave), movido.dia(LUNES)!!.comidas.map { it.clave })
        assertEquals(borrador.dia(LUNES)!!.totales, movido.dia(LUNES)!!.totales)
        assertTrue(movido.hayCambios)
        // Fuera de la lista o a la misma posición no hace nada.
        assertSame(borrador, borrador.moverComida(LUNES, desayuno.clave, 0))
        assertSame(borrador, borrador.moverComida(LUNES, desayuno.clave, 2))
        assertSame(borrador, borrador.moverComida(LUNES, almuerzo.clave, -1))
    }

    // ---- Días ----

    @Test
    fun losDiasSeOrdenanDeLunesADomingoSinRepetirYHastaSiete() {
        val tres = BorradorPlan().agregarDia(VIERNES).agregarDia(LUNES).agregarDia(MIERCOLES)
        assertEquals(listOf(LUNES, MIERCOLES, VIERNES), tres.dias.map { it.dia })
        assertSame(tres, tres.agregarDia(LUNES))

        val siete = DiaDeLaSemana.entries.fold(BorradorPlan()) { b, dia -> b.agregarDia(dia) }
        assertEquals(7, siete.dias.size)
        assertEquals(listOf(MIERCOLES), tres.quitarDia(LUNES).quitarDia(VIERNES).dias.map { it.dia })
        assertSame(tres, tres.quitarDia(DOMINGO))
    }

    @Test
    fun copiarUnDiaCreaLosLibresReemplazaLosOcupadosYUsaClavesNuevas() {
        var borrador = conLunes().agregarDia(MIERCOLES).agregarComida(MIERCOLES, "Merienda")
        borrador = borrador.con(MIERCOLES, borrador.ultimaComida(MIERCOLES), arroz)

        val copiado = borrador.copiarDia(LUNES, setOf(MARTES, MIERCOLES, LUNES))

        assertEquals(listOf(LUNES, MARTES, MIERCOLES), copiado.dias.map { it.dia })
        val lunes = copiado.dia(LUNES)!!
        listOf(MARTES, MIERCOLES).forEach { destino ->
            val dia = copiado.dia(destino)!!
            assertEquals(lunes.totales, dia.totales)
            assertEquals(lunes.comidas.map { it.nombre }, dia.comidas.map { it.nombre })
        }
        val claves = copiado.dias.flatMap { d -> d.comidas.flatMap { c -> listOf(c.clave) + c.alimentos.map { it.clave } } }
        assertEquals(claves.size, claves.toSet().size)
        assertTrue(claves.all { it < copiado.proximaClave })
        // El origen no cambió.
        assertEquals(borrador.dia(LUNES), lunes)
    }

    @Test
    fun copiarNoRepiteDiasNiSuperaSieteYSinOrigenNoHaceNada() {
        val seis = listOf(MARTES, MIERCOLES, JUEVES, VIERNES, SABADO).fold(conLunes()) { b, d -> b.agregarDia(d) }

        val siete = seis.copiarDia(LUNES, DiaDeLaSemana.entries.toSet())

        assertEquals(DiaDeLaSemana.entries, siete.dias.map { it.dia })
        assertTrue(siete.dias.all { it.totales == siete.dia(LUNES)!!.totales })
        assertSame(seis, seis.copiarDia(DOMINGO, setOf(LUNES)))
        assertSame(seis, seis.copiarDia(LUNES, setOf(LUNES)))
    }

    // ---- Comidas y alimentos ----

    @Test
    fun agregarComidaUsaLaProximaClaveYParaEnOcho() {
        var borrador = BorradorPlan().agregarDia(LUNES)
        repeat(8) {
            val clave = borrador.proximaClave
            borrador = borrador.agregarComida(LUNES)
            assertEquals(clave, borrador.ultimaComida(LUNES))
            assertEquals("", borrador.dia(LUNES)!!.comidas.last().nombre)
        }

        assertSame(borrador, borrador.agregarComida(LUNES))
        assertSame(borrador, borrador.agregarComida(MARTES))
    }

    @Test
    fun agregarAlimentoParaEnVeinteYRechazaValoresInvalidos() {
        var borrador = BorradorPlan().agregarDia(LUNES).agregarComida(LUNES, "Colación")
        val comida = borrador.ultimaComida(LUNES)
        repeat(20) { borrador = borrador.con(LUNES, comida, yogur) }

        assertSame(borrador, borrador.con(LUNES, comida, avena))
        val vacia = BorradorPlan().agregarDia(LUNES).agregarComida(LUNES, "Cena")
        val cena = vacia.ultimaComida(LUNES)
        assertLanza { vacia.agregarAlimento(LUNES, cena, avena, yogur.porciones.first(), 100) }
        assertLanza { vacia.con(LUNES, cena, avena, cantidad = 0) }
        assertLanza { vacia.con(LUNES, cena, avena, cantidad = 1_000_000) }
    }

    @Test
    fun editarCambiaCantidadYPorcionConocidaYQuitarSacaElAlimento() {
        val borrador = conLunes()
        val desayuno = borrador.dia(LUNES)!!.comidas.first()
        val item = desayuno.alimentos.first()

        val editado = borrador.editarAlimento(LUNES, desayuno.clave, item.clave, cantidadCentesimas = 200, porcionId = "p-100")

        val nuevo = editado.dia(LUNES)!!.comidas.first().alimentos.first()
        assertEquals("p-100", nuevo.porcionId)
        assertEquals(Macros(10_000, 1_000, 1_500, 0), nuevo.macros)
        assertLanza { borrador.editarAlimento(LUNES, desayuno.clave, item.clave, 100, porcionId = "p-avena") }
        val sinYogur = borrador.quitarAlimento(LUNES, desayuno.clave, item.clave)
        assertEquals(listOf("a-avena"), sinYogur.dia(LUNES)!!.comidas.first().alimentos.map { it.alimentoId })
        assertEquals(1, borrador.quitarComida(LUNES, desayuno.clave).dia(LUNES)!!.comidas.size)
    }

    @Test
    fun unAlimentoDelPlanVigenteSoloConoceSuPorcion() {
        val precargado = alimentoBorrador(2).copy(porcionesConocidas = emptyList())
        val plan = PlanAlimentacionCoach("v", 1, java.time.Instant.EPOCH, listOf(DiaBorrador(LUNES, listOf(comida(1, "Desayuno", precargado)))))
        val borrador = BorradorPlan.desde(plan)

        assertEquals(300, borrador.editarAlimento(LUNES, 1, 2, 300).dia(LUNES)!!.comidas[0].alimentos[0].cantidadCentesimas)
        assertLanza { borrador.editarAlimento(LUNES, 1, 2, 100, porcionId = "p-100") }
    }

    // ---- Validación ----

    @Test
    fun unPlanCompletoEsValido() {
        assertEquals(emptyList<ErrorDeBorradorPlan>(), conLunes().agregarDia(MIERCOLES).validar())
    }

    @Test
    fun losDiasTienenQueSerDeUnoASieteSinRepetirYAlgunoConComidas() {
        val desayuno = comida(1, "Desayuno", alimentoBorrador(2))
        val conRepetido = BorradorPlan(listOf(DiaBorrador(LUNES, listOf(desayuno)), DiaBorrador(LUNES)))
        val ocho = BorradorPlan(DiaDeLaSemana.entries.map { DiaBorrador(it, listOf(desayuno)) } + DiaBorrador(LUNES))

        assertEquals(listOf(ErrorDeBorradorPlan.CantidadDeDiasFueraDeRango(0)), BorradorPlan().validar())
        assertEquals(listOf(ErrorDeBorradorPlan.DiaRepetido(LUNES)), conRepetido.validar())
        assertTrue(ErrorDeBorradorPlan.CantidadDeDiasFueraDeRango(8) in ocho.validar())
        assertEquals(listOf(ErrorDeBorradorPlan.PlanSinComidas), BorradorPlan().agregarDia(MIERCOLES).validar())
    }

    @Test
    fun unDiaNoPasaDeOchoComidas() {
        val nueve = DiaBorrador(LUNES, List(9) { comida(it * 10L, "Comida $it", alimentoBorrador(it * 10L + 1)) })

        assertEquals(listOf(ErrorDeBorradorPlan.DemasiadasComidas(LUNES)), BorradorPlan(listOf(nueve)).validar())
    }

    @Test
    fun unaComidaTieneDeUnoAVeinteAlimentosSinRepetir() {
        val sinAlimentos = comida(1, "Desayuno")
        val veintiuno = comida(2, "Almuerzo", *Array(21) { alimentoBorrador(it + 10L, alimento("a-$it", "A $it", yogur.porciones[0])) })
        val repetido = comida(3, "Cena", alimentoBorrador(40), alimentoBorrador(41))

        val errores = BorradorPlan(listOf(DiaBorrador(LUNES, listOf(sinAlimentos, veintiuno, repetido)))).validar()

        assertEquals(
            listOf(
                ErrorDeBorradorPlan.ComidaSinAlimentos(LUNES, 1),
                ErrorDeBorradorPlan.DemasiadosAlimentos(LUNES, 2),
                ErrorDeBorradorPlan.AlimentoRepetido(LUNES, 3, 41),
            ),
            errores,
        )
    }

    @Test
    fun elNombreDeLaComidaTieneDeUnoASesentaSinControlYNoSeRepiteEnElDia() {
        fun error(nombre: String) = BorradorPlan(listOf(DiaBorrador(MARTES, listOf(comida(7, nombre, alimentoBorrador(8)))))).validar()

        assertEquals(listOf(ErrorDeBorradorPlan.ComidaSinNombre(MARTES, 7)), error(""))
        assertEquals(listOf(ErrorDeBorradorPlan.ComidaSinNombre(MARTES, 7)), error("   "))
        assertEquals(listOf(ErrorDeBorradorPlan.ComidaSinNombre(MARTES, 7)), error("  "))
        assertEquals(listOf(ErrorDeBorradorPlan.NombreDeComidaDemasiadoLargo(MARTES, 7)), error("a".repeat(61)))
        assertEquals(emptyList<ErrorDeBorradorPlan>(), error("  " + "a".repeat(60) + "  "))
        assertEquals(listOf(ErrorDeBorradorPlan.NombreDeComidaConCaracteresNoPermitidos(MARTES, 7)), error("Des\tayuno"))
        assertEquals(listOf(ErrorDeBorradorPlan.NombreDeComidaConCaracteresNoPermitidos(MARTES, 7)), error("Desayuno​"))

        val repetidas = DiaBorrador(MARTES, listOf(comida(1, "Desayuno", alimentoBorrador(2)), comida(3, " desayuno ", alimentoBorrador(4))))
        assertEquals(listOf(ErrorDeBorradorPlan.NombreDeComidaRepetido(MARTES, 3)), BorradorPlan(listOf(repetidas)).validar())
    }

    @Test
    fun laCantidadTieneQueSerMayorQueCeroYHasta9999Coma99() {
        fun errores(cantidad: Long) =
            BorradorPlan(listOf(DiaBorrador(LUNES, listOf(comida(1, "Desayuno", alimentoBorrador(2, cantidad = cantidad)))))).validar()

        assertEquals(listOf(ErrorDeBorradorPlan.CantidadFueraDeRango(LUNES, 1, 2)), errores(0))
        assertEquals(listOf(ErrorDeBorradorPlan.CantidadFueraDeRango(LUNES, 1, 2)), errores(1_000_000))
        assertEquals(emptyList<ErrorDeBorradorPlan>(), errores(999_999))
        assertEquals(emptyList<ErrorDeBorradorPlan>(), errores(1))
    }

    // ---- Cambios ----

    @Test
    fun hayCambiosComparaLoQueSeGuardariaContraLaBase() {
        val cargado = conLunes()
        val plan = PlanAlimentacionCoach("v-3", 3, java.time.Instant.EPOCH, cargado.dias)
        val borrador = BorradorPlan.desde(plan)
        val desayuno = borrador.dia(LUNES)!!.comidas.first().clave

        assertFalse(borrador.hayCambios)
        assertFalse(borrador.renombrarComida(LUNES, desayuno, "  Desayuno ").hayCambios)
        assertFalse(borrador.renombrarComida(LUNES, desayuno, "Cena").renombrarComida(LUNES, desayuno, "Desayuno").hayCambios)
        assertTrue(borrador.renombrarComida(LUNES, desayuno, "Cena").hayCambios)
        assertTrue(borrador.agregarDia(MIERCOLES).hayCambios)
        assertFalse(BorradorPlan.desde(null).hayCambios)
        assertTrue(BorradorPlan.desde(null).agregarDia(LUNES).hayCambios)
    }

    private fun assertLanza(bloque: () -> Unit) {
        val lanzo = runCatching(bloque).exceptionOrNull() is IllegalArgumentException
        assertTrue("Tenía que lanzar IllegalArgumentException", lanzo)
    }
}
