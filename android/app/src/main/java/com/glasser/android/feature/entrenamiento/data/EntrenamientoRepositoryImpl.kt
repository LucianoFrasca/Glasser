package com.glasser.android.feature.entrenamiento.data

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.core.sync.ColaDeSalida
import com.glasser.android.core.sync.OutboxDao
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.core.sync.ProgramadorSync
import com.glasser.android.core.sync.elegibleDesdeParaDeshacer
import com.glasser.android.feature.entrenamiento.domain.EntrenamientoRepository
import com.glasser.android.feature.entrenamiento.domain.ErrorDeEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.EstadoDeEnvio
import com.glasser.android.feature.entrenamiento.domain.LimitesEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.NuevaSerie
import com.glasser.android.feature.entrenamiento.domain.SerieRegistrada
import com.glasser.android.feature.entrenamiento.domain.SesionDeEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.UltimaVez
import com.glasser.android.feature.entrenamiento.domain.diaSugerido
import com.glasser.android.feature.entrenamiento.domain.estadoDeEnvio
import com.glasser.android.feature.entrenamiento.domain.instanteDeCierre
import com.glasser.android.feature.entrenamiento.domain.ultimaVezPorEjercicio
import com.glasser.android.feature.entrenamiento.domain.validarSerie
import com.glasser.android.feature.rutinas.data.RutinaDao
import com.glasser.android.feature.rutinas.data.toDomain
import com.glasser.android.feature.rutinas.domain.DiaDeRutina
import java.security.GeneralSecurityException
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Entrenamiento offline first (CLAUDE.md, reglas 1 y 2; D-76 a D-79).
 *
 * - Lecturas: flujos de Room filtrados por el alumnoId de la sesión, que se vuelven a armar si la
 *   sesión cambia. Sin sesión de alumno emiten vacío.
 * - Escrituras: cada una es una transacción que vuelve a leer la sesión adentro (si el logout la borró
 *   mientras tanto, no escribe nada del alumno anterior, D-57), escribe primero la fila de la cola
 *   ([ColaDeSalida], cifrada, D-74) y después el registro. Una falla del Keystore revierte todo y
 *   devuelve [ErrorDeEntrenamiento.NoSePudoGuardar]: nunca se guarda en claro. Al terminar una
 *   transacción que encoló algo, y nunca dentro, programa el envío (D-55). Ninguna llama a la red.
 * - Los ids son UUID v4 del dispositivo (`UUID.randomUUID()`, D-44): la clave de idempotencia del
 *   backend. La hora se guarda en milisegundos, la misma en Room y en el payload.
 * - Registrar la serie siguiente, deshacer la serie que abrió el descanso y finalizar borran el descanso
 *   en curso en la misma transacción y, al terminar, cancelan su aviso (D-83).
 */
