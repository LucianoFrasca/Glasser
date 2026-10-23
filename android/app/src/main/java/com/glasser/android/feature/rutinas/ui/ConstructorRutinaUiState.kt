package com.glasser.android.feature.rutinas.ui

import com.glasser.android.feature.rutinas.domain.BorradorDia
import com.glasser.android.feature.rutinas.domain.BorradorRutina
import com.glasser.android.feature.rutinas.domain.ErrorDeBorrador
import com.glasser.android.feature.rutinas.domain.DetalleDeValidacion
import com.glasser.android.feature.rutinas.domain.LimitesRutina
import com.glasser.android.feature.rutinas.domain.validar
import java.time.Instant

/**
 * Estado del constructor de rutinas. El borrador vive solo en memoria (no se persiste) y lo
 * comparten las pantallas A (días), B (día) y D (parámetros).
 *
 * @property nombreAlumno nombre del alumno cuya rutina se arma; `null` hasta que llega.
 * @property diaActual posición del día abierto en la pantalla B.
 * @property nombreDiaTexto lo que el coach tipeó en "Nombre del día": vacío mientras el día
 *   conserva su nombre por defecto ("Día N").
 * @property formulario parámetros del ejercicio que se está agregando o editando (pantalla D).
 * @property diaPorQuitar día con ejercicios que espera la confirmación del diálogo.
 * @property validacionVisible el coach ya salió de un día o tocó "Guardar rutina": se muestran los
 *   problemas del borrador.
 * @property precarga estado de la carga de la versión vigente; el borrador no se edita hasta [PrecargaRutina.Lista].
 * @property versionVigente versión que se precargó; `null` si el alumno no tenía rutina.
 * @property vigenteDesde cuándo empezó a regir la versión precargada.
 * @property base lo precargado (con los nombres de día resueltos): contra esto se mide [hayCambios].
 * @property guardado estado del guardado de la rutina.
 * @property diasConProblemaDelServidor posiciones de los días que el backend marcó en un rechazo.
 */
data class ConstructorRutinaUiState(
    val nombreAlumno: String? = null,
    val borrador: BorradorRutina = BorradorRutina(),
    val diaActual: Int? = null,
    val nombreDiaTexto: String = "",
    val formulario: FormularioEjercicio? = null,
    val diaPorQuitar: Int? = null,
    val validacionVisible: Boolean = false,
    val precarga: PrecargaRutina = PrecargaRutina.Cargando,
    val versionVigente: Int? = null,
    val vigenteDesde: Instant? = null,
    val base: BorradorRutina = BorradorRutina(),
    val guardado: EstadoDeGuardado = EstadoDeGuardado.Inactivo,
    val diasConProblemaDelServidor: Set<Int> = emptySet(),
) {
    /** El borrador con los nombres que se validan y se envían: un "Día N" sigue a la posición. */
    val borradorResuelto: BorradorRutina get() = borrador.conNombresResueltos()

    /** El borrador es distinto de lo precargado (o de "sin días" si el alumno no tenía rutina). */
    val hayCambios: Boolean get() = borradorResuelto != base

    val guardando: Boolean get() = guardado is EstadoDeGuardado.Guardando

    /** "Guardar rutina" se habilita con al menos un día y con cambios; la conexión no cuenta. */
    val puedeGuardar: Boolean
        get() = precarga == PrecargaRutina.Lista && borrador.dias.isNotEmpty() && hayCambios && !guardando

    /** Qué se explica debajo del botón "Guardar rutina". */
    val ayudaDeGuardado: AyudaDeGuardado
        get() = when {
            borrador.dias.isEmpty() -> AyudaDeGuardado.SinDias
            !hayCambios -> AyudaDeGuardado.SinCambios
            versionVigente != null -> AyudaDeGuardado.NuevaVersion(versionVigente + 1)
            else -> AyudaDeGuardado.PrimeraVersion
        }

    val cantidadDeEjercicios: Int get() = borrador.dias.sumOf { it.ejercicios.size }

    val puedeAgregarDia: Boolean get() = borrador.dias.size < LimitesRutina.DIAS.last

    val dia: BorradorDia? get() = diaActual?.let { borrador.dias.getOrNull(it) }

    val puedeAgregarEjercicio: Boolean
        get() = (dia?.ejercicios?.size ?: 0) < LimitesRutina.EJERCICIOS_POR_DIA.last

    private val errores: List<ErrorDeBorrador> get() = borradorResuelto.validar()

    /** Posiciones de los días sin ejercicios, en orden. */
    val diasSinEjercicios: List<Int>
        get() = errores.filterIsInstance<ErrorDeBorrador.DiaSinEjercicios>().map { it.dia }

    /** Posiciones de los días cuyo nombre es muy largo o repetido. */
    val diasConNombreInvalido: List<Int>
        get() = errores.mapNotNull {
            when (it) {
                is ErrorDeBorrador.NombreDeDiaDemasiadoLargo -> it.dia
                is ErrorDeBorrador.NombreDeDiaRepetido -> it.dia
                else -> null
            }
        }.distinct()

    /** El nombre del día abierto supera el máximo. */
    val nombreDiaDemasiadoLargo: Boolean
        get() = nombreDiaTexto.trim().length > LimitesRutina.NOMBRE_DIA_MAXIMO

    /** Otro día tiene el mismo nombre que el día abierto, sin distinguir mayúsculas. */
    val nombreDiaRepetido: Boolean
        get() {
            val actual = dia?.nombre?.trim()?.lowercase() ?: return false
            return borrador.dias.withIndex().any { (indice, otro) ->
                indice != diaActual && otro.nombre.trim().lowercase() == actual
            }
        }
}

