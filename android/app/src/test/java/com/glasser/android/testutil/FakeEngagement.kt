package com.glasser.android.testutil

import com.glasser.android.feature.engagement.data.AlertaAlumnoEntity
import com.glasser.android.feature.engagement.data.AlertaResponseDto
import com.glasser.android.feature.engagement.data.AlertasDescargadasEntity
import com.glasser.android.feature.engagement.data.AlertasDescargadasFila
import com.glasser.android.feature.engagement.data.AlumnoTableroResponseDto
import com.glasser.android.feature.engagement.data.EngagementApi
import com.glasser.android.feature.engagement.data.RachaAlumnoEntity
import com.glasser.android.feature.engagement.data.RachaDao
import com.glasser.android.feature.engagement.data.RachaResponseDto
import com.glasser.android.feature.engagement.data.ResumenSemanalDao
import com.glasser.android.feature.engagement.data.ResumenSemanalEntity
import com.glasser.android.feature.engagement.data.ResumenSemanalResponseDto
import com.glasser.android.feature.engagement.data.TableroAlertaEntity
import com.glasser.android.feature.engagement.data.TableroAlumnoConAlertasFila
import com.glasser.android.feature.engagement.data.TableroAlumnoEntity
import com.glasser.android.feature.engagement.data.TableroCoachEntity
import com.glasser.android.feature.engagement.data.TableroConAlumnosFila
import com.glasser.android.feature.engagement.data.TableroDao
import com.glasser.android.feature.engagement.data.ZonaHorariaRequestDto
import com.glasser.android.feature.engagement.data.ZonasInformadas
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import retrofit2.Response

const val ID_ALERTA = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"
const val ID_OTRA_ALERTA = "bbbbbbbb-cccc-4ddd-8eee-ffffffffffff"

/** [EngagementApi] falsa: cada endpoint corre su lambda, que el test cambia; anota lo que se pidió. */
class FakeEngagementApi : EngagementApi {

    var alPedirRacha: suspend () -> RachaResponseDto = { rachaDto() }
    var alCambiarZona: suspend (String) -> Unit = {}
    var alPedirResumenPropio: suspend (String?) -> Response<ResumenSemanalResponseDto> = { semana ->
        Response.success(resumenDto(semana ?: "2026-10-26"))
    }
    var alPedirTablero: suspend () -> List<AlumnoTableroResponseDto> = { emptyList() }
    var alPedirAlertas: suspend (String) -> List<AlertaResponseDto> = { emptyList() }
    var alMarcarVista: suspend (String, String) -> AlertaResponseDto = { _, alertaId ->
        alertaDto(alertaId, estado = "VISTA", vistaEn = "2026-11-02T12:00:00Z")
    }
    var alPedirResumenDeAlumno: suspend (String, String?) -> Response<ResumenSemanalResponseDto> = { _, semana ->
        Response.success(resumenDto(semana ?: "2026-10-26"))
    }

    val zonasEnviadas = mutableListOf<String>()
    val semanasPedidas = mutableListOf<String?>()
    val vistasMarcadas = mutableListOf<Pair<String, String>>()
    var llamadas = 0
        private set

    override suspend fun racha(): RachaResponseDto = alPedirRacha().also { llamadas++ }

    override suspend fun cambiarZonaHoraria(cuerpo: ZonaHorariaRequestDto) {
        llamadas++
        zonasEnviadas += cuerpo.zona
        alCambiarZona(cuerpo.zona)
    }

    override suspend fun resumenPropio(semana: String?): Response<ResumenSemanalResponseDto> {
        llamadas++
        semanasPedidas += semana
        return alPedirResumenPropio(semana)
    }

    override suspend fun tablero(): List<AlumnoTableroResponseDto> = alPedirTablero().also { llamadas++ }

    override suspend fun alertas(alumnoId: String): List<AlertaResponseDto> = alPedirAlertas(alumnoId).also { llamadas++ }

    override suspend fun marcarVista(alumnoId: String, alertaId: String): AlertaResponseDto {
        llamadas++
        vistasMarcadas += alumnoId to alertaId
        return alMarcarVista(alumnoId, alertaId)
    }

    override suspend fun resumenDeAlumno(alumnoId: String, semana: String?): Response<ResumenSemanalResponseDto> {
        llamadas++
        semanasPedidas += semana
        return alPedirResumenDeAlumno(alumnoId, semana)
    }
}

fun rachaDto(
    rachaActual: Int = 4,
    rachaMaxima: Int = 9,
    ultimaActividad: String? = "2026-11-01",
    enRiesgoHoy: Boolean = true,
    diasActivosEstaSemana: Int = 0,
) = RachaResponseDto(rachaActual, rachaMaxima, ultimaActividad, enRiesgoHoy, diasActivosEstaSemana)