class EntrenamientoRepositoryImpl @Inject constructor(
    private val dao: EntrenamientoDao,
    private val rutinaDao: RutinaDao,
    private val outboxDao: OutboxDao,
    private val transaccion: TransactionRunner,
    private val cola: ColaDeSalida,
    private val programador: ProgramadorSync,
    private val descansoDao: DescansoDao,
    private val alarma: AlarmaDeDescanso,
    private val sesion: SesionActual,
    private val json: Json,
    private val reloj: () -> Instant,
    @IoDispatcher private val io: CoroutineDispatcher,
) : EntrenamientoRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarEnCurso(): Flow<SesionDeEntrenamiento?> = sesion.alumnoId.flatMapLatest { alumnoId ->
        if (alumnoId == null) flowOf(null) else dao.observarEnCurso(alumnoId).map { it?.toDomain() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarSesion(entrenamientoId: String): Flow<SesionDeEntrenamiento?> =
        sesion.alumnoId.flatMapLatest { alumnoId ->
            if (alumnoId == null) flowOf(null) else dao.observarPorId(entrenamientoId, alumnoId).map { it?.toDomain() }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarSeries(entrenamientoId: String): Flow<List<SerieRegistrada>> =
        sesion.alumnoId.flatMapLatest { alumnoId ->
            if (alumnoId == null) {
                flowOf(emptyList())
            } else {
                dao.observarSeriesConEnvio(entrenamientoId, alumnoId).map { filas -> filas.map { it.toDomain() } }
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarDiaSugerido(): Flow<DiaDeRutina?> = sesion.alumnoId.flatMapLatest { alumnoId ->
        if (alumnoId == null) {
            flowOf(null)
        } else {
            combine(
                rutinaDao.observarPropia(alumnoId).map { it?.toDomain() },
                dao.observarDiaOrdenDelUltimoFinalizado(alumnoId),
            ) { rutina, posicion -> diaSugerido(rutina, posicion) }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarUltimaVez(ejercicioIds: List<String>): Flow<Map<String, UltimaVez>> =
        sesion.alumnoId.flatMapLatest { alumnoId ->
            if (alumnoId == null) {
                flowOf(emptyMap())
            } else {
                dao.observarUltimaVez(alumnoId, ejercicioIds).map { filas -> ultimaVezPorEjercicio(filas.map { it.toDomain() }) }
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarEstadoDeEnvio(): Flow<EstadoDeEnvio> = sesion.alumnoId.flatMapLatest { alumnoId ->
        if (alumnoId == null) {
            flowOf(estadoDeEnvio(emptyList()))
        } else {
            outboxDao.observarConteoPorTipo(alumnoId).map { conteos -> estadoDeEnvio(conteos.map { it.toDomain() }) }
        }
    }

    override suspend fun iniciar(diaRutinaId: String): Result<String> = escribir { alumnoId, ahora ->
        val rutina = rutinaDao.propia(alumnoId) ?: throw ErrorDeEntrenamiento.DiaNoEncontrado()
        val dia = rutina.dias.firstOrNull { it.dia.id == diaRutinaId } ?: throw ErrorDeEntrenamiento.DiaNoEncontrado()
        // Una sola en curso por alumno: Room no tiene índices parciales, así que se garantiza acá,
        // dentro de la misma transacción que inserta.
        if (dao.enCurso(alumnoId) != null) throw ErrorDeEntrenamiento.YaHayUnEntrenamientoEnCurso()
        val id = UUID.randomUUID().toString()
        cola.encolar(
            OutboxEntity.nueva(
                alumnoId = alumnoId,
                tipoOperacion = OperacionDeEntrenamiento.TIPO_ENTRENAMIENTO_INICIADO,
                entidad = OperacionDeEntrenamiento.ENTIDAD_ENTRENAMIENTO,
                entidadId = id,
                payload = json.encodeToString(IniciarEntrenamientoRequestDto(id, diaRutinaId, ahora.toString())),
                creadoEn = ahora,
            ),
        )
        dao.insertarEntrenamiento(
            EntrenamientoEntity(
                id = id,
                alumnoId = alumnoId,
                diaRutinaId = diaRutinaId,
                versionRutina = rutina.rutina.version,
                diaOrden = dia.dia.orden,
                diaNombre = dia.dia.nombre,
                copiaDia = CopiaDia(dia.ejercicios.sortedBy { it.orden }.map { it.toCopia() }),
                estado = EstadoEntrenamiento.EN_CURSO,
                iniciadoEnMillis = ahora.toEpochMilli(),
                finalizadoEnMillis = null,
            ),
        )
        Encolado(id)
    }

    override suspend fun registrarSerie(entrenamientoId: String, serie: NuevaSerie): Result<String> {
        // El RIR no es obligatorio aunque el ejercicio lo pida: solo se valida su rango.
        validarSerie(serie)?.let { return Result.failure(it) }
        return escribir { alumnoId, ahora ->
            val sesionActual = dao.entrenamiento(entrenamientoId, alumnoId)
                ?: throw ErrorDeEntrenamiento.EntrenamientoNoEncontrado()
            if (sesionActual.estado != EstadoEntrenamiento.EN_CURSO) throw ErrorDeEntrenamiento.EntrenamientoFinalizado()
            val ejercicio = sesionActual.copiaDia.ejercicios.firstOrNull { it.id == serie.ejercicioRutinaId }
                ?: throw ErrorDeEntrenamiento.EjercicioFueraDelDia()
            val orden = (dao.maximoOrden(entrenamientoId, alumnoId) ?: 0) + 1
            if (orden > LimitesEntrenamiento.SERIES_MAXIMAS) throw ErrorDeEntrenamiento.LimiteDeSeries()
            val entidad = SerieEntity(
                id = UUID.randomUUID().toString(),
                entrenamientoId = entrenamientoId,
                alumnoId = alumnoId,
                ejercicioId = ejercicio.ejercicioId,
                ejercicioRutinaId = ejercicio.id,
                orden = orden,
                pesoCentesimasKg = serie.pesoCentesimasKg,
                repeticiones = serie.repeticiones,
                rir = serie.rir,
                realizadaEnMillis = ahora.toEpochMilli(),
            )
            val payload = SerieRegistradaPayload(
                entrenamientoId = entrenamientoId,
                serie = RegistrarSerieRequestDto(
                    id = entidad.id,
                    ejercicioId = entidad.ejercicioId,
                    ejercicioRutinaId = entidad.ejercicioRutinaId,
                    orden = entidad.orden,
                    pesoCentesimasKg = entidad.pesoCentesimasKg,
                    repeticiones = entidad.repeticiones,
                    rir = entidad.rir,
                    realizadaEn = ahora.toString(),
                ),
            )
            // Retenida para poder deshacerla (D-77): la cola no la envía antes de elegibleDesde.
            cola.encolar(
                OutboxEntity.nueva(
                    alumnoId = alumnoId,
                    tipoOperacion = OperacionDeEntrenamiento.TIPO_SERIE_REGISTRADA,
                    entidad = OperacionDeEntrenamiento.ENTIDAD_SERIE,
                    entidadId = entidad.id,
                    payload = json.encodeToString(payload),
                    creadoEn = ahora,
                    elegibleDesde = elegibleDesdeParaDeshacer(ahora),
                ),
            )
            dao.insertarSerie(entidad)
            // La serie siguiente corta el descanso anterior; el nuevo lo abre DescansoRepository.iniciar.
            Encolado(entidad.id, cortoDescanso = descansoDao.borrar(alumnoId) > 0)
        }
    }

    override suspend fun deshacerSerie(serieId: String): Result<Unit> = escribir { alumnoId, ahora ->
        val serie = dao.serie(serieId, alumnoId) ?: throw ErrorDeEntrenamiento.NoSePuedeDeshacer()
        val sesionDeLaSerie = dao.entrenamiento(serie.entrenamientoId, alumnoId)
        if (sesionDeLaSerie?.estado != EstadoEntrenamiento.EN_CURSO) throw ErrorDeEntrenamiento.NoSePuedeDeshacer()
        // La condición de la ventana y el borrado de la fila son una sola sentencia: si devuelve que no
        // borró nada, la cola ya la pudo haber tomado y la serie se queda.
        if (!cola.quitarRetenida(alumnoId, serieId, ahora)) throw ErrorDeEntrenamiento.NoSePuedeDeshacer()
        dao.borrarSerie(serieId, alumnoId)
        SinEncolar(Unit, cortoDescanso = descansoDao.borrarDeSerie(serieId, alumnoId) > 0)
    }

    override suspend fun finalizar(entrenamientoId: String): Result<Unit> = escribir { alumnoId, ahora ->
        val entrenamiento = dao.entrenamiento(entrenamientoId, alumnoId)
            ?: throw ErrorDeEntrenamiento.EntrenamientoNoEncontrado()
        // Idempotente: una sesión ya finalizada no encola otra fila ni cambia su cierre.
        if (entrenamiento.estado == EstadoEntrenamiento.FINALIZADO) return@escribir SinEncolar(Unit)
        val cierre = instanteDeCierre(
            iniciadoEn = Instant.ofEpochMilli(entrenamiento.iniciadoEnMillis),
            ultimaSerieEn = dao.ultimaSerieEn(entrenamientoId, alumnoId)?.let(Instant::ofEpochMilli),
            ahora = ahora,
        )
        cola.encolar(
            OutboxEntity.nueva(
                alumnoId = alumnoId,
                tipoOperacion = OperacionDeEntrenamiento.TIPO_ENTRENAMIENTO_FINALIZADO,
                entidad = OperacionDeEntrenamiento.ENTIDAD_ENTRENAMIENTO,
                entidadId = entrenamientoId,
                payload = json.encodeToString(FinalizarEntrenamientoRequestDto(cierre.toString())),
                creadoEn = ahora,
            ),
        )
        dao.finalizar(entrenamientoId, alumnoId, cierre.toEpochMilli())
        Encolado(Unit, cortoDescanso = descansoDao.borrar(alumnoId) > 0)
    }

    /**
     * Lo que devuelve el bloque de [escribir]: el valor, si encoló una fila (y hay que programar el envío)
     * y si borró el descanso en curso (y hay que cancelar su aviso, D-83).
     */
    private sealed interface Escritura<T> {
        val valor: T
        val cortoDescanso: Boolean
    }

    private data class Encolado<T>(override val valor: T, override val cortoDescanso: Boolean = false) : Escritura<T>

    private data class SinEncolar<T>(override val valor: T, override val cortoDescanso: Boolean = false) : Escritura<T>

    /**
     * Corre [bloque] en una transacción con el alumnoId de la sesión y la hora actual (en milisegundos).
     * La sesión se vuelve a leer dentro de la transacción. Un [ErrorDeEntrenamiento] o una falla del
     * Keystore la revierten entera. Si el bloque encoló una fila, programa el envío al terminar.
     */
    private suspend fun <T> escribir(bloque: suspend (alumnoId: String, ahora: Instant) -> Escritura<T>): Result<T> =
        withContext(io) {
            val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeEntrenamiento.SinSesion())
            val ahora = Instant.ofEpochMilli(reloj().toEpochMilli())
            val escritura = try {
                transaccion {
                    if (sesion.alumnoId() != alumnoId) throw ErrorDeEntrenamiento.SinSesion()
                    bloque(alumnoId, ahora)
                }
            } catch (e: ErrorDeEntrenamiento) {
                return@withContext Result.failure(e)
            } catch (_: GeneralSecurityException) {
                // Sin cifrado no se guarda en claro: la transacción se revirtió (D-74).
                return@withContext Result.failure(ErrorDeEntrenamiento.NoSePudoGuardar())
            }
            // Al terminar la transacción, nunca dentro: si se hubiera revertido, no habría nada que enviar.
            if (escritura is Encolado) programador.sincronizarAhora()
            if (escritura.cortoDescanso) alarma.cancelar()
            Result.success(escritura.valor)
        }
}
