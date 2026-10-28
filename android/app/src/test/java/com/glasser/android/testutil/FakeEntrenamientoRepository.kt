package com.glasser.android.testutil

import com.glasser.android.feature.entrenamiento.domain.DESCANSO_DE_UN_EXTRA
import com.glasser.android.feature.entrenamiento.domain.EjercicioEnSesion
import com.glasser.android.feature.entrenamiento.domain.EntrenamientoRepository
import com.glasser.android.feature.entrenamiento.domain.ErrorDeEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import com.glasser.android.feature.entrenamiento.domain.EstadoEnvioSerie
import com.glasser.android.feature.entrenamiento.domain.NuevaSerie
import com.glasser.android.feature.entrenamiento.domain.ObjetivoDeEjercicio
import com.glasser.android.feature.entrenamiento.domain.OrigenDeEjercicio
import com.glasser.android.feature.entrenamiento.domain.SerieAnterior
import com.glasser.android.feature.entrenamiento.domain.SerieRegistrada
import com.glasser.android.feature.entrenamiento.domain.SesionDeEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.UltimaVez
import com.glasser.android.feature.rutinas.domain.DiaDeRutina
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * [EntrenamientoRepository] en memoria para tests de ViewModels. Las lecturas emiten lo que el test
 * ponga con [ponerSesion], [ponerSeries], [ponerDiaSugerido], [ponerUltimaVez] y [ponerEstadoDeEnvio]. Las escrituras se
 * comportan como las reales (registrar suma una serie con el orden siguiente, deshacer la borra, finalizar
 * cierra la sesión) salvo que el test las reemplace con [alIniciar], [alRegistrarSerie], [alDeshacer] o
 * [alFinalizar]; cada llamada queda anotada para los asserts.
 */
