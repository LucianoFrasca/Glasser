package com.glasser.android.feature.progreso.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import coil3.SingletonImageLoader
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

/**
 * Los archivos temporales de la cámara de Progreso. La foto es un dato de salud: CameraX la deja en un subdirectorio del
 * caché de la app (nunca en la galería pública) y el repositorio la lee por la URI de un `FileProvider` no exportado, que
 * solo cubre ese subdirectorio (`res/xml/progreso_file_paths.xml`). La pantalla borra el archivo al guardar, al sacar otra y al
 * salir; el cierre de sesión barre lo que haya quedado (D-149). Nunca se loguean rutas ni nombres.
 */
internal object FotosTemporales {

    /** Subdirectorio del caché; el mismo `path` que declara `progreso_file_paths.xml`. */
    private const val SUBDIRECTORIO = "progreso_camara"

    private fun directorio(contexto: Context): File = File(contexto.cacheDir, SUBDIRECTORIO).apply { mkdirs() }

    /** Un archivo vacío y nuevo donde CameraX guarda la foto. */
    fun nuevo(contexto: Context): File = File.createTempFile("foto_", ".jpg", directorio(contexto))

    /**
     * El archivo temporal de nombre [nombre] (solo el nombre, nunca la ruta). Se resuelve siempre contra el directorio de la
     * cámara: un nombre con separadores se queda con su último tramo y no sale de ahí.
     */
    fun archivo(contexto: Context, nombre: String): File = File(directorio(contexto), File(nombre).name)

    /** La `content://` de [archivo] en el `FileProvider` de Progreso. */
    fun uriDe(contexto: Context, archivo: File): Uri =
        FileProvider.getUriForFile(contexto, "${contexto.packageName}.progreso.fileprovider", archivo)

    /** Borra lo que haya quedado de una foto anterior (por ejemplo, si la app murió con una vista previa abierta). */
    fun limpiar(contexto: Context) {
        directorio(contexto).listFiles()?.forEach { it.delete() }
    }
}

/**
 * Lo que Progreso deja en el celular fuera de Room y que hay que barrer al cerrar sesión (D-149): las fotos temporales de la
 * cámara y la caché de imágenes en memoria de Coil, que guarda miniaturas de las fotos del alumno anterior.
 */
fun interface LimpiadorDeFotosEnCache {
    fun limpiar()
}

class LimpiadorDeFotosEnCacheAndroid @Inject constructor(
    @ApplicationContext private val contexto: Context,
) : LimpiadorDeFotosEnCache {

    override fun limpiar() {
        FotosTemporales.limpiar(contexto)
        SingletonImageLoader.get(contexto).memoryCache?.clear()
    }
}
