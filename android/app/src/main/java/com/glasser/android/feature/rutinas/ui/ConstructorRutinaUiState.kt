package com.glasser.android.feature.rutinas.ui

import com.glasser.android.feature.rutinas.domain.BorradorDia
import com.glasser.android.feature.rutinas.domain.BorradorRutina
import com.glasser.android.feature.rutinas.domain.ErrorDeBorrador
import com.glasser.android.feature.rutinas.domain.LimitesRutina
import com.glasser.android.feature.rutinas.domain.validar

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
 * @property validacionVisible el coach ya salió de un día: se muestran los problemas del borrador.
 */
data class ConstructorRutinaUiState(
    val nombreAlumno: String? = null,
    val borrador: BorradorRutina = BorradorRutina(),
    val diaActual: Int? = null,
    val nombreDiaTexto: String = "",
    val formulario: FormularioEjercicio? = null,
    val diaPorQuitar: Int? = null,
    val validacionVisible: Boolean = false,
) {
    /** Hay algo armado que se perdería al salir. */
    val hayCambios: Boolean get() = borrador.dias.isNotEmpty()

    val cantidadDeEjercicios: Int get() = borrador.dias.sumOf { it.ejercicios.size }

    val puedeAgregarDia: Boolean get() = borrador.dias.size < LimitesRutina.DIAS.last

    val dia: BorradorDia? get() = diaActual?.let { borrador.dias.getOrNull(it) }

    val puedeAgregarEjercicio: Boolean
        get() = (dia?.ejercicios?.size ?: 0) < LimitesRutina.EJERCICIOS_POR_DIA.last

    private val errores: List<ErrorDeBorrador> get() = borrador.validar()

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

/** Avisos de una sola vez para la pantalla: se muestran como snackbar con "deshacer". */
sealed interface RutinaEvento {
    data object DiaQuitado : RutinaEvento
    data object EjercicioQuitado : RutinaEvento
}
