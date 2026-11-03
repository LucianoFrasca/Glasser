package com.glasser.android.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glasser.android.core.sync.ConteoPorTipoYEstado
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.core.sync.OutboxEntity
import com.glasser.android.feature.alumnos.data.AlumnoEntity
import com.glasser.android.feature.alumnos.data.ConsentimientoLocalEntity
import com.glasser.android.feature.entrenamiento.data.DescansoEntity
import com.glasser.android.feature.entrenamiento.data.EstadoEntrenamiento
import com.glasser.android.feature.engagement.data.AlertaAlumnoEntity
import com.glasser.android.feature.engagement.data.AlertasDescargadasEntity
import com.glasser.android.feature.engagement.data.RachaAlumnoEntity
import com.glasser.android.feature.engagement.data.ResumenSemanalEntity
import com.glasser.android.feature.engagement.data.TableroAlertaEntity
import com.glasser.android.feature.engagement.data.TableroAlumnoEntity
import com.glasser.android.feature.engagement.data.TableroCoachEntity
import com.glasser.android.feature.engagement.data.ZonasInformadas
import com.glasser.android.feature.progreso.data.AlmacenDeFotos
import com.glasser.android.feature.progreso.data.LimpiadorDeFotosEnCache
import com.glasser.android.feature.progreso.data.FotoProgresoEntity
import com.glasser.android.feature.progreso.data.RegistroPesoEntity
import com.glasser.android.feature.rutinas.data.DiaRutinaVigenteEntity
import com.glasser.android.feature.rutinas.data.EjercicioEntity
import com.glasser.android.feature.rutinas.data.EjercicioRutinaVigenteEntity
import com.glasser.android.feature.rutinas.data.GrupoMuscularEntity
import com.glasser.android.feature.rutinas.data.RutinaVigenteEntity
import com.glasser.android.testutil.alimentoConsumidoDePrueba
import com.glasser.android.testutil.alimentoGuardadoDePrueba
import com.glasser.android.testutil.alimentoPlanificadoDePrueba
import com.glasser.android.testutil.comidaDePrueba
import com.glasser.android.testutil.diaPlanDePrueba
import com.glasser.android.testutil.ejercicioDeSesionDePrueba
import com.glasser.android.testutil.entrenamientoDePrueba
import com.glasser.android.testutil.planDePrueba
import com.glasser.android.testutil.porcionDePrueba
import com.glasser.android.testutil.registroComidaDePrueba
import com.glasser.android.testutil.serieDePrueba
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La limpieza del logout (D-57) contra una base Room real, con las claves foráneas activas: borra los
 * datos de usuario, conserva la cola de salida, la marca local del consentimiento (D-63) y el catálogo,
 * y limpia en parte los entrenamientos (D-76) y la nutrición (D-104). Además verifica que toda tabla de la
 * base esté clasificada (D-75). Corre con emulador.
 */
@RunWith(AndroidJUnit4::class)
class DatosLocalesDeUsuarioTest {

    private lateinit var db: GlasserDatabase
    private lateinit var directorioDeFotos: File
    private lateinit var almacen: AlmacenDeFotos

    /** Las zonas horarias informadas, en memoria: el logout también las olvida (D-168). */
    private val zonas = object : ZonasInformadas {
        val guardadas = mutableMapOf<String, String>()
        override suspend fun ultima(alumnoId: String): String? = guardadas[alumnoId]
        override suspend fun guardar(alumnoId: String, zona: String) {
            guardadas[alumnoId] = zona
        }
        override suspend fun olvidarTodas() = guardadas.clear()
    }

