package com.glasser.android.feature.nutricion.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextButtonTone
import com.glasser.android.core.designsystem.components.GlassTextField
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.entrenamiento.ui.MantenerPantallaEncendida
import com.glasser.android.feature.entrenamiento.ui.PieDeAccionPrimaria
import com.glasser.android.feature.nutricion.domain.Alimento

/** Alto mínimo de la vista previa con fuente grande: el pie crece y la cámara cede hasta acá (spec 6.9). */
private val ALTO_MINIMO_DE_LA_CAMARA = 200.dp

/**
 * Pantalla Escáner de código de barras (docs/diseno/nutricion.md 6). [onEncontrado] recibe el alimento de un código
 * conocido; [onCargarAMano] abre la Carga manual con el código que no se conoce (o sin código); [onAtras] vuelve a
 * la Búsqueda. Pide el permiso de la cámara acá, con una explicación antes, y sin la cámara todo se puede hacer
 * escribiendo el código.
 */
@Composable
fun EscanerScreen(
    onAtras: () -> Unit,
    onEncontrado: (Alimento) -> Unit,
    onCargarAMano: (codigo: String?) -> Unit,
    viewModel: EscanerViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val contexto = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val alEncontrar by rememberUpdatedState(onEncontrado)
    var acceso by remember { mutableStateOf(accesoInicial(contexto)) }
    var linternaDisponible by remember { mutableStateOf(false) }
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        acceso = if (concedido) AccesoALaCamara.CONCEDIDO else AccesoALaCamara.DENEGADO
    }
    val abrirAjustes = {
        contexto.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", contexto.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    MantenerPantallaEncendida()
    // Al volver de los ajustes del sistema, el permiso pudo haber cambiado.
    val ciclo = LocalLifecycleOwner.current
    DisposableEffect(ciclo) {
        val observador = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_RESUME && acceso == AccesoALaCamara.DENEGADO && tienePermiso(contexto)) {
                acceso = AccesoALaCamara.CONCEDIDO
            }
        }
        ciclo.lifecycle.addObserver(observador)
        onDispose { ciclo.lifecycle.removeObserver(observador) }
    }
    LaunchedEffect(viewModel) { viewModel.encontrado.collect { alEncontrar(it) } }
    // La confirmación de una lectura es la háptica, nunca un sonido (spec 6.7).
    LaunchedEffect(state.etapa == EtapaDelEscaneo.Buscando) {
        if (state.etapa == EtapaDelEscaneo.Buscando) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
    }

    EscanerContent(
        state = state,
        acceso = acceso,
        linternaDisponible = linternaDisponible,
        vistaPrevia = { modificador ->
            CamaraDeEscaneo(
                linterna = state.linterna,
                onCodigo = viewModel::onCodigoLeido,
                onLinternaDisponible = { linternaDisponible = it },
                onSinCamara = { acceso = AccesoALaCamara.SIN_CAMARA },
                modifier = modificador,
            )
        },
        onAtras = onAtras,
        onPedirPermiso = { pedirPermiso.launch(Manifest.permission.CAMERA) },
        onAbrirAjustes = abrirAjustes,
        onLinterna = viewModel::onLinternaChange,
        onEscribirCodigo = viewModel::onEscribirCodigo,
        onCodigoEscritoChange = viewModel::onCodigoEscritoChange,
        onBuscarCodigoEscrito = viewModel::onBuscarCodigoEscrito,
        onCerrarEscribir = viewModel::onCerrarEscribir,
        onCancelar = viewModel::onCancelar,
        onEscanearOtro = viewModel::onEscanearOtro,
        onCargarAMano = onCargarAMano,
    )
}

private fun tienePermiso(contexto: Context): Boolean =
    ContextCompat.checkSelfPermission(contexto, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun accesoInicial(contexto: Context): AccesoALaCamara = when {
    !contexto.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) -> AccesoALaCamara.SIN_CAMARA
    tienePermiso(contexto) -> AccesoALaCamara.CONCEDIDO
    else -> AccesoALaCamara.SIN_PEDIR
}

/**
 * El contenido del Escáner. [vistaPrevia] es la cámara: la pantalla pone la real y los tests, un reemplazo, así lo
 * demás se prueba sin hardware.
 */
