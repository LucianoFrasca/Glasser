package com.glasser.android.feature.progreso.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayInputStream
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La compresión real con `BitmapFactory`, leyendo archivos de prueba con `prepararDesde` (D-130): lado mayor de
 * 1600 px, píxeles girados según el EXIF (el backend lo descarta), sin metadatos y con lo transparente sobre
 * blanco. Solo abre `content://` (D-137). Corre con emulador.
 */
@RunWith(AndroidJUnit4::class)
class CompresorDeFotosAndroidTest {

    private val contexto: Context = ApplicationProvider.getApplicationContext()
    private val compresor = CompresorDeFotosAndroid(contexto)
    private lateinit var directorio: File

    @Before
    fun crear() {
        directorio = File(contexto.cacheDir, "compresor-test").apply { deleteRecursively(); mkdirs() }
    }

    @After
    fun borrar() {
        directorio.deleteRecursively()
    }

    /** Una imagen de [ancho] × [alto] con la mitad izquierda roja y la derecha azul. */
    private fun mitades(ancho: Int, alto: Int, fondoTransparente: Boolean = false): Bitmap =
        Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888).apply {
            val canvas = Canvas(this)
            if (fondoTransparente) {
                eraseColor(Color.TRANSPARENT)
            } else {
                canvas.drawRect(0f, 0f, ancho / 2f, alto.toFloat(), Paint().apply { color = Color.RED })
                canvas.drawRect(ancho / 2f, 0f, ancho.toFloat(), alto.toFloat(), Paint().apply { color = Color.BLUE })
            }
        }

    private fun guardar(nombre: String, bitmap: Bitmap, formato: Bitmap.CompressFormat): File =
        File(directorio, nombre).apply { outputStream().use { bitmap.compress(formato, 95, it) } }

    private fun preparar(archivo: File): FotoPreparada = compresor.prepararDesde { archivo.inputStream() }

    private fun decodificar(preparada: FotoPreparada): Bitmap {
        assertTrue(preparada is FotoPreparada.Lista)
        val jpeg = (preparada as FotoPreparada.Lista).jpeg
        return BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
    }

    private fun esRojo(color: Int) = Color.red(color) > 200 && Color.blue(color) < 60
    private fun esAzul(color: Int) = Color.blue(color) > 200 && Color.red(color) < 60

    @Test
    fun achicaAlLadoMayorDe1600SinAgrandarLasChicas() {
        val grande = decodificar(preparar(guardar("grande.jpg", mitades(3200, 2000), Bitmap.CompressFormat.JPEG)))
        val chica = decodificar(preparar(guardar("chica.jpg", mitades(800, 600), Bitmap.CompressFormat.JPEG)))

        assertEquals(1600 to 1000, grande.width to grande.height)
        assertEquals(800 to 600, chica.width to chica.height)
    }

    @Test
    fun giraLosPixelesSegunElExifYNoDejaMetadatos() {
        val archivo = guardar("girada.jpg", mitades(3200, 2000), Bitmap.CompressFormat.JPEG)
        ExifInterface(archivo.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "34/1,36/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "S")
            saveAttributes()
        }

        val preparada = preparar(archivo)
        val foto = decodificar(preparada)

        // 90° horario: queda vertical y la mitad izquierda (roja) pasa arriba.
        assertEquals(1000 to 1600, foto.width to foto.height)
        assertTrue(esRojo(foto.getPixel(500, 100)))
        assertTrue(esAzul(foto.getPixel(500, 1500)))
        val exif = ExifInterface(ByteArrayInputStream((preparada as FotoPreparada.Lista).jpeg))
        assertTrue(
            exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED) in
                setOf(ExifInterface.ORIENTATION_UNDEFINED, ExifInterface.ORIENTATION_NORMAL),
        )
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
    }

    @Test
    fun loTransparenteQuedaBlanco() {
        val foto = decodificar(preparar(guardar("transparente.png", mitades(400, 400, fondoTransparente = true), Bitmap.CompressFormat.PNG)))

        val color = foto.getPixel(200, 200)
        assertTrue(Color.red(color) > 240 && Color.green(color) > 240 && Color.blue(color) > 240)
    }

    @Test
    fun unArchivoQueNoEsImagenOQueNoExisteEsIlegible() {
        val texto = File(directorio, "texto.jpg").apply { writeText("esto no es una imagen") }

        assertEquals(FotoPreparada.Ilegible, preparar(texto))
        assertEquals(FotoPreparada.Ilegible, preparar(File(directorio, "inexistente.jpg")))
    }

    @Test
    fun unUriQueNoEsDeContenidoNoSeAbre() {
        // Una imagen válida, pero por `file://`: podría ser un archivo privado de la app (D-137).
        val foto = guardar("valida.jpg", mitades(400, 300), Bitmap.CompressFormat.JPEG)

        assertEquals(FotoPreparada.Ilegible, compresor.preparar(Uri.fromFile(foto).toString()))
        assertEquals(FotoPreparada.Ilegible, compresor.preparar(foto.path))
    }
}