fun alertaDto(
    id: String = ID_ALERTA,
    tipo: String = "INACTIVIDAD",
    estado: String = "ABIERTA",
    semanaInicio: String = "2026-10-26",
    creadaEn: String = "2026-10-30T10:00:00Z",
    vistaEn: String? = null,
    valor: Int? = 3,
) = AlertaResponseDto(id, tipo, estado, semanaInicio, creadaEn, vistaEn, valor)

fun filaTableroDto(
    alumnoId: String = ID_ALUMNO,
    nombre: String = "Ana",
    adherencia: Long? = 67,
    alertas: List<AlertaResponseDto> = emptyList(),
) = AlumnoTableroResponseDto(alumnoId, nombre, 2, adherencia, 3, "2026-10-30", inactivo = alertas.isNotEmpty(), alertas)

fun resumenDto(
    semanaInicio: String = "2026-10-26",
    volumenCentesimas: Long = 1_234_550,
    variacionPeso: Long? = -80,
) = ResumenSemanalResponseDto(
    semanaInicio = semanaInicio,
    semanaFin = java.time.LocalDate.parse(semanaInicio).plusDays(6).toString(),
    entrenamientos = 4,
    series = 52,
    volumenKg = volumenCentesimas,
    comidasRegistradas = 17,
    comidasAsignadas = 21,
    adherenciaAlimentaria = 81,
    rachaAlCierre = 6,
    variacionPesoKg = variacionPeso,
    calculadoEn = "2026-11-02T08:14:00Z",
)

/** [RachaDao] en memoria. */
class FakeRachaDao : RachaDao {
    private val filas = MutableStateFlow<Map<String, RachaAlumnoEntity>>(emptyMap())

    fun filas(): List<RachaAlumnoEntity> = filas.value.values.toList()

    override fun observar(alumnoId: String): Flow<RachaAlumnoEntity?> = filas.map { it[alumnoId] }

    override suspend fun guardar(racha: RachaAlumnoEntity) = filas.update { it + (racha.alumnoId to racha) }

    override suspend fun borrarTodas() = filas.update { emptyMap() }
}

/** [ResumenSemanalDao] en memoria. Lee las filas de [tablero] para el resumen que ve el coach, como el JOIN. */
class FakeResumenSemanalDao(private val tablero: FakeTableroDao = FakeTableroDao()) : ResumenSemanalDao {
    private val filas = MutableStateFlow<Map<Pair<String, String>, ResumenSemanalEntity>>(emptyMap())

    fun filas(): List<ResumenSemanalEntity> = filas.value.values.toList()

    override fun observar(alumnoId: String, semanaInicio: String): Flow<ResumenSemanalEntity?> =
        filas.map { it[alumnoId to semanaInicio] }

    override fun observarDelTablero(coachId: String, alumnoId: String, semanaInicio: String): Flow<ResumenSemanalEntity?> =
        combine(filas, tablero.estado) { resumenes, e ->
            resumenes[alumnoId to semanaInicio]?.takeIf { e.filas.any { it.coachId == coachId && it.alumnoId == alumnoId } }
        }

    override suspend fun alumnos(): List<String> = filas.value.keys.map { it.first }.distinct()

    override suspend fun guardar(resumen: ResumenSemanalEntity) =
        filas.update { it + ((resumen.alumnoId to resumen.semanaInicio) to resumen) }

    override suspend fun borrar(alumnoId: String, semanaInicio: String) = filas.update { it - (alumnoId to semanaInicio) }

    override suspend fun borrarDelAlumno(alumnoId: String) = filas.update { mapa -> mapa.filterKeys { it.first != alumnoId } }

    override suspend fun borrarTodos() = filas.update { emptyMap() }
}

/** [TableroDao] en memoria, con las relaciones por alumnoId como las arma Room. */
class FakeTableroDao : TableroDao {

    data class Estado(
        val marcas: List<TableroCoachEntity> = emptyList(),
        val filas: List<TableroAlumnoEntity> = emptyList(),
        val alertasDelTablero: List<TableroAlertaEntity> = emptyList(),
        val marcasDeAlertas: List<AlertasDescargadasEntity> = emptyList(),
        val alertas: List<AlertaAlumnoEntity> = emptyList(),
    )

    val estado = MutableStateFlow(Estado())

    override fun observarTablero(coachId: String): Flow<TableroConAlumnosFila?> = estado.map { e ->
        e.marcas.find { it.coachId == coachId }?.let { marca ->
            TableroConAlumnosFila(
                marca,
                e.filas.filter { it.coachId == coachId }.map { fila ->
                    TableroAlumnoConAlertasFila(fila, e.alertasDelTablero.filter { it.alumnoId == fila.alumnoId })
                },
            )
        }
    }

