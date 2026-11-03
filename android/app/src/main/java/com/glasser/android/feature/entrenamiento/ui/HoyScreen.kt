package com.glasser.android.feature.entrenamiento.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCardVariant
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTextButtonTone
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.engagement.ui.StreakCard
import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import com.glasser.android.feature.nutricion.ui.ComidasDeHoy
import com.glasser.android.feature.nutricion.ui.NutricionViewModel
import com.glasser.android.feature.nutricion.ui.TarjetaDeComidasDeHoy
import com.glasser.android.feature.nutricion.ui.comidasDeHoy
import com.glasser.android.feature.rutinas.domain.DiaDeRutina
import com.glasser.android.feature.rutinas.ui.etiquetaDia
import com.glasser.android.feature.rutinas.ui.rememberResources
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Desde esta escala de fuente la acción primaria pasa dentro del scroll para que las barras no se coman la
 * pantalla (Hoy y Resumen) y, en Hoy, "Cerrar sesión" sale de la barra superior y pasa al final del contenido
 * (3.9): la barra mide primero la acción y al título "Hoy" no le queda ancho.
 */
internal const val ESCALA_DE_FUENTE_GRANDE = 1.5f

/** Cuántos ejercicios del día se listan en la tarjeta de Hoy antes de resumir con "y n más". */
private const val EJERCICIOS_VISIBLES = 3

/** "18:32": hora local en 24 h. */
private val FORMATO_DE_HORA: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

/**
 * Pantalla Hoy del alumno: qué día le toca, "Empezá" o "Continuar", el estado de sincronización y,
 * provisoriamente hasta que exista Perfil, el cierre de sesión. [onIrAEntrenar] cambia de pestaña;
 * [onSesionIniciada] abre la sesión recién creada y [onContinuar] la que quedó en curso.
 */
@Composable
fun HoyScreen(
    onIrAEntrenar: () -> Unit,
    onIrANutricion: () -> Unit,
    onIrAProgreso: () -> Unit,
    onIrATuSemana: () -> Unit,
    onSesionIniciada: (entrenamientoId: String, ejercicioRutinaId: String) -> Unit,
    onContinuar: (entrenamientoId: String) -> Unit,
    viewModel: InicioAlumnoViewModel,
    nutricionViewModel: NutricionViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val nutricion by nutricionViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // "Tus comidas de hoy" depende de la fecha local: si cambió el día con la app abierta, se recalcula.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        nutricionViewModel.onPantallaVisible()
        // Zona horaria y racha, con antirrebote de 60 s en el ViewModel (engagement.md 0.2).
        viewModel.onHoyVisible()
    }

    AvisoPorSnackbar(
        eventos = viewModel.sinConexionAlRevisar,
        mensaje = stringResource(R.string.entrenamiento_snackbar_sin_conexion),
        snackbarHostState = snackbarHostState,
    )
    AvisoPorSnackbar(
        eventos = viewModel.errorAlCerrarSesion,
        mensaje = stringResource(R.string.entrenamiento_logout_error),
        snackbarHostState = snackbarHostState,
    )
    AvisosDeInicio(
        eventos = viewModel.eventosDeInicio,
        snackbarHostState = snackbarHostState,
        onSesionIniciada = onSesionIniciada,
    )

    HoyContent(
        state = state,
        snackbarHostState = snackbarHostState,
        comidasDeHoy = nutricion.plan.comidasDeHoy(),
        onIrAEntrenar = onIrAEntrenar,
        onIrANutricion = onIrANutricion,
        onIrAProgreso = onIrAProgreso,
        onVerSemana = onIrATuSemana,
        onReintentarRacha = viewModel::onReintentarRacha,
        onEmpezar = viewModel::onEmpezar,
        onContinuar = onContinuar,
        onReintentar = viewModel::onReintentar,
        onCerrarSesion = viewModel::onCerrarSesion,
        onCancelarCierreDeSesion = viewModel::onCancelarCierreDeSesion,
        onConfirmarCierreDeSesion = viewModel::onConfirmarCierreDeSesion,
    )
}

