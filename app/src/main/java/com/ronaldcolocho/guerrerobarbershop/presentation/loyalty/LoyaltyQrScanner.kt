package com.ronaldcolocho.guerrerobarbershop.presentation.loyalty

import android.Manifest
import android.content.pm.PackageManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@androidx.annotation.OptIn(markerClass = [androidx.camera.core.ExperimentalGetImage::class])
@Composable
fun LoyaltyQrScanner(onCode: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val currentOnCode by rememberUpdatedState(onCode)
    var permitted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { permitted = it }
    LaunchedEffect(Unit) { if (!permitted) launcher.launch(Manifest.permission.CAMERA) }
    if (!permitted) { Box(modifier, contentAlignment = Alignment.Center) { Text("Se necesita permiso de cámara para escanear el QR.") }; return }
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    var error by remember { mutableStateOf<String?>(null) }
    DisposableEffect(previewView, lifecycle) {
        val closed = AtomicBoolean(false)
        val handled = AtomicBoolean(false)
        val busy = AtomicBoolean(false)
        val scanner = BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
        val future = ProcessCameraProvider.getInstance(context)
        val executor = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        var provider: ProcessCameraProvider? = null
        analysis.setAnalyzer(executor) { proxy ->
            if (closed.get() || handled.get() || !busy.compareAndSet(false, true)) { proxy.close(); return@setAnalyzer }
            val image = proxy.image
            if (image == null) { busy.set(false); proxy.close(); return@setAnalyzer }
            try {
                scanner.process(InputImage.fromMediaImage(image, proxy.imageInfo.rotationDegrees))
                    .addOnSuccessListener(main) { codes ->
                        if (!closed.get()) codes.firstOrNull { it.rawValue?.matches(Regex("GBL1:[A-Za-z0-9_-]{32,128}")) == true }
                            ?.rawValue?.let { if (handled.compareAndSet(false, true)) currentOnCode(it) }
                    }.addOnCompleteListener {
                        proxy.close()
                        busy.set(false)
                        if (closed.get()) scanner.close()
                    }
            } catch (_: Exception) { proxy.close(); busy.set(false) }
        }
        future.addListener({
            if (!closed.get()) try {
                provider = future.get()
                provider?.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            } catch (_: Exception) { error = "No pudimos abrir la cámara. Intenta nuevamente." }
        }, main)
        onDispose {
            closed.set(true)
            analysis.clearAnalyzer()
            provider?.unbind(preview, analysis)
            executor.shutdown()
            if (!busy.get()) scanner.close()
        }
    }
    Box(modifier.fillMaxSize()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        error?.let { Text(it, modifier = Modifier.align(Alignment.Center)) }
    }
}
