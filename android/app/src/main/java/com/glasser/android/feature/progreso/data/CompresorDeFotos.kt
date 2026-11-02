package com.glasser.android.feature.progreso.data

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import com.glasser.android.feature.progreso.domain.LimitesProgreso
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

/** Cómo terminó la preparación de una foto. */
sealed interface FotoPreparada {
    /** El JPEG listo para guardar y subir. */
    class Lista(val jpeg: ByteArray) : FotoPreparada

    /** El archivo no se puede abrir o no es una imagen. */
    data object Ilegible : FotoPreparada

    /** Ni con la calidad más baja entra en [LimitesProgreso.FOTO_BYTES_MAX]. */
    data object DemasiadoGrande : FotoPreparada
}

/** Prepara en el celular la foto que sacó o eligió el alumno, antes de guardarla (D-130). */
fun interface CompresorDeFotos {

    /**
     * Lee la imagen de [uri] (solo `content://`; cualquier otro esquema es [FotoPreparada.Ilegible], D-137) y la
     * devuelve como JPEG con el lado mayor de como mucho
     * [LimitesProgreso.LADO_MAYOR_FOTO_PX], con los píxeles ya girados según su orientación EXIF (el backend
     * descarta el EXIF y con él la orientación, D-117), sin metadatos, con lo transparente sobre blanco y de
     * como mucho [LimitesProgreso.FOTO_BYTES_MAX]. Es trabajo de CPU y de IO: se llama fuera del hilo principal.
     */
    fun preparar(uri: String): FotoPreparada
}

/**
 * [CompresorDeFotos] con `BitmapFactory`: decodifica muestreada (potencia de 2) para no cargar en memoria la
 * foto entera, aplica escala, giro y espejo en una sola pasada sobre un lienzo blanco, y codifica a JPEG.
 * `Bitmap.compress` no escribe EXIF, así que no sale ni la ubicación ni el modelo del celular.
 */
class CompresorDeFotosAndroid @Inject constructor(
    @ApplicationContext private val contexto: Context,
) : CompresorDeFotos {

    override fun preparar(uri: String): FotoPreparada {
        val origen = Uri.parse(uri)
        // Segunda barrera después del repositorio: nunca se abre un `file://` (D-137).
        if (origen.scheme != ContentResolver.SCHEME_CONTENT) return FotoPreparada.Ilegible
        return prepararDesde { contexto.contentResolver.openInputStream(origen) ?: throw IOException("No se pudo abrir la imagen") }
    }

    /**
     * Lo mismo que [preparar], leyendo la imagen de los streams que da [abrir] (se abre tres veces: medidas,
     * píxeles y EXIF). Separado para probar la compresión con archivos de prueba.
     */
    internal fun prepararDesde(abrir: () -> InputStream): FotoPreparada =
        try {
            val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            abrir().use { BitmapFactory.decodeStream(it, null, limites) }
            if (limites.outWidth <= 0 || limites.outHeight <= 0) return FotoPreparada.Ilegible
            val opciones = BitmapFactory.Options().apply {
                inSampleSize = factorDeMuestreo(limites.outWidth, limites.outHeight, LimitesProgreso.LADO_MAYOR_FOTO_PX)
            }
            val decodificada = abrir().use { BitmapFactory.decodeStream(it, null, opciones) }
                ?: return FotoPreparada.Ilegible
            val final = transformar(decodificada, transformacionExif(orientacion(abrir)))
            decodificada.recycle()
            try {
                codificarDentroDelTope(CALIDADES_JPEG, LimitesProgreso.FOTO_BYTES_MAX) { calidad -> jpeg(final, calidad) }
            } finally {
                final.recycle()
            }
        } catch (_: IOException) {
            FotoPreparada.Ilegible
        } catch (_: SecurityException) {
            FotoPreparada.Ilegible // El permiso de lectura del uri ya no vale.
        } catch (_: IllegalArgumentException) {
            FotoPreparada.Ilegible
        } catch (_: OutOfMemoryError) {
            // Una imagen que ni muestreada entra en memoria: se rechaza en vez de cerrar la app.
            FotoPreparada.Ilegible
        }

    /** La etiqueta de orientación, o normal si la imagen no tiene EXIF (un PNG, por ejemplo). */
    private fun orientacion(abrir: () -> InputStream): Int = try {
        abrir().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
    } catch (_: IOException) {
        ExifInterface.ORIENTATION_NORMAL
    }

    private fun transformar(origen: Bitmap, transformacion: TransformacionExif): Bitmap {
        val escala = escalaFinal(origen.width, origen.height, LimitesProgreso.LADO_MAYOR_FOTO_PX)
        val matriz = Matrix().apply {
            setScale(escala, escala)
            postRotate(transformacion.grados.toFloat())
            if (transformacion.espejo) postScale(-1f, 1f)
        }
        val area = RectF(0f, 0f, origen.width.toFloat(), origen.height.toFloat())
        matriz.mapRect(area)
        matriz.postTranslate(-area.left, -area.top)
        val destino = Bitmap.createBitmap(
            max(1, area.width().roundToInt()),
            max(1, area.height().roundToInt()),
            Bitmap.Config.ARGB_8888,
        )
        Canvas(destino).apply {
            drawColor(Color.WHITE)
            drawBitmap(origen, matriz, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        return destino
    }

    private fun jpeg(bitmap: Bitmap, calidad: Int): ByteArray = ByteArrayOutputStream().use { salida ->
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, calidad, salida)) throw IOException("No se pudo codificar la foto")
        salida.toByteArray()
    }

    private companion object {
        /** La primera es la del backend (0,85, D-117); las demás solo si una foto rara no entra en el tope. */
        val CALIDADES_JPEG = listOf(85, 75, 60, 45)
    }
}

