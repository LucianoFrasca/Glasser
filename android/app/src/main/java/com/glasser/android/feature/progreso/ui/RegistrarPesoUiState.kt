package com.glasser.android.feature.progreso.ui

import com.glasser.android.feature.progreso.domain.ErrorDeProgreso
import com.glasser.android.feature.progreso.domain.decimasDeKg
import java.time.LocalDate
import kotlin.math.abs

/** Cuánto tiene que distar el peso del último para avisar que es muy distinto (progreso.md 6.2). No bloquea. */
internal const val DIFERENCIA_QUE_AVISA_EN_DECIMAS = 100

/** Cuántos días ofrece el selector de "Otro día": hoy y los 6 anteriores. */
internal const val DIAS_DEL_SELECTOR = 7

/** Lo que dice el campo de peso, ya validado contra las reglas del dominio. */
sealed interface PesoIngresado {
    data object Vacio : PesoIngresado
    data object NoEsNumero : PesoIngresado
    data object DemasiadosDecimales : PesoIngresado
    data object FueraDeRango : PesoIngresado

    /** Un peso que se puede guardar, en décimas de kg. */
    data class Valido(val decimas: Int) : PesoIngresado
}

/** Valida [texto] como el peso del alumno con las mismas reglas que el repositorio. */
internal fun validarPeso(texto: String): PesoIngresado = when (val kg = interpretarKg(texto)) {
    KgTipeado.Vacio -> PesoIngresado.Vacio
    KgTipeado.Invalido -> PesoIngresado.NoEsNumero
    is KgTipeado.Numero -> decimasDeKg(kg.kg).fold(
        onSuccess = { PesoIngresado.Valido(it) },
        onFailure = {
            if (it is ErrorDeProgreso.PesoConDemasiadosDecimales) PesoIngresado.DemasiadosDecimales else PesoIngresado.FueraDeRango
        },
    )
}

/**
 * Estado de Registrar peso (docs/diseno/progreso.md 6.2).
 *
 * @property cargado ya se leyó el último peso para precargar el campo.
 * @property pesoDelDia el peso que ya hay cargado en [fecha], en décimas: se reemplaza al guardar.
 * @property ultimoPesoDecimas el peso más reciente, para el aviso de "muy distinto" y para el stepper.
 * @property errorAlGuardar no se pudo guardar en el celular (raro): el valor se conserva.
 */
data class RegistrarPesoUiState(
    val hoy: LocalDate,
    val fecha: LocalDate = hoy,
    val texto: String = "",
    val cargado: Boolean = false,
    val pesoDelDia: Int? = null,
    val ultimoPesoDecimas: Int? = null,
    val guardando: Boolean = false,
    val errorAlGuardar: Boolean = false,
) {
    /** Los días que se pueden elegir, de hoy hacia atrás. */
    val dias: List<LocalDate> get() = (0 until DIAS_DEL_SELECTOR).map { hoy.minusDays(it.toLong()) }

    val peso: PesoIngresado get() = validarPeso(texto)

    /** Un peso válido que dista mucho del último. */
    val muyDistinto: Boolean
        get() {
            val valido = (peso as? PesoIngresado.Valido)?.decimas ?: return false
            val ultimo = ultimoPesoDecimas ?: return false
            return abs(valido - ultimo) > DIFERENCIA_QUE_AVISA_EN_DECIMAS
        }

    val puedeGuardar: Boolean get() = cargado && !guardando && peso is PesoIngresado.Valido

    /** De dónde parte el stepper cuando el campo está vacío o inválido. */
    val baseDelStepperDecimas: Int
        get() = (peso as? PesoIngresado.Valido)?.decimas ?: ultimoPesoDecimas ?: PESO_DE_PARTIDA_EN_DECIMAS
}

/** Donde arranca el stepper de un alumno sin ningún peso: 70 kg, dentro del rango. */
internal const val PESO_DE_PARTIDA_EN_DECIMAS = 700

/** Avisos de una sola vez de Registrar peso. */
sealed interface EventoDeRegistrarPeso {

    /** El peso quedó en Room y en la cola. [sinConexion]: el aviso agrega que se sube cuando vuelva la red. */
    data class Guardado(val sinConexion: Boolean) : EventoDeRegistrarPeso
}

