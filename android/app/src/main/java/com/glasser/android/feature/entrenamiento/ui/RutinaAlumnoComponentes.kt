package com.glasser.android.feature.entrenamiento.ui

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.glasser.android.R
import com.glasser.android.core.designsystem.GlassSpacing
import com.glasser.android.core.designsystem.GlasserTheme
import com.glasser.android.core.designsystem.components.GlassBottomNav
import com.glasser.android.core.designsystem.components.GlassNavDestination
import com.glasser.android.core.designsystem.components.GlassPrimaryButton
import com.glasser.android.feature.rutinas.domain.DiaDeRutina
import com.glasser.android.feature.rutinas.domain.EjercicioDeRutina
import com.glasser.android.feature.rutinas.domain.Rutina
import com.glasser.android.feature.rutinas.ui.CargandoConTexto
import com.glasser.android.feature.rutinas.ui.descansoCorto
import com.glasser.android.feature.rutinas.ui.descansoHablado
import com.glasser.android.feature.rutinas.ui.esNombreDeDiaPorDefecto
import com.glasser.android.feature.rutinas.ui.numeroDeDia
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Destinos de la barra inferior del alumno, en el orden en que se muestran. */
internal enum class DestinoAlumno { HOY, ENTRENAR, NUTRICION, PROGRESO, PERFIL }

/** La barra inferior del alumno. Hoy, Entrenar, Nutrición, Progreso y Perfil la comparten. */
@Composable
internal fun BarraDeNavegacionAlumno(
    seleccionado: DestinoAlumno,
    onIrAHoy: () -> Unit,
    onIrAEntrenar: () -> Unit,
    onIrANutricion: () -> Unit,
    onIrAProgreso: () -> Unit,
    onIrAPerfil: () -> Unit,
) {
    val destinos = listOf(
        GlassNavDestination(stringResource(R.string.alumno_nav_hoy), R.drawable.ic_house),
        GlassNavDestination(stringResource(R.string.alumno_nav_entrenar), R.drawable.ic_dumbbell),
        GlassNavDestination(stringResource(R.string.alumno_nav_nutricion), R.drawable.ic_utensils),
        GlassNavDestination(stringResource(R.string.alumno_nav_progreso), R.drawable.ic_chart),
        GlassNavDestination(stringResource(R.string.perfil_nav_etiqueta), R.drawable.ic_user),
    )
    GlassBottomNav(
        destinations = destinos,
        selectedIndex = seleccionado.ordinal,
        onSelect = { indice ->
            when (DestinoAlumno.entries[indice]) {
                DestinoAlumno.HOY -> onIrAHoy()
                DestinoAlumno.ENTRENAR -> onIrAEntrenar()
                DestinoAlumno.NUTRICION -> onIrANutricion()
                DestinoAlumno.PROGRESO -> onIrAProgreso()
                DestinoAlumno.PERFIL -> onIrAPerfil()
            }
        },
    )
}

/**
 * Lo que ven Hoy y Entrenar cuando no hay una rutina para mostrar (3.6): nada mientras Room responde,
 * la espera de la primera descarga y los tres casos sin rutina. Con una rutina en Room no se usa.
 *
 * Los tres casos sin rutina ocupan el resto de la pantalla (`weight(1f)`), con el bloque centrado y la
 * acción como [GlassPrimaryButton] a ancho completo: es la única salida de la pantalla. [alFinal] se
 * dibuja debajo del botón, dentro de la zona que scrollea (en Hoy, la tarjeta de racha).
 */
