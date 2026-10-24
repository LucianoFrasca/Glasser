package com.glasser.android.core.sync

import java.security.GeneralSecurityException
import javax.inject.Inject

/**
 * Único punto de escritura de la cola de salida: cifra el payload ([CifradorDeCola], D-74) y escribe
 * la fila. Ningún repositorio llama a [OutboxDao.insertar] directo.
 *
 * Se llama dentro de la transacción de la escritura local (CLAUDE.md, regla 2) y, al terminarla, quien
 * llama programa el envío con [ProgramadorSync.sincronizarAhora] (D-55).
 */
class ColaDeSalida @Inject constructor(
    private val dao: OutboxDao,
    private val cifrador: CifradorDeCola,
) {

    /**
     * Encola [fila] (armada con [OutboxEntity.nueva]) con su payload cifrado.
     *
     * @throws GeneralSecurityException si el Keystore no pudo cifrar. No se escribe nada y la
     *   transacción que la contiene se revierte: quien llama informa el error, nunca guarda en claro.
     */
    suspend fun encolar(fila: OutboxEntity) {
        dao.insertar(cifrador.cifrar(fila))
    }
}
