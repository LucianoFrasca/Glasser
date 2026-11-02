package com.glasser.android.core.sync

import java.security.GeneralSecurityException
import java.time.Instant
import javax.inject.Inject

/**
 * Único punto de escritura de la cola de salida: cifra el payload ([CifradorDeCola], D-74) y escribe
 * la fila. Ningún repositorio llama a [OutboxDao.insertar] directo. También quita una fila retenida
 * al deshacer su registro ([quitarRetenida]).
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

    /**
     * Deshacer (D-77): borra las filas pendientes del registro [entidadId] del alumno [alumnoId] si en
     * [ahora] siguen retenidas y dentro de la ventana para deshacer, con las reglas de `Retencion.kt`.
     * Devuelve `false` si no borró nada (ya pasó la ventana, ya se envió, está en ERROR o es de otro
     * alumno). Se llama dentro de la transacción que borra el registro.
     */
    suspend fun quitarRetenida(alumnoId: String, entidadId: String, ahora: Instant): Boolean =
        dao.borrarRetenida(
            alumnoId = alumnoId,
            entidadId = entidadId,
            ahoraMillis = ahora.toEpochMilli(),
            margenMillis = MARGEN_DESHACER.toMillis(),
            retencionMaximaMillis = RETENCION_MAXIMA.toMillis(),
        ) > 0

    /**
     * Saca de la cola las filas de tipo [tipoOperacion] del registro [entidadId] del alumno [alumnoId], en
     * cualquier estado: el registro se reemplazó o se borró y su envío ya no corresponde (D-129, D-132). Si la
     * fila estaba en vuelo, el procesador la termina y después no encuentra nada que borrar ni que marcar. Se
     * llama dentro de la transacción que reemplaza o borra el registro.
     */
    suspend fun retirar(alumnoId: String, tipoOperacion: String, entidadId: String) {
        dao.borrarDeEntidad(alumnoId, tipoOperacion, entidadId)
    }
}
