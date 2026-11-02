package com.glasser.android.testutil

import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.feature.progreso.data.AlmacenDeFotos
import com.glasser.android.feature.progreso.data.CompresorDeFotos
import com.glasser.android.feature.progreso.data.FotoPreparada
import com.glasser.android.feature.progreso.data.FotoProgresoConEnvioFila
import com.glasser.android.feature.progreso.data.FotoProgresoDao
import com.glasser.android.feature.progreso.data.FotoProgresoEntity
import com.glasser.android.feature.progreso.data.FotoProgresoResponseDto
import com.glasser.android.feature.progreso.data.ProgresoApi
import com.glasser.android.feature.progreso.data.RegistrarPesoRequestDto
import com.glasser.android.feature.progreso.data.RegistroPesoConEnvioFila
import com.glasser.android.feature.progreso.data.RegistroPesoDao
import com.glasser.android.feature.progreso.data.RegistroPesoEntity
import com.glasser.android.feature.progreso.data.RegistroPesoResponseDto
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import okio.Buffer
import retrofit2.Response

/** El estado de la fila de la cola de [entidadId], como la subconsulta de los DAOs reales: gana `ERROR`. */
private fun estadoEnCola(filas: List<OutboxEntity>, alumnoId: String, entidadId: String): String? {
    val estados = filas.filter { it.alumnoId == alumnoId && it.entidadId == entidadId }.map { it.estado }
    return if (EstadoOutbox.ERROR in estados) EstadoOutbox.ERROR else estados.firstOrNull()
}

private fun List<OutboxEntity>.tieneFila(alumnoId: String, entidadId: String) =
    any { it.alumnoId == alumnoId && it.entidadId == entidadId }

/** [RegistroPesoDao] en memoria, con el `UNIQUE (alumnoId, fecha)` y el join con [outbox]. Las consultas reales se prueban en `ProgresoDaoTest`. */
class FakeRegistroPesoDao(private val outbox: FakeOutboxDao = FakeOutboxDao()) : RegistroPesoDao {

    private val tabla = MutableStateFlow<List<RegistroPesoEntity>>(emptyList())

    fun pesos(): List<RegistroPesoEntity> = tabla.value

    override fun observar(alumnoId: String): Flow<List<RegistroPesoConEnvioFila>> =
        combine(tabla, outbox.observarFilas()) { pesos, filas ->
            pesos.filter { it.alumnoId == alumnoId }
                .sortedByDescending { it.fecha }
                .map { RegistroPesoConEnvioFila(it, estadoEnCola(filas, it.alumnoId, it.id)) }
        }.distinctUntilChanged()

    override suspend fun delDia(alumnoId: String, fecha: String): RegistroPesoEntity? =
        tabla.value.singleOrNull { it.alumnoId == alumnoId && it.fecha == fecha }

    override suspend fun fechas(alumnoId: String): List<String> = tabla.value.filter { it.alumnoId == alumnoId }.map { it.fecha }

    override suspend fun insertar(pesos: List<RegistroPesoEntity>) {
        for (peso in pesos) {
            val actuales = tabla.value
            require(actuales.none { it.id == peso.id }) { "UNIQUE constraint failed: registro_peso.id" }
            require(actuales.none { it.alumnoId == peso.alumnoId && it.fecha == peso.fecha }) {
                "UNIQUE constraint failed: registro_peso.alumnoId, registro_peso.fecha"
            }
            tabla.value = actuales + peso
        }
    }

    override suspend fun borrarDelDia(alumnoId: String, fecha: String) {
        tabla.value = tabla.value.filterNot { it.alumnoId == alumnoId && it.fecha == fecha }
    }

    override suspend fun borrarEnviadosDelRango(alumnoId: String, desde: String, hasta: String) {
        val filas = outbox.filas()
        tabla.value = tabla.value.filterNot {
            it.alumnoId == alumnoId && it.fecha in desde..hasta && !filas.tieneFila(it.alumnoId, it.id)
        }
    }

    override suspend fun borrarEnviados() {
        val filas = outbox.filas()
        tabla.value = tabla.value.filter { filas.tieneFila(it.alumnoId, it.id) }
    }
}

/** [FotoProgresoDao] en memoria, con el join con [outbox]. Las consultas reales se prueban en `ProgresoDaoTest`. */
class FakeFotoProgresoDao(private val outbox: FakeOutboxDao = FakeOutboxDao()) : FotoProgresoDao {

    private val tabla = MutableStateFlow<List<FotoProgresoEntity>>(emptyList())

    fun fotos(): List<FotoProgresoEntity> = tabla.value

    override fun observar(alumnoId: String): Flow<List<FotoProgresoConEnvioFila>> =
        combine(tabla, outbox.observarFilas()) { fotos, filas ->
            fotos.filter { it.alumnoId == alumnoId }
                .sortedWith(compareByDescending<FotoProgresoEntity> { it.fecha }.thenByDescending { it.creadoEnMillis }.thenBy { it.id })
                .map { FotoProgresoConEnvioFila(it, estadoEnCola(filas, it.alumnoId, it.id)) }
        }.distinctUntilChanged()

