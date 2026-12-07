package com.ronaldcolocho.guerrerobarbershop.facefilter

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.*
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** One in-flight image, retained until LIVE_STREAM has completed; local processing only. */
class FilterFaceManager(private val appContext: Context) : AutoCloseable {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = ContextCompat.getMainExecutor(appContext)
    private val closed = AtomicBoolean(false)
    private val started = AtomicBoolean(false)
    private val busy = AtomicBoolean(false)
    private val morphology = LiveMorphologyEstimator()
    private val measurementsWindow = StableProportions()
    private val mutableState = MutableStateFlow(FilterFaceUiState())
    val state: StateFlow<FilterFaceUiState> = mutableState
    private var provider: ProcessCameraProvider? = null
    private var analysis: ImageAnalysis? = null
    private var preview: Preview? = null
    private var landmarker: FaceLandmarker? = null
    @Volatile private var pending: MPImage? = null
    @Volatile private var pendingBitmap: Bitmap? = null
    @Volatile var capturedFaceBitmap: Bitmap? = null
    private var lastTimestamp = 0L
    private var firstUsableFrameAt = -1L
    private var previousFrame: HeadTrackingFrame? = null
    private var lastUiAt = 0L
    private var lastLogAt = 0L
    @Volatile private var brightness = 128f

    fun start(owner: LifecycleOwner, previewView: PreviewView) {
        if (closed.get() || !started.compareAndSet(false,true)) return
        worker.execute {
            try {
                createTracker()
                main.execute { if (!closed.get()) bindCamera(owner,previewView) }
            } catch (error: Throwable) {
                Log.e(TAG,"tracker_init_failed",error)
                update { it.copy(message="No se pudo iniciar el análisis facial. Pulsa Reintentar.") }
            }
        }
    }

    fun setMorphology(value: FaceMorphology?) {
        update {
            val selected = value?.takeUnless { shape -> shape == FaceMorphology.UNKNOWN }
            it.copy(manualMorphology=selected, awaitingChoice=if(selected != null) false else it.awaitingChoice,
                completedMorphology=if (!it.completed && selected != null) selected else it.completedMorphology,
                tracking=if (selected != null) null else it.tracking,
                phase=if (selected != null) ScanPhase.COMPLETED else it.phase)
        }
        if (value != null && value != FaceMorphology.UNKNOWN) main.execute { stopCamera() }
    }


