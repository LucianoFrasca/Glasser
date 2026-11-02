package com.glasser.android.feature.nutricion.ui

import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.AlimentoBorrador
import com.glasser.android.feature.nutricion.domain.BorradorPlan
import com.glasser.android.feature.nutricion.domain.CalculoDeMacros
import com.glasser.android.feature.nutricion.domain.ComidaBorrador
import com.glasser.android.feature.nutricion.domain.DetalleDeValidacionPlan
import com.glasser.android.feature.nutricion.domain.DiaBorrador
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.ErrorDeBorradorPlan
import com.glasser.android.feature.nutricion.domain.LecturaDeCantidad
import com.glasser.android.feature.nutricion.domain.LimitesPlan
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.Porcion
import com.glasser.android.feature.nutricion.domain.leerCantidad
import java.time.Instant

/**
 * Estado del constructor del plan de alimentación del coach (`docs/diseno/plan-alimentacion.md`). El borrador vive
 * solo en memoria y lo comparten las pantallas de días (A), comidas del día (B), alimentos de la comida (C) y el
 * selector de alimentos (D); la hoja de parámetros (E) es [formulario].
 *
 * @property diaActual el día abierto en B y C; [comidaActual], la comida abierta en C.
 * @property comidaRecienCreada la comida que se acaba de agregar y todavia no se confirmo: al confirmar su nombre se abren sus alimentos.
 * @property comidaEnNombre la comida cuyo nombre se está tipeando en B y [nombreTocado] si ya se escribió algo: hasta
 *   entonces no se muestra el error de "falta el nombre" (la comida nace sin nombre).
 * @property formulario los parámetros del alimento que se agrega o edita (hoja E).
 * @property selectorDeDia la hoja de "Agregar día" o de "Copiar día a…".
 * @property diaPorQuitar y [comidaPorQuitar] esperan la confirmación de su diálogo.
 * @property conflicto otro guardado cambió el plan (409): se puede revisar el borrador, pero no guardar hasta recargar.
 * @property marcasDelServidor lo que un 400 marcó: cada día con las claves de sus comidas marcadas.
 * @property resumenGuardado lo que muestra la confirmación del guardado (estado 31).
 */