@Composable
fun HoyContent(
    state: InicioAlumnoUiState,
    comidasDeHoy: ComidasDeHoy?,
    snackbarHostState: SnackbarHostState,
    onIrAEntrenar: () -> Unit,
    onIrANutricion: () -> Unit,
    onIrAProgreso: () -> Unit,
    onVerSemana: () -> Unit = {},
    onReintentarRacha: () -> Unit = {},
    ahora: Instant = Instant.now(),
    onEmpezar: (diaRutinaId: String) -> Unit,
    onContinuar: (entrenamientoId: String) -> Unit,
    onReintentar: () -> Unit,
    onCerrarSesion: () -> Unit,
    onCancelarCierreDeSesion: () -> Unit,
    onConfirmarCierreDeSesion: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val fuenteGrande = LocalDensity.current.fontScale >= ESCALA_DE_FUENTE_GRANDE
    val inicializando = state.rutina == EstadoRutinaAlumno.Inicializando
    val conRutina = state.rutina as? EstadoRutinaAlumno.ConRutina
    // Una sesión en curso se muestra aunque la rutina no esté en el celular: "Continuar" no depende de ella.
    val hayDia = !inicializando && (conRutina != null || state.entrenamiento != null)
    val boton: @Composable () -> Unit = {
        BotonDeSesion(state = state, onEmpezar = onEmpezar, onContinuar = onContinuar)
    }
    val accionDeBarra: (@Composable () -> Unit)? = if (fuenteGrande) {
        null
    } else {
        { BotonCerrarSesion(enabled = !state.cerrandoSesion, onClick = onCerrarSesion) }
    }

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = stringResource(R.string.entrenamiento_hoy_titulo),
                action = accionDeBarra,
            )
        },
        bottomBar = {
            Column {
                SnackbarHost(hostState = snackbarHostState)
                if (hayDia && !fuenteGrande) PieDeAccionPrimaria(boton)
                BarraDeNavegacionAlumno(
                    seleccionado = DestinoAlumno.HOY,
                    onIrAHoy = {},
                    onIrAEntrenar = onIrAEntrenar,
                    onIrANutricion = onIrANutricion,
                    onIrAProgreso = onIrAProgreso,
                )
            }
        },
        // Con rutina el contenido scrollea entero. Sin rutina, el mensaje ocupa el resto y scrollea él.
        scrollable = hayDia,
    ) {
        // Mientras Room no responde no se dibuja nada: ni saludo ni "Todo sincronizado" (3.6).
        if (!inicializando) {
            Spacer(Modifier.height(GlassSpacing.s))
            state.nombre?.let { nombre ->
                Text(
                    text = stringResource(R.string.entrenamiento_hoy_saludo, nombre),
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(GlassSpacing.xs))
            }
            // El banner ocupa el lugar de la fila (0.5); la fila de pendiente queda debajo.
            val indicador = state.indicadorDeEnvio
            if (indicador.registrosRechazados > 0) {
                GlassErrorBanner(
                    message = pluralStringResource(
                        R.plurals.entrenamiento_sync_error,
                        indicador.registrosRechazados,
                        indicador.registrosRechazados,
                    ),
                )
                Spacer(Modifier.height(GlassSpacing.s))
            }
            IndicadorDeSincronizacion(envio = indicador, sinConexion = state.sinConexion)
            Spacer(Modifier.height(GlassSpacing.l))
        }
        if (hayDia) {
            val enCurso = state.entrenamiento
            if (enCurso != null) {
                TarjetaEnCurso(enCurso)
            } else if (conRutina != null) {
                TarjetaDelDia(dia = conRutina.diaSugerido, posicion = conRutina.posicionDiaSugerido + 1)
            }
            comidasDeHoy?.let {
                Spacer(Modifier.height(GlassSpacing.m))
                TarjetaDeComidasDeHoy(comidas = it, onClick = onIrANutricion)
            }
            if (fuenteGrande) {
                // Con fuente grande el botón y "Cerrar sesión" pasan dentro del scroll, para que las barras no se coman la pantalla.
                // "Empezá" va antes de la racha: la tarjeta es alta y, con fuente grande, lo empujaría una pantalla abajo.
                Spacer(Modifier.height(GlassSpacing.l))
                boton()
                Spacer(Modifier.height(GlassSpacing.m))
                StreakCard(estado = state.racha, ahora = ahora, onVerSemana = onVerSemana, onReintentar = onReintentarRacha)
                Spacer(Modifier.height(GlassSpacing.l))
                BotonCerrarSesion(
                    enabled = !state.cerrandoSesion,
                    onClick = onCerrarSesion,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            } else {
                Spacer(Modifier.height(GlassSpacing.m))
                StreakCard(estado = state.racha, ahora = ahora, onVerSemana = onVerSemana, onReintentar = onReintentarRacha)
            }
            Spacer(Modifier.height(GlassSpacing.xxl))
        } else {
            if (!inicializando) comidasDeHoy?.let {
                TarjetaDeComidasDeHoy(comidas = it, onClick = onIrANutricion)
                Spacer(Modifier.height(GlassSpacing.m))
            }
            EstadoSinRutina(
                estado = state.rutina,
                revisando = state.revisando,
                onReintentar = onReintentar,
                alFinal = {
                    Spacer(Modifier.height(GlassSpacing.l))
                    StreakCard(estado = state.racha, ahora = ahora, onVerSemana = onVerSemana, onReintentar = onReintentarRacha)
                    if (fuenteGrande) {
                        Spacer(Modifier.height(GlassSpacing.l))
                        BotonCerrarSesion(enabled = !state.cerrandoSesion, onClick = onCerrarSesion)
                    }
                },
            )
        }
    }

    if (state.confirmandoCierre) {
        DialogoCerrarSesion(
            envio = state.envio,
            hayEntrenamientoEnCurso = state.entrenamiento != null,
            sinConexion = state.cierreSinConexion,
            onCancelar = onCancelarCierreDeSesion,
            onConfirmar = onConfirmarCierreDeSesion,
        )
    }
}

