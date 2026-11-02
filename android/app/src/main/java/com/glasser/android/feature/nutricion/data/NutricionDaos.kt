package com.glasser.android.feature.nutricion.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/*
 * DAOs de la nutrición del alumno (Room v8). Toda consulta filtra por el alumnoId que el repositorio toma
 * de la sesión, nunca por uno que mande la pantalla (regla 3). Los borrados del logout no filtran: la
 * regla es la misma para todas las cuentas del dispositivo (D-57, D-104).
 */

/** Copia local del plan de alimentación vigente (D-102). */
@Dao
interface PlanAlimentacionDao {

    /** El plan de [alumnoId] con todos sus días, comidas y alimentos, o `null` si no hay. */
    @Transaction
    @Query("SELECT * FROM plan_alimentacion WHERE alumnoId = :alumnoId")
    fun observar(alumnoId: String): Flow<PlanConDiasFila?>

    /** La comida [comidaId] del plan de [alumnoId], con su día de la semana y su versión, o `null` si no está. */
    @Query(
        "SELECT c.*, d.diaSemana AS diaSemana, p.versionId AS versionId FROM comida_planificada c " +
            "INNER JOIN dia_plan d ON d.id = c.diaId " +
            "INNER JOIN plan_alimentacion p ON p.alumnoId = d.alumnoId " +
            "WHERE c.id = :comidaId AND c.alumnoId = :alumnoId",
    )
    suspend fun comida(comidaId: String, alumnoId: String): ComidaDelPlanFila?

    /** Los alimentos de la comida [comidaId] de [alumnoId], en orden. */
    @Query("SELECT * FROM alimento_planificado WHERE comidaId = :comidaId AND alumnoId = :alumnoId ORDER BY orden")
    suspend fun alimentosDeComida(comidaId: String, alumnoId: String): List<AlimentoPlanificadoEntity>

    @Insert
    suspend fun insertarPlan(plan: PlanAlimentacionEntity)

    @Insert
    suspend fun insertarDias(dias: List<DiaPlanEntity>)

    @Insert
    suspend fun insertarComidas(comidas: List<ComidaPlanificadaEntity>)

    @Insert
    suspend fun insertarAlimentos(alimentos: List<AlimentoPlanificadoEntity>)

    // Hijos antes que padres, por las claves foráneas sin cascada.

    @Query("DELETE FROM alimento_planificado WHERE alumnoId = :alumnoId")
    suspend fun borrarAlimentos(alumnoId: String)

    @Query("DELETE FROM comida_planificada WHERE alumnoId = :alumnoId")
    suspend fun borrarComidas(alumnoId: String)

    @Query("DELETE FROM dia_plan WHERE alumnoId = :alumnoId")
    suspend fun borrarDias(alumnoId: String)

    @Query("DELETE FROM plan_alimentacion WHERE alumnoId = :alumnoId")
    suspend fun borrarPlan(alumnoId: String)

    // Logout: el plan de todas las cuentas, hijos antes que padres.

    @Query("DELETE FROM alimento_planificado")
    suspend fun borrarTodosLosAlimentos()

    @Query("DELETE FROM comida_planificada")
    suspend fun borrarTodasLasComidas()

    @Query("DELETE FROM dia_plan")
    suspend fun borrarTodosLosDias()

    @Query("DELETE FROM plan_alimentacion")
    suspend fun borrarTodosLosPlanes()
}

/** Alimentos y porciones guardados en el celular (D-104). */
@Dao
interface AlimentoDao {

    /**
     * Alimentos de [alumnoId] cuyo `nombreBusqueda` contiene [termino], ya normalizado con
     * `normalizarBusqueda`; vacío no filtra. Con `instr` y no `LIKE`, así `%` y `_` se buscan literales,
     * como en el backend (D-52). Emite de nuevo cuando se guardan alimentos: las porciones se guardan en
     * la misma transacción.
     */
    @Query(
        "SELECT * FROM alimento WHERE alumnoId = :alumnoId AND (:termino = '' OR instr(nombreBusqueda, :termino) > 0) " +
            "ORDER BY nombreBusqueda, nombre, id",
    )
    fun buscar(alumnoId: String, termino: String): Flow<List<AlimentoEntity>>