    @Before
    fun crear() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            GlasserDatabase::class.java,
        ).build()
        directorioDeFotos = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "fotos-limpieza-test")
        directorioDeFotos.deleteRecursively()
        almacen = AlmacenDeFotos(directorioDeFotos)
    }

    @After
    fun cerrar() {
        db.close()
        directorioDeFotos.deleteRecursively()
    }

    /**
     * Una fila en cada tabla de [TABLAS_QUE_BORRA_EL_LOGOUT] y de [TABLAS_QUE_SE_CONSERVAN], y en cada
     * tabla de [TABLAS_QUE_SE_LIMPIAN_EN_PARTE] una fila que el logout borra (de una sesión finalizada y
     * enviada) y una que conserva (de la sesión en curso).
     */
    private suspend fun poblarTodasLasTablas() {
        db.alumnoDao().guardar(
            AlumnoEntity("a", "coach-1", "Ana", "ana@ejemplo.com", "ACTIVO", "Hernia L4-L5", 1_000L, 1_000L),
        )
        val rutinaDao = db.rutinaDao()
        rutinaDao.insertarRutina(RutinaVigenteEntity("a", coachId = null, version = 1, fechaInicioMillis = 1_000L))
        rutinaDao.insertarDias(listOf(DiaRutinaVigenteEntity("d", "a", orden = 0, nombre = "Pecho")))
        rutinaDao.insertarEjercicios(
            listOf(
                EjercicioRutinaVigenteEntity(
                    id = "er", diaId = "d", alumnoId = "a", orden = 0, ejercicioId = "e-press",
                    nombre = "Press de banca plano", grupoMuscular = "Pecho", series = 4, repeticionesMin = 8,
                    repeticionesMax = 12, descansoSegundos = 90, cargaSugeridaKg = null, pideRir = true, nota = null,
                ),
            ),
        )
        db.ejercicioDao().insertarGrupos(listOf(GrupoMuscularEntity("g-pecho", "Pecho")))
        db.ejercicioDao().insertarEjercicios(
            listOf(EjercicioEntity("e-press", "Press de banca plano", "press de banca plano", "g-pecho")),
        )
        db.outboxDao().insertar(
            OutboxEntity.nueva("a", "CONSENTIMIENTO_ACEPTADO", "ALUMNO", "a", """{"acepto":true}""", Instant.EPOCH),
        )
        db.consentimientoLocalDao().insertarSiNoExiste(ConsentimientoLocalEntity("a", 1_000L))
        val entrenamientoDao = db.entrenamientoDao()
        entrenamientoDao.insertarEntrenamiento(entrenamientoDePrueba("enviada", "a", EstadoEntrenamiento.FINALIZADO))
        entrenamientoDao.insertarSerie(serieDePrueba("s-enviada", "enviada", "a", orden = 1))
        entrenamientoDao.insertarEntrenamiento(entrenamientoDePrueba("en-curso", "a", iniciadoEnMillis = 9_000L))
        entrenamientoDao.insertarSerie(serieDePrueba("s-en-curso", "en-curso", "a", orden = 1))
        // Un extra de la sesión enviada (se borra) y uno de la sesión en curso (se conserva), D-96.
        entrenamientoDao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-enviada", "enviada", "a"))
        entrenamientoDao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("x-en-curso", "en-curso", "a"))
        // El descanso de la sesión en curso, que sí se borra aunque la sesión se conserve (D-83).
        db.descansoDao().guardar(DescansoEntity("en-curso", "a", "s-en-curso", 91_000L, totalSegundos = 90, avisado = false))
        // Nutrición de otra cuenta ("n"), para no sumar filas a la cola de "a": el plan se borra entero; un
        // registro enviado se borra con su alimento y uno con fila en la cola se conserva con el suyo (D-104).
        val planDao = db.planAlimentacionDao()
        planDao.insertarPlan(planDePrueba("n"))
        planDao.insertarDias(listOf(diaPlanDePrueba("n-d", "n")))
        planDao.insertarComidas(listOf(comidaDePrueba("n-c", "n-d", "n")))
        planDao.insertarAlimentos(listOf(alimentoPlanificadoDePrueba("n-ap", "n-c", "n")))
        guardarRegistroConAlimento("n", "n-enviado", alimentoId = "al-enviado")
        guardarRegistroConAlimento("n", "n-pendiente", alimentoId = "al-pendiente")
        db.outboxDao().insertar(filaDeLaCola("n", "n-pendiente", EstadoOutbox.PENDIENTE))
        // Progreso de otra cuenta ("p"): un peso y una foto enviados se borran; uno de cada uno con fila en la
        // cola se conserva (D-134).
        guardarProgreso("p", "p-enviado", conFila = false)
        guardarProgreso("p", "p-pendiente", conFila = true)
        // Engagement (D-168): caché del backend, se borra entera.
        db.rachaDao().guardar(RachaAlumnoEntity("a", 4, 9, "2026-11-01", true, 2, 1_000L))
        val tableroDao = db.tableroDao()
        tableroDao.guardarMarcaDelTablero(TableroCoachEntity("coach-1", 1_000L))
        tableroDao.insertarFilasDelTablero(listOf(TableroAlumnoEntity("coach-1", "a", 0, "Ana", 2, 67L, 3, "2026-11-01", false)))
        tableroDao.insertarAlertasDelTablero(
            listOf(TableroAlertaEntity("coach-1", "al-1", "a", 0, "INACTIVIDAD", "ABIERTA", "2026-10-26", 1_000L, null, 3)),
        )
        tableroDao.guardarMarcaDeAlertas(AlertasDescargadasEntity("coach-1", "a", 1_000L))
        tableroDao.insertarAlertas(
            listOf(AlertaAlumnoEntity("coach-1", "al-1", "a", 0, "INACTIVIDAD", "ABIERTA", "2026-10-26", 1_000L, null, 3)),
        )
        db.resumenSemanalDao().guardar(
            ResumenSemanalEntity("a", "2026-10-26", "2026-11-01", 4, 52, 1_234_550L, 17, 21, 81L, 6, -80L, 1_000L, 1_000L),
        )
        zonas.guardar("a", "America/Argentina/Buenos_Aires")
    }

    /** Un peso y una foto de [alumnoId] con ids [prefijo] y el archivo de la foto; con [conFila], con su fila pendiente. */
    private suspend fun guardarProgreso(alumnoId: String, prefijo: String, conFila: Boolean, estado: String = EstadoOutbox.PENDIENTE) {
        val dia = if (conFila) "2026-10-29" else "2026-10-28"
        val idPeso = uuidDe("$prefijo-peso")
        val idFoto = uuidDe("$prefijo-foto")
        db.registroPesoDao().insertar(listOf(RegistroPesoEntity(idPeso, alumnoId, dia, 725)))
        db.fotoProgresoDao().insertar(listOf(FotoProgresoEntity(idFoto, alumnoId, dia, 1_000L, 3L)))
        almacen.guardar(idFoto, byteArrayOf(1, 2, 3))
        if (conFila) {
            db.outboxDao().insertar(filaDeLaCola(alumnoId, idPeso, estado))
            db.outboxDao().insertar(filaDeLaCola(alumnoId, idFoto, estado))
        }
    }

    /** Un UUID fijo para cada texto: el id de una foto es el nombre de su archivo. */
    private fun uuidDe(texto: String): String = UUID.nameUUIDFromBytes(texto.toByteArray()).toString()

    /** Un registro EDITADO de [alumnoId] con un alimento consumido guardado en el celular, con su porción. */
    private suspend fun guardarRegistroConAlimento(alumnoId: String, registroId: String, alimentoId: String) {
        db.alimentoDao().guardarAlimentos(listOf(alimentoGuardadoDePrueba(alimentoId, alumnoId)))
        db.alimentoDao().guardarPorciones(listOf(porcionDePrueba("p-$alimentoId", alimentoId, alumnoId)))
        db.registroComidaDao().insertarRegistro(registroComidaDePrueba(registroId, alumnoId, modalidad = "EDITADO"))
        db.registroComidaDao().insertarConsumidos(
            listOf(alimentoConsumidoDePrueba(registroId, alumnoId, alimentoId, "p-$alimentoId")),
        )
    }

    private suspend fun borrarDatosDeUsuario() {
        DatosLocalesDeUsuarioRoom(
            RoomTransactionRunner(db), db.alumnoDao(), db.rutinaDao(), db.entrenamientoDao(), db.descansoDao(),
            db.planAlimentacionDao(), db.registroComidaDao(), db.alimentoDao(), db.registroPesoDao(), db.fotoProgresoDao(),
            almacen, LimpiadorDeFotosEnCache { }, db.rachaDao(), db.tableroDao(), db.resumenSemanalDao(), zonas,
        ).borrar()
    }

    private fun contarFilas(tabla: String): Int =
        db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM `$tabla`").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    @Test
    fun borraAlumnosYRutinasYConservaLaColaElConsentimientoLocalYElCatalogo() = runTest {
        poblarTodasLasTablas()

        borrarDatosDeUsuario()

        assertNull(db.alumnoDao().observarPorId("a", "coach-1").first())
        // La marca del consentimiento sobrevive, como la cola (D-63).
        assertTrue(db.consentimientoLocalDao().observarAceptado("a").first())
        assertNull(db.rutinaDao().observarPropia("a").first())
        assertEquals(1, db.ejercicioDao().observarGrupos().first().size)
        assertEquals(
            listOf(ConteoPorTipoYEstado("CONSENTIMIENTO_ACEPTADO", EstadoOutbox.PENDIENTE, 1)),
            db.outboxDao().observarConteoPorTipo("a").first(),
        )
    }

    @Test
    fun cadaTablaQuedaVaciaOSeConservaSegunSuClasificacion() = runTest {
        poblarTodasLasTablas()
        for (tabla in TABLAS_QUE_BORRA_EL_LOGOUT + TABLAS_QUE_SE_CONSERVAN) {
            assertTrue("El test no llena la tabla $tabla: sumale una fila en poblarTodasLasTablas()", contarFilas(tabla) > 0)
        }
        val antesDeLaLimpiezaParcial = TABLAS_QUE_SE_LIMPIAN_EN_PARTE.associateWith { contarFilas(it) }
        for ((tabla, filas) in antesDeLaLimpiezaParcial) {
            assertTrue(
                "El test tiene que llenar $tabla con al menos una fila que el logout borra y una que conserva",
                filas >= 2,
            )
        }

        borrarDatosDeUsuario()

        for (tabla in TABLAS_QUE_BORRA_EL_LOGOUT) {
            assertEquals(
                "La tabla $tabla está en TABLAS_QUE_BORRA_EL_LOGOUT pero DatosLocalesDeUsuarioRoom.borrar() no la vacía",
                0,
                contarFilas(tabla),
            )
        }
        for (tabla in TABLAS_QUE_SE_CONSERVAN) {
            assertTrue("El logout borró $tabla, que se tiene que conservar (D-57, D-63)", contarFilas(tabla) > 0)
        }
        assertNull("El logout tiene que olvidar las zonas informadas (D-168)", zonas.ultima("a"))
        for ((tabla, filas) in antesDeLaLimpiezaParcial) {
            val despues = contarFilas(tabla)
            assertTrue("El logout no borró nada de $tabla, que se limpia en parte (D-76)", despues < filas)
            assertTrue("El logout vació $tabla, que se limpia en parte (D-76)", despues > 0)
        }
    }

    @Test
    fun borraLasSesionesFinalizadasYEnviadasYConservaLaEnCursoYLasQueTienenFilasEnLaCola() = runTest {
        val entrenamientoDao = db.entrenamientoDao()
        val outboxDao = db.outboxDao()
        val finalizado = EstadoEntrenamiento.FINALIZADO
        for (alumno in listOf("a", "b")) {
            // Finalizada y enviada entera: se borra con sus series.
            entrenamientoDao.insertarEntrenamiento(entrenamientoDePrueba("$alumno-enviada", alumno, finalizado))
            entrenamientoDao.insertarSerie(serieDePrueba("$alumno-enviada-s1", "$alumno-enviada", alumno, orden = 1))
            entrenamientoDao.insertarSerie(serieDePrueba("$alumno-enviada-s2", "$alumno-enviada", alumno, orden = 2))
            entrenamientoDao.insertarEjercicioDeSesion(
                ejercicioDeSesionDePrueba("$alumno-enviada-x", "$alumno-enviada", alumno, ejercicioRutinaId = "er-press"),
            )
            // Finalizada, enviada y sin series: se borra, también con un extra que nunca tuvo series.
            entrenamientoDao.insertarEntrenamiento(entrenamientoDePrueba("$alumno-vacia", alumno, finalizado))
            entrenamientoDao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("$alumno-vacia-x", "$alumno-vacia", alumno))
            // Finalizada con una serie PENDIENTE en la cola: se conserva con todas sus series y sus extras.
            entrenamientoDao.insertarEntrenamiento(entrenamientoDePrueba("$alumno-serie-pendiente", alumno, finalizado))
            entrenamientoDao.insertarSerie(serieDePrueba("$alumno-sp-s1", "$alumno-serie-pendiente", alumno, orden = 1))
            entrenamientoDao.insertarSerie(serieDePrueba("$alumno-sp-s2", "$alumno-serie-pendiente", alumno, orden = 2))
            outboxDao.insertar(filaDeLaCola(alumno, "$alumno-sp-s2", EstadoOutbox.PENDIENTE))
            entrenamientoDao.insertarEjercicioDeSesion(
                ejercicioDeSesionDePrueba("$alumno-sp-x", "$alumno-serie-pendiente", alumno),
            )
            // Finalizada con la fila de la sesión en ERROR: se conserva.
            entrenamientoDao.insertarEntrenamiento(entrenamientoDePrueba("$alumno-sesion-error", alumno, finalizado))
            entrenamientoDao.insertarSerie(serieDePrueba("$alumno-se-s1", "$alumno-sesion-error", alumno, orden = 1))
            outboxDao.insertar(filaDeLaCola(alumno, "$alumno-sesion-error", EstadoOutbox.ERROR))
            // Finalizada con una serie en ERROR: se conserva con todas sus series.
            entrenamientoDao.insertarEntrenamiento(entrenamientoDePrueba("$alumno-serie-error", alumno, finalizado))
            entrenamientoDao.insertarSerie(serieDePrueba("$alumno-sr-s1", "$alumno-serie-error", alumno, orden = 1))
            entrenamientoDao.insertarSerie(serieDePrueba("$alumno-sr-s2", "$alumno-serie-error", alumno, orden = 2))
            outboxDao.insertar(filaDeLaCola(alumno, "$alumno-sr-s1", EstadoOutbox.ERROR))
            // En curso, con todo lo registrado ya enviado: se conserva.
            entrenamientoDao.insertarEntrenamiento(
                entrenamientoDePrueba("$alumno-en-curso", alumno, iniciadoEnMillis = 9_000L),
            )
            entrenamientoDao.insertarSerie(serieDePrueba("$alumno-ec-s1", "$alumno-en-curso", alumno, orden = 1))
            entrenamientoDao.insertarEjercicioDeSesion(ejercicioDeSesionDePrueba("$alumno-ec-x", "$alumno-en-curso", alumno))
        }

        borrarDatosDeUsuario()

        for (alumno in listOf("a", "b")) {
            assertEquals(
                setOf("$alumno-serie-pendiente", "$alumno-sesion-error", "$alumno-serie-error", "$alumno-en-curso"),
                idsDe("entrenamiento", alumno),
            )
            assertEquals(
                setOf("$alumno-sp-s1", "$alumno-sp-s2", "$alumno-se-s1", "$alumno-sr-s1", "$alumno-sr-s2", "$alumno-ec-s1"),
                idsDe("serie", alumno),
            )
            assertEquals(setOf("$alumno-sp-x", "$alumno-ec-x"), idsDe("ejercicio_de_sesion", alumno))
        }
        // La cola no se toca.
        assertEquals(6, contarFilas("outbox"))
    }

    @Test
    fun conservaLosRegistrosDeComidaConFilaEnLaColaYLosAlimentosQueUsanDeCadaCuenta() = runTest {
        for (alumno in listOf("a", "b")) {
            guardarRegistroConAlimento(alumno, "$alumno-enviado", alimentoId = "al-enviado")
            guardarRegistroConAlimento(alumno, "$alumno-pendiente", alimentoId = "al-pendiente")
            guardarRegistroConAlimento(alumno, "$alumno-rechazado", alimentoId = "al-rechazado")
            db.outboxDao().insertar(filaDeLaCola(alumno, "$alumno-pendiente", EstadoOutbox.PENDIENTE))
            db.outboxDao().insertar(filaDeLaCola(alumno, "$alumno-rechazado", EstadoOutbox.ERROR))
            // Uno que solo vino de una búsqueda: se borra, también si es MANUAL.
            db.alimentoDao().guardarAlimentos(listOf(alimentoGuardadoDePrueba("al-buscado", alumno, fuente = "MANUAL")))
            db.alimentoDao().guardarPorciones(listOf(porcionDePrueba("p-al-buscado", "al-buscado", alumno)))
        }

        borrarDatosDeUsuario()

        for (alumno in listOf("a", "b")) {
            assertEquals(setOf("$alumno-pendiente", "$alumno-rechazado"), idsDe("registro_comida", alumno))
            assertEquals(setOf("al-pendiente", "al-rechazado"), idsDe("alimento", alumno))
            assertEquals(setOf("p-al-pendiente", "p-al-rechazado"), idsDe("porcion_alimento", alumno))
        }
        assertEquals(4, contarFilas("alimento_consumido"))
        // La cola no se toca.
        assertEquals(4, contarFilas("outbox"))
    }

    @Test
    fun conservaLosPesosYLasFotosConFilaEnLaColaConSusArchivosYBorraLosEnviados() = runTest {
        for (alumno in listOf("a", "b")) {
            guardarProgreso(alumno, "$alumno-enviado", conFila = false)
            guardarProgreso(alumno, "$alumno-pendiente", conFila = true)
        }
        guardarProgreso("c", "c-rechazado", conFila = true, estado = EstadoOutbox.ERROR)
        // Un temporal que dejó una escritura cortada: no es de ninguna foto.
        File(directorioDeFotos, "foto-123.tmp").writeBytes(byteArrayOf(9))

        borrarDatosDeUsuario()

        for (alumno in listOf("a", "b")) {
            assertEquals(setOf(uuidDe("$alumno-pendiente-peso")), idsDe("registro_peso", alumno))
            assertEquals(setOf(uuidDe("$alumno-pendiente-foto")), idsDe("foto_progreso", alumno))
            assertTrue(almacen.archivo(uuidDe("$alumno-pendiente-foto")).isFile)
            assertFalse(almacen.archivo(uuidDe("$alumno-enviado-foto")).exists())
        }
        assertEquals(setOf(uuidDe("c-rechazado-foto")), idsDe("foto_progreso", "c"))
        assertTrue(almacen.archivo(uuidDe("c-rechazado-foto")).isFile)
        assertEquals(
            setOf(uuidDe("a-pendiente-foto"), uuidDe("b-pendiente-foto"), uuidDe("c-rechazado-foto")).map { "$it.jpg" }.toSet(),
            directorioDeFotos.listFiles()!!.map { it.name }.toSet(),
        )
        // La cola no se toca.
        assertEquals(6, contarFilas("outbox"))
    }

    private fun filaDeLaCola(alumnoId: String, entidadId: String, estado: String) =
        OutboxEntity.nueva(alumnoId, "PRUEBA", "PRUEBA", entidadId, "{}", Instant.EPOCH).copy(estado = estado)

    private fun idsDe(tabla: String, alumnoId: String): Set<String> =
        db.openHelper.readableDatabase.query("SELECT id FROM `$tabla` WHERE alumnoId = ?", arrayOf(alumnoId))
            .use { cursor -> buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) } }

    @Test
    fun todaTablaDeLaBaseEstaClasificadaParaElLogout() {
        val tablas = db.openHelper.readableDatabase
            .query("SELECT name FROM sqlite_master WHERE type = 'table'")
            .use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

        val sinClasificar = tablas.filterNot {
            it in TABLAS_QUE_BORRA_EL_LOGOUT || it in TABLAS_QUE_SE_CONSERVAN || it in TABLAS_QUE_SE_LIMPIAN_EN_PARTE ||
                esInterna(it)
        }

        assertTrue(
            "Tablas sin clasificar para el logout: $sinClasificar. Cada tabla va en una de las tres listas de " +
                "este test, con filas en poblarTodasLasTablas(). TABLAS_QUE_BORRA_EL_LOGOUT: guarda datos de " +
                "usuario; vaciala en DatosLocalesDeUsuarioRoom.borrar(). TABLAS_QUE_SE_CONSERVAN: sobrevive entera " +
                "al cierre de sesión; registrá el motivo en docs/decisiones.md (D-57). TABLAS_QUE_SE_LIMPIAN_EN_PARTE: " +
                "el logout borra solo algunas filas; cargá una que se borra y una que se conserva, y registrá la " +
                "regla en docs/decisiones.md (D-76).",
            sinClasificar.isEmpty(),
        )
    }

    private companion object {
        /** Las que vacía [DatosLocalesDeUsuarioRoom] (D-57; `descanso`, D-83; engagement, D-168). */
        val TABLAS_QUE_BORRA_EL_LOGOUT = setOf(
            "alumno",
            "rutina_vigente",
            "dia_rutina_vigente",
            "ejercicio_rutina_vigente",
            "descanso",
            "plan_alimentacion",
            "dia_plan",
            "comida_planificada",
            "alimento_planificado",
            "racha_alumno",
            "tablero_coach",
            "tablero_alumno",
            "tablero_alerta",
            "alertas_descargadas",
            "alerta_alumno",
            "resumen_semanal",
        )

        /** Las que sobreviven al logout: la cola (D-57), la marca del consentimiento (D-63) y el catálogo público. */
        val TABLAS_QUE_SE_CONSERVAN = setOf(
            "outbox",
            "consentimiento_local",
            "grupo_muscular",
            "ejercicio",
        )

        /**
         * Las que [DatosLocalesDeUsuarioRoom] limpia en parte. Entrenamiento (D-76): borra las sesiones
         * finalizadas y ya enviadas, y conserva la que está en curso y las que tienen filas en la cola, con sus
         * series y sus reemplazos y extras (D-96). Nutrición (D-104): conserva los registros de comida con filas
         * en la cola, con sus alimentos consumidos, y los alimentos guardados que esos registros usan. Progreso
         * (D-134): conserva los pesos y las fotos con filas en la cola.
         */
        val TABLAS_QUE_SE_LIMPIAN_EN_PARTE = setOf(
            "entrenamiento",
            "serie",
            "ejercicio_de_sesion",
            "registro_comida",
            "alimento_consumido",
            "alimento",
            "porcion_alimento",
            "registro_peso",
            "foto_progreso",
        )

        /** Internas de SQLite (`sqlite_sequence`, `sqlite_stat1`, ...), de Android y de Room. */
        fun esInterna(tabla: String): Boolean =
            tabla.startsWith("sqlite_") || tabla == "android_metadata" || tabla == "room_master_table"
    }
}
