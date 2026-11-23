package com.glasser.android.testutil

import com.glasser.android.feature.perfil.domain.PerfilRepository
import java.io.File

/**
 * [PerfilRepository] en memoria para tests de ViewModels. Cada test cambia [alExportar] y [alEliminar] para simular lo que
 * responde el backend; las llamadas quedan contadas.
 */
class FakePerfilRepository : PerfilRepository {

    var alExportar: suspend () -> Result<File> = { Result.success(File("glasser-mis-datos-2026-11-23.json")) }
    var alEliminar: suspend () -> Result<Unit> = { Result.success(Unit) }

    var exportaciones = 0
        private set

    var eliminaciones = 0
        private set

    override suspend fun exportarDatos(): Result<File> {
        exportaciones++
        return alExportar()
    }

    override suspend fun eliminarCuenta(): Result<Unit> {
        eliminaciones++
        return alEliminar()
    }
}
