package com.glasser.android.feature.perfil.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject

/**
 * La exportación de los datos del alumno en el caché privado de la app (RNF-29): un subdirectorio propio, nunca la
 * galería ni Descargas. Hay a lo sumo un archivo: cada exportación borra las anteriores, y eliminar la cuenta las borra
 * todas. Las funciones bloquean: se llaman desde el dispatcher de IO. Nunca se loguean rutas, nombres ni contenido.
 */
class ArchivosDeExportacion internal constructor(private val directorio: File) {

    @Inject
    constructor(@ApplicationContext contexto: Context) : this(File(contexto.cacheDir, SUBDIRECTORIO))

    /**
     * Copia [contenido] al archivo [nombre] y lo devuelve. Escribe primero en un archivo parcial y lo renombra al
     * terminar, así un corte a mitad no deja una exportación incompleta con el nombre final.
     */
    fun guardar(nombre: String, contenido: InputStream): File {
        limpiar()
        if (!directorio.isDirectory && !directorio.mkdirs()) throw IOException("No se pudo crear el directorio")
        val parcial = File(directorio, "$nombre$SUFIJO_PARCIAL")
        val final = File(directorio, nombre)
        try {
            parcial.outputStream().use { contenido.copyTo(it) }
            if (!parcial.renameTo(final)) throw IOException("No se pudo renombrar la exportación")
        } catch (e: Throwable) {
            parcial.delete()
            throw e
        }
        return final
    }

    /** Borra las exportaciones que haya, terminadas o a medias. */
    fun limpiar() {
        directorio.listFiles()?.forEach { it.delete() }
    }

    internal companion object {
        /** Subdirectorio del caché; el `path` que tiene que declarar el `FileProvider` que la comparta. */
        const val SUBDIRECTORIO = "exportaciones"
        private const val SUFIJO_PARCIAL = ".parcial"
    }
}
