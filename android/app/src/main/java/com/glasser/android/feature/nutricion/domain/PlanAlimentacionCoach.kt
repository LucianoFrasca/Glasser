package com.glasser.android.feature.nutricion.domain

import java.time.Instant

/**
 * Una versión del plan de alimentación de un alumno, vista por su coach. [dias] van de lunes a domingo, con
 * claves locales nuevas (los ids del servidor cambian en cada guardado y no se usan como identidad, spec 0.2):
 * es lo que [BorradorPlan.desde] toma como punto de partida.
 */
data class PlanAlimentacionCoach(
    val versionId: String,
    val version: Int,
    val fechaInicio: Instant,
    val dias: List<DiaBorrador>,
)

/** Una página de la búsqueda de alimentos del coach: 50 por página, desde 0. */
data class PaginaDeAlimentos(
    val alimentos: List<Alimento>,
    val pagina: Int,
    val hayMas: Boolean,
)

/**
 * Plan de alimentación de un alumno, armado por su coach (RF-03). Todo es en línea (spec 0.2): no pasa por Room
 * ni por la cola de salida, y el coach sale siempre del token. Sin red informada, cada llamada falla al instante
 * con el `SinConexion` de su error, sin esperar un timeout.
 */
interface PlanAlimentacionCoachRepository {

    /**
     * La versión vigente del plan de [alumnoId], o `null` si todavía no tiene (`204`, no es un error). Los fallos
     * son [ErrorDePlanCoach].
     */
    suspend fun vigente(alumnoId: String): Result<PlanAlimentacionCoach?>

    /**
     * Guarda [borrador] entero como una versión nueva y la devuelve (su `version` es el número a mostrar). El
     * borrador tiene que pasar [BorradorPlan.validar] antes: si el backend lo rechaza, falla con
     * [ErrorDePlanCoach.Validacion]. Con [ErrorDePlanCoach.SinConexion] no se sabe si llegó.
     */
    suspend fun guardar(alumnoId: String, borrador: BorradorPlan): Result<PlanAlimentacionCoach>

    /**
     * La página [pagina] de los alimentos cuyo nombre o marca contienen [texto], sin mayúsculas ni acentos: los
     * globales y los cargados a mano por el coach (D-52). Los fallos son [ErrorDeAlimento].
     */
    suspend fun buscarAlimentos(texto: String, pagina: Int): Result<PaginaDeAlimentos>
}

/**
 * Fallos de leer o guardar el plan de un alumno, ya traducidos para la UI. Solo [Validacion] lleva texto del
 * backend, el mensaje en español que escribe para el usuario (D-47); el resto la UI lo elige según el tipo.
 */
sealed class ErrorDePlanCoach : Exception() {

    /** No hay red o no se pudo contactar al servidor. Si fue un guardado, no se sabe si llegó. */
    class SinConexion : ErrorDePlanCoach()

    /** El alumno no existe, es de otro coach o está dado de baja (`404`). El borrador ya no tiene dónde guardarse. */
    class AlumnoNoDisponible : ErrorDePlanCoach()

    /** Otro guardado del mismo plan se procesó al mismo tiempo (`409` `CONFLICTO_CONCURRENCIA`). Hay que recargar. */
    class ConflictoDeConcurrencia : ErrorDePlanCoach()

    /**
     * El backend rechazó el plan (`400` `VALIDACION`). [mensaje] es el texto general; [detalles] ubica cada problema
     * en el borrador enviado, cuando el backend informa el campo.
     */
    class Validacion(
        val mensaje: String,
        val detalles: List<DetalleDeValidacionPlan>,
    ) : ErrorDePlanCoach()

    /** Error del servidor, respuesta que no se pudo interpretar o sesión sin coach. */
    class Inesperado : ErrorDePlanCoach()
}

/**
 * Un problema puntual de un `400`, ubicado en el borrador que se mandó: [dia], y las claves locales de la [comida]
 * y del [alimento] (`null` si el problema no es de ese nivel). [mensaje] viene del backend, en español.
 */
data class DetalleDeValidacionPlan(
    val dia: DiaDeLaSemana?,
    val comida: Long?,
    val alimento: Long?,
    val mensaje: String,
)
