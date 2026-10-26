package com.glasser.android.feature.entrenamiento.data

import com.glasser.android.core.sync.ManejadorDeOperacion
import com.glasser.android.core.sync.OutboxEntity
import javax.inject.Inject
import kotlinx.serialization.json.Json

/*
 * Los tres tipos de operación del entrenamiento en la cola de salida (D-55, D-78). Cada payload es el
 * cuerpo del request (más el id de la sesión en la serie, que va en la ruta) y no depende de otras
 * tablas. Ninguno redefine `yaAplicada` (queda en `false`): las creaciones son idempotentes por id y
 * un reintento después de una respuesta perdida recibe 200, así que ningún 4xx significa "ya estaba
 * aplicada". Un 409 `ORDEN_REPETIDO` o `ENTRENAMIENTO_FINALIZADO` es un rechazo de verdad.
 */

/** Tipos y entidades de las filas del entrenamiento. */
object OperacionDeEntrenamiento {
    const val TIPO_ENTRENAMIENTO_INICIADO = "ENTRENAMIENTO_INICIADO"
    const val TIPO_SERIE_REGISTRADA = "SERIE_REGISTRADA"
    const val TIPO_ENTRENAMIENTO_FINALIZADO = "ENTRENAMIENTO_FINALIZADO"
    const val ENTIDAD_ENTRENAMIENTO = "ENTRENAMIENTO"
    const val ENTIDAD_SERIE = "SERIE"
}

/** `ENTRENAMIENTO_INICIADO`: `entidadId` es el id de la sesión y el payload, `{id, diaRutinaId, iniciadoEn}`. */
class ManejadorEntrenamientoIniciado @Inject constructor(
    private val api: EntrenamientoApi,
    private val json: Json,
) : ManejadorDeOperacion {

    override val tipoOperacion: String = OperacionDeEntrenamiento.TIPO_ENTRENAMIENTO_INICIADO

    override suspend fun enviar(fila: OutboxEntity) {
        api.iniciar(json.decodeFromString<IniciarEntrenamientoRequestDto>(fila.payload))
    }
}

/**
 * `SERIE_REGISTRADA`: `entidadId` es el id de la serie y el payload, [SerieRegistradaPayload]. Se
 * encola retenida para poder deshacerla (D-77), siempre después de la fila que inicia su sesión.
 */
class ManejadorSerieRegistrada @Inject constructor(
    private val api: EntrenamientoApi,
    private val json: Json,
) : ManejadorDeOperacion {

    override val tipoOperacion: String = OperacionDeEntrenamiento.TIPO_SERIE_REGISTRADA

    override suspend fun enviar(fila: OutboxEntity) {
        val payload = json.decodeFromString<SerieRegistradaPayload>(fila.payload)
        api.registrarSerie(payload.entrenamientoId, payload.serie)
    }
}

/** `ENTRENAMIENTO_FINALIZADO`: `entidadId` es el id de la sesión, que va en la ruta, y el payload, `{finalizadoEn}`. */
class ManejadorEntrenamientoFinalizado @Inject constructor(
    private val api: EntrenamientoApi,
    private val json: Json,
) : ManejadorDeOperacion {

    override val tipoOperacion: String = OperacionDeEntrenamiento.TIPO_ENTRENAMIENTO_FINALIZADO

    override suspend fun enviar(fila: OutboxEntity) {
        api.finalizar(fila.entidadId, json.decodeFromString<FinalizarEntrenamientoRequestDto>(fila.payload))
    }
}
