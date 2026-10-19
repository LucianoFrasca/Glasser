package com.glasser.android.core.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.R
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCompactButton
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassNumericField
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassSelectionChip
import com.glasser.android.core.designsystem.components.GlassStepper
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Los componentes interactivos se renderizan con el tema y miden >= 48 dp de área táctil. */
@RunWith(AndroidJUnit4::class)
class DesignSystemComponentsTest {

    @get:Rule
    val rule = createComposeRule()

    private fun setThemedContent(content: @Composable () -> Unit) {
        rule.setContent { GlasserTheme { Column { content() } } }
    }

    private fun SemanticsNodeInteraction.assertTouchTargetIs48dp(): SemanticsNodeInteraction {
        val bounds = fetchSemanticsNode().touchBoundsInRoot
        val minimum = 48 * android.content.res.Resources.getSystem().displayMetrics.density
        assertTrue("Área táctil de ${bounds.width} x ${bounds.height} px, mínimo $minimum", bounds.width >= minimum - 0.5f && bounds.height >= minimum - 0.5f)
        return this
    }

    private fun assertTouchTarget(tag: String) {
        rule.onNodeWithTag(tag).assertIsDisplayed().assertTouchTargetIs48dp()
    }

    @Test
    fun botonesTienenAreaTactilDe48dp() {
        setThemedContent {
            GlassPrimaryButton(text = "iniciar", onClick = {}, modifier = Modifier.testTag("primary"))
            GlassCompactButton(text = "cargar", onClick = {}, modifier = Modifier.testTag("compact"))
            GlassTextButton(text = "ver", onClick = {}, modifier = Modifier.testTag("text"))
            GlassIconButton(
                icon = R.drawable.ic_close,
                contentDescription = "Cerrar",
                onClick = {},
                modifier = Modifier.testTag("icon"),
            )
            GlassIconButton(
                icon = R.drawable.ic_close,
                contentDescription = "Cerrar chico",
                onClick = {},
                compact = true,
                modifier = Modifier.testTag("iconCompact"),
            )
        }
        listOf("primary", "compact", "text", "icon", "iconCompact").forEach(::assertTouchTarget)
    }

    @Test
    fun chipsDeSeleccionTienenAreaTactilDe48dp() {
        setThemedContent {
            GlassSelectionChip(
                text = "Intermedio",
                selected = true,
                onClick = {},
                modifier = Modifier.testTag("selected"),
            )
            GlassSelectionChip(
                text = "Avanzado",
                selected = false,
                onClick = {},
                multiple = true,
                modifier = Modifier.testTag("multiple"),
            )
        }
        listOf("selected", "multiple").forEach(::assertTouchTarget)
    }

    @Test
    fun camposTienenAreaTactilDe48dp() {
        setThemedContent {
            GlassNumericField(
                value = "80",
                onValueChange = {},
                label = "Carga (kg)",
                modifier = Modifier.fillMaxWidth().testTag("numeric"),
            )
            GlassTextField(
                value = "",
                onValueChange = {},
                label = "Contraseña",
                isPassword = true,
                modifier = Modifier.fillMaxWidth().testTag("form"),
            )
            GlassCard(
                modifier = Modifier.fillMaxWidth().testTag("card"),
                onClick = {},
            ) {}
        }
        listOf("numeric", "form", "card").forEach(::assertTouchTarget)
        rule.onNodeWithContentDescription("Mostrar contraseña")
            .assertIsDisplayed()
            .assertTouchTargetIs48dp()
    }

    @Test
    fun botonesDelStepperTienenAreaTactilDe48dpYRespetanLosLimites() {
        var value by mutableDoubleStateOf(8.0)
        setThemedContent {
            GlassStepper(
                value = value,
                onValueChange = { value = it },
                valueText = value.toInt().toString(),
                valueDescription = "${value.toInt()} repeticiones",
                decreaseLabel = "Restar 1 repetición",
                increaseLabel = "Sumar 1 repetición",
                min = 8.0,
                max = 9.0,
            )
        }
        rule.onNodeWithContentDescription("Restar 1 repetición")
            .assertIsDisplayed()
            .assertTouchTargetIs48dp()
            .assertIsNotEnabled()
        rule.onNodeWithContentDescription("Sumar 1 repetición")
            .assertIsDisplayed()
            .assertTouchTargetIs48dp()
            .assertIsEnabled()
            .performClick()
        rule.waitForIdle()
        assertEquals(9.0, value, 0.0)
        rule.onNodeWithContentDescription("Sumar 1 repetición").assertIsNotEnabled()
    }

    @Test
    fun conFuenteAl200PorCientoElAreaTactilSigueSiendoDe48dp() {
        rule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                GlasserTheme {
                    GlassCompactButton(text = "cargar almuerzo", onClick = {}, modifier = Modifier.testTag("compact"))
                }
            }
        }
        assertTouchTarget("compact")
    }
}
