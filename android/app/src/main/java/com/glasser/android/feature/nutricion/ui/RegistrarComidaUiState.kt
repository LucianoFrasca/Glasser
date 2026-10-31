package com.glasser.android.feature.nutricion.ui

import com.glasser.android.feature.nutricion.domain.AlimentoPlanificado
import com.glasser.android.feature.nutricion.domain.CalculoDeMacros
import com.glasser.android.feature.nutricion.domain.Macros

/** Máximo de caracteres de una comida libre (spec 4.6). El dominio admite hasta 300; la pantalla pide hasta 200. */
const val LARGO_MAXIMO_DE_LA_COMIDA_LIBRE = 200

/** Estado de Registrar comida (docs/diseno/nutricion.md 4). Todo sale de Room: no hay estado de espera por la red. */
sealed interface RegistrarComidaUiState {

    /** Leyendo la comida del plan guardado: es instantáneo y no hay nada que dibujar. */
    data object Cargando : RegistrarComidaUiState

    /** La comida no está en el plan de hoy (el coach pudo publicar otra versión): se vuelve a Nutrición. */
    data object NoDisponible : RegistrarComidaUiState

    /**
     * La comida con sus alimentos precargados en lo asignado ([planificados]).
     *
     * @property alimentos los alimentos con la cantidad que el alumno está cargando.
     * @property libre está elegido el chip "Libre": se registra [textoLibre] y no suma macros.
     * @property guardando se está escribiendo el registro; no se vuelve a guardar.
     * @property errorAlGuardar la escritura falló: no se pierde nada y se puede volver a intentar.
     * @property confirmandoSalida el diálogo "¿Descartar los cambios?" está abierto.
     * @property quitado el último alimento quitado, que el `Snackbar` ofrece volver a poner.
     * @property aviso lo que pasó al elegir un alimento en la Búsqueda, que el `Snackbar` cuenta una sola vez.
     */
    data class Contenido(
        val comidaId: String,
        val comidaNombre: String,
        val asignado: Macros,
        val planificados: List<AlimentoPlanificado>,
        val alimentos: List<AlimentoEnEdicion>,
        val libre: Boolean = false,
        val textoLibre: String = "",
        val guardando: Boolean = false,
        val errorAlGuardar: Boolean = false,
        val confirmandoSalida: Boolean = false,
        val quitado: AlimentoQuitado? = null,
        val aviso: AvisoDeAlimento? = null,
    ) : RegistrarComidaUiState {

        /** Alguna cantidad cambió o falta algún alimento: aparece "Volver a lo asignado". */
        val cambiosEnAlimentos: Boolean get() = alimentos != planificados.map(AlimentoEnEdicion::de)

        /** Hay algo sin guardar que se perdería al salir. */
        val hayCambios: Boolean get() = cambiosEnAlimentos || textoLibre.isNotBlank()

        /** Lo que suma la comida, o `null` si alguna cantidad no es válida o no se puede calcular. */
        val total: Macros?
            get() {
                val macros = alimentos.map { it.macros ?: return null }
                return CalculoDeMacros.sumar(macros)
            }

        val sinAlimentos: Boolean get() = !libre && alimentos.isEmpty()

        val hayCantidadInvalida: Boolean get() = !libre && alimentos.any { it.macros == null }

        val libreVacia: Boolean get() = libre && textoLibre.isBlank()

        val puedeGuardar: Boolean get() = !guardando && !sinAlimentos && !hayCantidadInvalida && !libreVacia
    }
}

/** Un alimento quitado y el lugar en que estaba, para volver a ponerlo (spec 4.7). */
data class AlimentoQuitado(val alimento: AlimentoEnEdicion, val posicion: Int)

/** De dónde vino el alimento que se eligió: la Búsqueda o el escáner, o la Carga manual, que lo acaba de crear. */
enum class OrigenDelAlimento {
    ENCONTRADO,
    CARGADO_A_MANO,
}

/** El `Snackbar` que sigue a elegir un alimento (spec 4.7, 6.6 y 7.6). */
sealed interface AvisoDeAlimento {

    /** "Cambiaste {anterior} por {nuevo}". */
    data class Cambiado(val anterior: String, val nuevo: String) : AvisoDeAlimento

    /** "Agregamos {nombre}". */
    data class Agregado(val nombre: String) : AvisoDeAlimento

    /** "Guardamos {nombre} y lo agregamos." */
    data class GuardadoYAgregado(val nombre: String) : AvisoDeAlimento

    /** "Ya tenés {nombre} en esta comida.": un alimento no puede estar dos veces en la misma comida. */
    data class YaEstaba(val nombre: String) : AvisoDeAlimento
}
