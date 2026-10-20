package com.glasser.android

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.navigation.GlasserNavHost
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Fondo oscuro único: íconos de las barras del sistema siempre en claro.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            GlasserTheme {
                // Arranca en auth (parte 5): observa la sesión y decide Login o el destino
                // post-login. La galería del sistema de diseño (parte 3) sigue disponible como
                // una ruta extra de debug (ver GlasserNavHost), no se borró.
                GlasserNavHost()
            }
        }
    }
}
