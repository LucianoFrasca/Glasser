package com.glasser.android.feature.progreso.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaActionSound
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.GlassPalette
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCompactButton
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPreviewSurface
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.entrenamiento.ui.MantenerPantallaEncendida
import com.glasser.android.feature.progreso.data.FotosTemporales
import java.util.concurrent.atomic.AtomicBoolean
import com.glasser.android.feature.entrenamiento.ui.PieDeAccionPrimaria
import com.glasser.android.feature.rutinas.ui.rememberResources
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Si la app puede usar la cámara ahora (docs/diseno/progreso.md 6.3). Lo decide la pantalla: depende del permiso y del equipo. */
enum class PermisoDeCamara {
    /** Todavía no se pidió: se explica para qué se usa antes del diálogo del sistema. */
    SIN_PEDIR,

    /** Lo negó, pero se puede volver a preguntar. */
    DENEGADO,

    /** Lo negó con "no volver a preguntar" (o lo desactivó): solo se activa desde los ajustes. */
    BLOQUEADO,

    /** El equipo no tiene cámara. */
    SIN_CAMARA,

    /** Permiso concedido. */
    CONCEDIDO,
}

/**
 * Pantalla Nueva foto (docs/diseno/progreso.md 4.3 y 6.3): la cámara (CameraX) o la galería (Photo Picker, sin permiso), y la
 * vista previa con confirmación. La foto de la cámara va a un archivo temporal del caché con una URI de un `FileProvider` no
 * exportado y se borra al guardar, al sacar otra y al salir: nunca llega a la galería. El permiso se pide acá, con una
 * explicación antes, y siempre queda la salida a la galería. [onGuardada] recibe si no había conexión, para que Progreso lo diga.
 */
