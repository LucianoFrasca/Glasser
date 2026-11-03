package com.glasser.android.feature.engagement.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import kotlinx.coroutines.flow.first

/**
 * La última zona horaria que cada alumno informó al backend desde este celular (D-169). No es un secreto ni un
 * dato de salud: es una zona IANA por alumnoId. El logout la borra entera, así el próximo login la vuelve a
 * informar.
 */
interface ZonasInformadas {

    /** La última zona informada por [alumnoId], o `null` si no hay (o no se pudo leer). */
    suspend fun ultima(alumnoId: String): String?

    suspend fun guardar(alumnoId: String, zona: String)

    /** Borra las de todas las cuentas. */
    suspend fun olvidarTodas()
}

/** [ZonasInformadas] en un Preferences DataStore propio, una clave por alumno. */
class ZonasInformadasDataStore(private val dataStore: DataStore<Preferences>) : ZonasInformadas {

    override suspend fun ultima(alumnoId: String): String? = try {
        dataStore.data.first()[clave(alumnoId)]
    } catch (_: IOException) {
        // Sin poder leer, se informa de nuevo: es idempotente.
        null
    }

    override suspend fun guardar(alumnoId: String, zona: String) {
        dataStore.edit { it[clave(alumnoId)] = zona }
    }

    override suspend fun olvidarTodas() {
        dataStore.edit { it.clear() }
    }

    private fun clave(alumnoId: String) = stringPreferencesKey("zona_$alumnoId")
}

/** La zona horaria actual del celular. Se inyecta para que los tests la fijen. */
fun interface ZonaDelDispositivo {
    fun actual(): String
}
