package com.glasser.android.feature.nutricion.data

import com.glasser.android.core.common.IoDispatcher
import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.core.datastore.SesionActual
import com.glasser.android.core.sync.ColaDeSalida
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.core.sync.ProgramadorSync
import com.glasser.android.core.sync.elegibleDesdeParaDeshacer
import com.glasser.android.feature.nutricion.domain.AlimentoPlanificado
import com.glasser.android.feature.nutricion.domain.ComparativoDelDia
import com.glasser.android.feature.nutricion.domain.DiaDeLaSemana
import com.glasser.android.feature.nutricion.domain.ErrorDeRegistroComida
import com.glasser.android.feature.nutricion.domain.LimitesRegistroComida
import com.glasser.android.feature.nutricion.domain.Macros
import com.glasser.android.feature.nutricion.domain.ModalidadDeComida
import com.glasser.android.feature.nutricion.domain.NuevoAlimentoConsumido
import com.glasser.android.feature.nutricion.domain.RegistroComidaRepository
import com.glasser.android.feature.nutricion.domain.RegistroDeComida
import com.glasser.android.feature.nutricion.domain.comparativoDelDia
import com.glasser.android.feature.nutricion.domain.macrosDeLaPorcion
import com.glasser.android.feature.nutricion.domain.validarContenido
import com.glasser.android.feature.nutricion.domain.validarContraLaComida
import com.glasser.android.feature.nutricion.domain.validarFecha
import java.security.GeneralSecurityException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Registro de comidas offline first (reglas 1 a 5; D-77, D-101, D-103).
 *
 * - Lecturas: flujos de Room filtrados por el alumnoId de la sesión, que se vuelven a armar si la sesión
 *   cambia. Los macros se calculan al leer (regla 5) con la copia de la comida y las porciones guardadas.
 * - [registrar]: valida en el cliente con las mismas reglas que el backend (así una fila que se va a
 *   rechazar no entra a la cola) y, en una transacción que vuelve a leer la sesión, encola primero la
 *   fila `COMIDA_REGISTRADA` ([ColaDeSalida], cifrada, D-74) y después guarda el registro. La fila queda
 *   retenida 11 s para deshacer, como una serie (D-77); al terminar la transacción, y nunca dentro,
 *   programa el envío, y el worker la difiere con `sync-diferido` mientras siga retenida. Nunca llama a la red.
 * - El id es un UUID v4 del dispositivo (D-44), la clave de idempotencia del backend: un reintento después
 *   de una respuesta perdida recibe `200` y no duplica nada (D-101).
 * - La fecha la elige quien llama (la fecha local del celular, spec 0.6); "hoy" para validar el rango es la
 *   fecha del [reloj] en la zona del celular.
 */
