package com.glasser.android.testutil

import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.feature.nutricion.data.AlimentoConsumidoEntity
import com.glasser.android.feature.nutricion.data.AlimentoDao
import com.glasser.android.feature.nutricion.data.AlimentoEntity
import com.glasser.android.feature.nutricion.data.AlimentoPlanificadoEntity
import com.glasser.android.feature.nutricion.data.ComidaConAlimentosFila
import com.glasser.android.feature.nutricion.data.ComidaDelPlanFila
import com.glasser.android.feature.nutricion.data.ComidaPlanificadaEntity
import com.glasser.android.feature.nutricion.data.DiaConComidasFila
import com.glasser.android.feature.nutricion.data.DiaPlanEntity
import com.glasser.android.feature.nutricion.data.PlanAlimentacionDao
import com.glasser.android.feature.nutricion.data.PlanAlimentacionEntity
import com.glasser.android.feature.nutricion.data.PlanConDiasFila
import com.glasser.android.feature.nutricion.data.PorcionAlimentoEntity
import com.glasser.android.feature.nutricion.data.RegistroComidaDao
import com.glasser.android.feature.nutricion.data.RegistroComidaEntity
import com.glasser.android.feature.nutricion.data.RegistroConEnvioFila
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/*
 * DAOs de la nutrición en memoria, con las restricciones del esquema que importan a los repositorios:
 * claves primarias y el UNIQUE de registro por alumno, comida y fecha. Las relaciones vuelven en orden
 * inverso al de inserción, como puede pasar en Room, para que los tests cubran el orden que aplica el
 * mapper. Las consultas reales se prueban en `NutricionDaoTest` (instrumentado).
 */

/** [PlanAlimentacionDao] en memoria. */
class FakePlanAlimentacionDao : PlanAlimentacionDao {

    private data class Tablas(
        val planes: List<PlanAlimentacionEntity> = emptyList(),
        val dias: List<DiaPlanEntity> = emptyList(),
        val comidas: List<ComidaPlanificadaEntity> = emptyList(),
        val alimentos: List<AlimentoPlanificadoEntity> = emptyList(),
    )

    private val tablas = MutableStateFlow(Tablas())

    fun planes(): List<PlanAlimentacionEntity> = tablas.value.planes
    fun dias(): List<DiaPlanEntity> = tablas.value.dias
    fun comidas(): List<ComidaPlanificadaEntity> = tablas.value.comidas
    fun alimentos(): List<AlimentoPlanificadoEntity> = tablas.value.alimentos
    fun observarAlimentos(): Flow<List<AlimentoPlanificadoEntity>> = tablas.map { it.alimentos }.distinctUntilChanged()

    override fun observar(alumnoId: String): Flow<PlanConDiasFila?> = tablas.map { t ->
        val plan = t.planes.singleOrNull { it.alumnoId == alumnoId } ?: return@map null
        PlanConDiasFila(
            plan = plan,
            dias = t.dias.filter { it.alumnoId == alumnoId }.reversed().map { dia ->
                DiaConComidasFila(
                    dia = dia,
                    comidas = t.comidas.filter { it.diaId == dia.id }.reversed().map { comida ->
                        ComidaConAlimentosFila(comida, t.alimentos.filter { it.comidaId == comida.id }.reversed())
                    },
                )
            },
        )
    }.distinctUntilChanged()

    override suspend fun comida(comidaId: String, alumnoId: String): ComidaDelPlanFila? {
        val t = tablas.value
        val comida = t.comidas.singleOrNull { it.id == comidaId && it.alumnoId == alumnoId } ?: return null
        val dia = t.dias.single { it.id == comida.diaId }
        val plan = t.planes.single { it.alumnoId == dia.alumnoId }
        return ComidaDelPlanFila(comida, dia.diaSemana, plan.versionId)
    }

    override suspend fun alimentosDeComida(comidaId: String, alumnoId: String): List<AlimentoPlanificadoEntity> =
        tablas.value.alimentos.filter { it.comidaId == comidaId && it.alumnoId == alumnoId }.sortedBy { it.orden }

    override suspend fun insertarPlan(plan: PlanAlimentacionEntity) {
        val t = tablas.value
        require(t.planes.none { it.alumnoId == plan.alumnoId }) { "UNIQUE constraint failed: plan_alimentacion.alumnoId" }
        tablas.value = t.copy(planes = t.planes + plan)
    }

    override suspend fun insertarDias(dias: List<DiaPlanEntity>) {
        val t = tablas.value
        require(dias.all { dia -> t.planes.any { it.alumnoId == dia.alumnoId } }) { "FOREIGN KEY constraint failed: dia_plan" }
        tablas.value = t.copy(dias = t.dias + dias)
    }

