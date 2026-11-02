package com.glasser.android.feature.nutricion.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/*
 * Copia local del plan de alimentación vigente del alumno (Room v8, D-102). Se reemplaza entera en cada
 * descarga, en una transacción: los ids de día, comida y alimento son estables dentro de una versión
 * (D-71), pero una versión nueva trae todos nuevos. Las claves foráneas no tienen cascada (D-38): se
 * borra de hijos a padres. Los decimales van en centésimas (`Long`), nunca en `Double`.
 */

/** La versión vigente del plan de [alumnoId]: una por alumno. */
@Entity(tableName = "plan_alimentacion")
data class PlanAlimentacionEntity(
    @PrimaryKey val alumnoId: String,
    val versionId: String,
    val numero: Int,
    val fechaInicioMillis: Long,
)

/** Un día de la semana del plan con los totales que calculó el backend (D-73). */
@Entity(
    tableName = "dia_plan",
    foreignKeys = [
        ForeignKey(entity = PlanAlimentacionEntity::class, parentColumns = ["alumnoId"], childColumns = ["alumnoId"]),
    ],
    indices = [Index(value = ["alumnoId"])],
)
data class DiaPlanEntity(
    @PrimaryKey val id: String,
    val alumnoId: String,
    val diaSemana: String,
    val kcalCentesimas: Long,
    val proteinasCentesimas: Long,
    val carbohidratosCentesimas: Long,
    val grasasCentesimas: Long,
)

/** Una comida de un día, en la posición [orden] (desde 0) en que la devolvió el backend. */
@Entity(
    tableName = "comida_planificada",
    foreignKeys = [ForeignKey(entity = DiaPlanEntity::class, parentColumns = ["id"], childColumns = ["diaId"])],
    indices = [Index(value = ["diaId"]), Index(value = ["alumnoId"])],
)
data class ComidaPlanificadaEntity(
    @PrimaryKey val id: String,
    val diaId: String,
    val alumnoId: String,
    val nombre: String,
    val orden: Int,
)

/**
 * Un alimento planificado. Los macros son lo asignado para [cantidadCentesimas] porciones tal como lo
 * calculó el backend (D-73): una copia de un valor derivado, que nunca se usa como macros de la porción
 * (D-102). Los `porcion*` son los macros de una porción entera (`macrosPorcion`, D-106, v9): con ellos se
 * calcula otra cantidad de este alimento sin haberlo buscado (D-124). Son `null` los cuatro si el backend no
 * los mandó.
 */
@Entity(
    tableName = "alimento_planificado",
    foreignKeys = [
        ForeignKey(entity = ComidaPlanificadaEntity::class, parentColumns = ["id"], childColumns = ["comidaId"]),
    ],
    indices = [Index(value = ["comidaId"]), Index(value = ["alumnoId"])],
)
data class AlimentoPlanificadoEntity(
    @PrimaryKey val id: String,
    val comidaId: String,
    val alumnoId: String,
    val orden: Int,
    val alimentoId: String,
    val nombre: String,
    val marca: String?,
    val porcionId: String,
    val porcionDescripcion: String,
    val porcionGramosCentesimas: Long,
    val cantidadCentesimas: Long,
    val kcalCentesimas: Long,
    val proteinasCentesimas: Long,
    val carbohidratosCentesimas: Long,
    val grasasCentesimas: Long,
    val porcionKcalCentesimas: Long?,
    val porcionProteinasCentesimas: Long?,
    val porcionCarbohidratosCentesimas: Long?,
    val porcionGrasasCentesimas: Long?,
)

/** Una comida con sus alimentos. No es una tabla. */
data class ComidaConAlimentosFila(
    @Embedded val comida: ComidaPlanificadaEntity,
    @Relation(parentColumn = "id", entityColumn = "comidaId")
    val alimentos: List<AlimentoPlanificadoEntity>,
)

/** Un día con sus comidas. No es una tabla. */
data class DiaConComidasFila(
    @Embedded val dia: DiaPlanEntity,
    @Relation(entity = ComidaPlanificadaEntity::class, parentColumn = "id", entityColumn = "diaId")
    val comidas: List<ComidaConAlimentosFila>,
)

/** La versión vigente con todos sus días: se lee entera para que versión y días salgan siempre de la misma copia. No es una tabla. */
data class PlanConDiasFila(
    @Embedded val plan: PlanAlimentacionEntity,
    @Relation(entity = DiaPlanEntity::class, parentColumn = "alumnoId", entityColumn = "alumnoId")
    val dias: List<DiaConComidasFila>,
)

/** La comida [comida] con el día de la semana y la versión a la que pertenece. No es una tabla. */
data class ComidaDelPlanFila(
    @Embedded val comida: ComidaPlanificadaEntity,
    val diaSemana: String,
    val versionId: String,
)

/** Todo lo que se escribe al reemplazar la copia del plan, ya convertido desde la respuesta. */
data class PlanAlimentacionEntidades(
    val plan: PlanAlimentacionEntity,
    val dias: List<DiaPlanEntity>,
    val comidas: List<ComidaPlanificadaEntity>,
    val alimentos: List<AlimentoPlanificadoEntity>,
)
