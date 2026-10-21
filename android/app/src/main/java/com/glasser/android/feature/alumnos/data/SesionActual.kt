package com.glasser.android.feature.alumnos.data

import com.glasser.android.core.datastore.SessionDataStore
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Lo poco que el repositorio de alumnos necesita de la sesión: el coachId para aislar los alumnos
 * del coach (RNF-11) y el alumnoId para las acciones del propio alumno. Es un seam sobre
 * [SessionDataStore]: el repositorio no depende de todo el almacén de sesión, y los tests lo pueden
 * reemplazar sin tocar disco.
 */
interface SesionActual {

    /** coachId de la sesión actual (`null` si no hay sesión o no es coach). Emite ante cada cambio. */
    val coachId: Flow<String?>

    /** coachId actual en una lectura puntual. */
    suspend fun coachId(): String?

    /** alumnoId actual en una lectura puntual (`null` si no hay sesión o no es alumno). */
    suspend fun alumnoId(): String?
}

class SesionActualDataStore @Inject constructor(
    private val sesionLocal: SessionDataStore,
) : SesionActual {

    override val coachId: Flow<String?> = sesionLocal.sesion.map { it?.usuario?.coachId }

    override suspend fun coachId(): String? = sesionLocal.leer()?.usuario?.coachId

    override suspend fun alumnoId(): String? = sesionLocal.leer()?.usuario?.alumnoId
}