    override suspend fun foto(id: String, alumnoId: String): FotoProgresoEntity? =
        tabla.value.singleOrNull { it.id == id && it.alumnoId == alumnoId }

    override suspend fun contar(alumnoId: String): Int = tabla.value.count { it.alumnoId == alumnoId }

    override suspend fun ids(alumnoId: String): List<String> = tabla.value.filter { it.alumnoId == alumnoId }.map { it.id }

    override suspend fun subidas(alumnoId: String): List<FotoProgresoEntity> {
        val filas = outbox.filas()
        return tabla.value.filter { it.alumnoId == alumnoId && !filas.tieneFila(it.alumnoId, it.id) }
    }

    override suspend fun insertar(fotos: List<FotoProgresoEntity>) {
        for (foto in fotos) {
            require(tabla.value.none { it.id == foto.id }) { "UNIQUE constraint failed: foto_progreso.id" }
            tabla.value = tabla.value + foto
        }
    }

    override suspend fun anotarArchivo(id: String, alumnoId: String, bytes: Long): Int {
        if (tabla.value.none { it.id == id && it.alumnoId == alumnoId }) return 0
        tabla.value = tabla.value.map { if (it.id == id && it.alumnoId == alumnoId) it.copy(bytesLocal = bytes) else it }
        return 1
    }

    override suspend fun borrar(alumnoId: String, ids: List<String>) {
        tabla.value = tabla.value.filterNot { it.alumnoId == alumnoId && it.id in ids }
    }

    override suspend fun borrarSubidas() {
        val filas = outbox.filas()
        tabla.value = tabla.value.filter { filas.tieneFila(it.alumnoId, it.id) }
    }

    override suspend fun todosLosIds(): List<String> = tabla.value.map { it.id }
}

/** Una subida de foto tal como llegó a [FakeProgresoApi]: el id, la fecha y los bytes del archivo. */
data class SubidaDeFoto(val id: String, val fecha: String, val bytes: ByteArray)

/** [ProgresoApi] en memoria: registra cada pedido y responde lo que digan sus lambdas. */
class FakeProgresoApi : ProgresoApi {
    val pesosEnviados = CopyOnWriteArrayList<Pair<String, RegistrarPesoRequestDto>>()
    val subidas = CopyOnWriteArrayList<SubidaDeFoto>()
    val borradosDePeso = CopyOnWriteArrayList<String>()
    val borradosDeFoto = CopyOnWriteArrayList<String>()
    val descargas = CopyOnWriteArrayList<String>()

    var alRegistrarPeso: suspend (String, RegistrarPesoRequestDto) -> Unit = { _, _ -> }
    var alSubirFoto: suspend (SubidaDeFoto) -> Unit = {}
    var alListarPesos: suspend (String, String) -> List<RegistroPesoResponseDto> = { _, _ -> emptyList() }
    var alListarFotos: suspend () -> List<FotoProgresoResponseDto> = { emptyList() }
    var alBorrarPeso: suspend (String) -> Response<Unit> = { Response.success(204, Unit) }
    var alBorrarFoto: suspend (String) -> Response<Unit> = { Response.success(204, Unit) }
    var alDescargar: suspend (String) -> Response<ResponseBody> = { respuestaVacia(404) }

    override suspend fun registrarPeso(fecha: String, cuerpo: RegistrarPesoRequestDto) {
        pesosEnviados += fecha to cuerpo
        alRegistrarPeso(fecha, cuerpo)
    }

    override suspend fun pesos(desde: String, hasta: String): List<RegistroPesoResponseDto> = alListarPesos(desde, hasta)

    override suspend fun borrarPeso(fecha: String): Response<Unit> {
        borradosDePeso += fecha
        return alBorrarPeso(fecha)
    }

    override suspend fun subirFoto(id: String, archivo: MultipartBody.Part, fecha: RequestBody) {
        val subida = SubidaDeFoto(id, leer(fecha).decodeToString(), leer(archivo.body))
        subidas += subida
        alSubirFoto(subida)
    }

    override suspend fun fotos(): List<FotoProgresoResponseDto> = alListarFotos()

    override suspend fun archivoDeFoto(id: String): Response<ResponseBody> {
        descargas += id
        return alDescargar(id)
    }

    override suspend fun borrarFoto(id: String): Response<Unit> {
        borradosDeFoto += id
        return alBorrarFoto(id)
    }

    private fun leer(cuerpo: RequestBody): ByteArray = Buffer().also { cuerpo.writeTo(it) }.readByteArray()
}

/** [CompresorDeFotos] que devuelve [resultado] y anota cada uri que le piden. */
class FakeCompresorDeFotos(var resultado: FotoPreparada = FotoPreparada.Lista(byteArrayOf(1, 2, 3))) : CompresorDeFotos {
    val uris = CopyOnWriteArrayList<String>()

    override fun preparar(uri: String): FotoPreparada {
        uris += uri
        return resultado
    }
}

/** Un [AlmacenDeFotos] sobre un directorio temporal nuevo, para los tests que no miran los archivos. */
fun almacenDeFotosDePrueba(): AlmacenDeFotos = AlmacenDeFotos(Files.createTempDirectory("fotos-de-prueba").toFile())