@Composable
private fun BotonCerrarSesion(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassTextButton(
        text = stringResource(R.string.entrenamiento_hoy_cerrar_sesion),
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
    )
}

/**
 * Una línea discreta con el estado de sincronización (docs/diseno/entrenamiento.md 0.5): siempre con texto,
 * sin color como único portador. La unidad es el registro (series y comidas); si solo hay operaciones de la sesión, dice que hay
 * datos sin enviar. Con series rechazadas y nada más que decir no hay línea: lo dice el banner de error.
 */
@Composable
private fun IndicadorDeSincronizacion(envio: EstadoDeEnvio, sinConexion: Boolean) {
    val registros = envio.registrosSinEnviar
    val texto = when {
        sinConexion && registros > 0 ->
            pluralStringResource(R.plurals.entrenamiento_sync_sin_conexion_pendientes, registros, registros)
        sinConexion && envio.hayOtrasOperacionesSinEnviar ->
            stringResource(R.string.entrenamiento_sync_sin_conexion_otras_pendientes)
        sinConexion -> stringResource(R.string.entrenamiento_sync_sin_conexion)
        registros > 0 -> pluralStringResource(R.plurals.entrenamiento_sync_pendientes, registros, registros)
        envio.hayOtrasOperacionesSinEnviar -> stringResource(R.string.entrenamiento_sync_otras_pendientes)
        envio.registrosRechazados == 0 -> stringResource(R.string.entrenamiento_sync_ok)
        else -> return
    }
    val sincronizado = !sinConexion && !envio.hayPendientes && envio.registrosRechazados == 0
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (sincronizado) {
            GlassIcon(icon = R.drawable.ic_check, tint = MaterialTheme.colorScheme.primary, size = 16.dp)
            Spacer(Modifier.width(GlassSpacing.xs))
        }
        Text(
            text = texto,
            style = MaterialTheme.typography.bodySmall,
            color = GlasserTheme.colors.textSecondary,
        )
    }
}

