package com.glasser.android.testutil

import com.glasser.android.core.database.DatosLocalesDeUsuarioRoom
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.feature.alumnos.data.ConsentimientoLocalEntity
import com.glasser.android.feature.auth.data.LimpiezaAlEliminarCuenta
import com.glasser.android.feature.perfil.data.ArchivosDeExportacion
import com.glasser.android.feature.perfil.data.PerfilApi
import com.glasser.android.feature.progreso.data.RegistroPesoEntity
import com.glasser.android.feature.rutinas.data.toEntidades
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import okhttp3.ResponseBody

/** [PerfilApi] en memoria. Cada test define qué responde la exportación; si no lo define, falla. */
class FakePerfilApi : PerfilApi {

    var alExportar: suspend () -> ResponseBody = { error("exportación no configurada") }
    var alEliminar: suspend () -> Unit = {}

    var exportaciones = 0
        private set
    var eliminaciones = 0
        private set

    override suspend fun exportacion(): ResponseBody {
        exportaciones++
        return alExportar()
    }

    override suspend fun eliminarCuenta() {
        eliminaciones++
        alEliminar()
    }
}

/**
 * Un celular con la sesión de un alumno y sus datos locales, y la [LimpiezaAlEliminarCuenta] armada con fakes que
 * comparten la misma cola (como el join real con `outbox`). Lo usan los tests de la limpieza y del repositorio de Perfil.
 */
class CelularConCuentaDeAlumno(carpeta: File, scope: CoroutineScope, io: CoroutineDispatcher) {

    val sesionLocal = crearSessionDataStore(File(carpeta, "sesion.preferences_pb"), scope, io)
    val outboxDao = FakeOutboxDao()
    val rutinaDao = FakeRutinaDao()
    val entrenamientoDao = FakeEntrenamientoDao(outboxDao)
    val registroPesoDao = FakeRegistroPesoDao(outboxDao)
    val consentimientoLocalDao = FakeConsentimientoLocalDao()
    val programador = FakeProgramadorSync()
    val alarma = FakeAlarmaDeDescanso()
    val limpiadorDeCamara = FakeLimpiadorDeFotosEnCache()
    val directorioDeExportaciones = File(carpeta, "exportaciones")
    val exportaciones = ArchivosDeExportacion(directorioDeExportaciones)

    val limpieza = LimpiezaAlEliminarCuenta(
        sesionLocal = sesionLocal,
        transaccion = TransaccionDirecta(),
        datosLocales = DatosLocalesDeUsuarioRoom(
            TransaccionDirecta(), FakeAlumnoDao(), rutinaDao, entrenamientoDao, FakeDescansoDao(entrenamientoDao),
            FakePlanAlimentacionDao(), FakeRegistroComidaDao(outboxDao), FakeAlimentoDao(),
            registroPesoDao, FakeFotoProgresoDao(outboxDao), almacenDeFotosDePrueba(), limpiadorDeCamara,
            FakeRachaDao(), FakeTableroDao(), FakeResumenSemanalDao(), FakeZonasInformadas(),
        ),
        outboxDao = outboxDao,
        consentimientoLocalDao = consentimientoLocalDao,
        entrenamientoDao = entrenamientoDao,
        programador = programador,
        alarmaDeDescanso = alarma,
        exportaciones = exportaciones,
    )

    /**
     * Guarda la sesión del alumno y carga lo que el logout conserva (D-57, D-63, D-76, D-134): una sesión en curso con
     * una serie pendiente, un peso rechazado, la marca del consentimiento y una exportación vieja. Además una fila de
     * otra cuenta en la cola, que nunca se toca, y la rutina, que es caché.
     */
    suspend fun cargar() {
        sesionLocal.guardar(sesionGuardada(usuario = USUARIO_ALUMNO))
        val rutina = rutinaDto().toEntidades(ID_ALUMNO, coachId = null)
        rutinaDao.insertarRutina(rutina.rutina)
        rutinaDao.insertarDias(rutina.dias)
        rutinaDao.insertarEjercicios(rutina.ejercicios)
        entrenamientoDao.insertarEntrenamiento(sesionParaDescanso("e-1", ID_ALUMNO))
        entrenamientoDao.insertarSerie(serieParaDescanso("s-1", "e-1", ID_ALUMNO, ejercicioRutinaId = "er-1", orden = 1))
        outboxDao.agregar(fila(ID_ALUMNO, "SERIE_REGISTRADA", "s-1"))
        registroPesoDao.insertar(listOf(RegistroPesoEntity("p-1", ID_ALUMNO, "2026-11-20", decimasKg = 725)))
        outboxDao.agregar(fila(ID_ALUMNO, "PESO_REGISTRADO", "p-1").copy(estado = EstadoOutbox.ERROR))
        outboxDao.agregar(fila(ID_OTRO_USUARIO, "SERIE_REGISTRADA", "s-otra"))
        consentimientoLocalDao.insertarSiNoExiste(ConsentimientoLocalEntity(ID_ALUMNO, aceptadoEnMillis = 1_000L))
        directorioDeExportaciones.mkdirs()
        File(directorioDeExportaciones, "glasser-mis-datos-2026-11-01.json").writeText("{}")
    }

    /** Si queda algo del alumno en el celular, fuera de la sesión. */
    fun quedaAlgoDelAlumno(): Boolean =
        outboxDao.filas().any { it.alumnoId == ID_ALUMNO } || consentimientoLocalDao.contenido().isNotEmpty() ||
            entrenamientoDao.entrenamientos().isNotEmpty() || entrenamientoDao.series().isNotEmpty() ||
            registroPesoDao.pesos().isNotEmpty() || rutinaDao.rutinas().isNotEmpty() ||
            directorioDeExportaciones.listFiles().orEmpty().isNotEmpty()

    /** Si está todo lo que [cargar] dejó, intacto. */
    fun estaTodoIntacto(): Boolean =
        outboxDao.filas().size == 3 && consentimientoLocalDao.contenido().size == 1 &&
            entrenamientoDao.entrenamientos().size == 1 && entrenamientoDao.series().size == 1 &&
            registroPesoDao.pesos().size == 1 && rutinaDao.rutinas().isNotEmpty() &&
            directorioDeExportaciones.listFiles().orEmpty().size == 1

    private fun fila(alumnoId: String, tipo: String, entidadId: String) =
        OutboxEntity.nueva(alumnoId, tipo, "PRUEBA", entidadId, "{}", Instant.EPOCH)

    companion object {
        val USUARIO_ALUMNO = usuarioGuardado(rol = "ALUMNO").copy(coachId = null, alumnoId = ID_ALUMNO)
    }
}
