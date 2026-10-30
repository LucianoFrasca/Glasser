package com.glasser.android.feature.nutricion.data

import com.glasser.android.core.sync.ManejadorDeOperacion
import com.glasser.android.core.sync.OutboxEntity
import javax.inject.Inject
import kotlinx.serialization.json.Json

/** Tipos y entidades de las filas de la nutrición en la cola de salida (D-103). */
object OperacionDeNutricion {
    const val TIPO_COMIDA_REGISTRADA = "COMIDA_REGISTRADA"
    const val ENTIDAD_COMIDA = "COMIDA"
}

/**
 * `COMIDA_REGISTRADA`: `entidadId` es el id del registro y el payload, el cuerpo exacto del request
 * ([RegistrarComidaRequestDto]), que no depende de otras tablas (D-55). Se encola retenida para poder
 * deshacerla (D-77).
 *
 * No redefine `yaAplicada` (queda en `false`): la creación es idempotente por id y un reintento después
 * de una respuesta perdida recibe `200`, así que ningún 4xx significa "ya estaba aplicada". Un `409`
 * `COMIDA_YA_REGISTRADA` (la comida de ese día entró con otro id) o `LIMITE_DE_REGISTROS_DE_COMIDA` es un
 * rechazo de verdad y la fila pasa a ERROR; el `409` `CONFLICTO_CONCURRENCIA` lo reintenta la cola (D-101).
 */
class ManejadorComidaRegistrada @Inject constructor(
    private val api: RegistroComidaApi,
    private val json: Json,
) : ManejadorDeOperacion {

    override val tipoOperacion: String = OperacionDeNutricion.TIPO_COMIDA_REGISTRADA

    override suspend fun enviar(fila: OutboxEntity) {
        api.registrar(json.decodeFromString<RegistrarComidaRequestDto>(fila.payload))
    }
}
