package com.glasser.android.feature.progreso.domain

import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/**
 * Peso corporal y fotos de progreso del alumno, offline first (reglas 1 y 2; D-128 a D-133). Nunca recibe un
 * alumnoId: siempre es el de la sesión (regla 3). La UI lee de Room; registrar un peso y guardar una foto
 * escriben en Room y en la cola en una transacción, sin red. Borrar sí necesita red (D-121, D-132). Los
 * fallos son [ErrorDeProgreso].
 */
interface ProgresoRepository {

    /** El historial, el peso actual y sus variaciones. Emite de nuevo ante cualquier cambio de Room o de la cola. */
    fun observarPeso(): Flow<ProgresoDePeso>

    /**
     * Si el alumno de la sesión ya aceptó el consentimiento en este celular (la marca local `consentimiento_local`, D-63). Sin
     * ella no se abre la cámara ni la galería (progreso.md 6.3). Emite de nuevo si cambia.
     */
    fun observarConsentimiento(): Flow<Boolean>

    /** Las fotos, de la fecha más reciente a la más vieja, con su estado de subida. */
    fun observarFotos(): Flow<List<FotoDeProgreso>>

    /**
     * Guarda [kg] (entero o con 1 decimal, de 20 a 500) como el peso de [fecha] (de hoy a 7 días atrás) y
     * devuelve su id, un UUID del dispositivo. Si ese día ya tenía peso lo reemplaza: el anterior se borra y
     * su envío pendiente sale de la cola en la misma transacción (D-129).
     */
    suspend fun registrarPeso(fecha: LocalDate, kg: BigDecimal): Result<String>

    /**
     * Borra el peso de [fecha] en el backend y, si salió bien, en el celular con su fila de la cola. Sin red
     * falla al instante con [ErrorDeProgreso.SinConexion] y no toca nada (D-132).
     */
    suspend fun borrarPeso(fecha: LocalDate): Result<Unit>

    /**
     * Comprime la imagen de [uri], la guarda en el celular con [fecha] y la encola para subirla. Devuelve el id
     * de la foto, un UUID del dispositivo. [uri] tiene que ser `content://` (selector de fotos, MediaStore o
     * FileProvider); cualquier otro esquema falla con [ErrorDeProgreso.OrigenNoPermitido] (D-137).
     */
    suspend fun guardarFoto(fecha: LocalDate, uri: String): Result<String>

    /**
     * Borra la foto [id] en el backend y, si salió bien, en el celular con su archivo y su fila de la cola. Sin
     * red falla al instante con [ErrorDeProgreso.SinConexion] y no toca nada, aunque la foto no se haya subido
     * todavía (D-132).
     */
    suspend fun borrarFoto(id: String): Result<Unit>

    /**
     * Trae del backend los pesos de los últimos 90 días y los metadatos de las fotos, y actualiza Room sin
     * tocar lo que todavía tiene fila en la cola (D-133). Lo llama la pantalla al abrir Progreso.
     */
    suspend fun refrescar(): Result<Unit>

    /** Descarga el archivo de la foto [id] cuando está en el backend y no en el celular (D-133). */
    suspend fun descargarFoto(id: String): Result<Unit>
}
