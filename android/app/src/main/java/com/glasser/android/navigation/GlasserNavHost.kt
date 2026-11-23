package com.glasser.android.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.navigation
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.glasser.android.BuildConfig
import com.glasser.android.core.designsystem.components.GlassScreen
import com.glasser.android.core.designsystem.gallery.DesignSystemGallery
import com.glasser.android.feature.alumnos.ui.AlumnoSeleccionadoViewModel
import com.glasser.android.feature.alumnos.ui.AltaAlumnoScreen
import com.glasser.android.feature.alumnos.ui.AltaAlumnoViewModel
import com.glasser.android.feature.alumnos.ui.ConfirmacionAltaScreen
import com.glasser.android.feature.alumnos.ui.ConsentimientoScreen
import com.glasser.android.feature.alumnos.ui.DetalleAlumnoScreen
import com.glasser.android.feature.alumnos.ui.ListadoAlumnosScreen
import com.glasser.android.feature.auth.domain.Rol
import com.glasser.android.feature.auth.ui.LoginScreen
import com.glasser.android.feature.entrenamiento.ui.CronometroScreen
import com.glasser.android.feature.entrenamiento.ui.EntrenarScreen
import com.glasser.android.feature.engagement.ui.AlertasScreen
import com.glasser.android.feature.engagement.ui.AlertasViewModel
import com.glasser.android.feature.engagement.ui.ResumenDeAlumnoScreen
import com.glasser.android.feature.engagement.ui.ResumenDeAlumnoViewModel
import com.glasser.android.feature.engagement.ui.TableroScreen
import com.glasser.android.feature.engagement.ui.TuSemanaScreen
import com.glasser.android.feature.entrenamiento.ui.HoyScreen
import com.glasser.android.feature.entrenamiento.ui.RegistrarSerieScreen
import com.glasser.android.feature.entrenamiento.ui.ResumenScreen
import com.glasser.android.feature.entrenamiento.ui.SelectorDeEjercicioScreen
import com.glasser.android.feature.entrenamiento.ui.SesionScreen
import com.glasser.android.feature.entrenamiento.ui.SesionViewModel
import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.ui.BuscarAlimentoScreen
import com.glasser.android.feature.nutricion.ui.CargarAlimentoScreen
import com.glasser.android.feature.nutricion.ui.EscanerScreen
import com.glasser.android.feature.nutricion.ui.OrigenDelAlimento
import com.glasser.android.feature.nutricion.ui.RegistrarComidaViewModel
import com.glasser.android.feature.nutricion.ui.NutricionScreen
import com.glasser.android.feature.nutricion.ui.NutricionViewModel
import com.glasser.android.feature.nutricion.ui.RegistrarComidaScreen
import com.glasser.android.feature.perfil.ui.PerfilScreen
import com.glasser.android.feature.progreso.ui.AvisoDeProgreso
import com.glasser.android.feature.progreso.ui.FotoAmpliadaScreen
import com.glasser.android.feature.progreso.ui.FotosScreen
import com.glasser.android.feature.progreso.ui.NuevaFotoScreen
import com.glasser.android.feature.progreso.ui.ProgresoScreen
import com.glasser.android.feature.progreso.ui.RegistrarPesoScreen
import com.glasser.android.feature.nutricion.ui.ConstructorPlanViewModel
import com.glasser.android.feature.nutricion.ui.PlanAlimentosComidaScreen
import com.glasser.android.feature.nutricion.ui.PlanComidasScreen
import com.glasser.android.feature.nutricion.ui.PlanDiasScreen
import com.glasser.android.feature.nutricion.ui.PlanGuardadoScreen
import com.glasser.android.feature.nutricion.ui.PlanSelectorAlimentosScreen
import com.glasser.android.feature.rutinas.ui.ConstructorRutinaViewModel
import com.glasser.android.feature.rutinas.ui.DiaRutinaScreen
import com.glasser.android.feature.rutinas.ui.ParametrosEjercicioScreen
import com.glasser.android.feature.rutinas.ui.RutinaDiasScreen
import com.glasser.android.feature.rutinas.ui.SelectorEjerciciosScreen

/**
 * Grafo de navegación raíz de Glasser (parte 6). Arranca en [Splash] mientras se resuelve la
 * primera emisión de `sesionActual()`; desde ahí, un único efecto reactivo decide Login o el
 * destino post-login y los mantiene sincronizados con la sesión.
 *
 * [PostLogin] ya no muestra [SessionPlaceholderScreen]: actúa como routing hub que, según el rol
 * del usuario, navega a [CoachTablero] (COACH) o [Consentimiento] (ALUMNO).
 *
 * [SessionPlaceholderScreen] sigue compilando (sus tests siguen pasando); ya no está en el grafo.
 *
 * [AlumnoSeleccionadoViewModel] se inyecta en el NavHost para compartirlo entre [ListadoAlumnos]
 * y [DetalleAlumno]: guarda el alumnoId seleccionado sin pasar argumentos por las rutas.
 */
