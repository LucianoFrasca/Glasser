package com.glasser.android.feature.alumnos.data

import com.glasser.android.core.sync.ManejadorDeOperacion
import com.glasser.android.core.sync.OutboxEntity
import javax.inject.Inject
import kotlinx.serialization.json.Json

/**
 * Envía el consentimiento aceptado sin conexión (`POST /api/alumno/consentimiento`). El payload es el
 * cuerpo del request (`{"acepto":true}`); el alumnoId no viaja, sale del JWT.
 *
 * El backend no recibe un id: el consentimiento es inmutable y un segundo envío responde `409`
 * `CONSENTIMIENTO_YA_ACEPTADO`. Para esta operación eso significa que ya está aplicada (por ejemplo,
 * la respuesta del primer envío se perdió), así que la fila se da por enviada (D-54).
 */
class ManejadorConsentimiento @Inject constructor(
    private val api: AlumnoApi,
    private val json: Json,
) : ManejadorDeOperacion {

    override val tipoOperacion: String = TIPO_CONSENTIMIENTO_ACEPTADO

    override suspend fun enviar(fila: OutboxEntity) {
        api.aceptarConsentimiento(json.decodeFromString<ConsentimientoRequestDto>(fila.payload))
    }

    override fun yaAplicada(codigoHttp: Int, codigoApi: String?): Boolean =
        codigoHttp == 409 && codigoApi == CODIGO_CONSENTIMIENTO_YA_ACEPTADO

    companion object {
        const val TIPO_CONSENTIMIENTO_ACEPTADO = "CONSENTIMIENTO_ACEPTADO"
        const val ENTIDAD_ALUMNO = "ALUMNO"
        private const val CODIGO_CONSENTIMIENTO_YA_ACEPTADO = "CONSENTIMIENTO_YA_ACEPTADO"
    }
}