    override suspend fun insertarComidas(comidas: List<ComidaPlanificadaEntity>) {
        val t = tablas.value
        require(comidas.all { comida -> t.dias.any { it.id == comida.diaId } }) { "FOREIGN KEY constraint failed: comida_planificada" }
        tablas.value = t.copy(comidas = t.comidas + comidas)
    }

    override suspend fun insertarAlimentos(alimentos: List<AlimentoPlanificadoEntity>) {
        val t = tablas.value
        require(alimentos.all { a -> t.comidas.any { it.id == a.comidaId } }) { "FOREIGN KEY constraint failed: alimento_planificado" }
        tablas.value = t.copy(alimentos = t.alimentos + alimentos)
    }

    override suspend fun borrarAlimentos(alumnoId: String) {
        tablas.value = tablas.value.let { t -> t.copy(alimentos = t.alimentos.filterNot { it.alumnoId == alumnoId }) }
    }

    override suspend fun borrarComidas(alumnoId: String) {
        val t = tablas.value
        require(t.alimentos.none { a -> t.comidas.any { it.alumnoId == alumnoId && it.id == a.comidaId } }) {
            "FOREIGN KEY constraint failed: alimento_planificado"
        }
        tablas.value = t.copy(comidas = t.comidas.filterNot { it.alumnoId == alumnoId })
    }

    override suspend fun borrarDias(alumnoId: String) {
        val t = tablas.value
        require(t.comidas.none { c -> t.dias.any { it.alumnoId == alumnoId && it.id == c.diaId } }) {
            "FOREIGN KEY constraint failed: comida_planificada"
        }
        tablas.value = t.copy(dias = t.dias.filterNot { it.alumnoId == alumnoId })
    }

    override suspend fun borrarPlan(alumnoId: String) {
        val t = tablas.value
        require(t.dias.none { it.alumnoId == alumnoId }) { "FOREIGN KEY constraint failed: dia_plan" }
        tablas.value = t.copy(planes = t.planes.filterNot { it.alumnoId == alumnoId })
    }

    override suspend fun borrarTodosLosAlimentos() {
        tablas.value = tablas.value.copy(alimentos = emptyList())
    }

    override suspend fun borrarTodasLasComidas() {
        require(tablas.value.alimentos.isEmpty()) { "FOREIGN KEY constraint failed: alimento_planificado" }
        tablas.value = tablas.value.copy(comidas = emptyList())
    }

    override suspend fun borrarTodosLosDias() {
        require(tablas.value.comidas.isEmpty()) { "FOREIGN KEY constraint failed: comida_planificada" }
        tablas.value = tablas.value.copy(dias = emptyList())
    }

    override suspend fun borrarTodosLosPlanes() {
        require(tablas.value.dias.isEmpty()) { "FOREIGN KEY constraint failed: dia_plan" }
        tablas.value = tablas.value.copy(planes = emptyList())
    }
}

/**
 * [RegistroComidaDao] en memoria. El estado de envío sale de [outbox] por `entidadId` y `alumnoId`, como
 * la subconsulta real.
 */
class FakeRegistroComidaDao(private val outbox: FakeOutboxDao = FakeOutboxDao()) : RegistroComidaDao {

    private val registrosTabla = MutableStateFlow<List<RegistroComidaEntity>>(emptyList())
    private val consumidosTabla = MutableStateFlow<List<AlimentoConsumidoEntity>>(emptyList())

    fun registros(): List<RegistroComidaEntity> = registrosTabla.value
    fun consumidos(): List<AlimentoConsumidoEntity> = consumidosTabla.value

    /** Registros y consumidos juntos, para las consultas de [FakeAlimentoDao] que los cruzan. */
    fun observarRegistrosYConsumidos(): Flow<Pair<List<RegistroComidaEntity>, List<AlimentoConsumidoEntity>>> =
        combine(registrosTabla, consumidosTabla) { registros, consumidos -> registros to consumidos }

    override suspend fun insertarRegistro(registro: RegistroComidaEntity) {
        val actuales = registrosTabla.value
        require(actuales.none { it.id == registro.id }) { "UNIQUE constraint failed: registro_comida.id" }
        require(
            actuales.none {
                it.alumnoId == registro.alumnoId && it.comidaPlanificadaId == registro.comidaPlanificadaId && it.fecha == registro.fecha
            },
        ) { "UNIQUE constraint failed: registro_comida.alumnoId, comidaPlanificadaId, fecha" }
        registrosTabla.value = actuales + registro
    }

