package com.glasser.android.navigation

import kotlinx.serialization.Serializable

/**
 * Rutas tipadas del grafo de navegación raíz (Navigation Compose). Ninguna lleva datos del usuario como
 * argumento: una ruta se puede abrir con un Intent armado desde afuera, así que las pantallas leen la
 * sesión de la fuente local y nunca autorizan ni filtran con argumentos. Las del entrenamiento
 * ([AlumnoSesion], [AlumnoRegistrarSerie], [AlumnoRegistrarExtra], [AlumnoSelectorEjercicio],
 * [AlumnoCronometro] y [AlumnoResumen]) y [AlumnoRegistrarComida] llevan ids como argumento y son la excepción: el
 * repositorio los resuelve siempre contra el alumno de la sesión actual y, si no son suyos, responde como si no
 * existieran.
 */
@Serializable
internal object Splash

@Serializable
internal object Login

@Serializable
internal object PostLogin

/** Punto de entrada a la galería del sistema de diseño, solo alcanzable en builds de debug. */
@Serializable
internal object DesignSystemGalleryDebug

// Rutas de la feature alumnos (parte 6)
@Serializable
internal object ListadoAlumnos

@Serializable
internal object AltaAlumno

@Serializable
internal object ConfirmacionAlta

@Serializable
internal object DetalleAlumno

@Serializable
internal object Consentimiento

// Rutas del coach de engagement (parte 15c-2). El tablero es la pantalla inicial del coach (D-164); las alertas y el
// resumen semanal cuelgan del detalle del alumno y, como el resto de las rutas, leen el alumno seleccionado del NavHost.

/** El tablero del coach: raíz de su navegación y primer destino de la barra inferior. */
@Serializable
internal object CoachTablero

/** Las alertas del alumno seleccionado. Va fuera de la barra inferior, sobre el detalle del alumno. */
@Serializable
internal object CoachAlertas

/** El resumen semanal del alumno seleccionado. Va fuera de la barra inferior, sobre el detalle del alumno. */
@Serializable
internal object CoachResumen

// Rutas de la feature rutinas (parte 8a): constructor del coach. RutinaGraph agrupa las pantallas
// A a D para que compartan el borrador (un ViewModel por grafo) y se descarte al salir del grafo.
@Serializable
internal object RutinaGraph

/** Pantalla A: lista de días de la rutina. */
@Serializable
internal object RutinaDias

/** Pantalla B: ejercicios de un día. */
@Serializable
internal object RutinaDia

/** Pantalla C: selector de ejercicios del catálogo. */
@Serializable
internal object RutinaSelector

/** Pantalla D: parámetros de un ejercicio. */
@Serializable
internal object RutinaParametros

// Rutas del plan de alimentación del coach (parte 14b): constructor. PlanAlimentacionGraph agrupa las pantallas
// para que compartan el borrador (un ViewModel por grafo) y se descarte al salir del grafo.
@Serializable
internal object PlanAlimentacionGraph

/** Pantalla A: los días del plan. */
@Serializable
internal object PlanDias

/** Pantalla B: las comidas de un día. */
@Serializable
internal object PlanComidas

/** Alimentos de una comida (frame 19). */
@Serializable
internal object PlanAlimentos

/** Pantalla D: selector de alimentos del catálogo; la hoja de parámetros se abre sobre ella. */
@Serializable
internal object PlanSelector

/** Confirmación "Plan guardado · Versión N" (estado 31). Reemplaza a los días en la pila. */
@Serializable
internal object PlanGuardado

// Rutas del alumno (parte 10a). AlumnoGraph agrupa Hoy, Entrenar y Nutrición, los destinos de la barra
// inferior, para que compartan el ViewModel de la rutina.
@Serializable
internal object AlumnoGraph

/** Pantalla principal del alumno: a la que lleva el consentimiento. */
@Serializable
internal object AlumnoHoy

/** Los días de la rutina del alumno. */
@Serializable
internal object AlumnoEntrenar

/** Nombres de los argumentos de las rutas del entrenamiento: son los de las propiedades de [AlumnoSesion], [AlumnoRegistrarSerie], [AlumnoCronometro] y [AlumnoResumen]. */
internal const val ARGUMENTO_ENTRENAMIENTO_ID = "entrenamientoId"
internal const val ARGUMENTO_EJERCICIO_RUTINA_ID = "ejercicioRutinaId"

/** Los ejercicios del día de una sesión de entrenamiento (parte 10b). Va fuera de la barra inferior. */
@Serializable
internal data class AlumnoSesion(val entrenamientoId: String)

/**
 * Registrar la próxima serie de un ejercicio de la sesión: planificado, reemplazo o extra que ya tiene series.
 * [ejercicioRutinaId] es el id del ejercicio dentro de la sesión (`EjercicioEnSesion.id`). Va fuera de la barra
 * inferior.
 */
@Serializable
internal data class AlumnoRegistrarSerie(val entrenamientoId: String, val ejercicioRutinaId: String)

/** El resumen del entrenamiento recién finalizado. Va fuera de la barra inferior y reemplaza a la sesión en la pila. */
@Serializable
internal data class AlumnoResumen(val entrenamientoId: String)

