package com.glasser.android.testutil

import com.glasser.android.feature.entrenamiento.domain.Descanso
import com.glasser.android.feature.entrenamiento.domain.DescansoRepository
import com.glasser.android.feature.entrenamiento.domain.ErrorDeDescanso
import com.glasser.android.feature.entrenamiento.domain.sumar30s
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** [DescansoRepository] en memoria para los tests de ViewModels: el descanso actual se pone y se cambia a mano. */
class FakeDescansoRepository(private val ahora: () -> Instant = { Instant.parse("2026-10-26T18:00:00Z") }) :
    DescansoRepository {

    private val actual = MutableStateFlow<Descanso?>(null)

    /** Lo que responde [iniciar]. Por defecto, sin cronómetro. */
    var alIniciar: suspend (String) -> Result<Descanso?> = { Result.success(null) }

    /** Ids de serie recibidos por [iniciar], en orden. */
    val iniciadas = mutableListOf<String>()

    var reabiertas = 0
        private set
    var sumadas = 0
        private set
    var omitidas = 0
        private set

    fun poner(descanso: Descanso?) {
        actual.value = descanso
    }

    override fun observar(): Flow<Descanso?> = actual

    override suspend fun reabrir(): Descanso? {
        reabiertas++
        return actual.value
    }

    override suspend fun iniciar(serieId: String): Result<Descanso?> {
        iniciadas += serieId
        return alIniciar(serieId).onSuccess { actual.value = it }
    }

    override suspend fun sumar30s(): Result<Descanso> {
        sumadas++
        val descanso = actual.value ?: return Result.failure(ErrorDeDescanso.SinDescanso())
        val nuevo = descanso.sumar30s(ahora()) ?: return Result.failure(ErrorDeDescanso.NoSePuedeSumar())
        actual.value = nuevo
        return Result.success(nuevo)
    }

    override suspend fun omitir(): Result<Unit> {
        omitidas++
        actual.value = null
        return Result.success(Unit)
    }
}

/** Un descanso que termina en [finEn], de [total] segundos. */
fun descansoDePrueba(
    finEn: Instant,
    total: Long = 90,
    serieId: String = "s1",
    entrenamientoId: String = "e1",
    avisoDado: Boolean = false,
) = Descanso(entrenamientoId, serieId, finEn, Duration.ofSeconds(total), avisoDado)