class RegistroComidaRepositoryImpl @Inject constructor(
    private val dao: RegistroComidaDao,
    private val planDao: PlanAlimentacionDao,
    private val alimentoDao: AlimentoDao,
    private val transaccion: TransactionRunner,
    private val cola: ColaDeSalida,
    private val programador: ProgramadorSync,
    private val sesion: SesionActual,
    private val json: Json,
    private val reloj: () -> Instant,
    @IoDispatcher private val io: CoroutineDispatcher,
) : RegistroComidaRepository {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarRegistros(fecha: LocalDate): Flow<List<RegistroDeComida>> =
        sesion.alumnoId.flatMapLatest { alumnoId ->
            if (alumnoId == null) flowOf(emptyList()) else registrosDe(alumnoId, fecha)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarComparativo(fecha: LocalDate): Flow<ComparativoDelDia> =
        sesion.alumnoId.flatMapLatest { alumnoId ->
            if (alumnoId == null) {
                flowOf(comparativoDelDia(asignado = null, registros = emptyList()))
            } else {
                // Los asignados son los de la versión vigente (spec 0.6), aunque un registro sea de otra.
                val asignado = planDao.observar(alumnoId).map { plan ->
                    plan?.toPlanDelDia(DiaDeLaSemana.de(fecha))?.dia?.totales
                }
                combine(asignado, registrosDe(alumnoId, fecha)) { totales: Macros?, registros -> comparativoDelDia(totales, registros) }
            }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observarRechazadas(): Flow<Int> = sesion.alumnoId.flatMapLatest { alumnoId ->
        if (alumnoId == null) flowOf(0) else dao.observarRechazados(alumnoId)
    }.flowOn(io)

    /** Los registros de [alumnoId] en [fecha], en el orden de la comida en su versión del plan. */
    private fun registrosDe(alumnoId: String, fecha: LocalDate): Flow<List<RegistroDeComida>> =
        dao.observarDeLaFecha(alumnoId, fecha.toString()).map { filas ->
            if (filas.isEmpty()) return@map emptyList()
            val consumidos = dao.consumidosDe(alumnoId, filas.map { it.registro.id }).groupBy { it.registroId }
            val porcionIds = consumidos.values.flatten().map { it.porcionId }.distinct()
            val porciones = if (porcionIds.isEmpty()) emptyMap() else alimentoDao.porciones(alumnoId, porcionIds).associateBy { it.id }
            val alimentoIds = consumidos.values.flatten().map { it.alimentoId }.distinct()
            val nombres = if (alimentoIds.isEmpty()) emptyMap() else alimentoDao.alimentosPorId(alumnoId, alimentoIds).associate { it.id to it.nombre }
            filas.sortedBy { it.registro.copiaComida.orden }
                .map { it.toDomain(consumidos[it.registro.id].orEmpty(), porciones, nombres) }
        }.flowOn(io)

    override suspend fun registrar(
        comidaPlanificadaId: String,
        fecha: LocalDate,
        modalidad: ModalidadDeComida,
        alimentos: List<NuevoAlimentoConsumido>?,
        descripcion: String?,
    ): Result<String> = withContext(io) {
        validarContenido(modalidad, alimentos, descripcion)?.let { return@withContext Result.failure(it) }
        val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeRegistroComida.SinSesion())
        val ahora = Instant.ofEpochMilli(reloj().toEpochMilli())
        validarFecha(fecha, ahora.atZone(ZoneId.systemDefault()).toLocalDate())?.let { return@withContext Result.failure(it) }
        val consumidos = if (modalidad == ModalidadDeComida.EDITADO || modalidad == ModalidadDeComida.REEMPLAZADO) {
            alimentos.orEmpty()
        } else {
            emptyList()
        }
        // Solo en LIBRE, sin los espacios de las puntas (el backend la guarda igual).
        val texto = if (modalidad == ModalidadDeComida.LIBRE) descripcion?.trim() else null
        try {
            val id = transaccion {
                if (sesion.alumnoId() != alumnoId) throw ErrorDeRegistroComida.SinSesion()
                guardar(alumnoId, ahora, comidaPlanificadaId, fecha, modalidad, consumidos, texto)
            }
            // Al terminar la transacción, nunca dentro: si se hubiera revertido, no habría nada que enviar.
            programador.sincronizarAhora()
            Result.success(id)
        } catch (e: ErrorDeRegistroComida) {
            Result.failure(e)
        } catch (_: GeneralSecurityException) {
            // Sin cifrado no se guarda en claro: la transacción se revirtió (D-74).
            Result.failure(ErrorDeRegistroComida.NoSePudoGuardar())
        }
    }

    /** Valida contra el plan y lo guardado, encola y escribe. Corre dentro de la transacción de [registrar]. */
    private suspend fun guardar(
        alumnoId: String,
        ahora: Instant,
        comidaPlanificadaId: String,
        fecha: LocalDate,
        modalidad: ModalidadDeComida,
        consumidos: List<NuevoAlimentoConsumido>,
        descripcion: String?,
    ): String {
        val comida = planDao.comida(comidaPlanificadaId, alumnoId) ?: throw ErrorDeRegistroComida.ComidaNoEncontrada()
        if (comida.diaSemana != DiaDeLaSemana.de(fecha).name) throw ErrorDeRegistroComida.FechaNoCorrespondeALaComida()
        val fechaIso = fecha.toString()
        if (dao.existe(alumnoId, comidaPlanificadaId, fechaIso)) throw ErrorDeRegistroComida.ComidaYaRegistrada()
        if (dao.contarDeLaFecha(alumnoId, fechaIso) >= LimitesRegistroComida.REGISTROS_POR_FECHA_MAX) {
            throw ErrorDeRegistroComida.LimiteDeRegistros()
        }
        val planificados = planDao.alimentosDeComida(comidaPlanificadaId, alumnoId)
        val planificadosDelDominio = planificados.map { it.toDomain() }
        validarContraLaComida(modalidad, consumidos, planificadosDelDominio)?.let { throw it }
        exigirPorciones(alumnoId, consumidos, planificadosDelDominio)

        val id = UUID.randomUUID().toString()
        val cuerpo = RegistrarComidaRequestDto(
            id = id,
            comidaPlanificadaId = comidaPlanificadaId,
            fecha = fechaIso,
            modalidad = modalidad.name,
            alimentos = consumidos.takeIf { it.isNotEmpty() }?.map {
                AlimentoConsumidoRequestDto(it.alimentoId, it.porcionId, it.cantidadCentesimas)
            },
            descripcion = descripcion,
        )
        // Retenida para poder deshacerla (D-77): la cola no la envía antes de elegibleDesde.
        cola.encolar(
            OutboxEntity.nueva(
                alumnoId = alumnoId,
                tipoOperacion = OperacionDeNutricion.TIPO_COMIDA_REGISTRADA,
                entidad = OperacionDeNutricion.ENTIDAD_COMIDA,
                entidadId = id,
                payload = json.encodeToString(cuerpo),
                creadoEn = ahora,
                elegibleDesde = elegibleDesdeParaDeshacer(ahora),
            ),
        )
        dao.insertarRegistro(
            RegistroComidaEntity(
                id = id,
                alumnoId = alumnoId,
                comidaPlanificadaId = comidaPlanificadaId,
                versionId = comida.versionId,
                fecha = fechaIso,
                modalidad = modalidad.name,
                descripcion = descripcion,
                copiaComida = comida.comida.toCopia(planificados),
                creadoEnMillis = ahora.toEpochMilli(),
            ),
        )
        if (consumidos.isNotEmpty()) {
            dao.insertarConsumidos(
                consumidos.mapIndexed { orden, it ->
                    AlimentoConsumidoEntity(id, orden, alumnoId, it.alimentoId, it.porcionId, it.cantidadCentesimas)
                },
            )
        }
        return id
    }

    /**
     * Cada alimento consumido que no es exactamente uno planificado necesita los macros de su porción para
     * calcular los suyos (regla 5): los de la porción guardada de ese mismo alimento o los que trajo el plan
     * para esa porción en esta comida ([macrosDeLaPorcion], D-106). Si el celular no los conoce, no se registra.
     */
    private suspend fun exigirPorciones(
        alumnoId: String,
        consumidos: List<NuevoAlimentoConsumido>,
        planificados: List<AlimentoPlanificado>,
    ) {
        val aCalcular = consumidos.filterNot { consumido ->
            planificados.any {
                it.alimentoId == consumido.alimentoId && it.porcionId == consumido.porcionId &&
                    it.cantidadCentesimas == consumido.cantidadCentesimas
            }
        }
        if (aCalcular.isEmpty()) return
        val guardadas = alimentoDao.porciones(alumnoId, aCalcular.map { it.porcionId }.distinct()).associateBy { it.id }
        val faltaAlguna = aCalcular.any { consumido ->
            val guardada = guardadas[consumido.porcionId]?.takeIf { it.alimentoId == consumido.alimentoId }?.macros()
            macrosDeLaPorcion(consumido.alimentoId, consumido.porcionId, planificados, guardada) == null
        }
        if (faltaAlguna) throw ErrorDeRegistroComida.AlimentoNoDisponible()
    }

    override suspend fun deshacer(id: String): Result<Unit> = withContext(io) {
        val alumnoId = sesion.alumnoId() ?: return@withContext Result.failure(ErrorDeRegistroComida.SinSesion())
        val ahora = Instant.ofEpochMilli(reloj().toEpochMilli())
        try {
            transaccion {
                if (sesion.alumnoId() != alumnoId) throw ErrorDeRegistroComida.SinSesion()
                dao.registro(id, alumnoId) ?: throw ErrorDeRegistroComida.NoSePuedeDeshacer()
                // La condición de la ventana y el borrado de la fila son una sola sentencia: si no borró nada,
                // la cola ya la pudo haber tomado y el registro se queda.
                if (!cola.quitarRetenida(alumnoId, id, ahora)) throw ErrorDeRegistroComida.NoSePuedeDeshacer()
                dao.borrarConsumidos(id, alumnoId)
                dao.borrarRegistro(id, alumnoId)
            }
            // Deshacer no encola nada: no hay envío que programar.
            Result.success(Unit)
        } catch (e: ErrorDeRegistroComida) {
            Result.failure(e)
        }
    }
}