@Composable
fun EscanerContent(
    state: EscanerUiState,
    acceso: AccesoALaCamara,
    linternaDisponible: Boolean,
    vistaPrevia: @Composable (Modifier) -> Unit,
    onAtras: () -> Unit,
    onPedirPermiso: () -> Unit,
    onAbrirAjustes: () -> Unit,
    onLinterna: () -> Unit,
    onEscribirCodigo: () -> Unit,
    onCodigoEscritoChange: (String) -> Unit,
    onBuscarCodigoEscrito: () -> Unit,
    onCerrarEscribir: () -> Unit,
    onCancelar: () -> Unit,
    onEscanearOtro: () -> Unit,
    onCargarAMano: (codigo: String?) -> Unit,
) {
    val apuntandoConCamara = state.etapa == EtapaDelEscaneo.Apuntando && acceso == AccesoALaCamara.CONCEDIDO

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.nutricion_escaner_titulo),
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_close,
                        contentDescription = stringResource(R.string.nutricion_escaner_cerrar_cd),
                        onClick = onAtras,
                    )
                },
                action = {
                    if (apuntandoConCamara && linternaDisponible) {
                        GlassIconButton(
                            icon = R.drawable.ic_flashlight,
                            contentDescription = stringResource(
                                if (state.linterna) R.string.nutricion_escaner_apagar_linterna else R.string.nutricion_escaner_prender_linterna,
                            ),
                            onClick = onLinterna,
                        )
                    }
                },
            )
        },
        scrollable = false,
    ) {
        when (val etapa = state.etapa) {
            EtapaDelEscaneo.Buscando -> PanelBuscando(onCancelar)
            is EtapaDelEscaneo.Desconocido -> PanelSinResultado(
                titulo = R.string.nutricion_escaner_desconocido_titulo,
                cuerpo = R.string.nutricion_escaner_desconocido_cuerpo,
                codigo = etapa.codigo,
                onCargarAMano = onCargarAMano,
                onEscanearOtro = onEscanearOtro,
            )
            is EtapaDelEscaneo.SinConexion -> PanelSinResultado(
                titulo = R.string.nutricion_escaner_sin_conexion_titulo,
                cuerpo = R.string.nutricion_escaner_sin_conexion_cuerpo,
                codigo = etapa.codigo,
                onCargarAMano = onCargarAMano,
                onEscanearOtro = onEscanearOtro,
            )
            is EtapaDelEscaneo.ErrorDeBusqueda -> PanelSinResultado(
                titulo = R.string.nutricion_escaner_error_titulo,
                cuerpo = R.string.nutricion_escaner_error_cuerpo,
                codigo = etapa.codigo,
                onCargarAMano = onCargarAMano,
                onEscanearOtro = onEscanearOtro,
            )
            EtapaDelEscaneo.Apuntando -> when (acceso) {
                AccesoALaCamara.CONCEDIDO -> Apuntando(state, vistaPrevia, onEscribirCodigo, onCargarAMano)
                AccesoALaCamara.SIN_PEDIR -> PanelDeAcceso(
                    titulo = R.string.nutricion_escaner_permiso_titulo,
                    cuerpo = R.string.nutricion_escaner_permiso_cuerpo,
                    principal = R.string.nutricion_escaner_permitir,
                    onPrincipal = onPedirPermiso,
                    secundario = R.string.nutricion_escaner_escribir,
                    onSecundario = onEscribirCodigo,
                    onCargarAMano = onCargarAMano,
                )
                AccesoALaCamara.DENEGADO -> PanelDeAcceso(
                    titulo = R.string.nutricion_escaner_denegado_titulo,
                    cuerpo = R.string.nutricion_escaner_denegado_cuerpo,
                    principal = R.string.nutricion_escaner_escribir,
                    onPrincipal = onEscribirCodigo,
                    secundario = R.string.nutricion_escaner_abrir_ajustes,
                    onSecundario = onAbrirAjustes,
                    onCargarAMano = onCargarAMano,
                )
                AccesoALaCamara.SIN_CAMARA -> PanelDeAcceso(
                    titulo = R.string.nutricion_escaner_sin_camara_titulo,
                    cuerpo = R.string.nutricion_escaner_sin_camara_cuerpo,
                    principal = R.string.nutricion_escaner_escribir,
                    onPrincipal = onEscribirCodigo,
                    secundario = null,
                    onSecundario = {},
                    onCargarAMano = onCargarAMano,
                )
            }
        }
    }

    if (state.escribiendoCodigo) {
        DialogoDelCodigo(
            codigo = state.codigoEscrito,
            invalido = state.codigoEscritoInvalido,
            onCodigoChange = onCodigoEscritoChange,
            onBuscar = onBuscarCodigoEscrito,
            onCancelar = onCerrarEscribir,
        )
    }
}

