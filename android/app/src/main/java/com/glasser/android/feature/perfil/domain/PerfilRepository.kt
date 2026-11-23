package com.glasser.android.feature.perfil.domain

import java.io.File

/**
 * Exportar los datos y eliminar la cuenta del alumno de la sesión (RNF-29). Son operaciones en línea: no pasan por la
 * cola de salida ni se encolan, y sin conexión fallan sin tocar nada local. Los fallos son siempre un [ErrorDePerfil].
 *
 * Cuántos registros sin enviar se pierden al eliminar la cuenta lo da
 * `EntrenamientoRepository.observarEstadoDeEnvio().registrosSinEnviar`, el mismo número que avisa el cierre de sesión.
 */
interface PerfilRepository {

    /**
     * Descarga la exportación del backend y la deja en el caché privado de la app como
     * `glasser-mis-datos-AAAA-MM-DD.json` (fecha local), reemplazando las anteriores. El archivo no sale de la app
     * hasta que la UI lo comparte. Tope de 30 segundos.
     * Fallos: [ErrorDePerfil.SinConexion], [ErrorDePerfil.Servidor], [ErrorDePerfil.SesionInvalida].
     */
    suspend fun exportarDatos(): Result<File>

    /**
     * Pide al backend que elimine la cuenta y, cuando lo confirma (204, o 404 si ya no existía), borra todo lo local
     * de esa cuenta, también lo que no se había enviado, y cierra la sesión: la navegación vuelve a Login. Ante
     * cualquier fallo no se borra nada local ni se cierra la sesión.
     * Fallos: [ErrorDePerfil.SinConexion], [ErrorDePerfil.Servidor], [ErrorDePerfil.SesionInvalida].
     */
    suspend fun eliminarCuenta(): Result<Unit>
}