data class ConstructorPlanUiState(
    val nombreAlumno: String? = null,
    val precarga: PrecargaPlan = PrecargaPlan.Cargando,
    val borrador: BorradorPlan = BorradorPlan(),
    val versionVigente: Int? = null,
    val vigenteDesde: Instant? = null,
    val diaActual: DiaDeLaSemana? = null,
    val comidaActual: Long? = null,
    val comidaEnNombre: Long? = null,
    val nombreTocado: Boolean = false,
    val comidaRecienCreada: Long? = null,
    val formulario: FormularioAlimento? = null,
    val selectorDeDia: SelectorDeDia? = null,
    val diaPorQuitar: DiaDeLaSemana? = null,
    val comidaPorQuitar: Long? = null,
    val guardado: EstadoDeGuardadoPlan = EstadoDeGuardadoPlan.Inactivo,
    val conflicto: Boolean = false,
    val recargando: Boolean = false,
    val errorDeRecarga: Boolean = false,
    val marcasDelServidor: Map<DiaDeLaSemana, Set<Long>> = emptyMap(),
    val resumenGuardado: ResumenDePlanGuardado? = null,
) {
    val guardando: Boolean get() = guardado is EstadoDeGuardadoPlan.Guardando

    val hayCambios: Boolean get() = borrador.hayCambios

    val dia: DiaBorrador? get() = diaActual?.let(borrador::dia)

    val comida: ComidaBorrador? get() = comidaActual?.let { clave -> dia?.comidas?.firstOrNull { it.clave == clave } }

    val puedeAgregarDia: Boolean get() = borrador.dias.size < LimitesPlan.DIAS.last

    val puedeAgregarComida: Boolean get() = (dia?.comidas?.size ?: 0) < LimitesPlan.COMIDAS_POR_DIA_MAX

    val puedeAgregarAlimento: Boolean get() = (comida?.alimentos?.size ?: 0) < LimitesPlan.ALIMENTOS_POR_COMIDA.last

    /** Los días de la semana que todavía no están en el plan, de lunes a domingo. */
    val diasLibres: List<DiaDeLaSemana> get() = DiaDeLaSemana.entries - borrador.dias.map { it.dia }.toSet()

    val cantidadDeComidas: Int get() = borrador.dias.sumOf { it.comidas.size }

    private val errores: List<ErrorDeBorradorPlan> get() = borrador.validar()

    /** Por qué "Guardar plan" está deshabilitado, o `null` si se puede guardar (spec 8.2). */
    val bloqueoDeGuardado: BloqueoDeGuardado?
        get() = when {
            conflicto -> BloqueoDeGuardado.Conflicto
            borrador.dias.isEmpty() -> BloqueoDeGuardado.SinDias
            errores.any { it is ErrorDeBorradorPlan.PlanSinComidas } -> BloqueoDeGuardado.SinComidas
            errores.isNotEmpty() -> BloqueoDeGuardado.ComidaIncompleta
            !hayCambios -> BloqueoDeGuardado.SinCambios
            else -> null
        }

    /** "Guardar plan" se habilita sin cambios de conexión: solo cuentan las reglas de 8.2. */
    val puedeGuardar: Boolean
        get() = precarga == PrecargaPlan.Lista && !guardando && !recargando && bloqueoDeGuardado == null

    /** Qué se lee debajo del botón: la causa del bloqueo o lo que pasa al guardar. */
    val ayudaDeGuardado: AyudaDeGuardadoPlan
        get() = when (val bloqueo = bloqueoDeGuardado) {
            null -> versionVigente?.let { AyudaDeGuardadoPlan.NuevaVersion(it + 1) } ?: AyudaDeGuardadoPlan.PrimeraVersion
            else -> AyudaDeGuardadoPlan.Bloqueado(bloqueo)
        }

    /** Las comidas que el coach tiene que revisar: las que fallan una regla local y las que marcó el servidor. */
    val comidasConProblema: Set<Long>
        get() = errores.mapNotNull { it.comida() }.toSet() + marcasDelServidor.values.flatten()

    /** Los días con una comida para revisar. */
    val diasConProblema: Set<DiaDeLaSemana>
        get() = errores.mapNotNull { it.diaConComida() }.toSet() + marcasDelServidor.keys

    /** Por qué la comida [clave] está incompleta, en el orden en que se explican. */
    fun motivosDeComida(clave: Long): List<MotivoDeComida> = errores.mapNotNull { it.motivoDe(clave) }.distinct()
}

private fun ErrorDeBorradorPlan.comida(): Long? = when (this) {
    is ErrorDeBorradorPlan.ComidaSinNombre -> comida
    is ErrorDeBorradorPlan.NombreDeComidaDemasiadoLargo -> comida
    is ErrorDeBorradorPlan.NombreDeComidaConCaracteresNoPermitidos -> comida
    is ErrorDeBorradorPlan.NombreDeComidaRepetido -> comida
    is ErrorDeBorradorPlan.ComidaSinAlimentos -> comida
    is ErrorDeBorradorPlan.DemasiadosAlimentos -> comida
    is ErrorDeBorradorPlan.AlimentoRepetido -> comida
    is ErrorDeBorradorPlan.CantidadFueraDeRango -> comida
    else -> null
}

private fun ErrorDeBorradorPlan.diaConComida(): DiaDeLaSemana? = when (this) {
    is ErrorDeBorradorPlan.ComidaSinNombre -> dia
    is ErrorDeBorradorPlan.NombreDeComidaDemasiadoLargo -> dia
    is ErrorDeBorradorPlan.NombreDeComidaConCaracteresNoPermitidos -> dia
    is ErrorDeBorradorPlan.NombreDeComidaRepetido -> dia
    is ErrorDeBorradorPlan.ComidaSinAlimentos -> dia
    is ErrorDeBorradorPlan.DemasiadosAlimentos -> dia
    is ErrorDeBorradorPlan.AlimentoRepetido -> dia
    is ErrorDeBorradorPlan.CantidadFueraDeRango -> dia
    else -> null
}

