package com.glasser.android.feature.rutinas.ui

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassCard
import com.glasser.android.core.designsystem.components.GlassCompactButton
import com.glasser.android.core.designsystem.components.GlassDestructiveButton
import com.glasser.android.core.designsystem.components.GlassDialog
import com.glasser.android.core.designsystem.components.GlassErrorBanner
import com.glasser.android.core.designsystem.components.GlassIcon
import com.glasser.android.core.designsystem.components.GlassIconButton
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.components.GlassStatusChip
import com.glasser.android.core.designsystem.components.GlassStatusTone
import com.glasser.android.core.designsystem.components.GlassTextButton
import com.glasser.android.core.designsystem.components.GlassTopBar
import com.glasser.android.feature.rutinas.domain.BorradorDia
import com.glasser.android.feature.rutinas.domain.BorradorEjercicio
import com.glasser.android.feature.rutinas.domain.BorradorRutina
import com.glasser.android.feature.rutinas.domain.Ejercicio
import com.glasser.android.feature.rutinas.domain.GrupoMuscular
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Cantidad de problemas que se enumeran en el aviso antes de resumir con "y n más". */
private const val PROBLEMAS_VISIBLES = 3

private val LOCALE_AR: Locale = Locale.forLanguageTag("es-AR")

/**
 * Pantalla A del constructor: la lista de días de la rutina. [onSalir] abandona todo el constructor
 * (el borrador se descarta, o ya se guardó); [onAbrirDia] navega a la pantalla del día abierto en el
 * ViewModel; [onVolverAAlumnos] sale cuando el alumno ya no está disponible.
 */
@Composable
fun RutinaDiasScreen(
    onSalir: () -> Unit,
    onAbrirDia: () -> Unit,
    onVolverAAlumnos: () -> Unit,
    viewModel: ConstructorRutinaViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var mostrarDescartar by rememberSaveable { mutableStateOf(false) }
    val resources = rememberResources()
    val haptic = LocalHapticFeedback.current
    val avisarMovimiento = rememberAvisoDeMovimiento(haptic)

    AvisosDeBaja(viewModel.eventos, snackbarHostState, viewModel::deshacerQuitar)

    LaunchedEffect(viewModel) {
        viewModel.rutinaGuardada.collect {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            onSalir()
        }
    }
    LaunchedEffect(state.guardado) {
        if (state.guardado is EstadoDeGuardado.Fallo) haptic.performHapticFeedback(HapticFeedbackType.Reject)
    }

    val pedirSalida = {
        when {
            state.guardando -> Unit
            state.hayCambios -> mostrarDescartar = true
            else -> onSalir()
        }
    }
    BackHandler(enabled = state.guardando || (state.hayCambios && !mostrarDescartar)) { pedirSalida() }

    RutinaDiasContent(
        state = state,
        snackbarHostState = snackbarHostState,
        mostrarDescartar = mostrarDescartar,
        onVolver = pedirSalida,
        onAgregarDia = { if (viewModel.agregarDia()) onAbrirDia() },
        onAbrirDia = { indice ->
            viewModel.abrirDia(indice)
            onAbrirDia()
        },
        onMoverDia = { indice, delta ->
            val dia = state.borrador.dias.getOrNull(indice)
            if (dia != null && viewModel.moverDia(indice, delta)) {
                val destino = indice + delta
                avisarMovimiento(
                    resources.getString(
                        R.string.rutinas_movido_anuncio,
                        resources.etiquetaDia(destino + 1, dia.nombre),
                        destino + 1,
                        state.borrador.dias.size,
                    ),
                )
            }
        },
        onQuitarDia = viewModel::quitarDia,
        onConfirmarQuitarDia = viewModel::confirmarQuitarDia,
        onCancelarQuitarDia = viewModel::cancelarQuitarDia,
        onSeguirEditando = { mostrarDescartar = false },
        onDescartar = {
            mostrarDescartar = false
            onSalir()
        },
        onGuardar = viewModel::guardar,
        onReintentarCarga = viewModel::reintentarCarga,
        onVolverAAlumnos = onVolverAAlumnos,
    )
}

