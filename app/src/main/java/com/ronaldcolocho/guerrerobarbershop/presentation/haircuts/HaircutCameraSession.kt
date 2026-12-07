package com.ronaldcolocho.guerrerobarbershop.presentation.haircuts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Size
import androidx.camera.core.*
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Owns a CameraX preview and still-image capture for the "Mis Cortes" flow. */
class HaircutCameraSession(
    private val context: Context,
    private val previewView: PreviewView,
    private val owner: LifecycleOwner,
    private val onError: (String) -> Unit
) {
    private val executor = Executors.newSingleThreadExecutor()
    private val main = ContextCompat.getMainExecutor(context)
    private val closed = AtomicBoolean(false)
    private var provider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var lensFacing = CameraSelector.LENS_FACING_BACK

    fun start() {
        val lens = lensFacing
        val selector = CameraSelector.Builder().requireLensFacing(lens).build()
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (closed.get() || lens != lensFacing) return@addListener
            try {
                val cameraProvider = future.get()
                provider = cameraProvider
                if (!cameraProvider.hasCamera(selector)) {
                    onError("Este dispositivo no tiene una cámara disponible.")
                    return@addListener
                }
                val rotation = previewView.display?.rotation ?: android.view.Surface.ROTATION_0
                val preview = Preview.Builder().setTargetRotation(rotation).build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val capture = ImageCapture.Builder()
                    .setTargetRotation(rotation)
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setResolutionSelector(
                        ResolutionSelector.Builder().setResolutionStrategy(
                            ResolutionStrategy(Size(1600, 1200), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                        ).build()
                    )
                    .build()
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(owner, selector, preview, capture)
                imageCapture = capture
            } catch (_: Throwable) {
                onError("No pudimos abrir la cámara. Intenta nuevamente.")
            }
        }, main)
    }

    fun switchCamera() {
        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
            CameraSelector.LENS_FACING_FRONT
        } else {
            CameraSelector.LENS_FACING_BACK
        }
        restart()
    }

    private fun restart() {
        imageCapture = null
        provider?.unbindAll()
        start()
    }

    fun capture(onResult: (ByteArray) -> Unit) {
        val capture = imageCapture
        if (capture == null) {
            onError("La cámara aún no está lista.")
            return
        }
        capture.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                try {
                    if (closed.get()) return
                    val jpeg = encodePhoto(image)
                    main.execute { if (!closed.get()) onResult(jpeg) }
                } catch (_: Throwable) {
                    reportCaptureError("No pudimos procesar la fotografía.")
                } finally {
                    image.close()
                }
            }

            override fun onError(exception: ImageCaptureException) {
                reportCaptureError("No pudimos tomar la foto. Intenta nuevamente.")
            }
        })
    }

    private fun encodePhoto(image: ImageProxy): ByteArray {
        val source = image.toBitmap()
        var upright = source
        try {
            val scale = minOf(1f, 1600f / maxOf(source.width, source.height))
            val matrix = Matrix().apply {
                setScale(scale, scale)
                postRotate(image.imageInfo.rotationDegrees.toFloat())
            }
            if (!matrix.isIdentity) {
                upright = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
            }
            return ByteArrayOutputStream().use { stream ->
                check(upright.compress(Bitmap.CompressFormat.JPEG, 85, stream))
                stream.toByteArray()
            }
        } finally {
            if (upright !== source) upright.recycle()
            source.recycle()
        }
    }

    private fun reportCaptureError(message: String) {
        main.execute { if (!closed.get()) onError(message) }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        imageCapture = null
        provider?.unbindAll()
        executor.shutdown()
    }
}
