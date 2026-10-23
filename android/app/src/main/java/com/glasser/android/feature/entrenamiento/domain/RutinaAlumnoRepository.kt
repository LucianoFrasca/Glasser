package com.glasser.android.feature.entrenamiento.domain

import com.glasser.android.feature.rutinas.domain.Rutina
import kotlinx.coroutines.flow.Flow

/**
 * Rutina vigente del alumno autenticado, que define su coach y él solo lee. La UI la lee siempre de
 * la copia local (CLAUDE.md, regla 1), así funciona sin conexión; [sincronizar] la trae del backend
 * y reemplaza esa copia entera. Los fallos son [ErrorDeRutinaAlumno].
 */
interface RutinaAlumnoRepository {

    /**
     * Versión vigente guardada en el dispositivo, o `null` si no hay: el coach todavía no le asignó
     * una ("Tu coach todavía no te asignó una rutina", D-40) o todavía no se sincronizó nunca. Solo
     * emite datos del alumno de la sesión actual y emite de nuevo cada vez que [sincronizar] cambia la
     * copia local.
     */
    fun observar(): Flow<Rutina?>

    /**
     * Trae la versión vigente y reemplaza la copia local en una sola transacción. Que no tenga rutina
     * es un éxito: se borra la copia y [observar] emite `null`. Si la cuenta ya no está disponible
     * (dada de baja), también se borra y falla con [ErrorDeRutinaAlumno.CuentaNoDisponible]. Con
     * cualquier otro fallo la copia local queda como estaba.
     */
    suspend fun sincronizar(): Result<Unit>
}
