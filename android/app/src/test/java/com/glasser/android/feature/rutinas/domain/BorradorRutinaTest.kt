package com.glasser.android.feature.rutinas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BorradorRutinaTest {

    private val curl = Ejercicio("e-curl", "Curl martillo", GrupoMuscular("g-biceps", "Bíceps"))
    private val valido = BorradorEjercicio.nuevo(curl)

    /** [cantidad] ejercicios válidos y distintos entre sí. */
    private fun distintos(cantidad: Int) = Array(cantidad) { i ->
        valido.copy(ejercicio = curl.copy(id = "e-$i", nombre = "Ejercicio $i"))
    }

    private fun rutina(vararg dias: BorradorDia) = BorradorRutina(dias.toList())

    private fun dia(vararg ejercicios: BorradorEjercicio, nombre: String = "Día A") =
        BorradorDia(nombre, ejercicios.toList())

    @Test
    fun `una rutina con un dia y un ejercicio con los valores iniciales es valida`() {
        val borrador = rutina(dia(valido))

        assertEquals(emptyList<ErrorDeBorrador>(), borrador.validar())
        assertTrue(borrador.esValido)
    }

    @Test
    fun `el ejercicio nuevo arranca con los valores iniciales, sin carga y sin RIR`() {
        assertEquals(
            BorradorEjercicio(
                curl,
                series = 3,
                repeticionesMin = 10,
                repeticionesMax = 10,
                descansoSegundos = 90,
                cargaSugeridaKg = null,
                pideRir = false,
                nota = null,
            ),
            valido,
        )
        assertTrue(valido.series in LimitesRutina.SERIES)
        assertTrue(valido.repeticionesMin in LimitesRutina.REPETICIONES)
        assertTrue(valido.repeticionesMax in LimitesRutina.REPETICIONES)
        assertTrue(valido.descansoSegundos in LimitesRutina.DESCANSO_SEGUNDOS)
    }

    @Test
    fun `una rutina sin dias es invalida`() {
        assertEquals(listOf(ErrorDeBorrador.CantidadDeDiasFueraDeRango(0)), BorradorRutina().validar())
    }

    @Test
    fun `una rutina con mas dias que el maximo es invalida`() {
        val cantidad = LimitesRutina.DIAS.last + 1
        val borrador = BorradorRutina(List(cantidad) { i -> dia(valido, nombre = "Día ${i + 1}") })

        assertEquals(listOf(ErrorDeBorrador.CantidadDeDiasFueraDeRango(cantidad)), borrador.validar())
    }

    @Test
    fun `un dia sin ejercicios es invalido y se informa su posicion`() {
        val borrador = rutina(dia(valido), dia(nombre = "Día B"))

        assertEquals(listOf(ErrorDeBorrador.DiaSinEjercicios(1)), borrador.validar())
        assertFalse(borrador.esValido)
    }

    @Test
    fun `un dia con mas ejercicios que el maximo es invalido`() {
        val ejercicios = distintos(LimitesRutina.EJERCICIOS_POR_DIA.last + 1)

        assertEquals(listOf(ErrorDeBorrador.DemasiadosEjercicios(0)), rutina(dia(*ejercicios)).validar())
    }

    @Test
    fun `un dia con el maximo de ejercicios es valido`() {
        val ejercicios = distintos(LimitesRutina.EJERCICIOS_POR_DIA.last)

        assertTrue(rutina(dia(*ejercicios)).esValido)
    }

    @Test
    fun `el nombre del dia en blanco o demasiado largo es invalido`() {
        val largo = "x".repeat(LimitesRutina.NOMBRE_DIA_MAXIMO + 1)
        val justo = " " + "x".repeat(LimitesRutina.NOMBRE_DIA_MAXIMO) + " "

        assertEquals(listOf(ErrorDeBorrador.DiaSinNombre(0)), rutina(dia(valido, nombre = "   ")).validar())
        assertEquals(listOf(ErrorDeBorrador.NombreDeDiaDemasiadoLargo(0)), rutina(dia(valido, nombre = largo)).validar())
        assertTrue(rutina(dia(valido, nombre = justo)).esValido)
    }

    @Test
    fun `los bordes de cada rango son validos`() {
        val minimos = valido.copy(
            series = LimitesRutina.SERIES.first,
            repeticionesMin = LimitesRutina.REPETICIONES.first,
            repeticionesMax = LimitesRutina.REPETICIONES.first,
            descansoSegundos = LimitesRutina.DESCANSO_SEGUNDOS.first,
            cargaSugeridaKg = 0.0,
        )
        val maximos = valido.copy(
            ejercicio = curl.copy(id = "e-otro"),
            series = LimitesRutina.SERIES.last,
            repeticionesMin = LimitesRutina.REPETICIONES.last,
            repeticionesMax = LimitesRutina.REPETICIONES.last,
            descansoSegundos = LimitesRutina.DESCANSO_SEGUNDOS.last,
            cargaSugeridaKg = LimitesRutina.CARGA_SUGERIDA_MAXIMA_KG,
            pideRir = true,
            nota = "x".repeat(LimitesRutina.NOTA_MAXIMO),
        )

        assertTrue(rutina(dia(minimos, maximos)).esValido)
    }

    @Test
    fun `cada valor fuera de rango se informa con su dia, su ejercicio y su campo`() {
        val fueraDeRango = valido.copy(
            ejercicio = curl.copy(id = "e-otro"),
            series = LimitesRutina.SERIES.last + 1,
            repeticionesMin = LimitesRutina.REPETICIONES.first - 1,
            repeticionesMax = LimitesRutina.REPETICIONES.last + 1,
            descansoSegundos = LimitesRutina.DESCANSO_SEGUNDOS.last + 1,
            cargaSugeridaKg = -0.5,
        )

        assertEquals(
            listOf(
                ErrorDeBorrador.ValorFueraDeRango(1, 1, CampoEjercicio.SERIES),
                ErrorDeBorrador.ValorFueraDeRango(1, 1, CampoEjercicio.REPETICIONES_MIN),
                ErrorDeBorrador.ValorFueraDeRango(1, 1, CampoEjercicio.REPETICIONES_MAX),
                ErrorDeBorrador.ValorFueraDeRango(1, 1, CampoEjercicio.DESCANSO),
                ErrorDeBorrador.ValorFueraDeRango(1, 1, CampoEjercicio.CARGA_SUGERIDA),
            ),
            rutina(dia(valido), dia(valido, fueraDeRango, nombre = "Día B")).validar(),
        )
    }

    @Test
    fun `la carga sugerida es opcional, de cero al maximo y con hasta dos decimales`() {
        fun conCarga(kg: Double?) = rutina(dia(valido.copy(cargaSugeridaKg = kg))).validar()
        val errorDeCarga = listOf(ErrorDeBorrador.ValorFueraDeRango(0, 0, CampoEjercicio.CARGA_SUGERIDA))

        assertEquals(emptyList<ErrorDeBorrador>(), conCarga(null))
        assertEquals(emptyList<ErrorDeBorrador>(), conCarga(22.5))
        assertEquals(emptyList<ErrorDeBorrador>(), conCarga(22.25))
        assertEquals(emptyList<ErrorDeBorrador>(), conCarga(0.1 + 0.2)) // 0.30000000000000004
        assertEquals(emptyList<ErrorDeBorrador>(), conCarga(0.0)) // 0 kg no es lo mismo que sin carga
        assertEquals(errorDeCarga, conCarga(22.125))
        assertEquals(errorDeCarga, conCarga(-0.01))
        assertEquals(errorDeCarga, conCarga(Double.NaN))
        assertEquals(errorDeCarga, conCarga(Double.POSITIVE_INFINITY))
        assertEquals(errorDeCarga, conCarga(LimitesRutina.CARGA_SUGERIDA_MAXIMA_KG + 0.5))
    }

    @Test
    fun `el nombre de dia repetido sin distinguir mayusculas es invalido`() {
        val borrador = rutina(dia(valido, nombre = "Piernas"), dia(valido, nombre = " PIERNAS "))

        assertEquals(listOf(ErrorDeBorrador.NombreDeDiaRepetido(1)), borrador.validar())
    }

    @Test
    fun `el mismo ejercicio dos veces en un dia es invalido, pero en dias distintos no`() {
        val repetido = rutina(dia(valido, valido.copy(series = 5)))
        val enDosDias = rutina(dia(valido, nombre = "Día 1"), dia(valido, nombre = "Día 2"))

        assertEquals(listOf(ErrorDeBorrador.EjercicioRepetido(0, 1)), repetido.validar())
        assertTrue(enDosDias.esValido)
    }

    @Test
    fun `se informan todos los errores juntos, en orden`() {
        val borrador = rutina(dia(nombre = ""), dia(valido.copy(series = 0), nombre = "Día B"))

        assertEquals(
            listOf(
                ErrorDeBorrador.DiaSinNombre(0),
                ErrorDeBorrador.DiaSinEjercicios(0),
                ErrorDeBorrador.ValorFueraDeRango(1, 0, CampoEjercicio.SERIES),
            ),
            borrador.validar(),
        )
    }

    @Test
    fun `un rango de repeticiones es valido y el minimo no puede superar al maximo`() {
        val rango = valido.copy(repeticionesMin = 8, repeticionesMax = 12)
        val invertido = valido.copy(repeticionesMin = 12, repeticionesMax = 8)

        assertTrue(rutina(dia(rango)).esValido)
        assertEquals(
            listOf(ErrorDeBorrador.RepeticionesMinimasMayoresQueMaximas(0, 0)),
            rutina(dia(invertido)).validar(),
        )
    }

    @Test
    fun `el nombre del dia con caracteres de control es invalido`() {
        assertEquals(
            listOf(ErrorDeBorrador.NombreDeDiaConCaracteresNoPermitidos(0)),
            rutina(dia(valido, nombre = "Día\u0000A")).validar(),
        )
    }

    @Test
    fun `la nota se mide sin los espacios de los extremos y admite saltos de linea`() {
        fun conNota(nota: String?) = rutina(dia(valido.copy(nota = nota))).validar()
        val justa = " " + "x".repeat(LimitesRutina.NOTA_MAXIMO) + " "

        assertEquals(emptyList<ErrorDeBorrador>(), conNota(null))
        assertEquals(emptyList<ErrorDeBorrador>(), conNota("   "))
        assertEquals(emptyList<ErrorDeBorrador>(), conNota(justa))
        assertEquals(emptyList<ErrorDeBorrador>(), conNota("Bajá lento\r\nPausa abajo"))
        assertEquals(
            listOf(ErrorDeBorrador.NotaDemasiadoLarga(0, 0)),
            conNota("x".repeat(LimitesRutina.NOTA_MAXIMO + 1)),
        )
        assertEquals(listOf(ErrorDeBorrador.NotaConCaracteresNoPermitidos(0, 0)), conNota("Con\ttab"))
    }

    @Test
    fun `notaNormalizada recorta los extremos y deja en null la nota en blanco`() {
        assertEquals("Lento", notaNormalizada("  Lento \n"))
        assertEquals(null, notaNormalizada(" \n "))
        assertEquals(null, notaNormalizada(null))
    }
}