/** Carga de la versión vigente al abrir el constructor (spec 3.7): no se edita hasta que llega. */
sealed interface PrecargaRutina {
    data object Cargando : PrecargaRutina

    /** El borrador ya tiene la versión vigente, o está vacío si el alumno no tenía rutina. */
    data object Lista : PrecargaRutina

    /** No se pudo cargar; [sinConexion] distingue "estás sin conexión" de un error cualquiera. */
    data class Error(val sinConexion: Boolean) : PrecargaRutina

    /** El alumno no existe, es de otro coach o está de baja. */
    data object AlumnoNoDisponible : PrecargaRutina
}

/** Estado del guardado de la rutina (spec 7). */
sealed interface EstadoDeGuardado {
    data object Inactivo : EstadoDeGuardado
    data object Guardando : EstadoDeGuardado
    data class Fallo(val error: ErrorDeGuardado) : EstadoDeGuardado
}

/** Por qué no se guardó. Todos conservan el borrador, salvo [AlumnoNoDisponible]. */
sealed interface ErrorDeGuardado {
    data object SinConexion : ErrorDeGuardado
    data object Conflicto : ErrorDeGuardado
    data object AlumnoNoDisponible : ErrorDeGuardado

    /** Timeout, error del servidor o cualquier otro. */
    data object Generico : ErrorDeGuardado

    /** El backend rechazó la rutina: [mensaje] y los [detalles] por día y ejercicio. */
    data class Validacion(val mensaje: String, val detalles: List<DetalleDeValidacion>) : ErrorDeGuardado
}

/** Texto de ayuda bajo "Guardar rutina". */
sealed interface AyudaDeGuardado {
    data object SinDias : AyudaDeGuardado
    data object SinCambios : AyudaDeGuardado
    data object PrimeraVersion : AyudaDeGuardado
    data class NuevaVersion(val numero: Int) : AyudaDeGuardado
}

/** Avisos de una sola vez para la pantalla: se muestran como snackbar con "deshacer". */
sealed interface RutinaEvento {
    data object DiaQuitado : RutinaEvento
    data object EjercicioQuitado : RutinaEvento
}
