package com.glasser.android.feature.alumnos.ui

import com.glasser.android.feature.alumnos.domain.Alumno
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno

data class DetalleAlumnoUiState(
    val alumno: Alumno? = null,
    val cargando: Boolean = true,
    val error: ErrorDeAlumno? = null,
    val guardando: Boolean = false,
    val errorGuardado: ErrorDeAlumno? = null,
    val restriccionesEditadas: String? = null,
    val mostrarDialogoBaja: Boolean = false,
    val confirmaBaja: Boolean = false,
    val realizandoBaja: Boolean = false,
    val sinConexion: Boolean = false,
) {
    /** `true` si el campo de restricciones fue editado y difiere del valor guardado. */
    val hayRestriccionesEditadas: Boolean
        get() = restriccionesEditadas != null && restriccionesEditadas != (alumno?.restriccionesSalud ?: "")
}