@Composable
fun NuevaFotoScreen(
    onCerrar: () -> Unit,
    onGuardada: (sinConexion: Boolean) -> Unit,
    onRevisarConsentimiento: () -> Unit,
    viewModel: NuevaFotoViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val contexto = LocalContext.current
    val actividad = remember(contexto) { contexto.actividad() }
    val alGuardar by rememberUpdatedState(onGuardada)
    var permiso by rememberSaveable { mutableStateOf(permisoInicial(contexto)) }
    var errorDeCamara by rememberSaveable { mutableStateOf(false) }
    var disparando by remember { mutableStateOf(false) }
    var frontal by rememberSaveable { mutableStateOf(false) }
    // Solo el nombre (nunca la ruta) del temporal de la foto sacada con la cámara: sobrevive a girar la pantalla y se borra al salir.
    var temporal by rememberSaveable { mutableStateOf<String?>(null) }
    // Se apaga al salir: una captura que termina después no publica su archivo, lo borra (D-149).
    val activa = remember { AtomicBoolean(true) }
    val obturador = remember { MediaActionSound() }
    val controlador = remember(contexto) {
        LifecycleCameraController(contexto).apply { setEnabledUseCases(CameraController.IMAGE_CAPTURE) }
    }

    val borrarTemporal = {
        temporal?.let { FotosTemporales.archivo(contexto, it).delete() }
        temporal = null
    }
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        permiso = when {
            concedido -> PermisoDeCamara.CONCEDIDO
            actividad?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true -> PermisoDeCamara.DENEGADO
            else -> PermisoDeCamara.BLOQUEADO
        }
    }
    val elegirDeLaGaleria = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        // Cancelar vuelve a donde estaba, sin mensaje.
        if (uri != null) viewModel.onFotoElegida(uri.toString())
    }
    val abrirGaleria = { elegirDeLaGaleria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val abrirAjustes = {
        contexto.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", contexto.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    // La pantalla queda encendida solo con la cámara abierta (progreso.md 7).
    // La foto es un dato de salud: sin capturas de pantalla ni vista previa en recientes (D-149).
    PantallaProtegida()
    if (state.foto == null && !state.sinConsentimiento && permiso == PermisoDeCamara.CONCEDIDO && !errorDeCamara) MantenerPantallaEncendida()
    // Al volver de los ajustes del sistema el permiso pudo haber cambiado.
    val ciclo = LocalLifecycleOwner.current
    DisposableEffect(ciclo) {
        val observador = LifecycleEventObserver { _, evento ->
            val sinPermiso = permiso == PermisoDeCamara.DENEGADO || permiso == PermisoDeCamara.BLOQUEADO
            if (evento == Lifecycle.Event.ON_RESUME && sinPermiso && tienePermiso(contexto)) permiso = PermisoDeCamara.CONCEDIDO
        }
        ciclo.lifecycle.addObserver(observador)
        onDispose { ciclo.lifecycle.removeObserver(observador) }
    }
    DisposableEffect(Unit) {
        onDispose {
            // Girar la pantalla no cierra la vista previa: el archivo tiene que seguir ahí.
            activa.set(false)
            if (actividad?.isChangingConfigurations != true) temporal?.let { FotosTemporales.archivo(contexto, it).delete() }
            obturador.release()
        }
    }
    LaunchedEffect(Unit) {
        // Sin una vista previa abierta no puede haber nada que conservar: se barre lo que dejó una foto anterior.
        if (state.foto == null) withContext(Dispatchers.IO) { FotosTemporales.limpiar(contexto) }
    }
    LaunchedEffect(controlador) {
        controlador.initializationFuture.addListener(
            { runCatching { controlador.initializationFuture.get() }.onFailure { errorDeCamara = true } },
            ContextCompat.getMainExecutor(contexto),
        )
    }
    LaunchedEffect(frontal) {
        try {
            controlador.cameraSelector = if (frontal) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        } catch (_: IllegalArgumentException) {
            errorDeCamara = true
        } catch (_: IllegalStateException) {
            errorDeCamara = true
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.eventos.collect { evento ->
            when (evento) {
                // La háptica de confirmación es una sola, la de Progreso al mostrar el aviso (D-150).
                is EventoDeNuevaFoto.Guardada -> {
                    borrarTemporal()
                    alGuardar(evento.sinConexion)
                }
            }
        }
    }

    val disparar = {
        if (!disparando) {
            disparando = true
            val archivo = FotosTemporales.nuevo(contexto)
            controlador.takePicture(
                ImageCapture.OutputFileOptions.Builder(archivo).build(),
                ContextCompat.getMainExecutor(contexto),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(resultado: ImageCapture.OutputFileResults) {
                        disparando = false
                        if (!activa.get()) {
                            archivo.delete()
                            return
                        }
                        // El obturador suena cuando la foto se guardó: si la captura falla, no suena.
                        obturador.play(MediaActionSound.SHUTTER_CLICK)
                        temporal = archivo.name
                        viewModel.onFotoElegida(FotosTemporales.uriDe(contexto, archivo).toString())
                    }

                    override fun onError(excepcion: ImageCaptureException) {
                        disparando = false
                        archivo.delete()
                        errorDeCamara = true
                    }
                },
            )
        }
    }

    NuevaFotoContent(
        state = state,
        permiso = permiso,
        errorDeCamara = errorDeCamara,
        puedeGirar = frontalDisponible(contexto),
        vistaPrevia = { modificador -> CamaraDeFoto(controlador, modificador) },
        onCerrar = onCerrar,
        onGaleria = abrirGaleria,
        onDisparar = disparar,
        onGirar = { frontal = !frontal },
        onPedirPermiso = { pedirPermiso.launch(Manifest.permission.CAMERA) },
        onAbrirAjustes = abrirAjustes,
        onReintentarCamara = { errorDeCamara = false },
        onUsar = viewModel::onUsarFoto,
        onRevisarConsentimiento = onRevisarConsentimiento,
        onSacarOtra = {
            borrarTemporal()
            viewModel.onSacarOtra()
        },
    )
}

private fun tienePermiso(contexto: Context): Boolean =
    ContextCompat.checkSelfPermission(contexto, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun frontalDisponible(contexto: Context): Boolean = contexto.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT)

private fun permisoInicial(contexto: Context): PermisoDeCamara = when {
    !contexto.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) -> PermisoDeCamara.SIN_CAMARA
    tienePermiso(contexto) -> PermisoDeCamara.CONCEDIDO
    else -> PermisoDeCamara.SIN_PEDIR
}