private fun ErrorDeBorradorPlan.motivoDe(clave: Long): MotivoDeComida? {
    if (comida() != clave) return null
    return when (this) {
        is ErrorDeBorradorPlan.ComidaSinNombre -> MotivoDeComida.SIN_NOMBRE
        is ErrorDeBorradorPlan.NombreDeComidaDemasiadoLargo -> MotivoDeComida.NOMBRE_LARGO
        is ErrorDeBorradorPlan.NombreDeComidaConCaracteresNoPermitidos -> MotivoDeComida.NOMBRE_NO_PERMITIDO
        is ErrorDeBorradorPlan.NombreDeComidaRepetido -> MotivoDeComida.NOMBRE_REPETIDO
        is ErrorDeBorradorPlan.ComidaSinAlimentos -> MotivoDeComida.SIN_ALIMENTOS
        is ErrorDeBorradorPlan.AlimentoRepetido -> MotivoDeComida.ALIMENTO_REPETIDO
        else -> MotivoDeComida.REVISAR_ALIMENTOS
    }
}

/** Qué le falta a una comida para poder guardarse (estado 29). */
enum class MotivoDeComida {
    SIN_NOMBRE,
    NOMBRE_LARGO,
    NOMBRE_NO_PERMITIDO,
    NOMBRE_REPETIDO,
    SIN_ALIMENTOS,
    ALIMENTO_REPETIDO,
    REVISAR_ALIMENTOS,
}

/** Carga de la versión vigente al abrir el constructor: no se edita hasta que llega (spec 0.2). */
sealed interface PrecargaPlan {
    data object Cargando : PrecargaPlan

    /** El borrador ya tiene la versión vigente, o está vacío si el alumno no tenía plan (`204`). */
    data object Lista : PrecargaPlan

    /** No se pudo cargar; [sinConexion] distingue "estás sin conexión" de un error cualquiera. */
    data class Error(val sinConexion: Boolean) : PrecargaPlan

    /** El alumno no existe, es de otro coach o está dado de baja (`404`): no hay dónde guardar. */
    data object AlumnoNoDisponible : PrecargaPlan
}

/** Estado del guardado del plan (spec 9). */
sealed interface EstadoDeGuardadoPlan {
    data object Inactivo : EstadoDeGuardadoPlan
    data object Guardando : EstadoDeGuardadoPlan
    data class Fallo(val error: ErrorDeGuardadoPlan) : EstadoDeGuardadoPlan
}

/** Por qué no se guardó. Todos conservan el borrador, salvo el 404 (que pasa a [PrecargaPlan.AlumnoNoDisponible]). */
sealed interface ErrorDeGuardadoPlan {
    data object SinConexion : ErrorDeGuardadoPlan

    /** Timeout, error del servidor o cualquier otro. */
    data object Generico : ErrorDeGuardadoPlan

    /** El backend rechazó el plan: el texto general y los problemas ubicados. */
    data class Validacion(val mensaje: String, val detalles: List<DetalleDeValidacionPlan>) : ErrorDeGuardadoPlan
}

/** Por qué "Guardar plan" está deshabilitado, en el orden en que se explica (spec 8.2). */
enum class BloqueoDeGuardado { Conflicto, SinDias, SinComidas, ComidaIncompleta, SinCambios }

/** Lo que se lee debajo de "Guardar plan". */
sealed interface AyudaDeGuardadoPlan {
    data class Bloqueado(val causa: BloqueoDeGuardado) : AyudaDeGuardadoPlan
    data object PrimeraVersion : AyudaDeGuardadoPlan
    data class NuevaVersion(val numero: Int) : AyudaDeGuardadoPlan
}

/** La hoja de días: elegir uno para agregar, o varios para copiar [origen] (spec 4.5 y 4.7). */
sealed interface SelectorDeDia {
    data object Agregar : SelectorDeDia
    data class Copiar(val origen: DiaDeLaSemana, val elegidos: Set<DiaDeLaSemana> = emptySet()) : SelectorDeDia
}

/** Lo que dice la confirmación del guardado: la versión que devolvió el servidor y el tamaño del plan. */
data class ResumenDePlanGuardado(val version: Int, val dias: Int, val comidas: Int)

/** Avisos de una sola vez: se muestran con "Deshacer". */
sealed interface PlanEvento {
    data class DiaQuitado(val dia: DiaDeLaSemana) : PlanEvento
    data class DiaCopiado(val origen: DiaDeLaSemana, val destinos: Int) : PlanEvento
    data class ComidaQuitada(val nombre: String) : PlanEvento
    data object AlimentoQuitado : PlanEvento

