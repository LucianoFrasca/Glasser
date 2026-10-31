package com.glasser.android.feature.nutricion.ui

import android.annotation.SuppressLint
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

/**
 * La cámara trasera con la lectura de códigos de barras (CameraX y ML Kit), el único lugar de la app que las usa
 * (spec 6). Lee EAN-13, EAN-8, UPC-A y UPC-E; ignora QR y el resto (spec 6.7). No guarda fotos ni hace sonido.
 * Se enlaza al ciclo de vida de la pantalla y se libera, junto con la linterna, al salir de la composición.
 *
 * @param linterna si la linterna debe estar prendida.
 * @param onCodigo un código leído; llega en el hilo principal. No se loguea en ningún lado.
 * @param onLinternaDisponible si el equipo tiene linterna, apenas la cámara arranca.
 * @param onSinCamara la cámara no pudo arrancar: la pantalla ofrece escribir el código.
 */
@Composable
internal fun CamaraDeEscaneo(
    linterna: Boolean,
    onCodigo: (String) -> Unit,
    onLinternaDisponible: (Boolean) -> Unit,
    onSinCamara: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val ciclo = LocalLifecycleOwner.current
    val alCodigo by rememberUpdatedState(onCodigo)
    val alDisponible by rememberUpdatedState(onLinternaDisponible)
    val alFallar by rememberUpdatedState(onSinCamara)
    val vista = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    var camara by remember { mutableStateOf<Camera?>(null) }

    DisposableEffect(ciclo) {
        val ejecutor = Executors.newSingleThreadExecutor()
        val lector = BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
                .build(),
        )
        val analisis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analisis.setAnalyzer(ejecutor) { cuadro -> analizar(cuadro, lector) { alCodigo(it) } }
        val pedido = ProcessCameraProvider.getInstance(context)
        var proveedor: ProcessCameraProvider? = null
        pedido.addListener(
            {
                try {
                    val obtenido = pedido.get()
                    proveedor = obtenido
                    val vistaPrevia = Preview.Builder().build().also { it.surfaceProvider = vista.surfaceProvider }
                    obtenido.unbindAll()
                    val enlazada = obtenido.bindToLifecycle(ciclo, CameraSelector.DEFAULT_BACK_CAMERA, vistaPrevia, analisis)
                    camara = enlazada
                    alDisponible(enlazada.cameraInfo.hasFlashUnit())
                } catch (_: Exception) {
                    // Sin cámara, ocupada o con un error del driver: el detalle no cambia lo que se le ofrece al alumno.
                    alFallar()
                }
            },
            ContextCompat.getMainExecutor(context),
        )
        onDispose {
            camara = null
            analisis.clearAnalyzer()
            proveedor?.unbindAll()
            lector.close()
            ejecutor.shutdown()
        }
    }

    LaunchedEffect(camara, linterna) { camara?.cameraControl?.enableTorch(linterna) }

    AndroidView(factory = { vista }, modifier = modifier)
}

/** Lee los códigos de un cuadro y lo libera, pase lo que pase: sin liberarlo la cámara no entrega más. */
@SuppressLint("UnsafeOptInUsageError")
@OptIn(ExperimentalGetImage::class)
private fun analizar(cuadro: ImageProxy, lector: BarcodeScanner, alCodigo: (String) -> Unit) {
    val imagen = cuadro.image
    if (imagen == null) {
        cuadro.close()
        return
    }
    lector.process(InputImage.fromMediaImage(imagen, cuadro.imageInfo.rotationDegrees))
        .addOnSuccessListener { codigos -> codigos.firstNotNullOfOrNull { it.rawValue }?.let(alCodigo) }
        .addOnCompleteListener { cuadro.close() }
}
