package com.glasser.android.feature.alumnos.ui

import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno

data class ConsentimientoUiState(
    val cargando: Boolean = true,
    val alumnoNombre: String? = null,
    val coachNombre: String? = null,
    val aceptando: Boolean = false,
    val error: ErrorDeAlumno? = null,
    val mostrarDialogoTextoCompleto: Boolean = false,
)