/** La cámara en vivo con el marco de lectura y, al pie, las salidas sin cámara (spec 6.4). */
@Composable
private fun ColumnScope.Apuntando(
    state: EscanerUiState,
    vistaPrevia: @Composable (Modifier) -> Unit,
    onEscribirCodigo: () -> Unit,
    onCargarAMano: (String?) -> Unit,
) {
    val ayuda = stringResource(
        if (state.pocaLuz) R.string.nutricion_escaner_poca_luz else R.string.nutricion_escaner_ayuda,
    )
    val anuncio = if (state.pocaLuz) ayuda else stringResource(R.string.nutricion_escaner_camara_activa, ayuda)
    val colors = GlasserTheme.colors

    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .heightIn(min = ALTO_MINIMO_DE_LA_CAMARA)
            .clip(RoundedCornerShape(16.dp)),
    ) {
        // La imagen de la cámara es decorativa para TalkBack: lo que importa lo dice el texto de ayuda.
        vistaPrevia(Modifier.fillMaxSize().clearAndSetSemantics {})
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.8f)
                .aspectRatio(1.6f)
                .border(BorderStroke(3.dp, MaterialTheme.colorScheme.primary), RoundedCornerShape(16.dp))
                .clearAndSetSemantics {},
        )
        Text(
            text = ayuda,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.scrim)
                .padding(GlassSpacing.m)
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = anuncio
                },
        )
    }
    PieDeAccionPrimaria {
        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            GlassPrimaryButton(
                text = stringResource(R.string.nutricion_escaner_escribir),
                onClick = onEscribirCodigo,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(GlassSpacing.xs))
            GlassTextButton(
                text = stringResource(R.string.nutricion_escaner_cargar_el_alimento),
                onClick = { onCargarAMano(null) },
            )
        }
    }
}

/** "Buscando el alimento…", con la salida "Cancelar" (spec 6.6): ninguna espera pasa de 5 s sin una salida. */
@Composable
private fun ColumnScope.PanelBuscando(onCancelar: () -> Unit) {
    val anuncio = stringResource(R.string.nutricion_escaner_leido)
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.clearAndSetSemantics {})
        Spacer(Modifier.height(GlassSpacing.m))
        Text(
            text = stringResource(R.string.nutricion_escaner_buscando),
            style = MaterialTheme.typography.titleMedium,
            color = GlasserTheme.colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = anuncio
            },
        )
        Spacer(Modifier.height(GlassSpacing.l))
        GlassTextButton(text = stringResource(R.string.nutricion_escaner_cancelar), onClick = onCancelar)
    }
}

