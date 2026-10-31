package com.glasser.android.testutil

import com.glasser.android.feature.nutricion.data.AlimentoConsumidoEntity
import com.glasser.android.feature.nutricion.data.AlimentoEntity
import com.glasser.android.feature.nutricion.data.AlimentoPlanificadoEntity
import com.glasser.android.feature.nutricion.data.ComidaPlanificadaEntity
import com.glasser.android.feature.nutricion.data.CopiaComida
import com.glasser.android.feature.nutricion.data.DiaPlanEntity
import com.glasser.android.feature.nutricion.data.PlanAlimentacionEntity
import com.glasser.android.feature.nutricion.data.PorcionAlimentoEntity
import com.glasser.android.feature.nutricion.data.RegistroComidaEntity

/** Filas de la nutrición (Room v9) para los tests instrumentados. */

fun planDePrueba(alumnoId: String, versionId: String = "v-1") = PlanAlimentacionEntity(alumnoId, versionId, 1, 1_000L)

fun diaPlanDePrueba(id: String, alumnoId: String, diaSemana: String = "LUNES") =
    DiaPlanEntity(id, alumnoId, diaSemana, 180_000, 12_000, 20_000, 6_000)

fun comidaDePrueba(id: String, diaId: String, alumnoId: String, orden: Int = 0) =
    ComidaPlanificadaEntity(id, diaId, alumnoId, "Almuerzo", orden)

fun alimentoPlanificadoDePrueba(
    id: String,
    comidaId: String,
    alumnoId: String,
    orden: Int = 0,
    alimentoId: String = "a-pollo",
) = AlimentoPlanificadoEntity(
    id = id, comidaId = comidaId, alumnoId = alumnoId, orden = orden, alimentoId = alimentoId, nombre = "Pechuga de pollo",
    marca = null, porcionId = "p-pollo", porcionDescripcion = "100 g", porcionGramosCentesimas = 10_000,
    cantidadCentesimas = 200, kcalCentesimas = 33_000, proteinasCentesimas = 6_200, carbohidratosCentesimas = 0,
    grasasCentesimas = 720, porcionKcalCentesimas = 16_500, porcionProteinasCentesimas = 3_100,
    porcionCarbohidratosCentesimas = 0, porcionGrasasCentesimas = 360,
)

fun alimentoGuardadoDePrueba(id: String, alumnoId: String, nombre: String = "Banana", codigoBarras: String? = null, fuente: String = "CURADURIA") =
    AlimentoEntity(alumnoId, id, nombre, null, nombre.lowercase(), codigoBarras, fuente)

fun porcionDePrueba(id: String, alimentoId: String, alumnoId: String, orden: Int = 0) = PorcionAlimentoEntity(
    alumnoId = alumnoId, id = id, alimentoId = alimentoId, orden = orden, descripcion = "1 unidad", gramosCentesimas = 12_000,
    kcalCentesimas = 8_900, proteinasCentesimas = 110, carbohidratosCentesimas = 2_280, grasasCentesimas = 30, base = orden == 0,
)

fun registroComidaDePrueba(
    id: String,
    alumnoId: String,
    comidaPlanificadaId: String = "c-$id",
    fecha: String = "2026-10-26",
    modalidad: String = "PLAN_COMPLETO",
    creadoEnMillis: Long = 1_000L,
) = RegistroComidaEntity(
    id = id, alumnoId = alumnoId, comidaPlanificadaId = comidaPlanificadaId, versionId = "v-1", fecha = fecha,
    modalidad = modalidad, descripcion = if (modalidad == "LIBRE") "Empanadas" else null,
    copiaComida = CopiaComida("Almuerzo", 0, emptyList()), creadoEnMillis = creadoEnMillis,
)

fun alimentoConsumidoDePrueba(registroId: String, alumnoId: String, alimentoId: String, porcionId: String, orden: Int = 0) =
    AlimentoConsumidoEntity(registroId, orden, alumnoId, alimentoId, porcionId, cantidadCentesimas = 150)