/**
 * "Continuar" si hay una sesión en curso y, si no, "Empezá" el día que toca: `GlassPrimaryButton` de 56 dp
 * a ancho completo (spec 3.9). El nombre accesible empieza con el texto visible. "Empezá" se deshabilita
 * mientras se crea la sesión, para que un segundo toque no cree otra.
 */
@Composable
private fun BotonDeSesion(
    state: InicioAlumnoUiState,
    onEmpezar: (diaRutinaId: String) -> Unit,
    onContinuar: (entrenamientoId: String) -> Unit,
) {
    val resources = rememberResources()
    val enCurso = state.entrenamiento
    val conRutina = state.rutina as? EstadoRutinaAlumno.ConRutina
    if (enCurso != null) {
        val dia = resources.diaHablado(enCurso.posicionDelDia + 1, enCurso.nombreDelDia)
        GlassPrimaryButton(
            text = stringResource(R.string.entrenamiento_continuar),
            onClick = { onContinuar(enCurso.id) },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = resources.getString(R.string.entrenamiento_continuar_cd, dia) },
        )
    } else if (conRutina != null) {
        val dia = conRutina.diaSugerido
        val diaHablado = resources.diaHablado(conRutina.posicionDiaSugerido + 1, dia.nombre)
        GlassPrimaryButton(
            text = stringResource(R.string.entrenamiento_empezar),
            onClick = { onEmpezar(dia.id) },
            enabled = !state.empezando,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = resources.getString(R.string.entrenamiento_empezar_cd, diaHablado) },
        )
    }
}