class FakeEntrenamientoRepository(private val ahora: () -> Instant = { Instant.parse("2026-10-26T18:00:00Z") }) :
    EntrenamientoRepository {

    private val sesiones = MutableStateFlow<List<SesionDeEntrenamiento>>(emptyList())
    private val series = MutableStateFlow<List<SerieRegistrada>>(emptyList())
    private val diaSugerido = MutableStateFlow<DiaDeRutina?>(null)
    private val ultimaVez = MutableStateFlow<Map<String, UltimaVez>>(emptyMap())
    private val estadoDeEnvio = MutableStateFlow(EstadoDeEnvio.TODO_ENVIADO)

    var alIniciar: suspend (String) -> Result<String> = { Result.success("e-nuevo") }
    var alRegistrarSerie: suspend (String, NuevaSerie) -> Result<String> = { entrenamientoId, nueva ->
        val ejercicio = sesiones.value.single { it.id == entrenamientoId }.ejercicios.single { it.id == nueva.ejercicioEnSesionId }
        Result.success(sumarSerie(entrenamientoId, ejercicio, nueva))
    }

    /** Por defecto suma el extra `extra-{ejercicioId}` a la sesión y su primera serie, en un paso, como el real. */
    var alRegistrarSerieDeExtraNuevo: suspend (SerieDeExtraNuevo) -> Result<String> = { nueva ->
        val extra = extraDePrueba("extra-${nueva.ejercicioId}", ejercicioId = nueva.ejercicioId)
        sesiones.value = sesiones.value.map { if (it.id == nueva.entrenamientoId) it.copy(ejercicios = it.ejercicios + extra) else it }
        Result.success(sumarSerie(nueva.entrenamientoId, extra, NuevaSerie(extra.id, nueva.pesoCentesimasKg, nueva.repeticiones, nueva.rir)))
    }
    var alDeshacer: suspend (String) -> Result<Unit> = { serieId ->
        if (series.value.any { it.id == serieId }) {
            series.value = series.value.filterNot { it.id == serieId }
            Result.success(Unit)
        } else {
            Result.failure(ErrorDeEntrenamiento.NoSePuedeDeshacer())
        }
    }
    var alFinalizar: suspend (String) -> Result<Unit> = { entrenamientoId ->
        sesiones.value = sesiones.value.map { if (it.id == entrenamientoId) it.copy(finalizadoEn = ahora()) else it }
        Result.success(Unit)
    }

    /** Ids de día recibidos por [iniciar], en orden. */
    val iniciadas = mutableListOf<String>()

    /** Lo recibido por [registrarSerie], en orden: id de la sesión y la serie. */
    val registradas = mutableListOf<Pair<String, NuevaSerie>>()

    /** Lo recibido por [registrarSerieDeExtraNuevo], en orden. */
    val extrasNuevos = mutableListOf<SerieDeExtraNuevo>()

    /** Ids recibidos por [deshacerSerie], en orden. */
    val deshechas = mutableListOf<String>()

    /** Ids recibidos por [finalizar], en orden. */
    val finalizadas = mutableListOf<String>()

    fun ponerSesion(sesion: SesionDeEntrenamiento?) {
        sesiones.value = listOfNotNull(sesion)
    }

    fun ponerSeries(nuevas: List<SerieRegistrada>) {
        series.value = nuevas
    }

    /** Cambia el estado de envío de una serie, como cuando la cola la envía o el backend la rechaza. */
    fun cambiarEnvio(serieId: String, envio: EstadoEnvioSerie) {
        series.value = series.value.map { if (it.id == serieId) it.copy(envio = envio) else it }
    }

    fun ponerDiaSugerido(dia: DiaDeRutina?) {
        diaSugerido.value = dia
    }

    fun ponerUltimaVez(porEjercicio: Map<String, UltimaVez>) {
        ultimaVez.value = porEjercicio
    }

    /** Lo que emite [observarEstadoDeEnvio]; el test lo cambia como lo haría la cola al enviar o rechazar. */
    fun ponerEstadoDeEnvio(estado: EstadoDeEnvio) {
        estadoDeEnvio.value = estado
    }

    fun seriesActuales(): List<SerieRegistrada> = series.value

    override fun observarEnCurso(): Flow<SesionDeEntrenamiento?> =
        sesiones.map { lista -> lista.firstOrNull { it.finalizadoEn == null } }.distinctUntilChanged()

    override fun observarSesion(entrenamientoId: String): Flow<SesionDeEntrenamiento?> =
        sesiones.map { lista -> lista.firstOrNull { it.id == entrenamientoId } }.distinctUntilChanged()

    override fun observarSeries(entrenamientoId: String): Flow<List<SerieRegistrada>> =
        series.map { lista -> lista.filter { it.entrenamientoId == entrenamientoId }.sortedBy { it.orden } }
            .distinctUntilChanged()

    override fun observarDiaSugerido(): Flow<DiaDeRutina?> = diaSugerido

    override fun observarUltimaVez(ejercicioIds: List<String>): Flow<Map<String, UltimaVez>> =
        ultimaVez.map { todas -> todas.filterKeys { it in ejercicioIds } }

    override fun observarEstadoDeEnvio(): Flow<EstadoDeEnvio> = estadoDeEnvio

    override suspend fun iniciar(diaRutinaId: String): Result<String> {
        iniciadas += diaRutinaId
        return alIniciar(diaRutinaId)
    }

    override suspend fun registrarSerie(entrenamientoId: String, serie: NuevaSerie): Result<String> {
        registradas += entrenamientoId to serie
        return alRegistrarSerie(entrenamientoId, serie)
    }

    override suspend fun registrarSerieDeExtraNuevo(
        entrenamientoId: String,
        ejercicioId: String,
        pesoCentesimasKg: Int,
        repeticiones: Int,
        rir: Int?,
    ): Result<String> {
        val nueva = SerieDeExtraNuevo(entrenamientoId, ejercicioId, pesoCentesimasKg, repeticiones, rir)
        extrasNuevos += nueva
        return alRegistrarSerieDeExtraNuevo(nueva)
    }

    /** Lo que devuelve [reemplazarEjercicio]. */
    var alReemplazar: suspend (String, String, String) -> Result<Unit> = { _, _, _ -> Result.success(Unit) }

    override suspend fun reemplazarEjercicio(entrenamientoId: String, ejercicioRutinaId: String, ejercicioId: String) =
        alReemplazar(entrenamientoId, ejercicioRutinaId, ejercicioId)

    override suspend fun deshacerSerie(serieId: String): Result<Unit> {
        deshechas += serieId
        return alDeshacer(serieId)
    }

    override suspend fun finalizar(entrenamientoId: String): Result<Unit> {
        finalizadas += entrenamientoId
        return alFinalizar(entrenamientoId)
    }

    /** Suma [nueva] a las series de [ejercicio] con el orden siguiente y devuelve su id. */
    private fun sumarSerie(entrenamientoId: String, ejercicio: EjercicioEnSesion, nueva: NuevaSerie): String {
        val id = "serie-${series.value.size + 1}"
        series.value = series.value + SerieRegistrada(
            id = id,
            entrenamientoId = entrenamientoId,
            ejercicioId = ejercicio.ejercicioId,
            ejercicioRutinaId = ejercicio.ejercicioRutinaId,
            orden = (series.value.maxOfOrNull { it.orden } ?: 0) + 1,
            pesoCentesimasKg = nueva.pesoCentesimasKg,
            repeticiones = nueva.repeticiones,
            rir = nueva.rir,
            realizadaEn = ahora(),
            envio = EstadoEnvioSerie.PENDIENTE,
        )
        return id
    }
}

/** Lo que recibe [FakeEntrenamientoRepository.registrarSerieDeExtraNuevo]. */
data class SerieDeExtraNuevo(
    val entrenamientoId: String,
    val ejercicioId: String,
    val pesoCentesimasKg: Int,
    val repeticiones: Int,
    val rir: Int?,
)

