package com.glasser.android.core.sync

/**
 * Sabe enviar un tipo de operación de la cola de salida. Cada funcionalidad registra el suyo con
 * `@IntoSet` en su módulo de Hilt, y [ProcesadorOutbox] elige por [tipoOperacion]: sumar un tipo
 * nuevo no cambia el worker (D-55).
 */
interface ManejadorDeOperacion {

    /** Valor de [OutboxEntity.tipoOperacion] que atiende. Único entre todos los manejadores. */
    val tipoOperacion: String

    /**
     * Arma el request desde [fila] (su `payload` y su `entidadId`) y lo envía con el cliente
     * autenticado. El `payload` llega en claro: lo descifra [ProcesadorOutbox] (D-74). Termina normalmente con un 2xx. Ante un fallo deja pasar la excepción
     * (`HttpException`, `IOException`, etc.): la clasifica [ProcesadorOutbox].
     */
    suspend fun enviar(fila: OutboxEntity)

    /**
     * Si una respuesta de error significa, para este tipo, que la operación ya estaba aplicada en el
     * backend (por ejemplo, un reintento después de un envío exitoso cuya respuesta se perdió). En ese
     * caso la fila se da por enviada. [codigoApi] es el `codigo` del `ApiError`, o `null` si no vino.
     */
    fun yaAplicada(codigoHttp: Int, codigoApi: String?): Boolean = false
}