@Composable
internal fun ColumnScope.EstadoSinRutina(
    estado: EstadoRutinaAlumno,
    revisando: Boolean,
    onReintentar: () -> Unit,
    alFinal: @Composable ColumnScope.() -> Unit = {},
) {
    when (estado) {
        EstadoRutinaAlumno.Inicializando -> Unit
        EstadoRutinaAlumno.Cargando -> {
            // El anuncio vive acá y no en CargandoConTexto, que también usan las pantallas del coach.
            CargandoConTexto(
                texto = stringResource(R.string.entrenamiento_cargando),
                modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            )
            alFinal()
        }
        EstadoRutinaAlumno.SinRutina -> MensajeConAccion(
            titulo = stringResource(R.string.entrenamiento_sin_rutina_titulo),
            cuerpo = stringResource(R.string.entrenamiento_sin_rutina_cuerpo),
            accion = stringResource(R.string.entrenamiento_sin_rutina_boton),
            revisando = revisando,
            onAccion = onReintentar,
            alFinal = alFinal,
        )
        EstadoRutinaAlumno.NuncaDescargadaSinConexion -> MensajeConAccion(
            titulo = stringResource(R.string.entrenamiento_sin_conexion_titulo),
            cuerpo = stringResource(R.string.entrenamiento_sin_conexion_cuerpo),
            accion = stringResource(R.string.entrenamiento_reintentar),
            revisando = revisando,
            onAccion = onReintentar,
            alFinal = alFinal,
        )
        EstadoRutinaAlumno.ErrorDeDescarga -> MensajeConAccion(
            titulo = stringResource(R.string.entrenamiento_error_titulo),
            cuerpo = stringResource(R.string.entrenamiento_error_cuerpo),
            accion = stringResource(R.string.entrenamiento_reintentar),
            revisando = revisando,
            onAccion = onReintentar,
            alFinal = alFinal,
        )
        is EstadoRutinaAlumno.ConRutina -> Unit
    }
}

@Composable
internal fun ColumnScope.MensajeConAccion(
    titulo: String,
    cuerpo: String,
    accion: String,
    revisando: Boolean,
    onAccion: () -> Unit,
    alFinal: @Composable ColumnScope.() -> Unit,
    alInicio: @Composable ColumnScope.() -> Unit = {},
) {
    val colors = GlasserTheme.colors
    // El scroll va después del peso: la columna interna recibe como alto mínimo todo el espacio
    // disponible, así que `Arrangement.Center` centra el bloque y, si con fuente grande no entra, scrollea.
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        alInicio()
        Text(
            text = titulo,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(GlassSpacing.s))
        Text(
            text = cuerpo,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(GlassSpacing.l))
        GlassPrimaryButton(
            text = accion,
            onClick = onAccion,
            modifier = Modifier.fillMaxWidth(),
            loading = revisando,
        )
        alFinal()
    }
}

/**
 * Zona fija al pie para la acción primaria de la pantalla: `GlassPrimaryButton` de 56 dp a ancho
 * completo (spec 0.1), con los márgenes de pantalla y centrada con el ancho máximo del contenido.
 */
@Composable
internal fun PieDeAccionPrimaria(contenido: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .widthIn(max = GlassSpacing.MaxContentWidth)
            .fillMaxWidth()
            .padding(horizontal = GlassSpacing.ScreenMargin, vertical = GlassSpacing.m),
    ) { contenido() }
}

/**
 * Lo que hacen Hoy y Entrenar al terminar de tocar "Empezá": abrir la sesión creada ([onSesionIniciada])
 * o avisar con un `Snackbar` breve que no se pudo, sin decir por qué y sin navegar.
 */
@Composable
internal fun AvisosDeInicio(
    eventos: Flow<EventoDeInicio>,
    snackbarHostState: SnackbarHostState,
    onSesionIniciada: (entrenamientoId: String, ejercicioRutinaId: String) -> Unit,
) {
    val mensaje = stringResource(R.string.entrenamiento_empezar_error)
    val alIniciar by rememberUpdatedState(onSesionIniciada)
    LaunchedEffect(eventos) {
        eventos.collect { evento ->
            when (evento) {
                is EventoDeInicio.SesionIniciada -> alIniciar(evento.entrenamientoId, evento.ejercicioRutinaId)
                // Sin esperar a que se cierre: un nuevo evento no tiene que quedar detrás de este aviso.
                EventoDeInicio.NoSePudoEmpezar -> launch { snackbarHostState.showSnackbar(mensaje) }
            }
        }
    }
}

/** Muestra [mensaje] en el `Snackbar` cada vez que [eventos] emite. */
@Composable
internal fun AvisoPorSnackbar(eventos: Flow<Unit>, mensaje: String, snackbarHostState: SnackbarHostState) {
    LaunchedEffect(eventos) {
        eventos.collect { snackbarHostState.showSnackbar(mensaje) }
    }
}

