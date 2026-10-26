package com.glasser.android.testutil

import com.glasser.android.feature.entrenamiento.data.EntrenamientoApi
import com.glasser.android.feature.entrenamiento.data.FinalizarEntrenamientoRequestDto
import com.glasser.android.feature.entrenamiento.data.IniciarEntrenamientoRequestDto
import com.glasser.android.feature.entrenamiento.data.RegistrarSerieRequestDto
import java.util.concurrent.CopyOnWriteArrayList

/**
 * [EntrenamientoApi] en memoria: registra cada pedido con su ruta y su cuerpo, en orden. Responde 2xx
 * salvo que [alPedir] tire (un `HttpException` o un `IOException`).
 */
class FakeEntrenamientoApi : EntrenamientoApi {

    /** Un pedido recibido. [entrenamientoId] es el de la ruta (`null` en `iniciar`, que no lo lleva). */
    data class Pedido(val operacion: String, val entrenamientoId: String?, val cuerpo: Any)

    val pedidos = CopyOnWriteArrayList<Pedido>()

    var alPedir: suspend (Pedido) -> Unit = {}

    override suspend fun iniciar(cuerpo: IniciarEntrenamientoRequestDto) {
        recibir(Pedido(INICIAR, null, cuerpo))
    }

    override suspend fun registrarSerie(entrenamientoId: String, cuerpo: RegistrarSerieRequestDto) {
        recibir(Pedido(REGISTRAR_SERIE, entrenamientoId, cuerpo))
    }

    override suspend fun finalizar(entrenamientoId: String, cuerpo: FinalizarEntrenamientoRequestDto) {
        recibir(Pedido(FINALIZAR, entrenamientoId, cuerpo))
    }

    private suspend fun recibir(pedido: Pedido) {
        pedidos += pedido
        alPedir(pedido)
    }

    companion object {
        const val INICIAR = "iniciar"
        const val REGISTRAR_SERIE = "registrarSerie"
        const val FINALIZAR = "finalizar"
    }
}