    /**
     * "De tu plan" (spec 5.3): hasta [limite] alimentos guardados de [alumnoId] que están en su plan vigente,
     * por nombre. Solo los guardados (de una búsqueda o un escaneo): son los que el alumno ve en su catálogo,
     * así que se pueden registrar en cualquier comida (D-124). Emite de nuevo cuando cambia el plan o se
     * guardan alimentos.
     */
    @Query(
        "SELECT * FROM alimento WHERE alumnoId = :alumnoId AND EXISTS (SELECT 1 FROM alimento_planificado ap " +
            "WHERE ap.alumnoId = alimento.alumnoId AND ap.alimentoId = alimento.id) " +
            "ORDER BY nombreBusqueda, nombre, id LIMIT :limite",
    )
    fun observarDelPlan(alumnoId: String, limite: Int): Flow<List<AlimentoEntity>>

    /**
     * "Usados antes" (spec 5.3): hasta [limite] alimentos guardados de [alumnoId] que consumió en un registro
     * de comida, del usado más recientemente al más viejo (por el momento del registro). Emite de nuevo
     * cuando se registra o se deshace una comida, o se guardan alimentos.
     */
    @Query(
        "SELECT alimento.* FROM alimento INNER JOIN (SELECT ac.alimentoId AS alimentoId, " +
            "MAX(r.creadoEnMillis) AS ultimoUso FROM alimento_consumido ac " +
            "INNER JOIN registro_comida r ON r.id = ac.registroId AND r.alumnoId = ac.alumnoId " +
            "WHERE ac.alumnoId = :alumnoId GROUP BY ac.alimentoId) usos ON usos.alimentoId = alimento.id " +
            "WHERE alimento.alumnoId = :alumnoId ORDER BY usos.ultimoUso DESC, alimento.id LIMIT :limite",
    )
    fun observarUsadosAntes(alumnoId: String, limite: Int): Flow<List<AlimentoEntity>>

    /** El alimento de [alumnoId] con ese código; si hay un global y uno MANUAL, el global (D-52). */
    @Query(
        "SELECT * FROM alimento WHERE alumnoId = :alumnoId AND codigoBarras = :codigo " +
            "ORDER BY fuente = 'MANUAL', id LIMIT 1",
    )
    suspend fun porCodigoDeBarras(alumnoId: String, codigo: String): AlimentoEntity?

    /** Los alimentos guardados [alimentoIds] de [alumnoId], para nombrar lo que se registró. */
    @Query("SELECT * FROM alimento WHERE alumnoId = :alumnoId AND id IN (:alimentoIds)")
    suspend fun alimentosPorId(alumnoId: String, alimentoIds: List<String>): List<AlimentoEntity>

    /** Las porciones de los alimentos [alimentoIds] de [alumnoId], en el orden del backend. */
    @Query("SELECT * FROM porcion_alimento WHERE alumnoId = :alumnoId AND alimentoId IN (:alimentoIds) ORDER BY alimentoId, orden")
    suspend fun porcionesDe(alumnoId: String, alimentoIds: List<String>): List<PorcionAlimentoEntity>

    /** Las porciones [porcionIds] de [alumnoId] que están guardadas. */
    @Query("SELECT * FROM porcion_alimento WHERE alumnoId = :alumnoId AND id IN (:porcionIds)")
    suspend fun porciones(alumnoId: String, porcionIds: List<String>): List<PorcionAlimentoEntity>

    /** Agrega o actualiza sin borrar: un `REPLACE` borraría el alimento y rompería la clave de sus porciones. */
    @Upsert
    suspend fun guardarAlimentos(alimentos: List<AlimentoEntity>)

    @Upsert
    suspend fun guardarPorciones(porciones: List<PorcionAlimentoEntity>)

    /**
     * Logout (D-104): borra las porciones de los alimentos que ningún registro de comida que quedó usa
     * (de la misma cuenta). Corre después de limpiar los registros y antes de [borrarAlimentosSinRegistros].
     */
    @Query(
        "DELETE FROM porcion_alimento WHERE NOT EXISTS (SELECT 1 FROM alimento_consumido ac " +
            "WHERE ac.alumnoId = porcion_alimento.alumnoId AND ac.alimentoId = porcion_alimento.alimentoId)",
    )
    suspend fun borrarPorcionesSinRegistros()

    /** Logout (D-104): borra los alimentos que ningún registro de comida que quedó usa. */
    @Query(
        "DELETE FROM alimento WHERE NOT EXISTS (SELECT 1 FROM alimento_consumido ac " +
            "WHERE ac.alumnoId = alimento.alumnoId AND ac.alimentoId = alimento.id)",
    )
    suspend fun borrarAlimentosSinRegistros()
}

/** Comidas registradas por el alumno (D-103). */
@Dao
interface RegistroComidaDao {

    @Insert
    suspend fun insertarRegistro(registro: RegistroComidaEntity)

