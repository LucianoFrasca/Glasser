package com.glasser.android.feature.alumnos.ui

import com.glasser.android.feature.alumnos.domain.AltaAlumnoResult
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno

data class AltaAlumnoUiState(
    val nombre: String = "",
    val email: String = "",
    val restriccionesSalud: String = "",
    val errorNombre: Boolean = false,
    val errorEmailVacio: Boolean = false,
    val errorEmailFormato: Boolean = false,
    val errorEmailEnUso: Boolean = false,
    val errorGeneral: ErrorDeAlumno? = null,
    val enviando: Boolean = false,
    val sinConexion: Boolean = false,
    /** Resultado del alta exitosa; no null indica que se debe navegar a ConfirmacionAlta. */
    val altaExitosa: AltaAlumnoResult? = null,
) {
    val puedeEnviar: Boolean
        get() = nombre.isNotBlank() && email.isNotBlank() && !enviando && !sinConexion
}
