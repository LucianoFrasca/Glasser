package com.glasser.android.feature.progreso.data

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/**
 * Los JPEG de las fotos de progreso en el almacenamiento privado de la app (`filesDir/progreso/`, D-130).
 * Cada archivo se llama `<uuid>.jpg` con el id de la foto: no hay otra ruta que guardar ni nombres que
 * vengan de afuera. Ningún mensaje de error lleva la ruta ni el nombre (regla 9).
 *
 * Las escrituras son atómicas: primero un temporal en el mismo directorio y después un `rename`, así nunca
 * queda a la vista un JPEG a medio escribir.
 */
class AlmacenDeFotos(private val directorio: File) {

    /** El archivo de la foto [id] (exista o no). [id] tiene que ser un UUID. */
    fun archivo(id: String): File = File(directorio, "${UUID.fromString(id)}$EXTENSION")

    /** Guarda [bytes] como el archivo de [id] y devuelve su tamaño. */
    fun guardar(id: String, bytes: ByteArray): Long = escribir(id) { it.writeBytes(bytes) }

    /**
     * Copia [origen] como el archivo de [id] y devuelve su tamaño. Si pasa de [tope] bytes no guarda nada y
     * tira [ArchivoDemasiadoGrande]: una respuesta más grande que una foto válida no llena el almacenamiento.
     */
    fun guardar(id: String, origen: InputStream, tope: Long): Long = escribir(id) { temporal ->
        temporal.outputStream().use { salida ->
            val buffer = ByteArray(TAMANO_BUFFER)
            var total = 0L
            while (true) {
                val leidos = origen.read(buffer)
                if (leidos < 0) break
                total += leidos
                if (total > tope) throw ArchivoDemasiadoGrande()
                salida.write(buffer, 0, leidos)
            }
        }
    }

    /** Borra el archivo de [id], si existe. */
    fun borrar(id: String) {
        archivo(id).delete()
    }

    /**
     * Borra todo archivo del directorio que no sea el de una foto de [ids]: los de fotos que ya no están en
     * Room y los temporales que dejó un cierre a mitad de una escritura (D-134).
     */
    fun conservarSolo(ids: Collection<String>) {
        val nombres = ids.mapTo(HashSet()) { archivo(it).name }
        directorio.listFiles()?.filter { it.name !in nombres }?.forEach { it.delete() }
    }

    private fun escribir(id: String, contenido: (File) -> Unit): Long {
        val destino = archivo(id)
        if (!directorio.isDirectory && !directorio.mkdirs()) throw IOException("No se pudo crear el directorio de fotos")
        val temporal = File.createTempFile(PREFIJO_TEMPORAL, ".tmp", directorio)
        try {
            contenido(temporal)
            if (!temporal.renameTo(destino)) throw IOException("No se pudo guardar la foto")
            return destino.length()
        } finally {
            temporal.delete()
        }
    }

    private companion object {
        const val EXTENSION = ".jpg"
        const val PREFIJO_TEMPORAL = "foto-"
        const val TAMANO_BUFFER = 8 * 1024
    }
}

/** Lo que se quería guardar pasa del tope de una foto. No se guardó nada. */
class ArchivoDemasiadoGrande : IOException()
