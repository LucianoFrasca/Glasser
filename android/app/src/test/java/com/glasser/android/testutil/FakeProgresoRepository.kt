package com.glasser.android.testutil

import com.glasser.android.feature.progreso.domain.EstadoDeFoto
import com.glasser.android.feature.progreso.domain.EstadoDePeso
import com.glasser.android.feature.progreso.domain.FotoDeProgreso
import com.glasser.android.feature.progreso.domain.ProgresoDePeso
import com.glasser.android.feature.progreso.domain.ProgresoRepository
import com.glasser.android.feature.progreso.domain.RegistroDePeso
import com.glasser.android.feature.progreso.domain.progresoDePeso
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow

/** Un peso de prueba; [decimas] son décimas de kg (725 = 72,5 kg). */
fun pesoDePrueba(fecha: LocalDate, decimas: Int, estado: EstadoDePeso = EstadoDePeso.ENVIADO) =
    RegistroDePeso(id = "peso-$fecha", fecha = fecha, decimasKg = decimas, estado = estado)

/** Una foto de prueba. Con [rutaLocal] `null` está en el backend y todavía no se bajó. */
fun fotoDePrueba(
    id: String,
    fecha: LocalDate = LocalDate.of(2026, 10, 30),
    estado: EstadoDeFoto = EstadoDeFoto.SUBIDA,
    rutaLocal: String? = "/progreso/$id.jpg",
) = FotoDeProgreso(id = id, fecha = fecha, creadaEn = Instant.EPOCH, rutaLocal = rutaLocal, estado = estado)

/** El progreso en memoria. Cada comportamiento del repositorio se cambia desde el test. */
class FakeProgresoRepository : ProgresoRepository {

    val pesos = MutableStateFlow<List<RegistroDePeso>>(emptyList())
    val fotos = MutableStateFlow<List<FotoDeProgreso>>(emptyList())

    /** Si el alumno aceptó el consentimiento (la marca local). */
    val consentimiento = MutableStateFlow(true)

    /** Mientras sea `true`, leer el peso falla como un error de Room. */
    var lecturaFallida = false

    var alRefrescar: suspend () -> Result<Unit> = { Result.success(Unit) }
    var alRegistrarPeso: suspend (LocalDate, BigDecimal) -> Result<String> = { _, _ -> Result.success("peso-nuevo") }
    var alBorrarPeso: suspend (LocalDate) -> Result<Unit> = { Result.success(Unit) }
    var alGuardarFoto: suspend (LocalDate, String) -> Result<String> = { _, _ -> Result.success("foto-nueva") }
    var alBorrarFoto: suspend (String) -> Result<Unit> = { Result.success(Unit) }
    var alDescargarFoto: suspend (String) -> Result<Unit> = { Result.success(Unit) }

    var refrescos = 0
        private set
    val pesosRegistrados = mutableListOf<Pair<LocalDate, BigDecimal>>()
    val pesosBorrados = mutableListOf<LocalDate>()
    val fotosGuardadas = mutableListOf<Pair<LocalDate, String>>()
    val fotosBorradas = mutableListOf<String>()
    val fotosDescargadas = mutableListOf<String>()

    override fun observarPeso(): Flow<ProgresoDePeso> = flow {
        check(!lecturaFallida) { "Room no responde" }
        pesos.collect { emit(progresoDePeso(it)) }
    }

    override fun observarFotos(): Flow<List<FotoDeProgreso>> = fotos

    override fun observarConsentimiento(): Flow<Boolean> = consentimiento

    override suspend fun registrarPeso(fecha: LocalDate, kg: BigDecimal): Result<String> {
        pesosRegistrados += fecha to kg
        return alRegistrarPeso(fecha, kg)
    }

    override suspend fun borrarPeso(fecha: LocalDate): Result<Unit> {
        pesosBorrados += fecha
        return alBorrarPeso(fecha)
    }

    override suspend fun guardarFoto(fecha: LocalDate, uri: String): Result<String> {
        fotosGuardadas += fecha to uri
        return alGuardarFoto(fecha, uri)
    }

    override suspend fun borrarFoto(id: String): Result<Unit> {
        fotosBorradas += id
        return alBorrarFoto(id)
    }

    override suspend fun refrescar(): Result<Unit> {
        refrescos++
        return alRefrescar()
    }

    override suspend fun descargarFoto(id: String): Result<Unit> {
        fotosDescargadas += id
        return alDescargarFoto(id)
    }
}

/** [com.glasser.android.feature.progreso.data.LimpiadorDeFotosEnCache] que cuenta las limpiezas. */
class FakeLimpiadorDeFotosEnCache : com.glasser.android.feature.progreso.data.LimpiadorDeFotosEnCache {
    var limpiezas = 0
        private set

    override fun limpiar() {
        limpiezas++
    }
}