    override suspend fun insertarConsumidos(consumidos: List<AlimentoConsumidoEntity>) {
        require(consumidos.all { c -> registrosTabla.value.any { it.id == c.registroId } }) {
            "FOREIGN KEY constraint failed: alimento_consumido"
        }
        consumidosTabla.value = consumidosTabla.value + consumidos
    }

    override suspend fun existe(alumnoId: String, comidaPlanificadaId: String, fecha: String): Boolean =
        registrosTabla.value.any { it.alumnoId == alumnoId && it.comidaPlanificadaId == comidaPlanificadaId && it.fecha == fecha }

    override suspend fun contarDeLaFecha(alumnoId: String, fecha: String): Int =
        registrosTabla.value.count { it.alumnoId == alumnoId && it.fecha == fecha }

    override suspend fun registro(id: String, alumnoId: String): RegistroComidaEntity? =
        registrosTabla.value.singleOrNull { it.id == id && it.alumnoId == alumnoId }

    override fun observarDeLaFecha(alumnoId: String, fecha: String): Flow<List<RegistroConEnvioFila>> =
        combine(registrosTabla, outbox.observarFilas()) { registros, filas ->
            registros.filter { it.alumnoId == alumnoId && it.fecha == fecha }
                .sortedWith(compareBy({ it.creadoEnMillis }, { it.id }))
                .reversed()
                .map { registro ->
                    val estados = filas.filter { it.alumnoId == registro.alumnoId && it.entidadId == registro.id }.map { it.estado }
                    val estado = if (EstadoOutbox.ERROR in estados) EstadoOutbox.ERROR else estados.firstOrNull()
                    RegistroConEnvioFila(registro, estado)
                }
        }.distinctUntilChanged()

    override fun observarRechazados(alumnoId: String): Flow<Int> =
        combine(registrosTabla, outbox.observarFilas()) { registros, filas ->
            registros.count { registro ->
                registro.alumnoId == alumnoId &&
                    filas.any { it.alumnoId == registro.alumnoId && it.entidadId == registro.id && it.estado == EstadoOutbox.ERROR }
            }
        }.distinctUntilChanged()

    override suspend fun consumidosDe(alumnoId: String, registroIds: List<String>): List<AlimentoConsumidoEntity> =
        consumidosTabla.value.filter { it.alumnoId == alumnoId && it.registroId in registroIds }.reversed()

    override suspend fun borrarConsumidos(registroId: String, alumnoId: String) {
        consumidosTabla.value = consumidosTabla.value.filterNot { it.registroId == registroId && it.alumnoId == alumnoId }
    }

    override suspend fun borrarRegistro(id: String, alumnoId: String) {
        require(consumidosTabla.value.none { it.registroId == id }) { "FOREIGN KEY constraint failed: alimento_consumido" }
        registrosTabla.value = registrosTabla.value.filterNot { it.id == id && it.alumnoId == alumnoId }
    }

    override suspend fun borrarConsumidosDeRegistrosEnviados() {
        val enviados = registrosTabla.value.filter(::enviado).map { it.id }.toSet()
        consumidosTabla.value = consumidosTabla.value.filterNot { it.registroId in enviados }
    }

    override suspend fun borrarRegistrosEnviados() {
        val enviados = registrosTabla.value.filter(::enviado).map { it.id }.toSet()
        require(consumidosTabla.value.none { it.registroId in enviados }) { "FOREIGN KEY constraint failed: alimento_consumido" }
        registrosTabla.value = registrosTabla.value.filterNot { it.id in enviados }
    }

    private fun enviado(registro: RegistroComidaEntity): Boolean =
        outbox.filas().none { it.alumnoId == registro.alumnoId && it.entidadId == registro.id }
}

/**
 * [AlimentoDao] en memoria. La limpieza del logout y "Usados antes" miran los consumidos de [registros]; "De tu
 * plan", los alimentos planificados de [plan].
 */