    /** El alimento elegido ya está en la comida (spec 8.1): no se agregó. */
    data class AlimentoRepetido(val nombre: String) : PlanEvento
}

/**
 * Los parámetros del alimento que se agrega o se edita (hoja E). [alimento] es el del catálogo al agregar;
 * [claveEnEdicion] es el alimento del borrador al editar. [porciones] son las que se pueden elegir: de un alimento
 * que viene del plan vigente solo se conoce la porción elegida ([porcionesCompletas] es `false`).
 */
data class FormularioAlimento(
    val nombre: String,
    val alimento: Alimento?,
    val claveEnEdicion: Long?,
    val porciones: List<Porcion>,
    val porcionId: String?,
    val cantidadTexto: String,
    val porcionesCompletas: Boolean,
    val eligiendoPorcion: Boolean = false,
) {
    val porcion: Porcion? get() = porciones.firstOrNull { it.id == porcionId }

    val lectura: LecturaDeCantidad get() = leerCantidad(cantidadTexto)

    /** La cantidad en centésimas si el texto es válido. */
    val cantidadCentesimas: Long? get() = (lectura as? LecturaDeCantidad.Valida)?.centesimas

    /** Lo que se le explica al coach cuando no se puede confirmar, o `null` si todo está bien. */
    val error: ErrorDeParametros?
        get() = when (lectura) {
            LecturaDeCantidad.Vacia -> ErrorDeParametros.CantidadVacia
            LecturaDeCantidad.Cero -> ErrorDeParametros.CantidadCero
            LecturaDeCantidad.ExcedeMaximo -> ErrorDeParametros.CantidadExcedeMaximo
            LecturaDeCantidad.FormatoInvalido -> ErrorDeParametros.CantidadFormatoInvalido
            is LecturaDeCantidad.Valida -> null
        }

    val puedeConfirmar: Boolean get() = error == null

    /** `cantidad × macros de la porción`; `null` si falta la porción o la cantidad no es válida (nunca "0 kcal"). */
    val macros: Macros?
        get() {
            val cantidad = cantidadCentesimas ?: return null
            return porcion?.let { CalculoDeMacros.macrosDe(it.macros, cantidad) }
        }

    val esEdicion: Boolean get() = claveEnEdicion != null

    companion object {
        /** Cantidad inicial: 1 porción (spec 13). */
        const val CANTIDAD_INICIAL = "1"

        /** Un [alimento] del catálogo con su primera porción preseleccionada y cantidad 1; `null` si no tiene porciones. */
        fun alta(alimento: Alimento): FormularioAlimento? {
            if (alimento.porciones.isEmpty()) return null
            return FormularioAlimento(
                nombre = alimento.nombre,
                alimento = alimento,
                claveEnEdicion = null,
                porciones = alimento.porciones,
                porcionId = alimento.porciones.first().id,
                cantidadTexto = CANTIDAD_INICIAL,
                porcionesCompletas = true,
            )
        }

        /** Un alimento ya agregado, con sus valores. */
        fun edicion(alimento: AlimentoBorrador): FormularioAlimento {
            val conocidas = alimento.porcionesConocidas
            val porciones = conocidas.ifEmpty {
                listOf(
                    Porcion(
                        id = alimento.porcionId,
                        descripcion = alimento.porcionDescripcion,
                        gramosCentesimas = alimento.porcionGramosCentesimas,
                        macros = alimento.macrosPorcion,
                        base = true,
                    ),
                )
            }
            return FormularioAlimento(
                nombre = alimento.nombre,
                alimento = null,
                claveEnEdicion = alimento.clave,
                porciones = porciones,
                porcionId = alimento.porcionId,
                cantidadTexto = formatearCentesimas(alimento.cantidadCentesimas),
                porcionesCompletas = conocidas.isNotEmpty(),
            )
        }
    }
}

/** Por qué la hoja no deja agregar el alimento (estados 22 a 24). */
enum class ErrorDeParametros {
    CantidadVacia,
    CantidadCero,
    CantidadExcedeMaximo,
    CantidadFormatoInvalido,
}