    override suspend fun guardarMarcaDelTablero(marca: TableroCoachEntity) =
        estado.update { e -> e.copy(marcas = e.marcas.filterNot { it.coachId == marca.coachId } + marca) }

    override suspend fun insertarFilasDelTablero(filas: List<TableroAlumnoEntity>) = estado.update { it.copy(filas = it.filas + filas) }

    override suspend fun insertarAlertasDelTablero(alertas: List<TableroAlertaEntity>) =
        estado.update { it.copy(alertasDelTablero = it.alertasDelTablero + alertas) }

    override suspend fun borrarFilasDelTablero(coachId: String) =
        estado.update { e -> e.copy(filas = e.filas.filterNot { it.coachId == coachId }) }

    override suspend fun borrarAlertasDelTablero(coachId: String) =
        estado.update { e -> e.copy(alertasDelTablero = e.alertasDelTablero.filterNot { it.coachId == coachId }) }

    override suspend fun alumnosConCache(coachId: String): List<String> = estado.value.let { e ->
        (e.filas.filter { it.coachId == coachId }.map { it.alumnoId } +
            e.marcasDeAlertas.filter { it.coachId == coachId }.map { it.alumnoId } +
            e.alertas.filter { it.coachId == coachId }.map { it.alumnoId }).distinct()
    }

    override suspend fun quitarAlertaDelTablero(coachId: String, alertaId: String) = estado.update { e ->
        e.copy(alertasDelTablero = e.alertasDelTablero.filterNot { it.coachId == coachId && it.id == alertaId })
    }

    override fun observarAlertas(coachId: String, alumnoId: String): Flow<AlertasDescargadasFila?> = estado.map { e ->
        e.marcasDeAlertas.find { it.coachId == coachId && it.alumnoId == alumnoId }?.let { marca ->
            AlertasDescargadasFila(marca, e.alertas.filter { it.alumnoId == alumnoId })
        }
    }

    override suspend fun guardarMarcaDeAlertas(marca: AlertasDescargadasEntity) = estado.update { e ->
        e.copy(marcasDeAlertas = e.marcasDeAlertas.filterNot { it.coachId == marca.coachId && it.alumnoId == marca.alumnoId } + marca)
    }

    override suspend fun insertarAlertas(alertas: List<AlertaAlumnoEntity>) = estado.update { it.copy(alertas = it.alertas + alertas) }

    override suspend fun borrarAlertas(coachId: String, alumnoId: String) = estado.update { e ->
        e.copy(alertas = e.alertas.filterNot { it.coachId == coachId && it.alumnoId == alumnoId })
    }

    override suspend fun borrarMarcaDeAlertas(coachId: String, alumnoId: String) = estado.update { e ->
        e.copy(marcasDeAlertas = e.marcasDeAlertas.filterNot { it.coachId == coachId && it.alumnoId == alumnoId })
    }

    override suspend fun anotarVista(coachId: String, alumnoId: String, alertaId: String, estado: String, vistaEnMillis: Long?): Int {
        var cambiadas = 0
        this.estado.update { e ->
            e.copy(
                alertas = e.alertas.map {
                    if (it.coachId == coachId && it.alumnoId == alumnoId && it.id == alertaId) {
                        cambiadas++
                        it.copy(estado = estado, vistaEnMillis = vistaEnMillis)
                    } else {
                        it
                    }
                },
            )
        }
        return cambiadas
    }

    override suspend fun borrarTodasLasAlertasDelTablero() = estado.update { it.copy(alertasDelTablero = emptyList()) }

    override suspend fun borrarTodasLasFilasDelTablero() = estado.update { it.copy(filas = emptyList()) }

    override suspend fun borrarTodasLasMarcasDelTablero() = estado.update { it.copy(marcas = emptyList()) }

    override suspend fun borrarTodasLasAlertas() = estado.update { it.copy(alertas = emptyList()) }

    override suspend fun borrarTodasLasMarcasDeAlertas() = estado.update { it.copy(marcasDeAlertas = emptyList()) }
}

/** [ZonasInformadas] en memoria, sin DataStore. */
class FakeZonasInformadas : ZonasInformadas {
    val zonas = mutableMapOf<String, String>()
    var fallarAlGuardar = false

    override suspend fun ultima(alumnoId: String): String? = zonas[alumnoId]

    override suspend fun guardar(alumnoId: String, zona: String) {
        if (fallarAlGuardar) throw java.io.IOException("disco")
        zonas[alumnoId] = zona
    }

    override suspend fun olvidarTodas() = zonas.clear()
}
