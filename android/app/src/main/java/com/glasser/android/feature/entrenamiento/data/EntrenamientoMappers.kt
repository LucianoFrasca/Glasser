package com.glasser.android.feature.entrenamiento.data

import com.glasser.android.core.sync.ConteoPorTipoYEstado
import com.glasser.android.core.sync.EstadoOutbox
import com.glasser.android.feature.entrenamiento.domain.CambioDeEjercicio
import com.glasser.android.feature.entrenamiento.domain.ConteoEnCola
import com.glasser.android.feature.entrenamiento.domain.Descanso
import com.glasser.android.feature.entrenamiento.domain.EstadoEnvioSerie
import com.glasser.android.feature.entrenamiento.domain.OperacionEnCola
import com.glasser.android.feature.entrenamiento.domain.SerieAnterior
import com.glasser.android.feature.entrenamiento.domain.SerieRegistrada
import com.glasser.android.feature.entrenamiento.domain.SesionDeEntrenamiento
import com.glasser.android.feature.entrenamiento.domain.ejerciciosDeLaSesion
import com.glasser.android.feature.nutricion.data.OperacionDeNutricion
import com.glasser.android.feature.rutinas.data.EjercicioRutinaVigenteEntity
import com.glasser.android.feature.rutinas.domain.EjercicioDeRutina
import java.time.Duration
import java.time.Instant

/*
 * Mappers entre las entidades de Room del entrenamiento y el dominio. Los DTOs de red los arma el
 * repositorio al encolar (son el payload de la cola, D-78).
 */

/** La sesión con sus ejercicios: la copia del día con los reemplazos y extras de [cambios] (D-96). */
fun EntrenamientoEntity.toDomain(cambios: List<EjercicioDeSesionEntity>): SesionDeEntrenamiento = SesionDeEntrenamiento(
    id = id,
    diaRutinaId = diaRutinaId,
    versionRutina = versionRutina,
    posicionDelDia = diaOrden,
    nombreDelDia = diaNombre,
    ejercicios = ejerciciosDeLaSesion(copiaDia.ejercicios.map { it.toDomain() }, cambios.map { it.toDomain() }),
    iniciadoEn = Instant.ofEpochMilli(iniciadoEnMillis),
    finalizadoEn = finalizadoEnMillis?.let(Instant::ofEpochMilli),
)

private fun EjercicioCopiado.toDomain(): EjercicioDeRutina = EjercicioDeRutina(
    id = id,
    ejercicioId = ejercicioId,
    nombre = nombre,
    grupoMuscular = grupoMuscular,
    series = series,
    repeticionesMin = repeticionesMin,
    repeticionesMax = repeticionesMax,
    descansoSegundos = descansoSegundos,
    cargaSugeridaKg = cargaSugeridaKg,
    pideRir = pideRir,
    nota = nota,
)

fun EjercicioDeSesionEntity.toDomain(): CambioDeEjercicio = CambioDeEjercicio(
    id = id,
    ejercicioId = ejercicioId,
    nombre = nombre,
    grupoMuscular = grupoMuscular,
    ejercicioRutinaId = ejercicioRutinaId,
    orden = orden,
    seriesObjetivo = seriesObjetivo,
    descansoSegundos = descansoSegundos,
)

/** Un ejercicio de la rutina guardada, copiado a la sesión que empieza. */
fun EjercicioRutinaVigenteEntity.toCopia(): EjercicioCopiado = EjercicioCopiado(
    id = id,
    ejercicioId = ejercicioId,
    nombre = nombre,
    grupoMuscular = grupoMuscular,
    series = series,
    repeticionesMin = repeticionesMin,
    repeticionesMax = repeticionesMax,
    descansoSegundos = descansoSegundos,
    cargaSugeridaKg = cargaSugeridaKg,
    pideRir = pideRir,
    nota = nota,
)

/** Sin fila en la cola es enviada; `PENDIENTE` es sin enviar y `ERROR`, rechazada (D-76). */
fun SerieConEnvioFila.toDomain(): SerieRegistrada = SerieRegistrada(
    id = serie.id,
    entrenamientoId = serie.entrenamientoId,
    ejercicioId = serie.ejercicioId,
    ejercicioRutinaId = serie.ejercicioRutinaId,
    orden = serie.orden,
    pesoCentesimasKg = serie.pesoCentesimasKg,
    repeticiones = serie.repeticiones,
    rir = serie.rir,
    realizadaEn = Instant.ofEpochMilli(serie.realizadaEnMillis),
    envio = when (estadoEnvio) {
        null -> EstadoEnvioSerie.ENVIADA
        EstadoOutbox.ERROR -> EstadoEnvioSerie.RECHAZADA
        else -> EstadoEnvioSerie.PENDIENTE
    },
)

fun SerieAnteriorFila.toDomain(): SerieAnterior = SerieAnterior(
    entrenamientoId = entrenamientoId,
    ejercicioId = ejercicioId,
    orden = orden,
    pesoCentesimasKg = pesoCentesimasKg,
    repeticiones = repeticiones,
    rir = rir,
    sesionIniciadaEn = Instant.ofEpochMilli(sesionIniciadaEnMillis),
)

fun DescansoEntity.toDomain(): Descanso = Descanso(
    entrenamientoId = entrenamientoId,
    serieId = serieId,
    finEn = Instant.ofEpochMilli(finEnMillis),
    total = Duration.ofSeconds(totalSegundos.toLong()),
    avisoDado = avisado,
)

/** El descanso como fila del alumno [alumnoId]. El total siempre es de segundos enteros. */
fun Descanso.toEntity(alumnoId: String): DescansoEntity = DescansoEntity(
    entrenamientoId = entrenamientoId,
    alumnoId = alumnoId,
    serieId = serieId,
    finEnMillis = finEn.toEpochMilli(),
    totalSegundos = total.seconds.toInt(),
    avisado = avisoDado,
)

/** Una serie es una fila `SERIE_REGISTRADA` y una comida, `COMIDA_REGISTRADA` (D-105); cualquier otro tipo cuenta como otra operación. */
fun ConteoPorTipoYEstado.toDomain(): ConteoEnCola = ConteoEnCola(
    operacion = when (tipoOperacion) {
        OperacionDeEntrenamiento.TIPO_SERIE_REGISTRADA -> OperacionEnCola.SERIE
        OperacionDeNutricion.TIPO_COMIDA_REGISTRADA -> OperacionEnCola.COMIDA
        else -> OperacionEnCola.OTRA
    },
    rechazada = estado == EstadoOutbox.ERROR,
    cantidad = cantidad,
)
