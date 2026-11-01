package com.glasser.android.feature.progreso.data

import com.glasser.android.core.sync.ManejadorDeOperacion
import com.glasser.android.core.sync.OutboxEntity
import javax.inject.Inject
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody

/*
 * Los dos tipos de operación del progreso en la cola de salida (D-129, D-130). Ninguno redefine `yaAplicada`
 * (queda en `false`): las altas son idempotentes por id y un reintento después de una respuesta perdida
 * recibe 200, así que ningún 4xx significa "ya estaba aplicada". La clasificación es la de
 * `ProcesadorOutbox.clasificarHttp` sin cambios (D-131): los 4xx son definitivos, incluido el `409`
 * `CONSENTIMIENTO_REQUERIDO`; los 5xx (también el `503` `SERVIDOR_OCUPADO`) y la falta de red se reintentan.
 */

/** Tipos y entidades de las filas del progreso. */
object OperacionDeProgreso {
    const val TIPO_PESO_REGISTRADO = "PESO_REGISTRADO"
    const val TIPO_FOTO_SUBIDA = "FOTO_SUBIDA"
    const val ENTIDAD_PESO = "PESO"
    const val ENTIDAD_FOTO = "FOTO"
}

/**
 * `PESO_REGISTRADO`: `entidadId` es el id del peso y el payload, [PesoRegistradoPayload]. Un reemplazo del
 * mismo día retira esta fila de la cola antes de encolar la suya (D-129), así nunca sale un id viejo después
 * de uno nuevo.
 */
class ManejadorPesoRegistrado @Inject constructor(
    private val api: ProgresoApi,
    private val json: Json,
) : ManejadorDeOperacion {

    override val tipoOperacion: String = OperacionDeProgreso.TIPO_PESO_REGISTRADO

    override suspend fun enviar(fila: OutboxEntity) {
        val payload = json.decodeFromString<PesoRegistradoPayload>(fila.payload)
        api.registrarPeso(payload.fecha, payload.cuerpo)
    }
}

/**
 * `FOTO_SUBIDA`: `entidadId` es el id de la foto y el payload, [FotoSubidaPayload]. El JPEG se lee del
 * [AlmacenDeFotos] recién al enviar. Si ya no está, tira [ArchivoDeFotoNoDisponible]: la cola la clasifica
 * como error local y la fila pasa a ERROR, porque reintentar no lo trae de vuelta. La excepción no lleva la
 * ruta ni el nombre del archivo.
 */
class ManejadorFotoSubida @Inject constructor(
    private val api: ProgresoApi,
    private val almacen: AlmacenDeFotos,
    private val json: Json,
) : ManejadorDeOperacion {

    override val tipoOperacion: String = OperacionDeProgreso.TIPO_FOTO_SUBIDA

    override suspend fun enviar(fila: OutboxEntity) {
        val payload = json.decodeFromString<FotoSubidaPayload>(fila.payload)
        val archivo = almacen.archivo(payload.id)
        if (!archivo.isFile) throw ArchivoDeFotoNoDisponible()
        val parte = MultipartBody.Part.createFormData(PARTE_ARCHIVO, NOMBRE_ARCHIVO, archivo.asRequestBody(JPEG))
        api.subirFoto(payload.id, parte, payload.fecha.toRequestBody(TEXTO))
    }

    private companion object {
        const val PARTE_ARCHIVO = "archivo"

        /** Nombre fijo: el backend no lo usa (D-117) y así no viaja nada del celular. */
        const val NOMBRE_ARCHIVO = "foto.jpg"
        val JPEG = "image/jpeg".toMediaType()
        val TEXTO = "text/plain".toMediaType()
    }
}

/** El archivo de una foto encolada ya no está en el celular. No es una [java.io.IOException]: no se reintenta. */
class ArchivoDeFotoNoDisponible : Exception()