class FakeAlimentoDao(
    private val registros: FakeRegistroComidaDao = FakeRegistroComidaDao(),
    private val plan: FakePlanAlimentacionDao = FakePlanAlimentacionDao(),
) : AlimentoDao {

    private val alimentosTabla = MutableStateFlow<List<AlimentoEntity>>(emptyList())
    private val porcionesTabla = MutableStateFlow<List<PorcionAlimentoEntity>>(emptyList())

    fun alimentos(): List<AlimentoEntity> = alimentosTabla.value
    fun porciones(): List<PorcionAlimentoEntity> = porcionesTabla.value

    /**
     * Emite también cuando cambian las porciones: el fake no tiene transacciones, y así el último valor ya
     * las tiene, como en Room, donde la consulta se repite recién al terminar la transacción que guarda las dos.
     */
    override fun buscar(alumnoId: String, termino: String): Flow<List<AlimentoEntity>> =
        combine(alimentosTabla, porcionesTabla) { alimentos, _ ->
            alimentos.filter { it.alumnoId == alumnoId && (termino.isEmpty() || termino in it.nombreBusqueda) }
                .sortedWith(compareBy({ it.nombreBusqueda }, { it.nombre }, { it.id }))
        }

    override fun observarDelPlan(alumnoId: String, limite: Int): Flow<List<AlimentoEntity>> =
        combine(alimentosTabla, porcionesTabla, plan.observarAlimentos()) { alimentos, _, planificados ->
            alimentos.filter { a -> a.alumnoId == alumnoId && planificados.any { it.alumnoId == alumnoId && it.alimentoId == a.id } }
                .sortedWith(compareBy({ it.nombreBusqueda }, { it.nombre }, { it.id }))
                .take(limite)
        }

    override fun observarUsadosAntes(alumnoId: String, limite: Int): Flow<List<AlimentoEntity>> =
        combine(alimentosTabla, porcionesTabla, registros.observarRegistrosYConsumidos()) { alimentos, _, (filas, consumidos) ->
            val ultimoUso = consumidos.filter { it.alumnoId == alumnoId }
                .mapNotNull { c -> filas.singleOrNull { it.id == c.registroId && it.alumnoId == alumnoId }?.let { c.alimentoId to it.creadoEnMillis } }
                .groupBy({ it.first }, { it.second })
                .mapValues { (_, usos) -> usos.max() }
            alimentos.filter { it.alumnoId == alumnoId && it.id in ultimoUso }
                .sortedWith(compareByDescending<AlimentoEntity> { ultimoUso.getValue(it.id) }.thenBy { it.id })
                .take(limite)
        }

    override suspend fun porCodigoDeBarras(alumnoId: String, codigo: String): AlimentoEntity? =
        alimentosTabla.value.filter { it.alumnoId == alumnoId && it.codigoBarras == codigo }
            .sortedWith(compareBy({ it.fuente == "MANUAL" }, { it.id }))
            .firstOrNull()

    override suspend fun porcionesDe(alumnoId: String, alimentoIds: List<String>): List<PorcionAlimentoEntity> =
        porcionesTabla.value.filter { it.alumnoId == alumnoId && it.alimentoId in alimentoIds }.reversed()

    override suspend fun alimentosPorId(alumnoId: String, alimentoIds: List<String>): List<AlimentoEntity> =
        alimentosTabla.value.filter { it.alumnoId == alumnoId && it.id in alimentoIds }

    override suspend fun porciones(alumnoId: String, porcionIds: List<String>): List<PorcionAlimentoEntity> =
        porcionesTabla.value.filter { it.alumnoId == alumnoId && it.id in porcionIds }

    override suspend fun guardarAlimentos(alimentos: List<AlimentoEntity>) {
        val claves = alimentos.map { it.alumnoId to it.id }.toSet()
        alimentosTabla.value = alimentosTabla.value.filterNot { (it.alumnoId to it.id) in claves } + alimentos
    }

    override suspend fun guardarPorciones(porciones: List<PorcionAlimentoEntity>) {
        require(porciones.all { p -> alimentosTabla.value.any { it.alumnoId == p.alumnoId && it.id == p.alimentoId } }) {
            "FOREIGN KEY constraint failed: porcion_alimento"
        }
        val claves = porciones.map { it.alumnoId to it.id }.toSet()
        porcionesTabla.value = porcionesTabla.value.filterNot { (it.alumnoId to it.id) in claves } + porciones
    }

    override suspend fun borrarPorcionesSinRegistros() {
        porcionesTabla.value = porcionesTabla.value.filter { usado(it.alumnoId, it.alimentoId) }
    }

    override suspend fun borrarAlimentosSinRegistros() {
        require(porcionesTabla.value.all { p -> usado(p.alumnoId, p.alimentoId) }) { "FOREIGN KEY constraint failed: porcion_alimento" }
        alimentosTabla.value = alimentosTabla.value.filter { usado(it.alumnoId, it.id) }
    }

    private fun usado(alumnoId: String, alimentoId: String): Boolean =
        registros.consumidos().any { it.alumnoId == alumnoId && it.alimentoId == alimentoId }
}
