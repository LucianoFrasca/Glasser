package com.glasser.android.testutil

import com.glasser.android.core.database.TransactionRunner
import com.glasser.android.feature.rutinas.data.DiaRutinaVigenteEntity
import com.glasser.android.feature.rutinas.data.EjercicioRutinaVigenteEntity
import com.glasser.android.feature.rutinas.data.RutinaDao
import com.glasser.android.feature.rutinas.data.RutinaVigenteEntity

/** Corre el bloque sin transacción real, pero cuenta las transacciones y sabe si hay una abierta. */
class TransaccionRegistrada : TransactionRunner {
    var abiertas = 0
        private set
    var cantidad = 0
        private set

    override suspend fun <R> invoke(bloque: suspend () -> R): R {
        cantidad++
        abiertas++
        try {
            return bloque()
        } finally {
            abiertas--
        }
    }
}

/** [FakeRutinaDao] que falla si se escribe fuera de una transacción. */
class RutinaDaoQueExigeTransaccion(
    private val real: FakeRutinaDao,
    private val transaccion: TransaccionRegistrada,
) : RutinaDao by real {
    private fun exigir() = check(transaccion.abiertas > 0) { "Escritura fuera de una transacción" }

    override suspend fun insertarRutina(rutina: RutinaVigenteEntity) = exigir().also { real.insertarRutina(rutina) }
    override suspend fun insertarDias(dias: List<DiaRutinaVigenteEntity>) = exigir().also { real.insertarDias(dias) }
    override suspend fun insertarEjercicios(ejercicios: List<EjercicioRutinaVigenteEntity>) =
        exigir().also { real.insertarEjercicios(ejercicios) }
    override suspend fun borrarEjercicios(alumnoId: String) = exigir().also { real.borrarEjercicios(alumnoId) }
    override suspend fun borrarDias(alumnoId: String) = exigir().also { real.borrarDias(alumnoId) }
    override suspend fun borrarRutina(alumnoId: String) = exigir().also { real.borrarRutina(alumnoId) }
}
