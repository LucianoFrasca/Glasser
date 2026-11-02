package com.glasser.android.testutil

import com.glasser.android.feature.nutricion.data.AlimentoApi
import com.glasser.android.feature.nutricion.data.AlimentoDto
import com.glasser.android.feature.nutricion.data.AlimentosPaginaDto
import com.glasser.android.feature.nutricion.data.CrearAlimentoRequestDto
import com.glasser.android.feature.nutricion.data.GuardarPlanAlimentacionRequestDto
import com.glasser.android.feature.nutricion.data.PlanAlimentacionCoachApi
import com.glasser.android.feature.nutricion.data.PorcionDto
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

/** [AlimentoApi] en memoria: registra cada pedido y responde lo que digan [alBuscar], [alPedirCodigo] y [alCrear]. */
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

    val creados = CopyOnWriteArrayList<CrearAlimentoRequestDto>()

    /** Por defecto responde el alimento MANUAL que crearía el backend, con id y porción fijos. */
    var alCrear: suspend (CrearAlimentoRequestDto) -> AlimentoDto = { cuerpo ->
        AlimentoDto(
            id = "a-creado",
            nombre = cuerpo.nombre,
            marca = cuerpo.marca,
            codigoBarras = cuerpo.codigoBarras,
            fuente = "MANUAL",
            porciones = listOf(
                with(cuerpo.porcion) {
                    PorcionDto("p-creado", descripcion, gramos, kcal, proteinas, carbohidratos, grasas, base = true)
                },
            ),
        )
    }

    override suspend fun crear(cuerpo: CrearAlimentoRequestDto): AlimentoDto {
        creados += cuerpo
        return alCrear(cuerpo)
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

/** [PlanAlimentacionCoachApi] en memoria. Cada test define qué responde; si no lo define, falla. */
class FakePlanAlimentacionCoachApi : PlanAlimentacionCoachApi {

    var alPedirVigente: suspend (alumnoId: String) -> Response<PlanAlimentacionDto> = { error("vigente no configurado") }
    var alGuardar: suspend (alumnoId: String, cuerpo: GuardarPlanAlimentacionRequestDto) -> PlanAlimentacionDto =
        { _, _ -> error("guardar no configurado") }

    val vigentesPedidas = CopyOnWriteArrayList<String>()
    val guardados = CopyOnWriteArrayList<Pair<String, GuardarPlanAlimentacionRequestDto>>()

    override suspend fun vigente(alumnoId: String): Response<PlanAlimentacionDto> {
        vigentesPedidas += alumnoId
        return alPedirVigente(alumnoId)
    }

    override suspend fun guardar(alumnoId: String, cuerpo: GuardarPlanAlimentacionRequestDto): PlanAlimentacionDto {
        guardados += alumnoId to cuerpo
        return alGuardar(alumnoId, cuerpo)
    }
}

/** Una respuesta no exitosa (o un `204`) sin cuerpo útil. */
fun <T> respuestaVacia(codigo: Int): Response<T> =
    if (codigo in 200..299) Response.success(codigo, null as T?) else Response.error(codigo, "{}".toResponseBody(JSON))

private val JSON = "application/json".toMediaType()