/**
 * El contenido de Nueva foto. [vistaPrevia] es la cámara: la pantalla pone la real y los tests, un reemplazo, así lo demás se
 * prueba sin hardware.
 */
@Composable
fun NuevaFotoContent(
    state: NuevaFotoUiState,
    permiso: PermisoDeCamara,
    errorDeCamara: Boolean,
    puedeGirar: Boolean,
    vistaPrevia: @Composable (Modifier) -> Unit,
    onCerrar: () -> Unit,
    onGaleria: () -> Unit,
    onDisparar: () -> Unit,
    onGirar: () -> Unit,
    onPedirPermiso: () -> Unit,
    onAbrirAjustes: () -> Unit,
    onReintentarCamara: () -> Unit,
    onUsar: () -> Unit,
    onRevisarConsentimiento: () -> Unit,
    onSacarOtra: () -> Unit,
) {
    when {
        state.sinConsentimiento -> SinConsentimiento(onCerrar, onRevisarConsentimiento)
        state.foto != null -> VistaPrevia(state, onCerrar = onCerrar, onUsar = onUsar, onSacarOtra = onSacarOtra)
        permiso == PermisoDeCamara.CONCEDIDO && !errorDeCamara ->
            Camara(vistaPrevia, puedeGirar, onCerrar = onCerrar, onGaleria = onGaleria, onDisparar = onDisparar, onGirar = onGirar)
        else -> SinCamara(permiso, errorDeCamara, onCerrar, onGaleria, onPedirPermiso, onAbrirAjustes, onReintentarCamara)
    }
}

/** La cámara a pantalla completa: el disparador abajo y a ancho completo del pulgar, la galería a su izquierda y girar a su derecha. */
@Composable
private fun Camara(
    vistaPrevia: @Composable (Modifier) -> Unit,
    puedeGirar: Boolean,
    onCerrar: () -> Unit,
    onGaleria: () -> Unit,
    onDisparar: () -> Unit,
    onGirar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    Box(modifier = Modifier.fillMaxSize().background(GlassPalette.Black)) {
        vistaPrevia(Modifier.fillMaxSize())
        // Una franja oscura translúcida detrás de los controles: sobre una vista previa clara no se verían (progreso.md 9).
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .background(colors.cameraScrim)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(GlassSpacing.s),
        ) {
            GlassIconButton(
                icon = R.drawable.ic_close,
                contentDescription = stringResource(R.string.progreso_camara_cerrar_cd),
                onClick = onCerrar,
            )
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(colors.cameraScrim)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = GlassSpacing.xxl, vertical = GlassSpacing.l),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassIconButton(
                icon = R.drawable.ic_image,
                contentDescription = stringResource(R.string.progreso_camara_galeria_cd),
                onClick = onGaleria,
            )
            Disparador(onClick = onDisparar)
            if (puedeGirar) {
                GlassIconButton(
                    icon = R.drawable.ic_rotate_camera,
                    contentDescription = stringResource(R.string.progreso_camara_girar_cd),
                    onClick = onGirar,
                )
            } else {
                // Mantiene el disparador centrado sin el botón de girar.
                Spacer(Modifier.size(GlassSpacing.MinTouchTarget))
            }
        }
    }
}

/** El disparador: 72 dp de área táctil, un aro y un círculo llenos en blanco. */
@Composable
private fun Disparador(onClick: () -> Unit) {
    val blanco = GlasserTheme.colors.textPrimary
    val descripcion = stringResource(R.string.progreso_camara_disparar_cd)
    Box(
        // El área táctil es el círculo entero de 72 dp: el `clickable` va antes del aro y del relleno, que lo achicarían a 56 dp.
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = descripcion }
            .border(4.dp, blanco, CircleShape)
            .padding(8.dp)
            .clip(CircleShape)
            .background(blanco),
    )
}

