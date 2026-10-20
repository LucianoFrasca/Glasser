package com.glasser.android.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.glasser.android.BuildConfig
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.gallery.DesignSystemGallery
import com.glasser.android.feature.auth.ui.LoginScreen
import com.glasser.android.feature.auth.ui.SessionPlaceholderScreen
import com.glasser.android.feature.auth.ui.SessionPlaceholderUiState

/**
 * Grafo de navegación raíz de Glasser (parte 5). Arranca en [Splash] mientras se resuelve la
 * primera emisión de `sesionActual()`; desde ahí, un único efecto reactivo decide Login o el
 * destino post-login y los mantiene sincronizados con la sesión (login, logout, sesión vencida).
 * El efecto está indexado por el destino, no por la sesión: si solo cambian los datos del usuario
 * (por ejemplo, un nombre actualizado desde el servidor) no se vuelve a navegar.
 *
 * La galería del sistema de diseño (parte 3) queda como [DesignSystemGalleryDebug]: una ruta
 * extra que solo existe en builds de debug, a la que se llega con un toque largo sobre el título
 * de Login.
 */
@Composable
fun GlasserNavHost(navController: NavHostController = rememberNavController()) {
    val sesionNavViewModel: SesionNavViewModel = hiltViewModel()
    val estado by sesionNavViewModel.estado.collectAsStateWithLifecycle()

    val destino: Any? = when (estado) {
        is InicioState.Cargando -> null
        is InicioState.SinSesion -> Login
        is InicioState.ConSesion -> PostLogin
    }
    LaunchedEffect(destino) {
        if (destino == null) return@LaunchedEffect
        navController.navigate(destino) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
        }
    }

    NavHost(navController = navController, startDestination = Splash) {
        composable<Splash> {
            // Fondo del tema mientras se resuelve la sesión inicial: no hay nada que leer todavía.
            GlassScreen(modifier = Modifier) {}
        }
        composable<Login> {
            LoginScreen(
                onAbrirGaleriaDebug = if (BuildConfig.DEBUG) {
                    { navController.navigate(DesignSystemGalleryDebug) }
                } else {
                    null
                },
            )
        }
        composable<PostLogin> {
            val sesion = (estado as? InicioState.ConSesion)?.sesion
            SessionPlaceholderScreen(
                state = SessionPlaceholderUiState(nombre = sesion?.nombre, rol = sesion?.rol),
            )
        }
        if (BuildConfig.DEBUG) {
            composable<DesignSystemGalleryDebug> {
                DesignSystemGallery(onClose = { navController.popBackStack() })
            }
        }
    }
}
