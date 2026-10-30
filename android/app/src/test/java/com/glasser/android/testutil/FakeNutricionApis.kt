package com.glasser.android.testutil

import com.glasser.android.feature.nutricion.data.AlimentoApi
import com.glasser.android.feature.nutricion.data.AlimentoDto
import com.glasser.android.feature.nutricion.data.AlimentosPaginaDto
import com.glasser.android.feature.nutricion.data.PlanAlimentacionAlumnoApi
import com.glasser.android.feature.nutricion.data.PlanAlimentacionDto
import com.glasser.android.feature.nutricion.data.RegistrarComidaRequestDto
import com.glasser.android.feature.nutricion.data.RegistroComidaApi
import java.util.concurrent.CopyOnWriteArrayList
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

/** [PlanAlimentacionAlumnoApi] que responde [respuesta] (o tira lo que tire). Cuenta los pedidos. */
class FakePlanAlimentacionAlumnoApi(var respuesta: suspend () -> Response<PlanAlimentacionDto>) : PlanAlimentacionAlumnoApi {
    var pedidos = 0
        private set

    override suspend fun vigente(): Response<PlanAlimentacionDto> {
        pedidos++
        return respuesta()
    }
}

/** [AlimentoApi] en memoria: registra cada pedido y responde lo que digan [alBuscar] y [alPedirCodigo]. */
class FakeAlimentoApi : AlimentoApi {
    val busquedas = CopyOnWriteArrayList<Pair<String, Int>>()
    val codigos = CopyOnWriteArrayList<String>()

    var alBuscar: suspend (String, Int) -> AlimentosPaginaDto = { _, pagina -> AlimentosPaginaDto(emptyList(), pagina, 50, 0, 0) }
    var alPedirCodigo: suspend (String) -> Response<AlimentoDto> = { respuestaVacia(404) }

    override suspend fun buscar(q: String, pagina: Int): AlimentosPaginaDto {
        busquedas += q to pagina
        return alBuscar(q, pagina)
    }

    override suspend fun porCodigoDeBarras(codigo: String): Response<AlimentoDto> {
        codigos += codigo
        return alPedirCodigo(codigo)
    }
}

/** [RegistroComidaApi] que registra cada cuerpo recibido y responde 2xx salvo que [alPedir] tire. */
class FakeRegistroComidaApi : RegistroComidaApi {
    val pedidos = CopyOnWriteArrayList<RegistrarComidaRequestDto>()
    var alPedir: suspend (RegistrarComidaRequestDto) -> Unit = {}

    override suspend fun registrar(cuerpo: RegistrarComidaRequestDto) {
        pedidos += cuerpo
        alPedir(cuerpo)
    }
}

/** Una respuesta no exitosa (o un `204`) sin cuerpo útil. */
fun <T> respuestaVacia(codigo: Int): Response<T> =
    if (codigo in 200..299) Response.success(codigo, null as T?) else Response.error(codigo, "{}".toResponseBody(JSON))

private val JSON = "application/json".toMediaType()