/** Un código que no se pudo resolver: "Cargar a mano" con el código ya completado, o "Escanear otro". */
@Composable
private fun ColumnScope.PanelSinResultado(
    titulo: Int,
    cuerpo: Int,
    codigo: String,
    onCargarAMano: (String?) -> Unit,
    onEscanearOtro: () -> Unit,
) {
    PanelCentrado(titulo = titulo, cuerpo = cuerpo) {
        GlassPrimaryButton(
            text = stringResource(R.string.nutricion_escaner_cargar_a_mano),
            onClick = { onCargarAMano(codigo) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(GlassSpacing.xs))
        GlassTextButton(text = stringResource(R.string.nutricion_escaner_escanear_otro), onClick = onEscanearOtro)
    }
}

/** Sin cámara disponible: pedir el permiso, o escribir el código, que cubre todo el flujo (spec 6.9). */
@Composable
private fun ColumnScope.PanelDeAcceso(
    titulo: Int,
    cuerpo: Int,
    principal: Int,
    onPrincipal: () -> Unit,
    secundario: Int?,
    onSecundario: () -> Unit,
    onCargarAMano: (String?) -> Unit,
) {
    PanelCentrado(titulo = titulo, cuerpo = cuerpo) {
        GlassPrimaryButton(text = stringResource(principal), onClick = onPrincipal, modifier = Modifier.fillMaxWidth())
        if (secundario != null) {
            Spacer(Modifier.height(GlassSpacing.xs))
            GlassTextButton(text = stringResource(secundario), onClick = onSecundario)
        }
        Spacer(Modifier.height(GlassSpacing.xs))
        GlassTextButton(
            text = stringResource(R.string.nutricion_escaner_cargar_el_alimento),
            onClick = { onCargarAMano(null) },
        )
    }
}

/** Título, cuerpo y botones centrados en lo que queda de la pantalla; con fuente grande scrollea. */
@Composable
private fun ColumnScope.PanelCentrado(
    titulo: Int,
    cuerpo: Int,
    botones: @Composable ColumnScope.() -> Unit,
) {
    val colors = GlasserTheme.colors
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(titulo),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
        )
        Spacer(Modifier.height(GlassSpacing.s))
        Text(
            text = stringResource(cuerpo),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(GlassSpacing.l))
        botones()
    }
}

/** "Escribí el código": solo dígitos, de 8 a 14, validado antes de consultar (spec 6.7). */
@Composable
private fun DialogoDelCodigo(
    codigo: String,
    invalido: Boolean,
    onCodigoChange: (String) -> Unit,
    onBuscar: () -> Unit,
    onCancelar: () -> Unit,
) {
    GlassDialog(
        onDismiss = onCancelar,
        titulo = stringResource(R.string.nutricion_escaner_dialogo_titulo),
        contenido = {
            GlassTextField(
                value = codigo,
                onValueChange = onCodigoChange,
                label = stringResource(R.string.nutricion_escaner_dialogo_etiqueta),
                hint = stringResource(R.string.nutricion_escaner_dialogo_hint),
                errorMessage = if (invalido) stringResource(R.string.nutricion_escaner_dialogo_error) else null,
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done,
                onDone = onBuscar,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        acciones = {
            GlassTextButton(text = stringResource(R.string.nutricion_escaner_cancelar), onClick = onCancelar)
            GlassTextButton(
                text = stringResource(R.string.nutricion_escaner_buscar),
                onClick = onBuscar,
                tone = GlassTextButtonTone.Accent,
            )
        },
    )
}

@Composable
private fun PreviewDelEscaner(state: EscanerUiState, acceso: AccesoALaCamara = AccesoALaCamara.CONCEDIDO) {
    GlasserTheme {
        EscanerContent(
            state = state,
            acceso = acceso,
            linternaDisponible = true,
            vistaPrevia = { modificador -> Box(modificador.background(MaterialTheme.colorScheme.surfaceVariant)) },
            onAtras = {},
            onPedirPermiso = {},
            onAbrirAjustes = {},
            onLinterna = {},
            onEscribirCodigo = {},
            onCodigoEscritoChange = {},
            onBuscarCodigoEscrito = {},
            onCerrarEscribir = {},
            onCancelar = {},
            onEscanearOtro = {},
            onCargarAMano = {},
        )
    }
}

@Preview(name = "Escáner - apuntando", widthDp = 360, heightDp = 720)
@Composable
private fun EscanerApuntandoPreview() = PreviewDelEscaner(EscanerUiState())

@Preview(name = "Escáner - permiso", widthDp = 360, heightDp = 720)
@Composable
private fun EscanerPermisoPreview() = PreviewDelEscaner(EscanerUiState(), AccesoALaCamara.SIN_PEDIR)

@Preview(name = "Escáner - código desconocido, fuente 200 % a 320 dp", widthDp = 320, heightDp = 640, fontScale = 2f)
@Composable
private fun EscanerDesconocidoPreview() = PreviewDelEscaner(EscanerUiState(etapa = EtapaDelEscaneo.Desconocido("7790040123456")))