/** La tarjeta de la sesión en curso: manda la copia del día de la sesión, no la rutina vigente (spec 3.3). */
@Composable
private fun TarjetaEnCurso(entrenamiento: EntrenamientoEnCurso) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val dia = etiquetaDia(entrenamiento.posicionDelDia + 1, entrenamiento.nombreDelDia)
    val progreso = if (entrenamiento.seriesHechas == 0) {
        stringResource(R.string.entrenamiento_hoy_sin_series)
    } else if (entrenamiento.seriesHechas > entrenamiento.seriesTotales) {
        // Con series o ejercicios extra no tiene sentido "14 de 12" (spec 13.6).
        pluralStringResource(
            R.plurals.entrenamiento_hoy_hiciste_mas,
            entrenamiento.seriesHechas,
            entrenamiento.seriesHechas,
        )
    } else {
        pluralStringResource(
            R.plurals.entrenamiento_hoy_progreso,
            entrenamiento.seriesTotales,
            entrenamiento.seriesHechas,
            entrenamiento.seriesTotales,
        )
    }
    val inicio = stringResource(
        R.string.entrenamiento_hoy_empezaste,
        entrenamiento.horaDeInicio.format(FORMATO_DE_HORA),
    )
    val descripcion = resources.getString(
        R.string.entrenamiento_hoy_en_curso_cd,
        resources.diaHablado(entrenamiento.posicionDelDia + 1, entrenamiento.nombreDelDia),
        progreso,
        inicio,
    )

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = descripcion },
        variant = GlassCardVariant.Active,
    ) {
        Text(
            text = stringResource(R.string.entrenamiento_en_curso_etiqueta),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(GlassSpacing.xs))
        Text(
            text = dia,
            style = MaterialTheme.typography.headlineSmall,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(GlassSpacing.s))
        Text(text = progreso, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
        Text(text = inicio, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
    }
}

/** La tarjeta "Te toca": el día sugerido con sus primeros ejercicios. Un solo foco para TalkBack. */
@Composable
private fun TarjetaDelDia(dia: DiaDeRutina, posicion: Int) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val ejercicios = dia.ejercicios
    val visibles = ejercicios.take(EJERCICIOS_VISIBLES)
    val restantes = ejercicios.size - visibles.size
    val cantidad = pluralStringResource(R.plurals.rutinas_ejercicios_cantidad, ejercicios.size, ejercicios.size)
    val nombresHablados = visibles.map { it.nombre }
    val enumeracion = when {
        restantes > 0 -> resources.getString(
            R.string.entrenamiento_lista_mas,
            nombresHablados.joinToString(", "),
            resources.getString(R.string.entrenamiento_hoy_y_mas, restantes),
        )
        nombresHablados.size >= 2 -> resources.getString(
            R.string.entrenamiento_lista_y,
            nombresHablados.dropLast(1).joinToString(", "),
            nombresHablados.last(),
        )
        else -> nombresHablados.joinToString(", ")
    }
    val descripcion = resources.getString(
        R.string.entrenamiento_hoy_tarjeta_cd,
        resources.diaHablado(posicion, dia.nombre),
        cantidad,
        enumeracion,
    )

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = descripcion },
    ) {
        Text(
            text = stringResource(R.string.entrenamiento_te_toca),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(GlassSpacing.xs))
        Text(
            text = etiquetaDia(posicion, dia.nombre),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.textPrimary,
        )
        Text(
            text = cantidad,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(GlassSpacing.m))
        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
            visibles.forEach { ejercicio ->
                Text(
                    text = stringResource(
                        R.string.entrenamiento_hoy_ejercicio,
                        ejercicio.nombre,
                        ejercicio.series,
                        resources.repeticionesCorto(ejercicio.repeticionesMin, ejercicio.repeticionesMax),
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                )
            }
            if (restantes > 0) {
                Text(
                    text = stringResource(R.string.entrenamiento_hoy_y_mas, restantes),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

/**
 * Confirmación de cierre de sesión (0.7). Siempre se pregunta, porque volver a entrar necesita red. El cuerpo
 * se arma con los párrafos que apliquen, en el orden de la spec: siempre, sin conexión, entrenamiento en
 * curso y lo pendiente (con la cantidad de registros, o solo operaciones de la sesión). No hay opción de
 * descartar: los registros sin enviar quedan en el celular. "Cancelar" es la salida segura y recibe el foco
 * inicial.
 */
@Composable
private fun DialogoCerrarSesion(
    envio: EstadoDeEnvio,
    hayEntrenamientoEnCurso: Boolean,
    sinConexion: Boolean,
    onCancelar: () -> Unit,
    onConfirmar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val foco = remember { FocusRequester() }
    GlassDialog(
        onDismiss = onCancelar,
        titulo = stringResource(R.string.entrenamiento_logout_titulo),
        contenido = {
            Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.m)) {
                Parrafo(stringResource(R.string.entrenamiento_logout_siempre), colors.textSecondary)
                if (sinConexion) {
                    Parrafo(stringResource(R.string.entrenamiento_logout_sin_conexion), colors.textSecondary)
                }
                if (hayEntrenamientoEnCurso) {
                    Parrafo(stringResource(R.string.entrenamiento_logout_en_curso), colors.textSecondary)
                }
                if (envio.registrosSinEnviar > 0) {
                    Parrafo(
                        pluralStringResource(
                            R.plurals.entrenamiento_logout_series_pendientes,
                            envio.registrosSinEnviar,
                            envio.registrosSinEnviar,
                        ),
                        colors.textSecondary,
                    )
                } else if (envio.hayOtrasOperacionesSinEnviar) {
                    Parrafo(stringResource(R.string.entrenamiento_logout_otras_pendientes), colors.textSecondary)
                }
            }
        },
        acciones = {
            LaunchedEffect(Unit) { foco.requestFocus() }
            GlassTextButton(
                text = stringResource(R.string.entrenamiento_logout_cancelar),
                onClick = onCancelar,
                tone = GlassTextButtonTone.Accent,
                modifier = Modifier.focusRequester(foco),
            )
            GlassTextButton(
                text = stringResource(R.string.entrenamiento_logout_confirmar),
                onClick = onConfirmar,
            )
        },
    )
}

@Composable
private fun Parrafo(texto: String, color: Color) {
    Text(text = texto, style = MaterialTheme.typography.bodyMedium, color = color)
}

@Preview(name = "Hoy — con rutina", widthDp = 360, heightDp = 640)
@Composable
private fun HoyConRutinaPreview() {
    GlasserTheme {
        HoyContent(
            comidasDeHoy = null,
            state = InicioAlumnoUiState(
                nombre = "Tomás",
                rutina = EstadoRutinaAlumno.ConRutina(rutinaDeEjemplo()),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onIrAEntrenar = {},
            onIrANutricion = {},
            onIrAProgreso = {},
            onEmpezar = {},
            onContinuar = {},
            onReintentar = {},
            onCerrarSesion = {},
            onCancelarCierreDeSesion = {},
            onConfirmarCierreDeSesion = {},
        )
    }
}

@Preview(name = "Hoy — sin rutina, con registros sin enviar", widthDp = 360, heightDp = 640)
@Composable
private fun HoySinRutinaPreview() {
    GlasserTheme {
        HoyContent(
            comidasDeHoy = null,
            state = InicioAlumnoUiState(
                nombre = "Tomás",
                rutina = EstadoRutinaAlumno.SinRutina,
                sinConexion = true,
                envio = EstadoDeEnvio(seriesSinEnviar = 2, hayOtrasOperacionesSinEnviar = false, seriesRechazadas = 1),
                pendienteVisible = true,
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onIrAEntrenar = {},
            onIrANutricion = {},
            onIrAProgreso = {},
            onEmpezar = {},
            onContinuar = {},
            onReintentar = {},
            onCerrarSesion = {},
            onCancelarCierreDeSesion = {},
            onConfirmarCierreDeSesion = {},
        )
    }
}

@Preview(name = "Hoy — con rutina, fuente 200 % a 320 dp", widthDp = 320, heightDp = 640, fontScale = 2f)
@Composable
private fun HoyConRutinaFuenteGrandePreview() {
    GlasserTheme {
        HoyContent(
            comidasDeHoy = null,
            state = InicioAlumnoUiState(
                nombre = "Tomás",
                rutina = EstadoRutinaAlumno.ConRutina(rutinaDeEjemplo()),
            ),
            snackbarHostState = remember { SnackbarHostState() },
            onIrAEntrenar = {},
            onIrANutricion = {},
            onIrAProgreso = {},
            onEmpezar = {},
            onContinuar = {},
            onReintentar = {},
            onCerrarSesion = {},
            onCancelarCierreDeSesion = {},
            onConfirmarCierreDeSesion = {},
        )
    }
}

@Preview(name = "Hoy — sin rutina, fuente 200 % a 320 dp", widthDp = 320, heightDp = 640, fontScale = 2f)
@Composable
private fun HoySinRutinaFuenteGrandePreview() {
    GlasserTheme {
        HoyContent(
            comidasDeHoy = null,
            state = InicioAlumnoUiState(nombre = "Tomás", rutina = EstadoRutinaAlumno.SinRutina),
            snackbarHostState = remember { SnackbarHostState() },
            onIrAEntrenar = {},
            onIrANutricion = {},
            onIrAProgreso = {},
            onEmpezar = {},
            onContinuar = {},
            onReintentar = {},
            onCerrarSesion = {},
            onCancelarCierreDeSesion = {},
            onConfirmarCierreDeSesion = {},
        )
    }
}
