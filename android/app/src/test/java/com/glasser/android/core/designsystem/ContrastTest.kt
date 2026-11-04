package com.glasser.android.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Verifica los pares de `docs/diseno/sistema-de-diseno.md` sección 2 con los tokens reales del
 * código. Los translúcidos se componen sobre el peor caso: el tope del degradé `Default`.
 * Texto >= 4.5:1; componentes y bordes de campos >= 3:1.
 */
class ContrastTest {

    private val colors = GlassColors.Default
    private val scheme = GlassDarkColorScheme
    private val gradient = GlassGradient.Default

    private val top = gradient.topColor
    private val at38 = gradient.stops[1].second
    private val bottom = gradient.stops.last().second

    private val normalCard = colors.glassNormal.compositeOver(top)
    private val activeCard = colors.glassActive.compositeOver(top)
    private val completedCard = colors.glassCompleted.compositeOver(normalCard)
    private val pendingCard = colors.glassPending.compositeOver(top)
    private val neutralChip = colors.chipNeutralFill.compositeOver(normalCard)
    private val positiveChip = colors.chipPositiveFill.compositeOver(normalCard)
    private val infoChip = colors.chipInfoFill.compositeOver(normalCard)
    private val numericOnCard = colors.fieldFill.compositeOver(normalCard)
    private val numericOnGradient = colors.fieldFill.compositeOver(top)
    private val compactButtonOnCard = colors.compactButtonFill.compositeOver(normalCard)
    private val navigation = colors.navFill.compositeOver(bottom)

