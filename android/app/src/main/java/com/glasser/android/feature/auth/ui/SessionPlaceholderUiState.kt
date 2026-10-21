package com.glasser.android.feature.auth.ui

import com.glasser.android.feature.auth.domain.Rol

/**
 * Estado de [SessionPlaceholderScreen]. `nombre`/`rol` en `null` es el caso defensivo de
 * `docs/diseno/auth.md` (sesión local no legible): la pantalla muestra un texto fijo en vez de
 * crashear o mostrar "null".
 */
data class SessionPlaceholderUiState(
    val nombre: String?,
    val rol: Rol?,
)