/**
 * Un ejercicio planificado de la copia del día, como ejercicio de la sesión, con parámetros por defecto: 3 series
 * de 8 a 12, sin carga sugerida ni RIR.
 */
fun ejercicioDeSesionDePrueba(
    id: String,
    nombre: String = "Ejercicio $id",
    ejercicioId: String = "cat-$id",
    series: Int = 3,
    repeticionesMin: Int = 8,
    repeticionesMax: Int = 12,
    descansoSegundos: Int = 90,
    cargaSugeridaKg: Double? = null,
    pideRir: Boolean = false,
    nota: String? = null,
) = EjercicioEnSesion(
    id = id,
    origen = OrigenDeEjercicio.PLANIFICADO,
    ejercicioId = ejercicioId,
    nombre = nombre,
    grupoMuscular = "Pecho",
    ejercicioRutinaId = id,
    reemplazaA = null,
    objetivo = ObjetivoDeEjercicio(series, repeticionesMin, repeticionesMax),
    descansoSegundos = descansoSegundos,
    cargaSugeridaKg = cargaSugeridaKg,
    pideRir = pideRir,
    nota = nota,
)

/** Un ejercicio extra de la sesión (D-96): sin objetivo, con el descanso de un extra y sin carga sugerida. */
fun extraDePrueba(id: String, ejercicioId: String = "cat-$id", nombre: String = "Extra $id") = EjercicioEnSesion(
    id = id,
    origen = OrigenDeEjercicio.EXTRA,
    ejercicioId = ejercicioId,
    nombre = nombre,
    grupoMuscular = "Espalda",
    ejercicioRutinaId = null,
    reemplazaA = null,
    objetivo = null,
    descansoSegundos = DESCANSO_DE_UN_EXTRA,
    cargaSugeridaKg = null,
    pideRir = false,
    nota = null,
)

/** Una sesión con los ejercicios dados. Sin [finalizadoEn] está en curso. */
fun sesionDePrueba(
    id: String = "e1",
    ejercicios: List<EjercicioEnSesion> = listOf(ejercicioDeSesionDePrueba("er1")),
    posicionDelDia: Int = 0,
    versionRutina: Int = 1,
    nombreDelDia: String = "Día ${posicionDelDia + 1}",
    iniciadoEn: Instant = Instant.parse("2026-10-26T17:30:00Z"),
    finalizadoEn: Instant? = null,
) = SesionDeEntrenamiento(
    id = id,
    diaRutinaId = "dia-$posicionDelDia",
    versionRutina = versionRutina,
    posicionDelDia = posicionDelDia,
    nombreDelDia = nombreDelDia,
    ejercicios = ejercicios,
    iniciadoEn = iniciadoEn,
    finalizadoEn = finalizadoEn,
)

/** Una serie registrada de un ejercicio de la copia del día (su ejercicio del catálogo es `cat-{id}`). */
fun serieRegistradaDePrueba(
    id: String,
    ejercicioRutinaId: String = "er1",
    orden: Int = 1,
    pesoCentesimasKg: Int = 6_000,
    repeticiones: Int = 10,
    rir: Int? = null,
    realizadaEn: Instant = Instant.parse("2026-10-26T17:40:00Z"),
    envio: EstadoEnvioSerie = EstadoEnvioSerie.PENDIENTE,
    entrenamientoId: String = "e1",
) = SerieRegistrada(
    id = id,
    entrenamientoId = entrenamientoId,
    ejercicioId = "cat-$ejercicioRutinaId",
    ejercicioRutinaId = ejercicioRutinaId,
    orden = orden,
    pesoCentesimasKg = pesoCentesimasKg,
    repeticiones = repeticiones,
    rir = rir,
    realizadaEn = realizadaEn,
    envio = envio,
)

/** Una serie de un ejercicio extra: sin planificado, se reconoce por el ejercicio del catálogo (D-96). */
fun serieDeExtra(id: String, ejercicioId: String, orden: Int = 1, entrenamientoId: String = "e1") =
    serieRegistradaDePrueba(id, orden = orden, entrenamientoId = entrenamientoId)
        .copy(ejercicioId = ejercicioId, ejercicioRutinaId = null)

/** "La última vez" de un ejercicio del catálogo: una serie por par (peso en centésimas de kg, repeticiones), en orden. */
fun ultimaVezDePrueba(ejercicioId: String, vararg series: Pair<Int, Int>) = UltimaVez(
    ejercicioId = ejercicioId,
    series = series.mapIndexed { indice, (peso, repeticiones) ->
        SerieAnterior(
            entrenamientoId = "anterior",
            ejercicioId = ejercicioId,
            orden = indice + 1,
            pesoCentesimasKg = peso,
            repeticiones = repeticiones,
            rir = null,
            sesionIniciadaEn = Instant.parse("2026-10-20T17:00:00Z"),
        )
    },
)