@Composable
fun GlasserNavHost(navController: NavHostController = rememberNavController()) {
    val sesionNavViewModel: SesionNavViewModel = hiltViewModel()
    val estado by sesionNavViewModel.estado.collectAsStateWithLifecycle()
    val alumnoSeleccionadoViewModel: AlumnoSeleccionadoViewModel = hiltViewModel()

    val destino: Any? = when (estado) {
        is InicioState.Cargando -> null
        is InicioState.SinSesion -> Login
        is InicioState.ConSesion -> PostLogin
    }
    LaunchedEffect(destino) {
        if (destino == null) return@LaunchedEffect
        navController.navigate(destino) {
            popUpTo(0) { inclusive = true }
            launchSingleTop = true
        }
    }

    NavHost(navController = navController, startDestination = Splash) {
        composable<Splash> {
            GlassScreen(modifier = Modifier) {}
        }
        composable<Login> {
            LoginScreen(
                onAbrirGaleriaDebug = if (BuildConfig.DEBUG) {
                    { navController.navigate(DesignSystemGalleryDebug) }
                } else {
                    null
                },
            )
        }

        /**
         * PostLogin: routing hub. Según el rol de la sesión activa, navega al destino correcto y se
         * saca a sí mismo de la pila. Muestra una pantalla en blanco mientras decide (la primera
         * emisión de sesión ya llegó, así que es instantáneo en la práctica).
         */
        composable<PostLogin> {
            val sesion = (estado as? InicioState.ConSesion)?.sesion
            if (sesion != null) {
                LaunchedEffect(sesion.rol) {
                    val siguienteDestino = when (sesion.rol) {
                        Rol.COACH -> CoachTablero
                        Rol.ALUMNO -> Consentimiento
                    }
                    navController.navigate(siguienteDestino) {
                        popUpTo(PostLogin) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            GlassScreen(modifier = Modifier) {}
        }

        // Tablero y Alumnos: las dos pestañas de la barra inferior del coach (D-164). Alumnos se apila sobre el Tablero: atrás
        // vuelve al Tablero y desde el Tablero se sale de la app. El detalle y lo que cuelga de él van sin barra.
        composable<CoachTablero> { entry ->
            TableroScreen(
                onAlumnoClick = { alumnoId ->
                    alumnoSeleccionadoViewModel.seleccionar(alumnoId)
                    navController.navigate(DetalleAlumno)
                },
                onVerAlumnos = { navController.navigate(ListadoAlumnos) { launchSingleTop = true } },
                barraInferior = {
                    BarraDeNavegacionCoach(
                        seleccionado = DestinoCoach.TABLERO,
                        onIrATablero = {},
                        onIrAAlumnos = { navController.navigate(ListadoAlumnos) { launchSingleTop = true } },
                    )
                },
                // Al volver de Alertas pudo cambiar algo: ahí el tablero se refresca sin esperar el antirrebote.
                consumirDesactualizado = { entry.savedStateHandle.remove<Boolean>(CLAVE_TABLERO_DESACTUALIZADO) == true },
                viewModel = hiltViewModel(entry),
            )
        }

        composable<ListadoAlumnos> {
            ListadoAlumnosScreen(
                onAltaClick = { navController.navigate(AltaAlumno) },
                onAlumnoClick = { alumnoId ->
                    alumnoSeleccionadoViewModel.seleccionar(alumnoId)
                    navController.navigate(DetalleAlumno)
                },
                barraInferior = {
                    BarraDeNavegacionCoach(
                        seleccionado = DestinoCoach.ALUMNOS,
                        onIrATablero = { navController.popBackStack(CoachTablero, inclusive = false) },
                        onIrAAlumnos = {},
                    )
                },
            )
        }

        composable<AltaAlumno> {
            AltaAlumnoScreen(
                onAlumnoCreado = { navController.navigate(ConfirmacionAlta) },
                onVolver = { navController.popBackStack() },
            )
        }

        composable<ConfirmacionAlta> { confirmacionEntry ->
            // Lee el AltaAlumnoViewModel del BackStackEntry de AltaAlumno. La ruta AltaAlumno
            // siempre está en la pila cuando se navega a ConfirmacionAlta (se llega solo desde ahí).
            val altaEntry = remember(confirmacionEntry) {
                runCatching {
                    navController.getBackStackEntry(AltaAlumno::class.java.name)
                }.getOrNull()
            }
            val altaAlumnoViewModel: AltaAlumnoViewModel? = altaEntry?.let { hiltViewModel(it) }
            if (altaAlumnoViewModel != null) {
                ConfirmacionAltaScreen(
                    onListo = {
                        altaAlumnoViewModel.altaExitosa()?.alumno?.id?.let { id ->
                            alumnoSeleccionadoViewModel.seleccionar(id)
                        }
                        navController.navigate(DetalleAlumno) {
                            popUpTo(AltaAlumno) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    altaAlumnoViewModel = altaAlumnoViewModel,
                )
            } else {
                LaunchedEffect(Unit) {
                    navController.navigate(CoachTablero) {
                        popUpTo(0) { inclusive = true }
                    }
                }
                GlassScreen(modifier = Modifier) {}
            }
        }

        composable<DetalleAlumno> {
            DetalleAlumnoScreen(
                onVolver = { navController.popBackStack() },
                onAbrirRutina = { navController.navigate(RutinaGraph) },
                onAbrirPlanAlimentacion = { navController.navigate(PlanAlimentacionGraph) },
                onAbrirAlertas = { navController.navigate(CoachAlertas) },
                onAbrirResumen = { navController.navigate(CoachResumen) },
                alumnoSeleccionadoViewModel = alumnoSeleccionadoViewModel,
            )
        }

        // Alertas y resumen semanal del alumno seleccionado (parte 15c-2): sin barra inferior, atrás vuelve al detalle.
        composable<CoachAlertas> { entry ->
            val viewModel: AlertasViewModel = hiltViewModel(entry)
            val alumnoId by alumnoSeleccionadoViewModel.alumnoId.collectAsStateWithLifecycle()
            LaunchedEffect(alumnoId) { alumnoId?.let(viewModel::iniciar) }
            DisposableEffect(Unit) {
                onDispose {
                    runCatching {
                        navController.getBackStackEntry<CoachTablero>().savedStateHandle[CLAVE_TABLERO_DESACTUALIZADO] = true
                    }
                }
            }
            AlertasScreen(
                onVolver = { navController.popBackStack() },
                hayAlumno = alumnoId != null,
                viewModel = viewModel,
            )
        }
        composable<CoachResumen> { entry ->
            val viewModel: ResumenDeAlumnoViewModel = hiltViewModel(entry)
            val alumnoId by alumnoSeleccionadoViewModel.alumnoId.collectAsStateWithLifecycle()
            LaunchedEffect(alumnoId) { alumnoId?.let(viewModel::iniciar) }
            ResumenDeAlumnoScreen(
                onVolver = { navController.popBackStack() },
                hayAlumno = alumnoId != null,
                viewModel = viewModel,
            )
        }

        // Constructor de rutinas del coach (partes 8a y 8b). El borrador vive en el ViewModel del grafo;
        // al guardar bien, onSalir vuelve al detalle del alumno.
        navigation<RutinaGraph>(startDestination = RutinaDias) {
            composable<RutinaDias> { entry ->
                val constructor: ConstructorRutinaViewModel = hiltViewModel(navController.rutinaGraphEntry(entry))
                val alumnoId by alumnoSeleccionadoViewModel.alumnoId.collectAsStateWithLifecycle()
                LaunchedEffect(alumnoId) { alumnoId?.let(constructor::iniciar) }
                RutinaDiasScreen(
                    onSalir = { navController.popBackStack(RutinaGraph, inclusive = true) },
                    onAbrirDia = { navController.navigate(RutinaDia) },
                    onVolverAAlumnos = { navController.popBackStack(DetalleAlumno, inclusive = true) },
                    viewModel = constructor,
                )
            }
            composable<RutinaDia> { entry ->
                val constructor: ConstructorRutinaViewModel = hiltViewModel(navController.rutinaGraphEntry(entry))
                DiaRutinaScreen(
                    onVolver = { navController.popBackStack() },
                    onAgregarEjercicio = { navController.navigate(RutinaSelector) },
                    onEditarEjercicio = { navController.navigate(RutinaParametros) },
                    viewModel = constructor,
                )
            }
            composable<RutinaSelector> { entry ->
                val graphEntry = navController.rutinaGraphEntry(entry)
                SelectorEjerciciosScreen(
                    onVolver = { navController.popBackStack() },
                    onEjercicioElegido = { navController.navigate(RutinaParametros) },
                    constructorViewModel = hiltViewModel(graphEntry),
                    viewModel = hiltViewModel(graphEntry),
                )
            }
            composable<RutinaParametros> { entry ->
                val constructor: ConstructorRutinaViewModel = hiltViewModel(navController.rutinaGraphEntry(entry))
                ParametrosEjercicioScreen(
                    onVolver = { navController.popBackStack() },
                    // Vuelve al día (no al selector): si ya está ahí, no hace nada.
                    onConfirmado = { navController.popBackStack(RutinaDia, inclusive = false) },
                    viewModel = constructor,
                )
            }
        }

        // Constructor del plan de alimentación del coach (parte 14b). El borrador vive en el ViewModel del grafo;
        // al guardar bien se pasa a la confirmación y de ahí se vuelve al detalle del alumno.
        navigation<PlanAlimentacionGraph>(startDestination = PlanDias) {
            composable<PlanDias> { entry ->
                val constructor: ConstructorPlanViewModel = hiltViewModel(navController.planGraphEntry(entry))
                val alumnoId by alumnoSeleccionadoViewModel.alumnoId.collectAsStateWithLifecycle()
                LaunchedEffect(alumnoId) { alumnoId?.let(constructor::iniciar) }
                PlanDiasScreen(
                    onSalir = { navController.popBackStack(PlanAlimentacionGraph, inclusive = true) },
                    onAbrirDia = { navController.navigate(PlanComidas) },
                    onGuardado = {
                        navController.navigate(PlanGuardado) {
                            popUpTo(PlanDias) { inclusive = true }
                        }
                    },
                    onVolverAAlumnos = { navController.popBackStack(DetalleAlumno, inclusive = true) },
                    viewModel = constructor,
                )
            }
            composable<PlanComidas> { entry ->
                PlanComidasScreen(
                    onVolver = { navController.popBackStack() },
                    onAbrirComida = { navController.navigate(PlanAlimentos) },
                    viewModel = hiltViewModel(navController.planGraphEntry(entry)),
                )
            }
            composable<PlanAlimentos> { entry ->
                PlanAlimentosComidaScreen(
                    onVolver = { navController.popBackStack() },
                    onAgregarAlimento = { navController.navigate(PlanSelector) },
                    viewModel = hiltViewModel(navController.planGraphEntry(entry)),
                )
            }
            composable<PlanSelector> { entry ->
                val graphEntry = navController.planGraphEntry(entry)
                PlanSelectorAlimentosScreen(
                    onVolver = { navController.popBackStack() },
                    // Vuelve a los alimentos de la comida (no al selector): la hoja ya agregó el alimento.
                    onAgregado = { navController.popBackStack(PlanAlimentos, inclusive = false) },
                    constructorViewModel = hiltViewModel(graphEntry),
                    viewModel = hiltViewModel(graphEntry),
                )
            }
            composable<PlanGuardado> { entry ->
                PlanGuardadoScreen(
                    onVolverAlPerfil = { navController.popBackStack(PlanAlimentacionGraph, inclusive = true) },
                    viewModel = hiltViewModel(navController.planGraphEntry(entry)),
                )
            }
        }

        composable<Consentimiento> {
            ConsentimientoScreen(
                onAceptado = {
                    navController.navigate(AlumnoHoy) {
                        popUpTo(Consentimiento) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onLogout = {
                    navController.navigate(Login) {
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }

        // Hoy y Entrenar (parte 10a): las dos pestañas de la barra inferior del alumno. Entrenar se apila
        // sobre Hoy, así que atrás vuelve a Hoy y desde Hoy se sale de la app. El ViewModel del grafo
        // comparte la rutina y su descarga entre las dos pantallas.
        // Sesión, Registrar serie y Resumen (parte 10b) van en el mismo grafo pero fuera de la barra inferior. La
        // sesión siempre queda directamente sobre Hoy (atrás vuelve a Hoy, no a Entrenar) y Registrar serie
        // sobre la sesión. Al finalizar, el resumen ocupa el lugar de la sesión y "Listo" vuelve a Hoy.
        navigation<AlumnoGraph>(startDestination = AlumnoHoy) {
            composable<AlumnoHoy> { entry ->
                val graphEntry = navController.alumnoGraphEntry(entry)
                HoyScreen(
                    onIrAEntrenar = { navController.navigate(AlumnoEntrenar) { launchSingleTop = true } },
                    onIrANutricion = { navController.navigate(AlumnoNutricion) { launchSingleTop = true } },
                    onIrAProgreso = { navController.navigate(AlumnoProgreso) { launchSingleTop = true } },
                    onIrAPerfil = { navController.navigate(AlumnoPerfil) { launchSingleTop = true } },
                    onIrATuSemana = { navController.navigate(AlumnoTuSemana) { launchSingleTop = true } },
                    onSesionIniciada = navController::abrirSesionConRegistro,
                    onContinuar = navController::abrirSesion,
                    viewModel = hiltViewModel(graphEntry),
                    // Se crea con Hoy: baja el plan de alimentación al entrar, igual que la rutina.
                    nutricionViewModel = hiltViewModel(graphEntry),
                )
            }
            composable<AlumnoEntrenar> { entry ->
                EntrenarScreen(
                    onIrAHoy = { navController.popBackStack(AlumnoHoy, inclusive = false) },
                    onIrANutricion = { navController.cambiarAPestana(AlumnoNutricion) },
                    onIrAProgreso = { navController.cambiarAPestana(AlumnoProgreso) },
                    onIrAPerfil = { navController.cambiarAPestana(AlumnoPerfil) },
                    onSesionIniciada = navController::abrirSesionConRegistro,
                    onContinuar = navController::abrirSesion,
                    viewModel = hiltViewModel(navController.alumnoGraphEntry(entry)),
                )
            }
            // Nutrición se apila sobre Hoy como Entrenar: atrás vuelve a Hoy y las pestañas no se acumulan.
            composable<AlumnoNutricion> { entry ->
                NutricionScreen(
                    onIrAHoy = { navController.popBackStack(AlumnoHoy, inclusive = false) },
                    onIrAEntrenar = { navController.cambiarAPestana(AlumnoEntrenar) },
                    onIrAProgreso = { navController.cambiarAPestana(AlumnoProgreso) },
                    onIrAPerfil = { navController.cambiarAPestana(AlumnoPerfil) },
                    onCambiar = { comidaId -> navController.navigate(AlumnoRegistrarComida(comidaId)) },
                    viewModel = hiltViewModel(navController.alumnoGraphEntry(entry)),
                )
            }
            // Progreso se apila sobre Hoy como Entrenar y Nutrición. Registrar peso, Nueva foto, la grilla completa y la
            // foto ampliada van sobre Progreso y sin barra inferior. Registrar peso y Nueva foto le dejan a Progreso, por su
            // SavedStateHandle, el aviso de lo que se guardó para que lo muestre en su Snackbar.
            composable<AlumnoProgreso> { entry ->
                val aviso by entry.savedStateHandle.getStateFlow<String?>(CLAVE_AVISO_DE_PROGRESO, null).collectAsStateWithLifecycle()
                ProgresoScreen(
                    onIrAHoy = { navController.popBackStack(AlumnoHoy, inclusive = false) },
                    onIrAEntrenar = { navController.cambiarAPestana(AlumnoEntrenar) },
                    onIrANutricion = { navController.cambiarAPestana(AlumnoNutricion) },
                    onIrAPerfil = { navController.cambiarAPestana(AlumnoPerfil) },
                    onRegistrarPeso = { dia -> navController.navigate(AlumnoRegistrarPeso(dia?.toString())) },
                    onSacarFoto = { navController.navigate(AlumnoNuevaFoto) },
                    onVerTodas = { navController.navigate(AlumnoFotosDeProgreso) },
                    onAbrirFoto = { fotoId -> navController.navigate(AlumnoFotoAmpliada(fotoId)) },
                    onRevisarConsentimiento = { navController.navigate(Consentimiento) },
                    aviso = aviso?.let(AvisoDeProgreso::valueOf),
                    onAvisoMostrado = { entry.savedStateHandle[CLAVE_AVISO_DE_PROGRESO] = null },
                    viewModel = hiltViewModel(entry),
                )
            }
            // Perfil se apila sobre Hoy como las demás pestañas. Cerrar sesión y eliminar la cuenta cambian la sesión y la
            // navegación raíz vuelve sola a Login.
            composable<AlumnoPerfil> { entry ->
                PerfilScreen(
                    onIrAHoy = { navController.popBackStack(AlumnoHoy, inclusive = false) },
                    onIrAEntrenar = { navController.cambiarAPestana(AlumnoEntrenar) },
                    onIrANutricion = { navController.cambiarAPestana(AlumnoNutricion) },
                    onIrAProgreso = { navController.cambiarAPestana(AlumnoProgreso) },
                    viewModel = hiltViewModel(entry),
                )
            }
            composable<AlumnoRegistrarPeso> { entry ->
                RegistrarPesoScreen(
                    onCerrar = { navController.popBackStack() },
                    onGuardado = { sinConexion ->
                        val aviso = if (sinConexion) AvisoDeProgreso.PESO_GUARDADO_SIN_CONEXION else AvisoDeProgreso.PESO_GUARDADO
                        navController.avisarAProgreso(aviso)
                        navController.popBackStack()
                    },
                    viewModel = hiltViewModel(entry),
                )
            }
            composable<AlumnoNuevaFoto> { entry ->
                NuevaFotoScreen(
                    onCerrar = { navController.popBackStack() },
                    onRevisarConsentimiento = { navController.navigate(Consentimiento) },
                    onGuardada = { sinConexion ->
                        val aviso = if (sinConexion) AvisoDeProgreso.FOTO_GUARDADA_SIN_CONEXION else AvisoDeProgreso.FOTO_GUARDADA
                        navController.avisarAProgreso(aviso)
                        navController.popBackStack()
                    },
                    viewModel = hiltViewModel(entry),
                )
            }
            composable<AlumnoFotosDeProgreso> { entry ->
                FotosScreen(
                    onAtras = { navController.popBackStack() },
                    onAbrirFoto = { fotoId -> navController.navigate(AlumnoFotoAmpliada(fotoId)) },
                    viewModel = hiltViewModel(entry),
                )
            }
            composable<AlumnoFotoAmpliada> { entry ->
                FotoAmpliadaScreen(
                    fotoId = entry.toRoute<AlumnoFotoAmpliada>().fotoId,
                    onAtras = { navController.popBackStack() },
                    viewModel = hiltViewModel(entry),
                )
            }
            // Registrar comida va sobre Nutrición, sin barra inferior. Al guardar vuelve a Nutrición, que es la dueña
            // de "Deshacer" y se entera de lo que se guardó.
            composable<AlumnoRegistrarComida> { entry ->
                val nutricionViewModel: NutricionViewModel = hiltViewModel(navController.alumnoGraphEntry(entry))
                RegistrarComidaScreen(
                    onCerrar = { navController.popBackStack() },
                    onGuardada = { registroId, nombre ->
                        nutricionViewModel.onComidaGuardada(registroId, nombre)
                        navController.popBackStack()
                    },
                    onCambiarAlimento = { clave -> navController.navigate(AlumnoBuscarAlimento(clave)) },
                    onAgregarAlimento = { navController.navigate(AlumnoBuscarAlimento()) },
                    viewModel = hiltViewModel(entry),
                )
            }
            // Búsqueda, Escáner y Carga manual (parte 12b) van sobre Registrar comida, sin barra inferior. Lo que se elige
            // vuelve a Registrar comida, que es la dueña de la comida en edición.
            composable<AlumnoBuscarAlimento> { entry ->
                val ruta = entry.toRoute<AlumnoBuscarAlimento>()
                val elegir = navController.elegirAlimento(entry, ruta.reemplazaClave)
                BuscarAlimentoScreen(
                    onAtras = { navController.popBackStack() },
                    onElegido = { elegir(it, OrigenDelAlimento.ENCONTRADO) },
                    onEscanear = { navController.navigate(AlumnoEscanearCodigo(ruta.reemplazaClave)) },
                    onCargarAMano = { navController.navigate(AlumnoCargarAlimento(reemplazaClave = ruta.reemplazaClave)) },
                    viewModel = hiltViewModel(entry),
                )
            }
            composable<AlumnoEscanearCodigo> { entry ->
                val ruta = entry.toRoute<AlumnoEscanearCodigo>()
                val elegir = navController.elegirAlimento(entry, ruta.reemplazaClave)
                EscanerScreen(
                    onAtras = { navController.popBackStack() },
                    onEncontrado = { elegir(it, OrigenDelAlimento.ENCONTRADO) },
                    onCargarAMano = { codigo -> navController.navigate(AlumnoCargarAlimento(codigo, ruta.reemplazaClave)) },
                    viewModel = hiltViewModel(entry),
                )
            }
            composable<AlumnoCargarAlimento> { entry ->
                val elegir = navController.elegirAlimento(entry, entry.toRoute<AlumnoCargarAlimento>().reemplazaClave)
                CargarAlimentoScreen(
                    onAtras = { navController.popBackStack() },
                    onCargado = { alimento, origen -> elegir(alimento, origen) },
                    viewModel = hiltViewModel(entry),
                )
            }
            composable<AlumnoSesion> { entry ->
                SesionScreen(
                    onVolver = { navController.popBackStack() },
                    onVolverAHoy = { navController.popBackStack(AlumnoHoy, inclusive = false) },
                    onRegistrarSerie = { ejercicioRutinaId ->
                        navController.navigate(
                            AlumnoRegistrarSerie(entry.toRoute<AlumnoSesion>().entrenamientoId, ejercicioRutinaId),
                        )
                    },
                    onCambiarEjercicio = { ejercicioRutinaId ->
                        navController.navigate(
                            AlumnoSelectorEjercicio(entry.toRoute<AlumnoSesion>().entrenamientoId, ejercicioRutinaId),
                        )
                    },
                    onAgregarEjercicio = {
                        navController.navigate(AlumnoSelectorEjercicio(entry.toRoute<AlumnoSesion>().entrenamientoId))
                    },
                    onAbrirCronometro = {
                        navController.navigate(AlumnoCronometro(entry.toRoute<AlumnoSesion>().entrenamientoId)) {
                            launchSingleTop = true
                        }
                    },
                    // El resumen reemplaza a la sesión en la pila: atrás desde el resumen vuelve a Hoy.
                    onFinalizada = {
                        navController.navigate(AlumnoResumen(entry.toRoute<AlumnoSesion>().entrenamientoId)) {
                            popUpTo<AlumnoSesion> { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    viewModel = hiltViewModel(entry),
                )
            }
            composable<AlumnoRegistrarSerie> { entry ->
                // La sesión siempre está debajo: es la dueña de "Deshacer" y se entera de lo que se guarda.
                val sesionViewModel: SesionViewModel = hiltViewModel(
                    remember(entry) { navController.getBackStackEntry<AlumnoSesion>() },
                )
                RegistrarSerieScreen(
                    onCerrar = { navController.popBackStack() },
                    // Con descanso, el Cronómetro ocupa el lugar de Registrar serie y ofrece él mismo "Deshacer"; sin
                    // descanso se vuelve a la sesión, que lo ofrece (D-86).
                    onGuardada = { serieId, conDescanso ->
                        if (conDescanso) {
                            navController.navigate(AlumnoCronometro(entry.toRoute<AlumnoRegistrarSerie>().entrenamientoId)) {
                                popUpTo<AlumnoRegistrarSerie> { inclusive = true }
                                launchSingleTop = true
                            }
                        } else {
                            sesionViewModel.onSerieGuardada(serieId)
                            navController.popBackStack()
                        }
                    },
                    onVolverAHoy = { navController.popBackStack(AlumnoHoy, inclusive = false) },
                    viewModel = hiltViewModel(entry),
                )
            }
            // El selector de ejercicios vive sobre la sesión. Cambiar un ejercicio vuelve a ella; sumar uno abre
            // Registrar serie de ese ejercicio sin crear nada hasta que se guarde su primera serie (parte 10d).
            composable<AlumnoSelectorEjercicio> { entry ->
                val ruta = entry.toRoute<AlumnoSelectorEjercicio>()
                val sesionEntry = remember(entry) { navController.getBackStackEntry<AlumnoSesion>() }
                val sesionViewModel: SesionViewModel = hiltViewModel(sesionEntry)
                SelectorDeEjercicioScreen(
                    ejercicioRutinaId = ruta.ejercicioRutinaId,
                    onVolver = { navController.popBackStack() },
                    onCambiado = { ejercicioRutinaId, nombreAnterior, nombreNuevo ->
                        sesionViewModel.onEjercicioCambiado(ejercicioRutinaId, nombreAnterior, nombreNuevo)
                        navController.popBackStack()
                    },
                    onElegidoParaAgregar = { ejercicioId ->
                        navController.navigate(AlumnoRegistrarExtra(ruta.entrenamientoId, ejercicioId))
                    },
                    viewModel = hiltViewModel(sesionEntry),
                )
            }
            composable<AlumnoRegistrarExtra> { entry ->
                val sesionViewModel: SesionViewModel = hiltViewModel(
                    remember(entry) { navController.getBackStackEntry<AlumnoSesion>() },
                )
                RegistrarSerieScreen(
                    // Atrás en la primera serie del extra vuelve al selector, con su filtro como estaba.
                    onCerrar = { navController.popBackStack() },
                    // Al guardar se limpia la pila hasta la sesión: el selector ya cumplió su función.
                    onGuardada = { serieId, conDescanso ->
                        if (conDescanso) {
                            navController.navigate(AlumnoCronometro(entry.toRoute<AlumnoRegistrarExtra>().entrenamientoId)) {
                                popUpTo<AlumnoSesion> { inclusive = false }
                                launchSingleTop = true
                            }
                        } else {
                            sesionViewModel.onSerieGuardada(serieId)
                            navController.popBackStack<AlumnoSesion>(inclusive = false)
                        }
                    },
                    onVolverAHoy = { navController.popBackStack(AlumnoHoy, inclusive = false) },
                    viewModel = hiltViewModel(entry),
                )
            }
            composable<AlumnoCronometro> { entry ->
                // Atrás del sistema vuelve a la sesión sin detener el descanso. "Registrar serie" reemplaza al
                // Cronómetro: Registrar serie queda sobre la sesión, como si se hubiera abierto desde ahí.
                CronometroScreen(
                    onVolver = { navController.popBackStack() },
                    onRegistrarSerie = { ejercicioRutinaId ->
                        navController.navigate(
                            AlumnoRegistrarSerie(entry.toRoute<AlumnoCronometro>().entrenamientoId, ejercicioRutinaId),
                        ) {
                            popUpTo<AlumnoCronometro> { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    viewModel = hiltViewModel(entry),
                )
            }
            // Tu semana se apila sobre Hoy sin barra inferior: atrás vuelve a Hoy.
            composable<AlumnoTuSemana> { entry ->
                TuSemanaScreen(
                    onVolver = { navController.popBackStack(AlumnoHoy, inclusive = false) },
                    onRevisarConsentimiento = { navController.navigate(Consentimiento) },
                    viewModel = hiltViewModel(entry),
                )
            }
            composable<AlumnoResumen> { entry ->
                ResumenScreen(
                    onListo = { navController.popBackStack(AlumnoHoy, inclusive = false) },
                    viewModel = hiltViewModel(entry),
                )
            }
        }

        if (BuildConfig.DEBUG) {
            composable<DesignSystemGalleryDebug> {
                DesignSystemGallery(onClose = { navController.popBackStack() })
            }
        }
    }
}

/** Entrada del grafo del constructor de rutinas: su ViewModelStoreOwner comparte el borrador entre pantallas. */
@Composable
private fun NavHostController.rutinaGraphEntry(entry: NavBackStackEntry): NavBackStackEntry =
    remember(entry) { getBackStackEntry(RutinaGraph) }

/** Entrada del grafo del constructor del plan: su ViewModelStoreOwner comparte el borrador entre pantallas. */
@Composable
private fun NavHostController.planGraphEntry(entry: NavBackStackEntry): NavBackStackEntry =
    remember(entry) { getBackStackEntry(PlanAlimentacionGraph) }

/** Entrada del grafo del alumno: su ViewModelStoreOwner comparte la rutina entre Hoy y Entrenar. */
@Composable
private fun NavHostController.alumnoGraphEntry(entry: NavBackStackEntry): NavBackStackEntry =
    remember(entry) { getBackStackEntry(AlumnoGraph) }

/**
 * Devuelve a Registrar comida el alimento elegido en la Búsqueda, el escáner o la Carga manual: se lo pasa a su
 * ViewModel (que sigue vivo debajo en la pila) y limpia la pila hasta ahí.
 */
@Composable
private fun NavHostController.elegirAlimento(entry: NavBackStackEntry, reemplazaClave: String?): (Alimento, OrigenDelAlimento) -> Unit {
    val registrar: RegistrarComidaViewModel = hiltViewModel(remember(entry) { getBackStackEntry<AlumnoRegistrarComida>() })
    return { alimento, origen ->
        registrar.onAlimentoElegido(alimento, reemplazaClave, origen)
        popBackStack<AlumnoRegistrarComida>(inclusive = false)
    }
}

/** Abre la sesión [entrenamientoId] directamente sobre Hoy, sacando Entrenar de la pila si venía de ahí. */
private fun NavHostController.abrirSesion(entrenamientoId: String) {
    navigate(AlumnoSesion(entrenamientoId)) {
        popUpTo(AlumnoHoy) { inclusive = false }
        launchSingleTop = true
    }
}

/** "Empezá": la sesión recién creada y, encima, Registrar serie del primer ejercicio. Atrás vuelve a la sesión. */
private fun NavHostController.abrirSesionConRegistro(entrenamientoId: String, ejercicioRutinaId: String) {
    abrirSesion(entrenamientoId)
    navigate(AlumnoRegistrarSerie(entrenamientoId, ejercicioRutinaId))
}

/** Cambia entre las pestañas del alumno dejando Hoy debajo: las pestañas no se acumulan en la pila. */
private fun NavHostController.cambiarAPestana(destino: Any) {
    navigate(destino) {
        popUpTo(AlumnoHoy) { inclusive = false }
        launchSingleTop = true
    }
}

/** Le deja a Progreso, que está debajo en la pila, el aviso de lo que se acaba de guardar. */
private fun NavHostController.avisarAProgreso(aviso: AvisoDeProgreso) {
    previousBackStackEntry?.savedStateHandle?.set(CLAVE_AVISO_DE_PROGRESO, aviso.name)
}