    private fun luminance(color: Color): Double {
        fun channel(value: Float): Double {
            val v = value.toDouble()
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    private fun ratio(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun assertAll(minimum: Double, vararg pairs: Triple<String, Color, Color>) {
        val failures = pairs.mapNotNull { (name, foreground, background) ->
            val value = ratio(foreground, background)
            println("%-60s %.2f".format(name, value))
            if (value >= minimum) null else "$name: %.2f (mínimo $minimum)".format(value)
        }
        assertTrue("Contraste insuficiente:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun textoPrimarioCumpleAA() = assertAll(
        4.5,
        Triple("textPrimary / degradé tope", colors.textPrimary, top),
        Triple("textPrimary / tarjeta activa", colors.textPrimary, activeCard),
        Triple("textPrimary / botón secundario sobre tarjeta", colors.textPrimary, compactButtonOnCard),
        Triple("textPrimary / campo numérico sobre tarjeta", colors.textPrimary, numericOnCard),
        Triple("textPrimary / campo numérico sobre degradé tope", colors.textPrimary, numericOnGradient),
    )

    @Test
    fun textoSecundarioCumpleAA() = assertAll(
        4.5,
        Triple("textSecondary / degradé tope", colors.textSecondary, top),
        Triple("textSecondary / tarjeta normal", colors.textSecondary, normalCard),
        Triple("textSecondary / tarjeta activa", colors.textSecondary, activeCard),
        Triple("textSecondary / tarjeta completada", colors.textSecondary, completedCard),
        Triple("textSecondary / tarjeta pendiente", colors.textSecondary, pendingCard),
        Triple("textSecondary / campo numérico sobre tarjeta", colors.textSecondary, numericOnCard),
        Triple("chipNeutralText / chip neutro", colors.chipNeutralText, neutralChip),
    )

    @Test
    fun textoTerciarioCumpleAA() = assertAll(
        4.5,
        Triple("textTertiary / tarjeta normal", colors.textTertiary, normalCard),
        Triple("textTertiary / tarjeta completada", colors.textTertiary, completedCard),
        Triple("textTertiary / tarjeta pendiente", colors.textTertiary, pendingCard),
        Triple("textTertiary / degradé al 38 %", colors.textTertiary, at38),
        Triple("textTertiary / navegación", colors.textTertiary, navigation),
    )

    @Test
    fun limaCumpleAA() = assertAll(
        4.5,
        Triple("primary / degradé tope", scheme.primary, top),
        Triple("primary / tarjeta normal", scheme.primary, normalCard),
        Triple("primary / tarjeta activa", scheme.primary, activeCard),
        Triple("primary / tarjeta pendiente", scheme.primary, pendingCard),
        Triple("primary / tarjeta completada", scheme.primary, completedCard),
        Triple("chipPositiveText / chip positivo", colors.chipPositiveText, positiveChip),
        Triple("primary / navegación", scheme.primary, navigation),
        Triple("onPrimary / primary", scheme.onPrimary, scheme.primary),
    )

    @Test
    fun violetaCumpleAA() = assertAll(
        4.5,
        Triple("onSecondary / secondary", scheme.onSecondary, scheme.secondary),
        Triple("chipInfoText / chip violeta", colors.chipInfoText, infoChip),
    )

    @Test
    fun campoDeFormularioYErrorCumplenAA() = assertAll(
        4.5,
        Triple("formFieldText / formFieldFill", colors.formFieldText, colors.formFieldFill),
        Triple("formFieldHint / formFieldFill", colors.formFieldHint, colors.formFieldFill),
        Triple("onErrorContainer / errorContainer", scheme.onErrorContainer, scheme.errorContainer),
        Triple("onError / error", scheme.onError, scheme.error),
    )

    @Test
    fun componentesCumplen3a1() = assertAll(
        3.0,
        Triple("outline (borde de campo) / degradé tope", scheme.outline.compositeOver(top), top),
        Triple("outline (borde de campo) / tarjeta normal", scheme.outline.compositeOver(normalCard), normalCard),
        Triple("formFieldFill / degradé tope", colors.formFieldFill, top),
        Triple("primary (botón) / degradé tope", scheme.primary, top),
        Triple("focusRing / degradé tope", colors.focusRing, top),
        Triple("macroProtein / tarjeta normal", colors.macroProtein.compositeOver(normalCard), normalCard),
        Triple("macroCarbs / tarjeta normal", colors.macroCarbs, normalCard),
        Triple("macroFat / tarjeta normal", colors.macroFat.compositeOver(normalCard), normalCard),
        Triple("error (borde) / tarjeta normal", scheme.error, normalCard),
        Triple("error (borde) / surface", scheme.error, scheme.surface),
        Triple("errorContainer (anillo) / formFieldFill", scheme.errorContainer, colors.formFieldFill),
    )

    // Progreso (parte 13c, progreso.md 9): la peor foto o vista previa posible es blanca pura.
    private val fotoBlanca = Color.White
    private val franjaDeFecha = colors.photoStrip.compositeOver(fotoBlanca)
    private val franjaDeCamara = colors.cameraScrim.compositeOver(fotoBlanca)
    private val botonDeCamara = colors.iconButtonFill.compositeOver(franjaDeCamara)

    @Test
    fun franjaDeFechaDeLaMiniaturaCumpleAASobreUnaFotoBlanca() = assertAll(
        4.5,
        Triple("textPrimary / franja de fecha sobre foto blanca", colors.textPrimary, franjaDeFecha),
        Triple("textPrimary / franja de fecha sobre foto negra", colors.textPrimary, colors.photoStrip.compositeOver(Color.Black)),
    )

    @Test
    fun controlesDeLaCamaraCumplen3a1SobreUnaVistaPreviaBlanca() = assertAll(
        3.0,
        Triple("ícono de control / botón sobre franja y vista previa blanca", colors.textPrimary, botonDeCamara),
        Triple("disparador / franja sobre vista previa blanca", colors.textPrimary, franjaDeCamara),
    )

    @Test
    fun textosDeProgresoCumplenAASobreLaTarjetaYElDegrade() = assertAll(
        4.5,
        Triple("textPrimary / tarjeta normal (peso actual)", colors.textPrimary, normalCard),
        Triple("textSecondary / tarjeta normal (fecha, marcas)", colors.textSecondary, normalCard),
        Triple("textSecondary / degradé tope (aviso, fila de sincronización)", colors.textSecondary, top),
        Triple("onSurface / surface (diálogos de borrado)", scheme.onSurface, scheme.surface),
        Triple("primary (línea del gráfico) / tarjeta normal", scheme.primary, normalCard),
    )

    // Plan de alimentación del coach (parte 14b, plan-alimentacion.md 0.8): la hoja inferior es `surfaceVariant`.
    private val hojaInferior = scheme.surfaceVariant

    @Test
    fun textosDeEngagementCumplenAA() = assertAll(
        4.5,
        // glassSmall es #080347 al 30 %: antes era blanco 8 % y daba 3,93:1 sobre el tope (D-183). Se cubre todo el degradé.
        Triple("textSecondary / tarjeta Small (racha) en el tope", colors.textSecondary, colors.glassSmall.compositeOver(top)),
        Triple("textSecondary / tarjeta Small (racha) a media altura", colors.textSecondary, colors.glassSmall.compositeOver(at38)),
        Triple("textSecondary / tarjeta Small (racha) al pie", colors.textSecondary, colors.glassSmall.compositeOver(bottom)),
        Triple("textPrimary / tarjeta Small (racha)", colors.textPrimary, colors.glassSmall.compositeOver(top)),
        Triple("chipInfoText / chip Info sobre tarjeta Normal (texto de Sin actividad y tipo de alerta)", colors.chipInfoText, infoChip),
        Triple("textPrimary / alerta vista (Pending)", colors.textPrimary, pendingCard),
    )

    @Test
    fun iconoDeAlertaDelChipInfoCumple3a1() = assertAll(
        3.0,
        Triple("chipInfoText (ic_alert) / chip Info sobre tarjeta Normal", colors.chipInfoText, infoChip),
        Triple("textSecondary (ic_check) / alerta vista (Pending)", colors.textSecondary, pendingCard),
    )

    private val trainingTop = GlassGradient.Training.topColor
    private val smallOnTop = colors.glassSmall.compositeOver(top)
    private val smallOnMid = colors.glassSmall.compositeOver(at38)
    private val smallOnBottom = colors.glassSmall.compositeOver(bottom)

    @Test
    fun limaSobreLaTarjetaSmallCumpleAAEnTodoElDegrade() = assertAll(
        4.5,
        Triple("primary / tarjeta Small en el tope (etiqueta de la racha, cronómetro)", scheme.primary, smallOnTop),
        Triple("primary / tarjeta Small a media altura", scheme.primary, smallOnMid),
        Triple("primary / tarjeta Small al pie", scheme.primary, smallOnBottom),
    )

    @Test
    fun iconosSecundariosSobreLaTarjetaSmallCumplen3a1() = assertAll(
        3.0,
        Triple("textSecondary (ícono) / tarjeta Small en el tope", colors.textSecondary, smallOnTop),
        Triple("textSecondary (ícono) / tarjeta Small a media altura", colors.textSecondary, smallOnMid),
        Triple("textSecondary (ícono) / tarjeta Small al pie", colors.textSecondary, smallOnBottom),
    )

    @Test
    fun tarjetaSmallSobreElDegradeDeEntrenamientoCumpleAA() = assertAll(
        4.5,
        Triple("textSecondary / Small sobre Training tope", colors.textSecondary, colors.glassSmall.compositeOver(trainingTop)),
        Triple("textPrimary / Small sobre Training tope", colors.textPrimary, colors.glassSmall.compositeOver(trainingTop)),
        Triple("primary / Small sobre Training tope", scheme.primary, colors.glassSmall.compositeOver(trainingTop)),
        Triple("textSecondary / Small sobre Training pie", colors.textSecondary, colors.glassSmall.compositeOver(GlassGradient.Training.stops.last().second)),
    )

    @Test
    fun textosDeLaHojaInferiorCumplenAA() = assertAll(
        4.5,
        Triple("textPrimary / hoja inferior (título, porción, cálculo)", colors.textPrimary, hojaInferior),
        Triple("textSecondary / hoja inferior (detalle de la porción)", colors.textSecondary, hojaInferior),
        Triple("primary / hoja inferior (tilde de la opción elegida)", scheme.primary, hojaInferior),
        Triple("textPrimary / fila seleccionable sobre la hoja", colors.textPrimary, colors.glassSmall.compositeOver(hojaInferior)),
        Triple("textSecondary / fila seleccionable sobre la hoja", colors.textSecondary, colors.glassSmall.compositeOver(hojaInferior)),
        Triple("textPrimary / campo numérico sobre la hoja", colors.textPrimary, colors.fieldFill.compositeOver(hojaInferior)),
        Triple("textSecondary / campo numérico sobre la hoja", colors.textSecondary, colors.fieldFill.compositeOver(hojaInferior)),
    )

    @Test
    fun erroresDeLaHojaYDeLasTarjetasDelPlanCumplen3a1() = assertAll(
        3.0,
        Triple("error (borde del campo) / hoja inferior", scheme.error, hojaInferior),
        Triple("outline (borde de campo) / hoja inferior", scheme.outline.compositeOver(hojaInferior), hojaInferior),
        Triple("error (ícono del chip y del banner) / tarjeta normal", scheme.error, normalCard),
    )
}
