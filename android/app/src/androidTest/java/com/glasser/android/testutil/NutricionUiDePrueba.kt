package com.glasser.android.testutil

import com.glasser.android.feature.entrenamiento.ui.MarcaDeEnvio
import com.glasser.android.feature.nutricion.domain.AlimentoPlanificado
import com.glasser.android.feature.nutricion.domain.AlimentoRegistrado
import com.glasser.android.feature.nutricion.domain.CalculoDeMacros
import com.glasser.android.feature.nutricion.domain.EstadoDeEnvioDeRegistro
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.ModalidadDeComida
import com.glasser.android.feature.nutricion.domain.RegistroDeComida
import com.glasser.android.feature.nutricion.ui.ComidaDelDia
import com.glasser.android.feature.nutricion.ui.EstadoDeComida
import java.time.Instant
import java.time.LocalDate

/** Estados de la UI de nutrición para los tests de Compose. */

val MACROS_DEL_POLLO_POR_100_G = Macros(16_500, 3_100, 0, 360)

/** Un alimento de una porción de 100 g: [cantidadCentesimas] son centésimas de porción (150 es 150 g). */
fun alimentoPlanificadoUi(
    id: String,
    nombre: String,
    cantidadCentesimas: Long = 150,
    porcionDescripcion: String = "100 g",
    porcionGramosCentesimas: Long = 10_000,
    macrosPorcion: Macros? = MACROS_DEL_POLLO_POR_100_G,
) = AlimentoPlanificado(
    id = id,
    alimentoId = "alimento-$id",
    nombre = nombre,
    marca = null,
    porcionId = "porcion-$id",
    porcionDescripcion = porcionDescripcion,
    porcionGramosCentesimas = porcionGramosCentesimas,
    cantidadCentesimas = cantidadCentesimas,
    macros = CalculoDeMacros.macrosDe(MACROS_DEL_POLLO_POR_100_G, cantidadCentesimas),
    macrosPorcion = macrosPorcion,
)

fun comidaUi(
    id: String,
    nombre: String,
    estado: EstadoDeComida,
    alimentos: List<AlimentoPlanificado> = listOf(
        alimentoPlanificadoUi("$id-1", "Pechuga de pollo", 150),
        alimentoPlanificadoUi("$id-2", "Arroz integral", 120),
    ),
) = ComidaDelDia(
    id = id,
    nombre = nombre,
    asignado = CalculoDeMacros.sumar(alimentos.map { it.macros }),
    alimentos = alimentos,
    estado = estado,
)

fun registradaUi(
    comidaId: String,
    nombre: String,
    modalidad: ModalidadDeComida = ModalidadDeComida.PLAN_COMPLETO,
    marca: MarcaDeEnvio = MarcaDeEnvio.NINGUNA,
    consumido: Macros? = if (modalidad == ModalidadDeComida.LIBRE) null else Macros(42_000, 3_800, 5_500, 1_400),
    descripcion: String? = if (modalidad == ModalidadDeComida.LIBRE) "Dos empanadas" else null,
    alimentos: List<AlimentoRegistrado> = emptyList(),
) = EstadoDeComida.Registrada(
    registro = RegistroDeComida(
        id = "registro-$comidaId",
        comidaPlanificadaId = comidaId,
        versionId = "v-1",
        comidaNombre = nombre,
        fecha = LocalDate.of(2026, 10, 29),
        modalidad = modalidad,
        descripcion = descripcion,
        asignado = Macros(64_000, 4_800, 7_000, 1_800),
        consumido = consumido,
        envio = EstadoDeEnvioDeRegistro.ENVIADO,
        creadoEn = Instant.parse("2026-10-29T15:00:00Z"),
        alimentos = alimentos,
    ),
    marca = marca,
)
