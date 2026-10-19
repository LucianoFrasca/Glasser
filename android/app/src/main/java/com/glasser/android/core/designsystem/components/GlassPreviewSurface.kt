package com.glasser.android.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.glasser.android.core.designsystem.GlassGradient
import com.glasser.android.core.designsystem.GlasserTheme

/** Fondo común de las previews: tema más degradé, como se ve en una pantalla real. */
@Composable
internal fun GlassPreviewSurface(content: @Composable ColumnScope.() -> Unit) {
    GlasserTheme {
        Column(
            modifier = Modifier
                .background(GlassGradient.Default.brush())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}