/** Sin consentimiento no se abre la cámara ni la galería: solo el aviso y el camino a la pantalla de consentimiento (spec 6.3). */
@Composable
private fun SinConsentimiento(onCerrar: () -> Unit, onRevisar: () -> Unit) {
    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.progreso_camara_titulo),
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_close,
                        contentDescription = stringResource(R.string.progreso_camara_cerrar_cd),
                        onClick = onCerrar,
                    )
                },
            )
        },
    ) {
        Spacer(Modifier.height(GlassSpacing.s))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.progreso_consentimiento_titulo),
                style = MaterialTheme.typography.titleMedium,
                color = GlasserTheme.colors.textPrimary,
            )
            Spacer(Modifier.height(GlassSpacing.s))
            Text(
                text = stringResource(R.string.progreso_consentimiento_cuerpo),
                style = MaterialTheme.typography.bodyMedium,
                color = GlasserTheme.colors.textSecondary,
            )
            Spacer(Modifier.height(GlassSpacing.l))
            GlassPrimaryButton(text = stringResource(R.string.progreso_consentimiento_boton), onClick = onRevisar)
        }
    }
}

/** Lo que se ve cuando la cámara no se puede usar: el motivo y siempre la salida a la galería (progreso.md 6.3). */
@Composable
private fun SinCamara(
    permiso: PermisoDeCamara,
    errorDeCamara: Boolean,
    onCerrar: () -> Unit,
    onGaleria: () -> Unit,
    onPedirPermiso: () -> Unit,
    onAbrirAjustes: () -> Unit,
    onReintentarCamara: () -> Unit,
) {
    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.progreso_camara_titulo),
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_close,
                        contentDescription = stringResource(R.string.progreso_camara_cerrar_cd),
                        onClick = onCerrar,
                    )
                },
            )
        },
    ) {
        Spacer(Modifier.height(GlassSpacing.s))
        if (errorDeCamara) {
            GlassErrorBanner(message = stringResource(R.string.progreso_camara_error))
            Spacer(Modifier.height(GlassSpacing.m))
            GlassPrimaryButton(text = stringResource(R.string.progreso_camara_galeria_boton), onClick = onGaleria)
            GlassTextButton(text = stringResource(R.string.progreso_reintentar), onClick = onReintentarCamara)
            return@GlassScreen
        }
        val (texto, principal, alPrincipal) = when (permiso) {
            PermisoDeCamara.SIN_PEDIR -> Triple(R.string.progreso_camara_contexto, R.string.progreso_camara_continuar, onPedirPermiso)
            PermisoDeCamara.DENEGADO -> Triple(R.string.progreso_camara_denegada, R.string.progreso_camara_dar_permiso, onPedirPermiso)
            PermisoDeCamara.BLOQUEADO -> Triple(R.string.progreso_camara_bloqueada, R.string.progreso_camara_abrir_ajustes, onAbrirAjustes)
            // Sin cámara la galería es el único camino: no hay un permiso que pedir.
            PermisoDeCamara.SIN_CAMARA, PermisoDeCamara.CONCEDIDO ->
                Triple(R.string.progreso_camara_sin_camara, R.string.progreso_camara_galeria_boton, onGaleria)
        }
        val conGaleriaAparte = permiso != PermisoDeCamara.SIN_CAMARA && permiso != PermisoDeCamara.CONCEDIDO
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(texto),
                style = MaterialTheme.typography.bodyLarge,
                color = GlasserTheme.colors.textPrimary,
            )
            Spacer(Modifier.height(GlassSpacing.l))
            GlassPrimaryButton(text = stringResource(principal), onClick = alPrincipal)
            if (conGaleriaAparte) {
                Spacer(Modifier.height(GlassSpacing.s))
                GlassCompactButton(
                    text = stringResource(R.string.progreso_camara_galeria_boton),
                    onClick = onGaleria,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** La vista previa y la confirmación: la foto, la fecha, el aviso de datos de salud y "Usar esta foto" en el pie. */
@Composable
private fun VistaPrevia(state: NuevaFotoUiState, onCerrar: () -> Unit, onUsar: () -> Unit, onSacarOtra: () -> Unit) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val fecha = "${etiquetaDeDia(state.hoy, state.hoy, resources).lowercase()}, ${fechaCorta(state.hoy)}"
    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.progreso_previa_titulo),
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_close,
                        contentDescription = stringResource(R.string.progreso_camara_cerrar_cd),
                        onClick = onCerrar,
                    )
                },
            )
        },
        bottomBar = {
            PieDeAccionPrimaria {
                Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
                    GlassPrimaryButton(
                        text = stringResource(
                            if (state.guardando) R.string.progreso_previa_preparando else R.string.progreso_previa_usar,
                        ),
                        onClick = onUsar,
                        enabled = state.puedeUsarla,
                    )
                    GlassTextButton(
                        text = stringResource(R.string.progreso_previa_otra),
                        onClick = onSacarOtra,
                        enabled = !state.guardando,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    ) {
        Spacer(Modifier.height(GlassSpacing.s))
        state.errorVisible?.let {
            GlassErrorBanner(message = stringResource(it.mensaje()))
            Spacer(Modifier.height(GlassSpacing.m))
        }
        val descripcion = stringResource(R.string.progreso_previa_imagen_cd)
        AsyncImage(
            model = state.foto,
            contentDescription = descripcion,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 200.dp, max = 420.dp)
                .clip(MaterialTheme.shapes.medium),
        )
        Spacer(Modifier.height(GlassSpacing.m))
        Text(
            text = stringResource(R.string.progreso_previa_fecha, fecha),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textPrimary,
        )
        Text(
            text = stringResource(R.string.progreso_previa_aviso),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(vertical = GlassSpacing.s),
        )
    }
}

