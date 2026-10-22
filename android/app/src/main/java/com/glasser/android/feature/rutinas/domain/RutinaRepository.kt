package com.glasser.android.feature.rutinas.domain

import kotlinx.coroutines.flow.Flow

/**
 * Rutina de un alumno, vista por su coach. La UI lee la versión vigente de la copia local (Room,
 * CLAUDE.md regla 1); [cargar] y [guardar] van a la red y, solo si responde OK, reemplazan esa copia
 * (D-29: la planificación del coach no es offline). Los fallos son [ErrorDeRutina].
 */
interface RutinaRepository {

    /**
     * Versión vigente cacheada del alumno [alumnoId], o `null` si no hay ninguna en local: el alumno
     * no tiene rutina o todavía no se cargó. Solo emite datos del coach de la sesión actual. Emite de
     * nuevo cada vez que [cargar] o [guardar] reemplazan la copia local.
     */
    fun rutinaVigente(alumnoId: String): Flow<Rutina?>

    /**
     * Trae la versión vigente del backend y reemplaza lo cacheado de ese alumno. Que el alumno no
     * tenga rutina es un éxito (el backend responde `204`): se borra lo cacheado y
     * [rutinaVigente] emite `null`. Si el alumno no existe, es ajeno o está de baja, también se borra
     * lo cacheado y falla con [ErrorDeRutina.AlumnoNoEncontrado]. Con cualquier otro fallo la copia
     * local queda como estaba.
     */
    suspend fun cargar(alumnoId: String): Result<Unit>

    /**
     * Guarda [borrador] completo como una versión nueva y devuelve esa versión, que también reemplaza
     * lo cacheado. El borrador tiene que pasar [validar] antes: el backend vuelve a validar y, si
     * rechaza, falla con [ErrorDeRutina.Validacion]. Con [ErrorDeRutina.SinConexion] no se sabe si el
     * guardado llegó; [cargar] lo aclara.
     */
    suspend fun guardar(alumnoId: String, borrador: BorradorRutina): Result<Rutina>
}
