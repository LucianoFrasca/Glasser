package com.glasser.android.feature.entrenamiento.ui

import com.glasser.android.feature.entrenamiento.domain.LimitesEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.NuevaSerie
import com.glasser.android.feature.entrenamiento.domain.ObjetivoDeEjercicio
import com.glasser.android.feature.entrenamiento.domain.OrigenDeEjercicio
import com.glasser.android.feature.entrenamiento.domain.validarSerie

/** Qué muestra Registrar serie (docs/diseno/entrenamiento.md §6.6 y §13.4). */
sealed interface RegistrarSerieUiState {

    /** Todo viene de Room y es instantáneo: mientras tanto no se dibuja nada. */
    data object Cargando : RegistrarSerieUiState

    /** La sesión no existe, ya terminó o no tiene ese ejercicio: no hay nada para registrar. */
    data object NoDisponible : RegistrarSerieUiState

    /**
     * @property origen un planificado, el reemplazo de uno o un ejercicio extra.
     * @property reemplazaA en un reemplazo, el nombre del ejercicio que planificó el coach.
     * @property numeroDeSerie la serie que se registra, desde 1 dentro del ejercicio.
     * @property objetivo lo que pidió el coach; `null` en un extra, que no tiene series objetivo ni rango.
     * @property pesoTexto lo que hay en el campo de peso (con coma o punto). Vacío no es 0.
     * @property repeticionesTexto lo que hay en el campo de repeticiones. Vacío es posible en un extra sin historial.
     * @property rir el RIR elegido; `null` si no eligió (no bloquea el guardado).
     * @property enfocarPeso se abrió sin un peso previo: el campo toma el foco con el teclado numérico abierto.
     * @property guardando ya se pidió guardar; un segundo toque no hace nada.
     * @property errorAlGuardar no se pudo escribir en el celular; los valores siguen cargados.
     */
    data class Contenido(
        val ejercicioNombre: String,
        val origen: OrigenDeEjercicio = OrigenDeEjercicio.PLANIFICADO,
        val reemplazaA: String? = null,
        val numeroDeSerie: Int,
        val objetivo: ObjetivoDeEjercicio?,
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

        /** El ejercicio lo sumó el alumno: no tiene objetivo y la serie se rotula "(extra)". */
        val esEjercicioExtra: Boolean get() = origen == OrigenDeEjercicio.EXTRA

        /** Una serie por encima de las que pidió el coach en un planificado o su reemplazo. */
        val esSerieExtra: Boolean get() = objetivo != null && numeroDeSerie > objetivo.series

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

        val repeticionesVacias: Boolean get() = repeticionesTexto.isBlank()

        /**
         * Desde dónde parte el stepper de repeticiones. Con el campo vacío es uno menos que el mínimo del
         * rango (o 0 si el rango empieza en 1 o no hay rango), así que el "+" carga ese mínimo.
         */
        val repeticionesDelStepper: Int
            get() = repeticiones
                ?: ((objetivo?.repeticionesMin ?: LimitesEntrenamiento.REPETICIONES.first)
                    .coerceIn(LimitesEntrenamiento.REPETICIONES) - 1)

        /** Las repeticiones tipeadas están fuera de 1 a 100 o no son un número. Vacías no es un error: es una ayuda. */
        val repeticionesConError: Boolean
            get() = !repeticionesVacias && validarSerie(NuevaSerie("", 0, repeticiones ?: 0, null)) != null

        /** Ya cargó el peso y le faltan las repeticiones: se le dice qué falta para guardar (13.4). */
        val faltanRepeticiones: Boolean get() = peso is PesoTipeado.Valido && !pesoConError && repeticionesVacias

        val puedeGuardar: Boolean
            get() = !guardando && peso is PesoTipeado.Valido && !pesoConError && !repeticionesVacias &&
                !repeticionesConError

        /** Lo que se guarda en el ejercicio [ejercicioEnSesionId], o `null` si todavía no se puede guardar. */
        internal fun aNuevaSerie(ejercicioEnSesionId: String): NuevaSerie? {
            val p = peso as? PesoTipeado.Valido ?: return null
            val reps = repeticiones ?: return null
            return NuevaSerie(ejercicioEnSesionId, p.centesimasKg, reps, rir.takeIf { pideRir })
                .takeIf { validarSerie(it) == null }
        }
    }
}
