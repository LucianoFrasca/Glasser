package com.glasser.android.feature.progreso.domain

import java.time.Instant
import java.time.LocalDate

/*
 * Modelos del progreso corporal del alumno (parte 13b): peso del día y fotos libres con fecha. Son datos de
 * salud: nunca se loguean (regla 9). Los kg van en décimas enteras (72,5 kg = 725), como el `NUMERIC(4,1)`
 * del backend (D-114), para no pasar nunca por `Double`.
 */

/** Si un peso ya llegó al backend. Sale de la fila de la cola de ese peso (D-128). */
enum class EstadoDePeso {
    /** Ya está en el backend (no tiene fila en la cola). */
    ENVIADO,

    /** Todavía no se envió, o falló de forma reintentable: se envía solo. */
    PENDIENTE,

    /** El backend lo rechazó (4xx): queda en el celular y no se reenvía. */
    ERROR,
}

/** Si una foto ya está subida. Sale de la fila de la cola de esa foto (D-128). */
enum class EstadoDeFoto {
    /** Guardada en el celular y esperando a subirse (o reintentando sola). */
    PENDIENTE_DE_SUBIDA,

    /** Ya está en el backend. */
    SUBIDA,

    /** El backend la rechazó (4xx) o el archivo ya no está en el celular: no se reintenta. */
    ERROR,
}

/** El peso de un día. [id] es el UUID que se mandó (o se va a mandar) al backend. */
data class RegistroDePeso(
    val id: String,
    val fecha: LocalDate,
    val decimasKg: Int,
    val estado: EstadoDePeso,
)

/**
 * El peso del alumno como lo muestra Progreso: el [historial] del más reciente al más viejo, el peso
 * [actual] (el de fecha más reciente) y cuánto cambió, en décimas de kg, contra el primer registro guardado
 * en el celular ([variacionDesdeInicioDecimas]) y contra el anterior ([variacionDesdeAnteriorDecimas]). Las
 * variaciones son `null` con menos de dos pesos. Un valor negativo es que bajó.
 */
data class ProgresoDePeso(
    val historial: List<RegistroDePeso>,
    val actual: RegistroDePeso?,
    val variacionDesdeInicioDecimas: Int?,
    val variacionDesdeAnteriorDecimas: Int?,
)

/**
 * Una foto de progreso. [rutaLocal] es el archivo JPEG en el celular, o `null` si la foto está en el backend
 * y todavía no se descargó ([ProgresoRepository.descargarFoto]). [creadaEn] ordena las fotos del mismo día.
 */
data class FotoDeProgreso(
    val id: String,
    val fecha: LocalDate,
    val creadaEn: Instant,
    val rutaLocal: String?,
    val estado: EstadoDeFoto,
)
