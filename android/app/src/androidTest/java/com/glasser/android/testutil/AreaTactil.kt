package com.glasser.android.testutil

import android.content.res.Resources
import androidx.compose.ui.test.SemanticsNodeInteraction
import org.junit.Assert.assertTrue

/**
 * El área táctil del elemento mide al menos 48 dp en los dos sentidos (RNF de accesibilidad). Se mira
 * `touchBoundsInRoot` y no el alto del nodo: los botones compactos y los chips se ven de 36 dp pero se tocan
 * en 48 dp (`minimumInteractiveComponentSize`).
 */
fun SemanticsNodeInteraction.assertAreaTactilDe48dp(): SemanticsNodeInteraction {
    val limites = fetchSemanticsNode().touchBoundsInRoot
    val minimo = 48 * Resources.getSystem().displayMetrics.density
    assertTrue(
        "Área táctil de ${limites.width} x ${limites.height} px, mínimo $minimo",
        limites.width >= minimo - 0.5f && limites.height >= minimo - 0.5f,
    )
    return this
}
