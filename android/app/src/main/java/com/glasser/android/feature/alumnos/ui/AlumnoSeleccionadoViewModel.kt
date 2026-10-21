package com.glasser.android.feature.alumnos.ui

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * ViewModel de nivel de grafo de navegación. Guarda el id del alumno seleccionado para que
 * [DetalleAlumnoViewModel] lo lea sin pasar argumentos por la ruta (ver Routes.kt: las rutas no
 * llevan argumentos).
 *
 * Nota: se declara con @HiltViewModel para poder inyectarlo con hiltViewModel() en el NavHost.
 * El NavHost lo obtiene con viewModelStoreOwner = navController.currentBackStackEntry del padre,
 * o simplemente como ViewModel del NavHost; ver GlasserNavHost.kt.
 */
@HiltViewModel
class AlumnoSeleccionadoViewModel @Inject constructor() : ViewModel() {

    private val _alumnoId = MutableStateFlow<String?>(null)
    val alumnoId: StateFlow<String?> = _alumnoId.asStateFlow()

    fun seleccionar(id: String) {
        _alumnoId.value = id
    }
}
