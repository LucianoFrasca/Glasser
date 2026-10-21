package com.glasser.android.feature.alumnos.ui

import com.glasser.android.feature.alumnos.domain.Alumno
import com.glasser.android.feature.alumnos.domain.ErrorDeAlumno
import com.glasser.android.feature.alumnos.domain.EstadoAlumno

data class ListadoAlumnosUiState(
    val lista: List<Alumno> = emptyList(),
    val filtroBusqueda: String = "",
    val filtroEstado: EstadoAlumno? = null,
    val cargando: Boolean = true,
    val errorSincro: ErrorDeAlumno? = null,
) {
    /** Lista filtrada en el cliente, sin red. */
    val listaFiltrada: List<Alumno>
        get() {
            var resultado = lista
            if (filtroEstado != null) {
                resultado = resultado.filter { it.estado == filtroEstado }
            }
            if (filtroBusqueda.isNotBlank()) {
                val termino = filtroBusqueda.trim().lowercase()
                resultado = resultado.filter {
                    it.nombre.lowercase().contains(termino) || it.email.lowercase().contains(termino)
                }
            }
            return resultado
        }

    val sinResultadosDeBusqueda: Boolean
        get() = lista.isNotEmpty() && listaFiltrada.isEmpty() && filtroBusqueda.isNotBlank()
}
