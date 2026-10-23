package com.glasser.android.testutil

import com.glasser.android.feature.rutinas.data.EjercicioApi
import com.glasser.android.feature.rutinas.data.EjercicioDto
import com.glasser.android.feature.rutinas.data.EjerciciosPaginaDto
import com.glasser.android.feature.rutinas.data.GrupoMuscularDto
import java.util.concurrent.CopyOnWriteArrayList

/** [EjercicioApi] en memoria. Cada test define qué responde; si no lo define, falla. */
class FakeEjercicioApi : EjercicioApi {

    /** Parámetros de un pedido de página, para verificar qué se pidió. */
    data class PedidoDePagina(val q: String?, val grupoMuscularId: String?, val page: Int, val size: Int)

    var alPedirGrupos: suspend () -> List<GrupoMuscularDto> = { error("gruposMusculares no configurado") }
    var alPedirPagina: suspend (PedidoDePagina) -> EjerciciosPaginaDto = { error("ejercicios no configurado") }

    val paginasPedidas = CopyOnWriteArrayList<PedidoDePagina>()

    override suspend fun gruposMusculares(): List<GrupoMuscularDto> = alPedirGrupos()

    override suspend fun ejercicios(q: String?, grupoMuscularId: String?, page: Int, size: Int): EjerciciosPaginaDto {
        val pedido = PedidoDePagina(q, grupoMuscularId, page, size)
        paginasPedidas += pedido
        return alPedirPagina(pedido)
    }
}

/**
 * Responde [ejercicios] partidos en páginas de `pedido.size`, como el backend: la página fuera de
 * rango viene vacía y [EjerciciosPaginaDto.totalPaginas] es el mismo en todas.
 */
fun paginar(ejercicios: List<EjercicioDto>): suspend (FakeEjercicioApi.PedidoDePagina) -> EjerciciosPaginaDto = { pedido ->
    val paginas = ejercicios.chunked(pedido.size)
    EjerciciosPaginaDto(
        contenido = paginas.getOrElse(pedido.page) { emptyList() },
        pagina = pedido.page,
        tamanio = pedido.size,
        totalElementos = ejercicios.size.toLong(),
        totalPaginas = paginas.size,
    )
}

val GRUPO_PECHO = GrupoMuscularDto("g-pecho", "Pecho")
val GRUPO_BICEPS = GrupoMuscularDto("g-biceps", "Bíceps")

fun ejercicioDto(id: String, nombre: String, grupo: GrupoMuscularDto = GRUPO_PECHO) =
    EjercicioDto(id = id, nombre = nombre, grupoMuscular = grupo)