@Composable
fun RutinaDiasContent(
    state: ConstructorRutinaUiState,
    snackbarHostState: SnackbarHostState,
    mostrarDescartar: Boolean,
    onVolver: () -> Unit,
    onAgregarDia: () -> Unit,
    onAbrirDia: (Int) -> Unit,
    onMoverDia: (indice: Int, delta: Int) -> Unit,
    onQuitarDia: (Int) -> Unit,
    onConfirmarQuitarDia: () -> Unit,
    onCancelarQuitarDia: () -> Unit,
    onSeguirEditando: () -> Unit,
    onDescartar: () -> Unit,
    onGuardar: () -> Unit,
    onReintentarCarga: () -> Unit,
    onVolverAAlumnos: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val dias = state.borrador.dias
    val titulo = state.nombreAlumno?.let { stringResource(R.string.rutinas_dias_titulo, it) }
        ?: stringResource(R.string.rutinas_dias_titulo_sin_nombre)

    GlassScreen(
        topBar = {
            GlassTopBar(
                title = titulo,
                navigation = {
                    GlassIconButton(
                        icon = R.drawable.ic_arrow_left,
                        contentDescription = stringResource(R.string.rutinas_volver_cd),
                        onClick = onVolver,
                    )
                },
            )
        },
        bottomBar = { SnackbarHost(hostState = snackbarHostState) },
    ) {
        Spacer(Modifier.height(GlassSpacing.s))
        when (val precarga = state.precarga) {
            PrecargaRutina.Cargando -> CargandoConTexto(stringResource(R.string.rutinas_cargando))
            is PrecargaRutina.Error -> ErrorDeCarga(
                sinConexion = precarga.sinConexion,
                nombreAlumno = state.nombreAlumno,
                onReintentar = onReintentarCarga,
            )
            PrecargaRutina.AlumnoNoDisponible -> AlumnoNoDisponible(onVolverAAlumnos)
            PrecargaRutina.Lista -> ContenidoDeRutina(
                state = state,
                onAgregarDia = onAgregarDia,
                onAbrirDia = onAbrirDia,
                onMoverDia = onMoverDia,
                onQuitarDia = onQuitarDia,
                onGuardar = onGuardar,
            )
        }
        Spacer(Modifier.height(GlassSpacing.xxl))
    }

    val diaPorQuitar = state.diaPorQuitar?.let { dias.getOrNull(it)?.let { dia -> it to dia } }
    if (diaPorQuitar != null) {
        val (indice, dia) = diaPorQuitar
        val cantidad = dia.ejercicios.size
        GlassDialog(
            onDismiss = onCancelarQuitarDia,
            titulo = stringResource(R.string.rutinas_dia_quitar_titulo, stringResource(R.string.rutinas_dia_etiqueta, indice + 1)),
            contenido = {
                Text(
                    text = pluralStringResource(R.plurals.rutinas_dia_quitar_cuerpo, cantidad, cantidad),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            },
            acciones = {
                GlassTextButton(text = stringResource(R.string.rutinas_dia_quitar_cancelar), onClick = onCancelarQuitarDia)
                GlassDestructiveButton(
                    text = stringResource(R.string.rutinas_dia_quitar_confirmar),
                    onClick = onConfirmarQuitarDia,
                    modifier = Modifier,
                )
            },
        )
    }

    if (mostrarDescartar) {
        GlassDialog(
            onDismiss = onSeguirEditando,
            titulo = stringResource(R.string.rutinas_descartar_titulo),
            contenido = {
                Text(
                    text = stringResource(R.string.rutinas_descartar_cuerpo),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            },
            acciones = {
                GlassTextButton(text = stringResource(R.string.rutinas_descartar_seguir), onClick = onSeguirEditando)
                GlassDestructiveButton(
                    text = stringResource(R.string.rutinas_descartar_confirmar),
                    onClick = onDescartar,
                    modifier = Modifier,
                )
            },
        )
    }

    if ((state.guardado as? EstadoDeGuardado.Fallo)?.error == ErrorDeGuardado.AlumnoNoDisponible) {
        // Sin cierre por fuera: no hay a dónde guardar el borrador, la única salida es volver.
        GlassDialog(
            onDismiss = {},
            titulo = stringResource(R.string.rutinas_alumno_no_disponible_titulo),
            contenido = {
                Text(
                    text = stringResource(R.string.rutinas_alumno_no_disponible_cuerpo),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            },
            acciones = {
                GlassTextButton(text = stringResource(R.string.rutinas_alumno_no_disponible_volver), onClick = onVolverAAlumnos)
            },
        )
    }
}

@Composable
private fun ContenidoDeRutina(
    state: ConstructorRutinaUiState,
    onAgregarDia: () -> Unit,
    onAbrirDia: (Int) -> Unit,
    onMoverDia: (indice: Int, delta: Int) -> Unit,
    onQuitarDia: (Int) -> Unit,
    onGuardar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val resources = rememberResources()
    val dias = state.borrador.dias
    val editable = !state.guardando

    val vigente = state.versionVigente
    val desde = state.vigenteDesde
    if (vigente != null && desde != null) {
        val descripcion = stringResource(R.string.rutinas_version_vigente_cd, vigente, desde.formateada(FECHA_HABLADA))
        Text(
            text = stringResource(R.string.rutinas_version_vigente, vigente, desde.formateada(FECHA_CORTA)),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.semantics { contentDescription = descripcion },
        )
    }
    if (dias.isEmpty()) {
        DiasVacio(
            nombreAlumno = state.nombreAlumno,
            sinRutinaAsignada = state.versionVigente == null,
            onAgregarDia = onAgregarDia,
        )
    } else {
        Text(
            text = resumen(state),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(GlassSpacing.m))
        Column(verticalArrangement = Arrangement.spacedBy(GlassSpacing.s)) {
            dias.forEachIndexed { indice, dia ->
                DiaCard(
                    posicion = indice + 1,
                    dia = dia,
                    editable = editable,
                    marcado = indice in state.diasConProblemaDelServidor,
                    puedeSubir = editable && indice > 0,
                    puedeBajar = editable && indice < dias.lastIndex,
                    onAbrir = { onAbrirDia(indice) },
                    onSubir = { onMoverDia(indice, -1) },
                    onBajar = { onMoverDia(indice, 1) },
                    onQuitar = { onQuitarDia(indice) },
                )
            }
        }
        Spacer(Modifier.height(GlassSpacing.l))
        GlassCompactButton(
            text = stringResource(R.string.rutinas_dias_agregar),
            onClick = onAgregarDia,
            enabled = state.puedeAgregarDia && editable,
        )
        if (!state.puedeAgregarDia) {
            Spacer(Modifier.height(GlassSpacing.s))
            Text(
                text = stringResource(R.string.rutinas_dias_tope),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }

    val fallo = (state.guardado as? EstadoDeGuardado.Fallo)?.error
    val problemas = when (fallo) {
        null, ErrorDeGuardado.AlumnoNoDisponible -> if (state.validacionVisible) problemasLocales(state, resources) else null
        ErrorDeGuardado.SinConexion -> resources.getString(R.string.rutinas_guardar_error_sin_conexion)
        ErrorDeGuardado.Generico -> resources.getString(R.string.rutinas_guardar_error_generico)
        ErrorDeGuardado.Conflicto -> resources.getString(R.string.rutinas_guardar_error_conflicto)
        is ErrorDeGuardado.Validacion -> mensajeDelServidor(fallo, state.borrador, resources)
    }
    if (problemas != null) {
        Spacer(Modifier.height(GlassSpacing.l))
        GlassErrorBanner(message = problemas, modifier = Modifier.fillMaxWidth())
    }

    Spacer(Modifier.height(GlassSpacing.xxl))
    val ayuda = ayudaDeGuardado(state, resources)
    GlassPrimaryButton(
        text = stringResource(R.string.rutinas_guardar),
        onClick = onGuardar,
        enabled = state.puedeGuardar,
        loading = state.guardando,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { if (!state.puedeGuardar && !state.guardando) stateDescription = ayuda },
    )
    Spacer(Modifier.height(GlassSpacing.s))
    Text(
        text = ayuda,
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ErrorDeCarga(sinConexion: Boolean, nombreAlumno: String?, onReintentar: () -> Unit) {
    val mensaje = when {
        !sinConexion -> stringResource(R.string.rutinas_carga_error)
        nombreAlumno != null -> stringResource(R.string.rutinas_carga_sin_conexion, nombreAlumno)
        else -> stringResource(R.string.rutinas_carga_sin_conexion_sin_nombre)
    }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    Spacer(Modifier.height(GlassSpacing.xxl))
    GlassErrorBanner(message = mensaje, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(GlassSpacing.m))
    GlassTextButton(
        text = stringResource(R.string.rutinas_carga_reintentar),
        onClick = onReintentar,
        modifier = Modifier.focusRequester(foco),
    )
}

@Composable
private fun AlumnoNoDisponible(onVolverAAlumnos: () -> Unit) {
    val colors = GlasserTheme.colors
    Spacer(Modifier.height(GlassSpacing.xxl))
    Text(
        text = stringResource(R.string.rutinas_alumno_no_disponible_titulo),
        style = MaterialTheme.typography.titleMedium,
        color = colors.textPrimary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(GlassSpacing.s))
    Text(
        text = stringResource(R.string.rutinas_alumno_no_disponible_cuerpo),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(GlassSpacing.l))
    GlassPrimaryButton(
        text = stringResource(R.string.rutinas_alumno_no_disponible_volver),
        onClick = onVolverAAlumnos,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun resumen(state: ConstructorRutinaUiState): String {
    val dias = state.borrador.dias.size
    val ejercicios = state.cantidadDeEjercicios
    return stringResource(
        R.string.rutinas_dias_resumen,
        pluralStringResource(R.plurals.rutinas_dias_cantidad, dias, dias),
        pluralStringResource(R.plurals.rutinas_ejercicios_cantidad, ejercicios, ejercicios),
    )
}

private const val FECHA_CORTA = "dd/MM/yyyy"
private const val FECHA_HABLADA = "d 'de' MMMM 'de' yyyy"

/** La fecha en la zona del dispositivo (spec 3.7). */
private fun Instant.formateada(patron: String): String =
    DateTimeFormatter.ofPattern(patron, LOCALE_AR).format(atZone(ZoneId.systemDefault()))

private fun ayudaDeGuardado(state: ConstructorRutinaUiState, resources: Resources): String =
    when (val ayuda = state.ayudaDeGuardado) {
        AyudaDeGuardado.SinDias -> resources.getString(R.string.rutinas_guardar_ayuda_sin_dias)
        AyudaDeGuardado.SinCambios -> resources.getString(R.string.rutinas_guardar_ayuda_sin_cambios)
        AyudaDeGuardado.PrimeraVersion -> resources.getString(R.string.rutinas_guardar_ayuda_primera)
        is AyudaDeGuardado.NuevaVersion -> state.nombreAlumno
            ?.let { resources.getString(R.string.rutinas_guardar_ayuda_version, ayuda.numero, it) }
            ?: resources.getString(R.string.rutinas_guardar_ayuda_version_sin_nombre, ayuda.numero)
    }

@Composable
private fun DiasVacio(nombreAlumno: String?, sinRutinaAsignada: Boolean, onAgregarDia: () -> Unit) {
    val colors = GlasserTheme.colors
    Spacer(Modifier.height(GlassSpacing.xxl))
    Text(
        text = stringResource(if (sinRutinaAsignada) R.string.rutinas_sin_rutina_titulo else R.string.rutinas_dias_vacio_titulo),
        style = MaterialTheme.typography.titleMedium,
        color = colors.textPrimary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(GlassSpacing.s))
    Text(
        text = when {
            sinRutinaAsignada && nombreAlumno != null -> stringResource(R.string.rutinas_sin_rutina_cuerpo, nombreAlumno)
            sinRutinaAsignada -> stringResource(R.string.rutinas_sin_rutina_cuerpo_sin_nombre)
            nombreAlumno != null -> stringResource(R.string.rutinas_dias_vacio_cuerpo, nombreAlumno)
            else -> stringResource(R.string.rutinas_dias_vacio_cuerpo_sin_nombre)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = colors.textSecondary,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(GlassSpacing.l))
    GlassPrimaryButton(
        text = stringResource(if (sinRutinaAsignada) R.string.rutinas_sin_rutina_boton else R.string.rutinas_dias_agregar),
        onClick = onAgregarDia,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Problemas del borrador que se ven antes de ir al servidor, o `null` si no hay ninguno que mostrar. */
private fun problemasLocales(state: ConstructorRutinaUiState, resources: Resources): String? {
    if (state.borrador.dias.isEmpty()) return null
    val problemas = buildList {
        state.diasSinEjercicios.forEach { add(resources.getString(R.string.rutinas_validacion_dia_sin_ejercicios, resources.numeroDeDia(it + 1))) }
        state.diasConNombreInvalido.forEach { add(resources.getString(R.string.rutinas_validacion_dia_nombre, resources.numeroDeDia(it + 1))) }
    }
    return bannerDeProblemas(problemas, resources)
}

/** Lo que el backend rechazó, con el día y el ejercicio en los términos que ve el coach (spec 7.3). */
private fun mensajeDelServidor(
    error: ErrorDeGuardado.Validacion,
    borrador: BorradorRutina,
    resources: Resources,
): String {
    val lineas = if (error.detalles.isEmpty()) {
        listOfNotNull(error.mensaje.takeIf { it.isNotBlank() })
    } else {
        error.detalles.map { detalle ->
            val dia = detalle.dia
            val ejercicio = dia?.let { d -> detalle.ejercicio?.let { borrador.dias.getOrNull(d)?.ejercicios?.getOrNull(it) } }
            when {
                dia != null && ejercicio != null -> resources.getString(
                    R.string.rutinas_validacion_servidor_ejercicio,
                    resources.numeroDeDia(dia + 1),
                    ejercicio.ejercicio.nombre,
                    detalle.mensaje,
                )
                dia != null -> resources.getString(R.string.rutinas_validacion_servidor_dia, resources.numeroDeDia(dia + 1), detalle.mensaje)
                else -> detalle.mensaje
            }
        }.distinct()
    }
    return bannerDeProblemas(lineas, resources) ?: resources.getString(R.string.rutinas_validacion_titulo)
}

/** Encabezado y hasta 3 líneas; el resto se resume con "y n más". `null` si no hay problemas. */
private fun bannerDeProblemas(problemas: List<String>, resources: Resources): String? {
    if (problemas.isEmpty()) return null
    val visibles = problemas.take(PROBLEMAS_VISIBLES)
    val restantes = problemas.size - visibles.size
    val detalle = buildList {
        addAll(visibles)
        if (restantes > 0) add(resources.getString(R.string.rutinas_validacion_y_mas, restantes))
    }.joinToString("\n")
    return resources.getString(R.string.rutinas_validacion_titulo) + "\n" + detalle
}

@Composable
private fun DiaCard(
    posicion: Int,
    dia: BorradorDia,
    editable: Boolean,
    marcado: Boolean,
    puedeSubir: Boolean,
    puedeBajar: Boolean,
    onAbrir: () -> Unit,
    onSubir: () -> Unit,
    onBajar: () -> Unit,
    onQuitar: () -> Unit,
) {
    val colors = GlasserTheme.colors
    val etiqueta = etiquetaDia(posicion, dia.nombre)
    val numero = stringResource(R.string.rutinas_dia_etiqueta, posicion)
    val cantidad = dia.ejercicios.size
    val cantidadTexto = pluralStringResource(R.plurals.rutinas_ejercicios_cantidad, cantidad, cantidad)
    val descSubir = stringResource(R.string.rutinas_dia_subir_cd, numero)
    val descBajar = stringResource(R.string.rutinas_dia_bajar_cd, numero)
    val descQuitar = stringResource(R.string.rutinas_dia_quitar_cd, numero)
    val acciones = accionesDeAccesibilidad(
        descSubir, descBajar, descQuitar, puedeSubir, puedeBajar, onSubir, onBajar, onQuitar, puedeQuitar = editable,
    )
    val revisar = stringResource(R.string.rutinas_dia_revisar_hablado)
    val descripcion = buildString {
        append(etiqueta)
        append(", ")
        append(if (cantidad == 0) stringResource(R.string.rutinas_dia_sin_ejercicios) else cantidadTexto)
        if (marcado) append(", $revisar")
    }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = descripcion
                if (editable) customActions = acciones
            },
        onClick = onAbrir,
        enabled = editable,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GlassSpacing.m),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = etiqueta, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                Spacer(Modifier.height(GlassSpacing.xs))
                if (cantidad > 0) {
                    Text(text = cantidadTexto, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
                if (cantidad == 0 || marcado) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(GlassSpacing.s),
                        verticalArrangement = Arrangement.spacedBy(GlassSpacing.xs),
                    ) {
                        if (cantidad == 0) GlassStatusChip(text = stringResource(R.string.rutinas_dia_sin_ejercicios))
                        if (marcado) {
                            GlassStatusChip(
                                text = stringResource(R.string.rutinas_dia_revisar),
                                tone = GlassStatusTone.Info,
                                icon = R.drawable.ic_alert,
                            )
                        }
                    }
                }
            }
            GlassIcon(icon = R.drawable.ic_chevron_right, tint = colors.textSecondary, size = 24.dp)
        }
        Spacer(Modifier.height(GlassSpacing.s))
        AccionesDeFila(
            descripcionSubir = descSubir,
            descripcionBajar = descBajar,
            descripcionQuitar = descQuitar,
            puedeSubir = puedeSubir,
            puedeBajar = puedeBajar,
            onSubir = onSubir,
            onBajar = onBajar,
            onQuitar = onQuitar,
            puedeQuitar = editable,
        )
    }
}

private val EJEMPLO = Ejercicio("e1", "Press de banca plano con barra", GrupoMuscular("g1", "Pecho"))

@Composable
private fun PreviewDeRutina(state: ConstructorRutinaUiState) {
    GlasserTheme {
        RutinaDiasContent(
            state = state,
            snackbarHostState = SnackbarHostState(),
            mostrarDescartar = false,
            onVolver = {},
            onAgregarDia = {},
            onAbrirDia = {},
            onMoverDia = { _, _ -> },
            onQuitarDia = {},
            onConfirmarQuitarDia = {},
            onCancelarQuitarDia = {},
            onSeguirEditando = {},
            onDescartar = {},
            onGuardar = {},
            onReintentarCarga = {},
            onVolverAAlumnos = {},
        )
    }
}

@Preview(name = "Rutina — sin rutina asignada", widthDp = 360, heightDp = 640)
@Composable
private fun RutinaDiasVaciaPreview() {
    PreviewDeRutina(ConstructorRutinaUiState(nombreAlumno = "Tomás Medina", precarga = PrecargaRutina.Lista))
}

@Preview(name = "Rutina — cargando", widthDp = 360, heightDp = 640)
@Composable
private fun RutinaDiasCargandoPreview() {
    PreviewDeRutina(ConstructorRutinaUiState(nombreAlumno = "Tomás Medina"))
}

@Preview(name = "Rutina — error de carga", widthDp = 360, heightDp = 640)
@Composable
private fun RutinaDiasErrorPreview() {
    PreviewDeRutina(
        ConstructorRutinaUiState(nombreAlumno = "Tomás Medina", precarga = PrecargaRutina.Error(sinConexion = true)),
    )
}

@Preview(name = "Rutina — con días", widthDp = 360, heightDp = 640)
@Composable
private fun RutinaDiasConDiasPreview() {
    val borrador = BorradorRutina(
        listOf(
            BorradorDia("Pecho y tríceps", listOf(BorradorEjercicio.nuevo(EJEMPLO))),
            BorradorDia("Día 2"),
        ),
    )
    PreviewDeRutina(
        ConstructorRutinaUiState(
            nombreAlumno = "Tomás Medina",
            precarga = PrecargaRutina.Lista,
            validacionVisible = true,
            borrador = borrador,
            versionVigente = 3,
            vigenteDesde = Instant.parse("2026-10-12T15:00:00Z"),
            base = BorradorRutina(listOf(BorradorDia("Pecho y tríceps", listOf(BorradorEjercicio.nuevo(EJEMPLO))))),
        ),
    )
}