/** Giro (en grados, horario) y espejo horizontal posterior que corrigen una orientación EXIF. */
data class TransformacionExif(val grados: Int, val espejo: Boolean)

/**
 * La transformación de cada valor de la etiqueta EXIF de orientación (1 a 8); cualquier otro valor se trata
 * como normal. Espejo va después del giro, como en `Matrix.postScale(-1, 1)`.
 */
fun transformacionExif(orientacion: Int): TransformacionExif = when (orientacion) {
    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> TransformacionExif(0, espejo = true)
    ExifInterface.ORIENTATION_ROTATE_180 -> TransformacionExif(180, espejo = false)
    ExifInterface.ORIENTATION_FLIP_VERTICAL -> TransformacionExif(180, espejo = true)
    ExifInterface.ORIENTATION_TRANSPOSE -> TransformacionExif(90, espejo = true)
    ExifInterface.ORIENTATION_ROTATE_90 -> TransformacionExif(90, espejo = false)
    ExifInterface.ORIENTATION_TRANSVERSE -> TransformacionExif(270, espejo = true)
    ExifInterface.ORIENTATION_ROTATE_270 -> TransformacionExif(270, espejo = false)
    else -> TransformacionExif(0, espejo = false)
}

/**
 * El mayor `inSampleSize` (potencia de 2) con el que el lado mayor decodificado sigue siendo de al menos
 * [ladoMax]: se decodifica lo justo y después se escala con filtro, sin perder nitidez.
 */
fun factorDeMuestreo(ancho: Int, alto: Int, ladoMax: Int): Int {
    val mayor = max(ancho, alto)
    var factor = 1
    while (mayor / (factor * 2) >= ladoMax) factor *= 2
    return factor
}

/** La escala que lleva el lado mayor a [ladoMax]; 1 si ya entra (una foto chica nunca se agranda). */
fun escalaFinal(ancho: Int, alto: Int, ladoMax: Int): Float {
    val mayor = max(ancho, alto)
    return if (mayor <= ladoMax) 1f else ladoMax.toFloat() / mayor
}

/**
 * Codifica con cada calidad de [calidades], en orden, hasta que el resultado entra en [tope] bytes. Si
 * ninguna entra, [FotoPreparada.DemasiadoGrande].
 */
fun codificarDentroDelTope(calidades: List<Int>, tope: Long, codificar: (Int) -> ByteArray): FotoPreparada {
    for (calidad in calidades) {
        val jpeg = codificar(calidad)
        if (jpeg.size <= tope) return FotoPreparada.Lista(jpeg)
    }
    return FotoPreparada.DemasiadoGrande
}
