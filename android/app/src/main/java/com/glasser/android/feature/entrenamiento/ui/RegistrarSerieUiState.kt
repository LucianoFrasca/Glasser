package com.glasser.android.feature.entrenamiento.ui

import com.glasser.android.feature.entrenamiento.domain.LimitesEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.NuevaSerie
import com.glasser.android.feature.entrenamiento.domain.validarSerie

/** Qué muestra Registrar serie (docs/diseno/entrenamiento.md §6.6). */
sealed interface RegistrarSerieUiState {

    /** Todo viene de Room y es instantáneo: mientras tanto no se dibuja nada. */
    data object Cargando : RegistrarSerieUiState

    /** La sesión no existe, ya terminó o no tiene ese ejercicio: no hay nada para registrar. */
    data object NoDisponible : RegistrarSerieUiState

    /**
     * @property numeroDeSerie la serie que se registra, desde 1 dentro del ejercicio.
     * @property seriesPlanificadas las que planificó el coach; si [numeroDeSerie] las supera es una serie extra.
     * @property pesoTexto lo que hay en el campo de peso (con coma o punto). Vacío no es 0.
     * @property repeticionesTexto lo que hay en el campo de repeticiones.
     * @property rir el RIR elegido; `null` si no eligió (no bloquea el guardado).
     * @property enfocarPeso se abrió sin un peso previo: el campo toma el foco con el teclado numérico abierto.
     * @property guardando ya se pidió guardar; un segundo toque no hace nada.
     * @property errorAlGuardar no se pudo escribir en el celular; los valores siguen cargados.
     */
    data class Contenido(
        val ejercicioNombre: String,
        val numeroDeSerie: Int,
        val seriesPlanificadas: Int,
        val repeticionesMin: Int,
        val repeticionesMax: Int,
        val ultimaVez: UltimaVezDeEjercicio?,
        val nota: String?,
        val pideRir: Boolean,
        val pesoTexto: String,
        val repeticionesTexto: String,
        val rir: Int?,
        val enfocarPeso: Boolean,
        val guardando: Boolean = false,
        val errorAlGuardar: Boolean = false,
    ) : RegistrarSerieUiState {

        val esExtra: Boolean get() = numeroDeSerie > seriesPlanificadas

        internal val peso: PesoTipeado get() = interpretarPeso(pesoTexto)

        val pesoVacio: Boolean get() = peso == PesoTipeado.Vacio

        /** El peso tipeado no es un número válido o no está entre 0 y 999,99 kg con hasta 2 decimales. */
        val pesoConError: Boolean
            get() = when (val p = peso) {
                PesoTipeado.Vacio -> false
                PesoTipeado.Invalido -> true
                is PesoTipeado.Valido ->
                    validarSerie(NuevaSerie("", p.centesimasKg, LimitesEntrenamiento.REPETICIONES.first, null)) != null
            }

        val repeticiones: Int? get() = repeticionesTexto.toIntOrNull()

        /**
         * Desde dónde parte el stepper de repeticiones. Con el campo vacío es uno menos que el mínimo del
         * rango (o 0 si el rango empieza en 1), así que el "+" carga ese mínimo.
         */
        val repeticionesDelStepper: Int
            get() = repeticiones ?: (repeticionesMin.coerceIn(LimitesEntrenamiento.REPETICIONES) - 1)

        /** Las repeticiones están vacías o fuera de 1 a 100. */
        val repeticionesConError: Boolean
            get() = validarSerie(NuevaSerie("", 0, repeticiones ?: 0, null)) != null

        val puedeGuardar: Boolean
            get() = !guardando && peso is PesoTipeado.Valido && !pesoConError && !repeticionesConError

        /** Lo que se guarda, o `null` si todavía no se puede guardar. */
        internal fun aNuevaSerie(ejercicioRutinaId: String): NuevaSerie? {
            val p = peso as? PesoTipeado.Valido ?: return null
            val reps = repeticiones ?: return null
            return NuevaSerie(ejercicioRutinaId, p.centesimasKg, reps, rir.takeIf { pideRir })
                .takeIf { validarSerie(it) == null }
        }
    }
}
