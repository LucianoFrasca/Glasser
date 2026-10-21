package com.glasser.android.core.database

import androidx.room.withTransaction
import javax.inject.Inject

/**
 * Corre un bloque dentro de una transacción de Room. Se abstrae en una interfaz para que los
 * repositorios no dependan de la clase concreta de la base y se puedan testear con un runner falso.
 */
interface TransactionRunner {
    suspend operator fun <R> invoke(bloque: suspend () -> R): R
}

class RoomTransactionRunner @Inject constructor(
    private val db: GlasserDatabase,
) : TransactionRunner {
    override suspend fun <R> invoke(bloque: suspend () -> R): R = db.withTransaction(bloque)
}
