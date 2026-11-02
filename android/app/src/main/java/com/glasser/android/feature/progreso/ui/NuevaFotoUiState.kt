package com.glasser.android.feature.progreso.ui

import com.glasser.android.feature.progreso.domain.LimitesProgreso
import java.time.LocalDate

/** Por qué no se pudo guardar la foto (docs/diseno/progreso.md 6.3). */
enum class ErrorDeFoto {
    /** El alumno ya tiene 100 fotos. */
    LIMITE,

    /** Sigue pasando de 5 MB después de comprimirla. */
    DEMASIADO_PESADA,

    /** El celular no tiene espacio para guardarla. */
    SIN_ESPACIO,

    /** El archivo elegido no se puede leer como imagen. */
    ILEGIBLE,

    /** Cualquier otro motivo: no se guardó nada. */
    NO_SE_PUDO_GUARDAR,
}

/**
 * Estado de Nueva foto, el paso de vista previa y confirmación (docs/diseno/progreso.md 6.3). La cámara y el permiso son
 * de la pantalla: dependen de Android.
 *
 * @property foto la `content://` de la foto sacada o elegida, o `null` mientras se está en la cámara.
 * @property fotosGuardadas cuántas fotos tiene ya el alumno, para avisar del tope antes de guardar.
 * @property sinConsentimiento el alumno todavía no aceptó el consentimiento (marca local, D-146): no se abre la cámara ni la galería.
 * @property guardando se está comprimiendo y guardando: "Usar esta foto" dice "Preparando foto…" y no responde.
 */
data class NuevaFotoUiState(
    val hoy: LocalDate,
    val foto: String? = null,
    val fotosGuardadas: Int = 0,
    val guardando: Boolean = false,
    val error: ErrorDeFoto? = null,
    val sinConsentimiento: Boolean = false,
) {
    val limiteAlcanzado: Boolean get() = fotosGuardadas >= LimitesProgreso.FOTOS_MAX

    /** El error que se ve en la vista previa: el del tope sale antes de intentar guardar. */
    val errorVisible: ErrorDeFoto? get() = error ?: ErrorDeFoto.LIMITE.takeIf { limiteAlcanzado && foto != null }

    val puedeUsarla: Boolean get() = foto != null && !guardando && !limiteAlcanzado && !sinConsentimiento
}

/** Avisos de una sola vez de Nueva foto. */
sealed interface EventoDeNuevaFoto {

    /** La foto quedó guardada en el celular y en la cola. [sinConexion]: el aviso agrega que se sube cuando vuelva la red. */
    data class Guardada(val sinConexion: Boolean) : EventoDeNuevaFoto
}
