package com.glasser.android.feature.engagement.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme

/**
 * [cantidad] tarjetas sin texto mientras responde la red con Room vacío (tope de 10 s). TalkBack las toma como un
 * solo elemento que dice [descripcion] ("Cargando…"); los bloques no se leen.
 */
@Composable
internal fun EsqueletoDeTarjetas(cantidad: Int, descripcion: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = descripcion
                stateDescription = descripcion
                liveRegion = LiveRegionMode.Polite
            },
        verticalArrangement = Arrangement.spacedBy(GlassSpacing.m),
    ) {
        repeat(cantidad) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(GlasserTheme.colors.glassNormal, MaterialTheme.shapes.large),
            )
        }
    }
}