private fun ErrorDeFoto.mensaje(): Int = when (this) {
    ErrorDeFoto.LIMITE -> R.string.progreso_error_foto_limite
    ErrorDeFoto.DEMASIADO_PESADA -> R.string.progreso_error_foto_pesada
    ErrorDeFoto.SIN_ESPACIO -> R.string.progreso_error_foto_espacio
    ErrorDeFoto.ILEGIBLE -> R.string.progreso_error_foto_ilegible
    ErrorDeFoto.NO_SE_PUDO_GUARDAR -> R.string.progreso_error_foto_guardar
}

@Preview(name = "Nueva foto: vista previa", widthDp = 360, heightDp = 760)
@Composable
private fun VistaPreviaPreview() {
    GlassPreviewSurface {
        NuevaFotoContent(
            state = NuevaFotoUiState(hoy = LocalDate.of(2026, 10, 30), foto = "content://preview/foto"),
            permiso = PermisoDeCamara.CONCEDIDO,
            errorDeCamara = false,
            puedeGirar = true,
            vistaPrevia = {},
            onCerrar = {},
            onGaleria = {},
            onDisparar = {},
            onGirar = {},
            onPedirPermiso = {},
            onAbrirAjustes = {},
            onReintentarCamara = {},
            onUsar = {},
            onSacarOtra = {},
            onRevisarConsentimiento = {},
        )
    }
}

@Preview(name = "Nueva foto: permiso bloqueado", widthDp = 360, heightDp = 640)
@Composable
private fun PermisoBloqueadoPreview() {
    GlassPreviewSurface {
        NuevaFotoContent(
            state = NuevaFotoUiState(hoy = LocalDate.of(2026, 10, 30)),
            permiso = PermisoDeCamara.BLOQUEADO,
            errorDeCamara = false,
            puedeGirar = true,
            vistaPrevia = {},
            onCerrar = {},
            onGaleria = {},
            onDisparar = {},
            onGirar = {},
            onPedirPermiso = {},
            onAbrirAjustes = {},
            onReintentarCamara = {},
            onUsar = {},
            onSacarOtra = {},
            onRevisarConsentimiento = {},
        )
    }
}