    @Insert
    suspend fun insertarConsumidos(consumidos: List<AlimentoConsumidoEntity>)

    /** Si [alumnoId] ya registró la comida [comidaPlanificadaId] en [fecha]. */
    @Query(
        "SELECT EXISTS(SELECT 1 FROM registro_comida WHERE alumnoId = :alumnoId " +
            "AND comidaPlanificadaId = :comidaPlanificadaId AND fecha = :fecha)",
    )
    suspend fun existe(alumnoId: String, comidaPlanificadaId: String, fecha: String): Boolean

    /** Cuántas comidas registró [alumnoId] en [fecha]. */
    @Query("SELECT COUNT(*) FROM registro_comida WHERE alumnoId = :alumnoId AND fecha = :fecha")
    suspend fun contarDeLaFecha(alumnoId: String, fecha: String): Int

    @Query("SELECT * FROM registro_comida WHERE id = :id AND alumnoId = :alumnoId")
    suspend fun registro(id: String, alumnoId: String): RegistroComidaEntity?

    /**
     * Los registros de [alumnoId] en [fecha] con el estado de su fila en la cola, por `entidadId`: sin fila
     * es enviado, `PENDIENTE` (también retenida, D-77) es sin enviar y `ERROR` es rechazado; si hubiera las
     * dos, gana `ERROR` (como las series, D-76). Emite de nuevo ante cambios del registro o de la cola.
     */
    @Query(
        "SELECT registro_comida.*, (SELECT outbox.estado FROM outbox WHERE outbox.alumnoId = registro_comida.alumnoId " +
            "AND outbox.entidadId = registro_comida.id ORDER BY outbox.estado = 'ERROR' DESC LIMIT 1) AS estadoEnvio " +
            "FROM registro_comida WHERE registro_comida.alumnoId = :alumnoId AND registro_comida.fecha = :fecha " +
            "ORDER BY registro_comida.creadoEnMillis, registro_comida.id",
    )
    fun observarDeLaFecha(alumnoId: String, fecha: String): Flow<List<RegistroConEnvioFila>>

    /**
     * Cuántos registros de [alumnoId], de cualquier fecha, tienen su fila de la cola en `ERROR` (rechazo
     * definitivo, spec 0.8). Es el mismo criterio que [observarDeLaFecha]: un registro con una fila en
     * `ERROR` es rechazado aunque tenga otra. Emite de nuevo ante cambios del registro o de la cola.
     */
    @Query(
        "SELECT COUNT(*) FROM registro_comida r WHERE r.alumnoId = :alumnoId AND EXISTS (SELECT 1 FROM outbox o " +
            "WHERE o.alumnoId = r.alumnoId AND o.entidadId = r.id AND o.estado = 'ERROR')",
    )
    fun observarRechazados(alumnoId: String): Flow<Int>

    /** Los alimentos consumidos de los registros [registroIds] de [alumnoId], en orden. */
    @Query("SELECT * FROM alimento_consumido WHERE alumnoId = :alumnoId AND registroId IN (:registroIds) ORDER BY registroId, orden")
    suspend fun consumidosDe(alumnoId: String, registroIds: List<String>): List<AlimentoConsumidoEntity>

    /** Deshacer: va antes que [borrarRegistro], por la clave foránea sin cascada. */
    @Query("DELETE FROM alimento_consumido WHERE registroId = :registroId AND alumnoId = :alumnoId")
    suspend fun borrarConsumidos(registroId: String, alumnoId: String)

    @Query("DELETE FROM registro_comida WHERE id = :id AND alumnoId = :alumnoId")
    suspend fun borrarRegistro(id: String, alumnoId: String)

    /**
     * Logout (D-104): borra los alimentos consumidos de los registros sin ninguna fila en la cola (ya
     * enviados). Va antes de [borrarRegistrosEnviados].
     */
    @Query(
        "DELETE FROM alimento_consumido WHERE registroId IN (SELECT r.id FROM registro_comida r " +
            "WHERE NOT EXISTS (SELECT 1 FROM outbox o WHERE o.alumnoId = r.alumnoId AND o.entidadId = r.id))",
    )
    suspend fun borrarConsumidosDeRegistrosEnviados()

    /** Logout (D-104): borra los registros sin ninguna fila en la cola, en cualquier estado. */
    @Query(
        "DELETE FROM registro_comida WHERE NOT EXISTS (SELECT 1 FROM outbox o " +
            "WHERE o.alumnoId = registro_comida.alumnoId AND o.entidadId = registro_comida.id)",
    )
    suspend fun borrarRegistrosEnviados()
}
