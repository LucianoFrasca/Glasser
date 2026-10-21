package com.glasser.android.testutil

import com.glasser.android.core.database.TransactionRunner

/** Corre el bloque sin transacción real: alcanza para los tests con DAOs en memoria. */
class TransaccionDirecta : TransactionRunner {
    override suspend fun <R> invoke(bloque: suspend () -> R): R = bloque()
}
