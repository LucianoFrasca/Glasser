package com.glasser.android.feature.auth.ui

import androidx.lifecycle.ViewModel
import com.glasser.android.feature.auth.domain.AvisoDeCuentaEliminada
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

/** Los avisos de una sola vez que Login muestra al aparecer, como el de la cuenta recién eliminada. */
@HiltViewModel
class AvisosDeLoginViewModel @Inject constructor(
    avisoDeCuentaEliminada: AvisoDeCuentaEliminada,
) : ViewModel() {

    val cuentaEliminada: Flow<Unit> = avisoDeCuentaEliminada.avisos
}