/** "8" si el mínimo y el máximo coinciden y "8-12" si no. */
internal fun Resources.repeticionesCorto(minimo: Int, maximo: Int): String =
    if (minimo == maximo) {
        minimo.toString()
    } else {
        getString(R.string.entrenamiento_rango_repeticiones, minimo, maximo)
    }

/** "4 x 6-8 · descanso 1 min 30 s" o "4 x 10 · sin descanso". */
internal fun Resources.parametrosDeEjercicio(ejercicio: EjercicioDeRutina): String {
    val descanso = if (ejercicio.descansoSegundos <= 0) {
        getString(R.string.entrenamiento_sin_descanso)
    } else {
        getString(R.string.entrenamiento_descanso_frase, descansoCorto(ejercicio.descansoSegundos))
    }
    return getString(
        R.string.entrenamiento_ejercicio_linea,
        ejercicio.series,
        repeticionesCorto(ejercicio.repeticionesMin, ejercicio.repeticionesMax),
        descanso,
    )
}

/** Lo mismo para TalkBack: "Dominadas, 4 series de 6 a 8 repeticiones, descanso 1 minuto 30 segundos". */
internal fun Resources.ejercicioHablado(ejercicio: EjercicioDeRutina): String {
    val series = getQuantityString(R.plurals.rutinas_series_hablado, ejercicio.series, ejercicio.series)
    val repeticiones = if (ejercicio.repeticionesMin == ejercicio.repeticionesMax) {
        getQuantityString(
            R.plurals.rutinas_repeticiones_hablado,
            ejercicio.repeticionesMin,
            ejercicio.repeticionesMin,
        )
    } else {
        getString(R.string.entrenamiento_reps_hablado_rango, ejercicio.repeticionesMin, ejercicio.repeticionesMax)
    }
    val descanso = if (ejercicio.descansoSegundos <= 0) {
        getString(R.string.entrenamiento_sin_descanso)
    } else {
        getString(R.string.entrenamiento_descanso_frase, descansoHablado(ejercicio.descansoSegundos))
    }
    return getString(R.string.entrenamiento_ejercicio_hablado, ejercicio.nombre, series, repeticiones, descanso)
}

/** "Día 2, Espalda" para TalkBack, o "Día 2" si el día no tiene nombre propio. */
internal fun Resources.diaHablado(posicion: Int, nombre: String): String =
    if (esNombreDeDiaPorDefecto(nombre)) {
        numeroDeDia(posicion)
    } else {
        getString(R.string.entrenamiento_dia_hablado, posicion, nombre.trim())
    }

/** Una rutina de ejemplo para las previews. */
internal fun rutinaDeEjemplo(): Rutina = Rutina(
    version = 1,
    fechaInicio = Instant.parse("2026-10-12T15:00:00Z"),
    dias = listOf(
        DiaDeRutina(
            id = "dia-1",
            nombre = "Pecho y tríceps",
            ejercicios = listOf(
                ejercicioDeEjemplo("Press de banca plano con barra", series = 4, repeticionesMin = 8, repeticionesMax = 12, descanso = 90),
                ejercicioDeEjemplo("Aperturas con mancuernas", series = 3, repeticionesMin = 12, repeticionesMax = 12, descanso = 60),
                ejercicioDeEjemplo("Fondos en banco", series = 3, repeticionesMin = 10, repeticionesMax = 10, descanso = 0),
                ejercicioDeEjemplo("Extensión de tríceps en polea", series = 3, repeticionesMin = 10, repeticionesMax = 15, descanso = 45),
            ),
        ),
        DiaDeRutina(
            id = "dia-2",
            nombre = "Día 2",
            ejercicios = listOf(
                ejercicioDeEjemplo("Dominadas", series = 4, repeticionesMin = 6, repeticionesMax = 8, descanso = 120),
            ),
        ),
    ),
)

private fun ejercicioDeEjemplo(
    nombre: String,
    series: Int,
    repeticionesMin: Int,
    repeticionesMax: Int,
    descanso: Int,
) = EjercicioDeRutina(
    id = "ejercicio-$nombre",
    ejercicioId = "catalogo-$nombre",
    nombre = nombre,
    grupoMuscular = "Pecho",
    series = series,
    repeticionesMin = repeticionesMin,
    repeticionesMax = repeticionesMax,
    descansoSegundos = descanso,
    cargaSugeridaKg = null,
    pideRir = false,
    nota = null,
)