/** El cronómetro de descanso de la sesión [entrenamientoId] (parte 10c). Va fuera de la barra inferior, sobre la sesión. */
@Serializable
internal data class AlumnoCronometro(val entrenamientoId: String)

/** Nombre del argumento de [AlumnoRegistrarExtra]: el ejercicio del catálogo que se va a sumar como extra. */
internal const val ARGUMENTO_EJERCICIO_ID = "ejercicioId"

/**
 * El selector de ejercicios del alumno (parte 10d). Con [ejercicioRutinaId] cambia ese ejercicio planificado por
 * otro del catálogo; sin él, suma un ejercicio extra a la sesión [entrenamientoId]. Va fuera de la barra inferior,
 * sobre la sesión.
 */
@Serializable
internal data class AlumnoSelectorEjercicio(val entrenamientoId: String, val ejercicioRutinaId: String? = null)

/**
 * Registrar la primera serie de un ejercicio extra que todavía no existe en la sesión: se crea al guardar esa
 * serie (parte 10d). [ejercicioId] es del catálogo. Las series siguientes del extra se registran con
 * [AlumnoRegistrarSerie], que lleva el id del extra.
 */
@Serializable
internal data class AlumnoRegistrarExtra(val entrenamientoId: String, val ejercicioId: String)

/** Nutrición: el plan de hoy y su comparativa. Tercer destino de la barra inferior del alumno (parte 12b). */
@Serializable
internal object AlumnoNutricion

/** Nombre del argumento de [AlumnoRegistrarComida]: es el de su propiedad. */
internal const val ARGUMENTO_COMIDA_PLANIFICADA_ID = "comidaPlanificadaId"

/**
 * Registrar la comida [comidaPlanificadaId] del plan de hoy con cambios o como comida libre. Va fuera de la barra
 * inferior, sobre Nutrición. El repositorio resuelve el id contra el plan del alumno de la sesión.
 */
@Serializable
internal data class AlumnoRegistrarComida(val comidaPlanificadaId: String)

/** Nombre del argumento de [AlumnoBuscarAlimento], [AlumnoEscanearCodigo] y [AlumnoCargarAlimento]. */
internal const val ARGUMENTO_REEMPLAZA_CLAVE = "reemplazaClave"

/** Nombre del argumento de [AlumnoCargarAlimento]: el código de barras que no se conocía. */
internal const val ARGUMENTO_CODIGO_DE_BARRAS = "codigo"

/**
 * Buscar un alimento para Registrar comida (parte 12b). Con [reemplazaClave] cambia ese alimento de la comida; sin
 * ella suma uno. Va fuera de la barra inferior, sobre Registrar comida.
 */
@Serializable
internal data class AlumnoBuscarAlimento(val reemplazaClave: String? = null)

/** El escáner de códigos de barras, abierto desde la Búsqueda. [reemplazaClave] viaja hasta Registrar comida. */
@Serializable
internal data class AlumnoEscanearCodigo(val reemplazaClave: String? = null)

/** La Carga manual de un alimento, con el [codigo] ya completado si vino del escáner. */
@Serializable
internal data class AlumnoCargarAlimento(val codigo: String? = null, val reemplazaClave: String? = null)

/** Progreso: peso, historial y fotos. Cuarto destino de la barra inferior del alumno (parte 13c). */
@Serializable
internal object AlumnoProgreso

/** Perfil: exportar los datos, cerrar sesión y eliminar la cuenta. Quinto y último destino de la barra inferior del alumno (RNF-29). */
@Serializable
internal object AlumnoPerfil

/**
 * Registrar peso, fuera de la barra inferior y sobre Progreso. Con [fecha] (ISO) cambia el peso de ese día; sin ella registra uno
 * nuevo. El ViewModel valida que sea uno de los 7 días permitidos: una fecha armada desde afuera no abre otra cosa.
 */
@Serializable
internal data class AlumnoRegistrarPeso(val fecha: String? = null)

/** Cámara, galería y vista previa de una foto nueva. Va fuera de la barra inferior, sobre Progreso. */
@Serializable
internal object AlumnoNuevaFoto

/** La grilla completa de las fotos de progreso ("Ver todas"). Va fuera de la barra inferior, sobre Progreso. */
@Serializable
internal object AlumnoFotosDeProgreso

/** La foto [fotoId] en grande. El repositorio la resuelve contra el alumno de la sesión: una foto ajena no existe. */
@Serializable
internal data class AlumnoFotoAmpliada(val fotoId: String)

/** Tu semana: el resumen semanal del alumno, desde la tarjeta de racha de Hoy. Va fuera de la barra inferior y sobre Hoy. */
@Serializable
internal object AlumnoTuSemana

/** Clave con la que Registrar peso y Nueva foto le dejan a Progreso el aviso de lo que se guardó. */
internal const val CLAVE_AVISO_DE_PROGRESO = "avisoDeProgreso"

/** Clave con la que Alertas le avisa al Tablero, que está debajo en la pila, que al volver tiene que refrescarse sin antirrebote. */
internal const val CLAVE_TABLERO_DESACTUALIZADO = "tableroDesactualizado"