    private fun createTracker() {
        landmarker=FaceLandmarker.createFromOptions(appContext,
            FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("face_landmarker.task").build())
                .setRunningMode(RunningMode.LIVE_STREAM).setNumFaces(2)
                .setMinFaceDetectionConfidence(.55f).setMinFacePresenceConfidence(.55f)
                .setMinTrackingConfidence(.55f).setOutputFacialTransformationMatrixes(true)
                .setOutputFaceBlendshapes(true)
                .setResultListener { result,input ->
                    try {
                        if (!closed.get() && !mutableState.value.completed && !mutableState.value.awaitingChoice) {
                            val faces=result.faceLandmarks()
                            val points=faces.singleOrNull()?.map { TrackedLandmark(it.x(),it.y(),it.z()) }.orEmpty()
                            if (firstUsableFrameAt >= 0 && result.timestampMs() - firstUsableFrameAt >= 8000) {
                                completeUndetermined("No se pudo determinar la forma del rostro. Intenta nuevamente.")
                            } else if (points.size<455) {
                                resetMeasurements()
                                update { if(it.completed) it else FilterFaceUiState(guidance=if(faces.size>1) "Debe aparecer una sola persona" else "Buscando rostro...", phase=ScanPhase.SEARCHING) }
                            } else {
                                val pose=FilterGeometry.pose(result.facialTransformationMatrixes().orElse(emptyList()).firstOrNull())
                                val frame=HeadTrackingFrame(points,pose,result.timestampMs(),input.width.toFloat()/input.height)
                                pendingBitmap?.let { brightness = sampleBrightness(it, points) }
                                val height=abs(points[152].y-points[10].y)
                                val expressions = result.faceBlendshapes().orElse(emptyList()).firstOrNull()
                                val expression = expressions?.filter { it.categoryName() in EXPRESSION_NAMES }
                                    ?.maxOfOrNull { it.score() }
                                val guidance=when {
                                    !FilterGeometry.isFrontal(pose) -> "Mira de frente y mantén la cabeza recta"
                                    expression == null -> "Analizando la expresión del rostro..."
                                    expression > .35f -> "Relaja el rostro y cierra suavemente la boca"
                                    height < .25f -> "Acércate un poco a la cámara"
                                    height > .85f -> "Aléjate un poco de la cámara"
                                    FACE_BOUNDS_POINTS.any { points[it].x !in .02f.. .98f || points[it].y !in .02f.. .98f } -> "Coloca tu rostro dentro del marco"
                                    brightness < 43f -> "Busca un lugar con más luz"
                                    brightness > 242f -> "Evita la luz directa sobre el rostro"
                                    isMoving(frame) -> "Mantente quieto"
                                    else -> null
                                }
                                previousFrame = frame
                                if (guidance != null) {
                                    measurementsWindow.reset()
                                    emitScan(frame, guidance, ScanPhase.POSITIONING, 0f)
                                } else {
                                    val measured = morphology.measure(points, frame.imageAspect)
                                    if (measured == null) {
                                        measurementsWindow.reset()
                                        emitScan(frame, "Analizando puntos faciales...", ScanPhase.LANDMARKS, 0f)
                                    } else {
                                        if (firstUsableFrameAt < 0) firstUsableFrameAt = frame.timestampMs
                                        val stable = measurementsWindow.observe(frame.timestampMs, measured)
                                        val classified = stable?.let(morphology::classify)
                                        logMeasurements(frame, measured, classified)
                                        if (classified != null && classified.shape != FaceMorphology.UNKNOWN &&
                                            measurementsWindow.supports(classified.shape) { morphology.classify(it).shape }) {
                                            runCatching {
                                                pendingBitmap?.let { bmp ->
                                                    capturedFaceBitmap?.recycle()
                                                    capturedFaceBitmap = bmp.copy(Bitmap.Config.ARGB_8888, false)
                                                }
                                            }
                                            update { if (it.completed) it else it.copy(tracking=null,
                                                suggestion=LiveMorphologyEstimator.suggestion(classified.shape),
                                                completedMorphology=classified.shape, progress=1f,
                                                guidance="Análisis completado", phase=ScanPhase.COMPLETED,
                                                measurements=classified.measurements, confidence=classified.confidence) }
                                            main.execute { stopCamera() }
                                        } else {
                                            emitScan(frame, if (stable != null) "Calculando proporciones..."
                                                else if (measurementsWindow.progress == 0f) "Puntos faciales identificados"
                                                else "Estabilizando rostro...",
                                                if (stable != null) ScanPhase.PROPORTIONS
                                                else if (measurementsWindow.progress == 0f) ScanPhase.LANDMARKS
                                                else ScanPhase.STABILIZING,
                                                measurementsWindow.progress, measured, classified?.confidence ?: 0f)
                                        }
                                    }
                                }
                            }
                        }
                    } catch (t: Throwable) {
                        Log.e(TAG, "listener_frame_failed", t)
                    } finally { finishImage() }
                }
                .setErrorListener { error ->
                    Log.e(TAG,"tracking_failed",error)
                    resetMeasurements()
                    update { if(it.completed) it else FilterFaceUiState(message="El análisis se interrumpió. Pulsa Reintentar.", phase=ScanPhase.ERROR) }
                    finishImage()
                }.build())
    }

    private fun bindCamera(owner: LifecycleOwner,previewView: PreviewView) {
        val future=ProcessCameraProvider.getInstance(appContext)
        future.addListener({
            if (closed.get()) return@addListener
            runCatching {
                val cameraProvider=future.get();provider=cameraProvider
                if (!cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    update { FilterFaceUiState(message="La cámara frontal no está disponible en este dispositivo.") }
                    return@runCatching
                }
                val rotation=previewView.display?.rotation ?: android.view.Surface.ROTATION_0
                val cameraPreview=Preview.Builder().setTargetRotation(rotation).build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val cameraAnalysis=ImageAnalysis.Builder().setTargetRotation(rotation)
                    .setResolutionSelector(ResolutionSelector.Builder().setResolutionStrategy(
                        ResolutionStrategy(android.util.Size(640,480),ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build())
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                cameraAnalysis.setAnalyzer(worker,::analyze)
                preview=cameraPreview;analysis=cameraAnalysis
                val groupBuilder=UseCaseGroup.Builder()
                    .addUseCase(cameraPreview).addUseCase(cameraAnalysis)
                previewView.viewPort?.let { vp -> groupBuilder.setViewPort(vp) }
                val group=groupBuilder.build()
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(owner,CameraSelector.DEFAULT_FRONT_CAMERA,group)
                update { it.copy(message=null) }
            }.onFailure { error ->
                Log.e(TAG,"camera_bind_failed",error)
                update { FilterFaceUiState(message="La cámara frontal no está disponible. Pulsa Reintentar.") }
            }
        },main)
    }

    private fun analyze(proxy: ImageProxy) {
        var raw: Bitmap?=null
        var ownsSlot=false
        try {
            val now = SystemClock.elapsedRealtime()
            if (closed.get() || mutableState.value.completed || mutableState.value.awaitingChoice ||
                now - lastTimestamp < 90L || !busy.compareAndSet(false,true)) return
            ownsSlot=true
            raw=proxy.toBitmap()
            val crop=proxy.cropRect
            val upright=Bitmap.createBitmap(raw,crop.left,crop.top,crop.width(),crop.height(),
                Matrix().apply { postRotate(proxy.imageInfo.rotationDegrees.toFloat()) },false)
            pendingBitmap=upright
            if (upright===raw) raw=null
            val image=BitmapImageBuilder(upright).build();pending=image
            val timestamp=maxOf(SystemClock.elapsedRealtime(),lastTimestamp+1);lastTimestamp=timestamp
            requireNotNull(landmarker).detectAsync(image,timestamp)
        } catch (error: Throwable) {
            Log.e(TAG,"frame_failed",error)
            resetMeasurements()
            update { FilterFaceUiState(message="No pudimos analizar el rostro. Pulsa Reintentar.", phase=ScanPhase.ERROR) }
            if (ownsSlot) releaseImage()
        } finally { raw?.recycle();proxy.close() }
    }

    private fun finishImage() {
        // Closing the task joins its callbacks. The close job owns cleanup when closed=true.
        if (!closed.get()) runCatching { worker.execute { releaseImage() } }
    }
    private fun releaseImage() {
        pending?.close();pending=null
        pendingBitmap?.recycle();pendingBitmap=null
        busy.set(false)
    }
    private fun update(transform: (FilterFaceUiState)->FilterFaceUiState) {
        if (!closed.get()) mutableState.update(transform)
    }
    private fun resetMeasurements() {
        measurementsWindow.reset()
        previousFrame = null
    }
    private fun isMoving(frame: HeadTrackingFrame): Boolean {
        val previous = previousFrame ?: return false
        if (frame.timestampMs - previous.timestampMs > 600) return false
        val faceWidth = abs(frame.landmarks[234].x - frame.landmarks[454].x).coerceAtLeast(.01f)
        val noseMovement = abs(frame.landmarks[1].x - previous.landmarks[1].x) / faceWidth
        val chinMovement = abs(frame.landmarks[152].y - previous.landmarks[152].y) / faceWidth
        return noseMovement > .055f || chinMovement > .055f ||
            abs(frame.pose.yawDegrees - previous.pose.yawDegrees) > 5f
    }
    private fun emitScan(frame: HeadTrackingFrame, guidance: String, phase: ScanPhase,
                         progress: Float, measurements: FaceProportions? = null, confidence: Float = 0f) {
        if (frame.timestampMs - lastUiAt < 100L) return
        lastUiAt = frame.timestampMs
        update { if (it.completed) it else it.copy(tracking=frame, guidance=guidance, phase=phase,
            progress=progress, measurements=measurements, confidence=confidence, message=null) }
    }
    private fun completeUndetermined(guidance: String) {
        update { if (it.completed) it else it.copy(tracking=null, awaitingChoice=true,
            guidance=guidance, phase=ScanPhase.UNDETERMINED, progress=1f) }
        main.execute { stopCamera() }
    }
    private fun logMeasurements(frame: HeadTrackingFrame, m: FaceProportions, result: MorphologyResult?) {
        if (appContext.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0 ||
            frame.timestampMs - lastLogAt < 500L) return
        lastLogAt = frame.timestampMs
        Log.d(TAG, "stable samples=" + measurementsWindow.sampleCount + " progress=" + measurementsWindow.progress +
            " aspect=" + frame.imageAspect + " yaw=" + frame.pose.yawDegrees + " pitch=" + frame.pose.pitchDegrees)
        Log.d(TAG, "measure length=${m.length} forehead=${m.forehead} temples=${m.temples} " +
            "cheeks=${m.cheeks} jaw=${m.jaw} chin=${m.chin} jawAngle=${m.jawAngle} " +
            "lengthRatio=${m.lengthRatio} foreheadRatio=${m.foreheadRatio} templeRatio=${m.templeRatio} " +
            "jawRatio=${m.jawRatio} chinRatio=${m.chinRatio} asymmetry=${m.asymmetry} " +
            "result=${result?.shape ?: FaceMorphology.UNKNOWN} confidence=${result?.confidence ?: 0f}")
    }
    private fun sampleBrightness(bitmap: Bitmap, points: List<TrackedLandmark>): Float {
        if (bitmap.isRecycled) return 128f
        val leftCheek = points.getOrNull(234)?.x ?: return 128f
        val rightCheek = points.getOrNull(454)?.x ?: return 128f
        val forehead = points.getOrNull(10)?.y ?: return 128f
        val chin = points.getOrNull(152)?.y ?: return 128f
        if (!leftCheek.isFinite() || !rightCheek.isFinite() ||
            !forehead.isFinite() || !chin.isFinite()) return 128f
        val maxW = (bitmap.width - 1).coerceAtLeast(0)
        val maxH = (bitmap.height - 1).coerceAtLeast(0)
        val left = (minOf(leftCheek, rightCheek).coerceIn(0f, 1f) * maxW).toInt()
        val right = (maxOf(leftCheek, rightCheek).coerceIn(0f, 1f) * maxW).toInt()
        val top = (minOf(forehead, chin).coerceIn(0f, 1f) * maxH).toInt()
        val bottom = (maxOf(forehead, chin).coerceIn(0f, 1f) * maxH).toInt()
        if (right - left < 12 || bottom - top < 12) return 128f
        var sum = 0L; var count = 0
        val stepX = ((right - left) / 10).coerceAtLeast(1)
        val stepY = ((bottom - top) / 10).coerceAtLeast(1)
        runCatching {
            for (y in top + stepY until bottom - stepY step stepY) {
                if (bitmap.isRecycled) return 128f
                for (x in left + stepX until right - stepX step stepX) {
                    val color = bitmap.getPixel(x, y)
                    sum += (android.graphics.Color.red(color) * 299 + android.graphics.Color.green(color) * 587 +
                        android.graphics.Color.blue(color) * 114) / 1000
                    count++
                }
            }
        }
        return if (count == 0) 128f else sum.toFloat() / count
    }
    fun stopCamera() {
        analysis?.clearAnalyzer()
        val useCases = listOfNotNull(preview, analysis).toTypedArray()
        if (useCases.isNotEmpty()) provider?.unbind(*useCases)
        analysis = null; preview = null
        runCatching { worker.execute { landmarker?.close(); landmarker = null; releaseImage() } }
    }
    override fun close() {
        if (!closed.compareAndSet(false,true)) return
        stopCamera()
        capturedFaceBitmap?.recycle()
        capturedFaceBitmap = null
        worker.shutdown()
    }
    companion object {
        private const val TAG="GuerreroRecommendations"
        private val EXPRESSION_NAMES = setOf("jawOpen", "mouthSmileLeft", "mouthSmileRight", "mouthPucker")
        private val FACE_BOUNDS_POINTS = intArrayOf(10,152,234,454,127,356,172,397,33,263)
    }
}
