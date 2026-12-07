package com.ronaldcolocho.guerrerobarbershop.facefilter

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.SubcomposeAsyncImage
import kotlinx.coroutines.delay
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Gold = Color(0xFFC89B5A)
private val Panel = Color(0xFF172B35)
private val Background = Color(0xFF0B141A)
private val HudLines = listOf(
    intArrayOf(10, 338, 297, 332, 284, 251, 389, 356, 454, 397, 152),
    intArrayOf(10, 109, 67, 103, 54, 21, 162, 127, 234, 172, 152),
    intArrayOf(33, 133, 362, 263), intArrayOf(1, 4, 168, 10, 152)
)
private val HudDots = intArrayOf(10, 152, 234, 454, 54, 284, 127, 356, 172, 397,
    149, 378, 33, 133, 362, 263, 1, 4, 168)

@Composable
fun FilterFaceScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    fun hasPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(hasPermission()) }
    var denied by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        denied = !it
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = hasPermission()
            resumed = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = Gold, onPrimary = Color(0xFF251C10), surface = Panel, background = Background)) {
        Surface(Modifier.fillMaxSize(), color = Background) {
            if (!granted) {
                Column(Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Cortes para tu rostro", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(16.dp))
                    Text("Mira a la cámara para descubrir fotos de cortes que acompañan tus proporciones. Tu rostro se analiza en este dispositivo y no se guarda.")
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = { permission.launch(Manifest.permission.CAMERA) }) { Text("Permitir cámara") }
                    if (denied) {
                        Text("Si el permiso está bloqueado, puedes habilitarlo en Ajustes.", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                        }) { Text("Abrir ajustes") }
                    }
                    TextButton(onClick = onClose) { Text("Volver") }
                }
            } else if (resumed) {
                // Removing this subtree on pause releases the analyzer, camera and in-memory result.
                key(attempt) { RecommendationCamera(onClose, onRetry = { attempt++ }) }
            }
        }
    }
}

@Composable
private fun RecommendationCamera(onClose: () -> Unit, onRetry: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val manager = remember { FilterFaceManager(context.applicationContext) }
    val state by manager.state.collectAsState()
    var selected by remember { mutableStateOf<HaircutPhoto?>(null) }

    var aiState by remember { mutableStateOf<AiTryOnState>(AiTryOnState.Idle) }
    var pendingAiPhoto by remember { mutableStateOf<HaircutPhoto?>(null) }
    var showPhotoSourceDialog by remember { mutableStateOf(false) }

    fun startAiInference(photo: HaircutPhoto, bitmap: Bitmap) {
        val shape = state.effectiveMorphology(SystemClock.elapsedRealtime())
        val tipoRostroStr = if (shape != FaceMorphology.UNKNOWN) shape.name else null

        coroutineScope.launch {
            aiState = AiTryOnState.UploadingPhoto(photo)
            val uploadRes = CloudinaryUploader().uploadBitmap(bitmap)
            if (uploadRes.isFailure) {
                aiState = AiTryOnState.Error(
                    photo,
                    uploadRes.exceptionOrNull()?.message ?: "Error al subir la fotografía a Cloudinary."
                )
                return@launch
            }

            val imageUrl = uploadRes.getOrThrow()
            aiState = AiTryOnState.GeneratingWithAi(photo, imageUrl)

            try {
                val response = RenderGateway.post("api/generar-corte",
                    org.json.JSONObject().put("imageUrl", imageUrl).put("corteId", photo.aiCorteId)
                        .put("tipoRostro", tipoRostroStr ?: org.json.JSONObject.NULL),
                    java.util.UUID.randomUUID().toString())

                if (response.optBoolean("success") && response.optString("resultadoUrl").isNotBlank()) {
                    aiState = AiTryOnState.Success(
                        corte = photo,
                        originalBitmap = bitmap,
                        originalUrl = imageUrl,
                        resultadoUrl = response.getString("resultadoUrl")
                    )
                } else {
                    val errMsg = response.optString("error", "No pudimos generar el corte. Intenta nuevamente.")
                    aiState = AiTryOnState.Error(photo, errMsg)
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                aiState = AiTryOnState.Error(
                    photo,
                    "Fallo al conectar con el microservicio en Render: ${e.localizedMessage ?: e.message}"
                )
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null && pendingAiPhoto != null) {
            val photo = pendingAiPhoto!!
            coroutineScope.launch(Dispatchers.IO) {
                val bitmap = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val src = ImageDecoder.createSource(context.contentResolver, uri)
                        ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                            val ratio = minOf(1f, 2048f / maxOf(info.size.width, info.size.height))
                            decoder.setTargetSize((info.size.width * ratio).toInt().coerceAtLeast(1),
                                (info.size.height * ratio).toInt().coerceAtLeast(1))
                            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                            decoder.isMutableRequired = true
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                    }
                }.getOrNull()

                withContext(Dispatchers.Main) {
                    if (bitmap != null) {
                        startAiInference(photo, bitmap)
                    } else {
                        aiState = AiTryOnState.Error(photo, "No se pudo leer la imagen de la galería.")
                    }
                }
            }
        }
    }

    fun onTryWithAiClicked(photo: HaircutPhoto) {
        val faceBitmap = manager.capturedFaceBitmap
        if (faceBitmap != null) {
            startAiInference(photo, faceBitmap)
        } else {
            pendingAiPhoto = photo
            showPhotoSourceDialog = true
        }
    }

    DisposableEffect(manager) { onDispose { manager.close() } }

    if (state.completed || state.awaitingChoice) {
        FaceResultScene(
            state = state,
            onClose = onClose,
            onRetry = onRetry,
            onSelectShape = manager::setMorphology,
            onPhoto = { selected = it },
            onTryWithAi = ::onTryWithAiClicked
        )
    } else {
        FaceScanScene(state, manager, owner, onClose, onRetry)
    }

    selected?.let { photo ->
        CutPhotoDialog(
            photo = photo,
            shape = state.effectiveMorphology(SystemClock.elapsedRealtime()),
            onClose = { selected = null },
            onTryWithAi = {
                selected = null
                onTryWithAiClicked(it)
            }
        )
    }

    if (showPhotoSourceDialog && pendingAiPhoto != null) {
        AlertDialog(
            onDismissRequest = { showPhotoSourceDialog = false },
            containerColor = Panel,
            title = {
                Text("Fotografía para la prueba con IA", color = Gold, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "Para probar '${pendingAiPhoto?.title}' con IA, selecciona una foto frontal desde tu galería.",
                    color = Color.White
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPhotoSourceDialog = false
                        galleryLauncher.launch("image/*")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold)
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = Color(0xFF251C10))
                    Spacer(Modifier.width(8.dp))
                    Text("Abrir galería", color = Color(0xFF251C10), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPhotoSourceDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    when (val currentAiState = aiState) {
        is AiTryOnState.UploadingPhoto -> {
            AiTryOnLoadingDialog(
                title = "1/2 Subiendo foto a Cloudinary…",
                subtitle = "Subiendo tu foto para probar '${currentAiState.corte.title}'…"
            )
        }
        is AiTryOnState.GeneratingWithAi -> {
            AiTryOnLoadingDialog(
                title = "2/2 Generando corte con IA…",
                subtitle = "Invocando FLUX Inpainting en Render para '${currentAiState.corte.title}'.\n\nTus facciones se conservarán intactas. Puede tardar entre 20 y 45 segundos."
            )
        }
        is AiTryOnState.Success -> {
            AiTryOnSuccessDialog(
                state = currentAiState,
                onDismiss = { aiState = AiTryOnState.Idle }
            )
        }
        is AiTryOnState.Error -> {
            AlertDialog(
                onDismissRequest = { aiState = AiTryOnState.Idle },
                containerColor = Panel,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Text("Error con IA", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                text = {
                    Column {
                        Text(currentAiState.message, color = Color.White)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Verifica que el microservicio en Render esté activo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFBBC4C8)
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onTryWithAiClicked(currentAiState.corte) },
                        colors = ButtonDefaults.buttonColors(containerColor = Gold)
                    ) {
                        Text("Reintentar", color = Color(0xFF251C10), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { aiState = AiTryOnState.Idle }) {
                        Text("Cerrar")
                    }
                }
            )
        }
        AiTryOnState.Idle -> { /* Nada */ }
    }
}

@Composable
private fun FaceScanScene(
    state: FilterFaceUiState,
    manager: FilterFaceManager,
    owner: androidx.lifecycle.LifecycleOwner,
    onClose: () -> Unit,
    onRetry: () -> Unit
) {
    var manualMenu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Regresar",
                    tint = Color.White
                )
            }
            Column(Modifier.weight(1f)) {
                Text("ESCANEO FACIAL", style = MaterialTheme.typography.labelMedium, color = Gold)
                Text("Cortes para mi rostro", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Text("LOCAL", color = Gold, style = MaterialTheme.typography.labelSmall)
        }
        Box(
            Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(26.dp)).background(Color.Black)
        ) {
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { viewContext ->
                PreviewView(viewContext).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    doOnLayout { manager.start(owner, this) }
                    post { if (isAttachedToWindow) manager.start(owner, this) }
                }
            })
            ScanOverlay(state)
            Surface(
                Modifier.align(Alignment.TopCenter).padding(top = 18.dp),
                color = Background.copy(alpha = .84f), shape = RoundedCornerShape(14.dp)
            ) {
                Text(scanPhaseLabel(state.phase), Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    style = MaterialTheme.typography.labelSmall, color = Gold)
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(state.message ?: state.guidance, style = MaterialTheme.typography.titleMedium,
                color = Gold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth(),
                color = Gold, trackColor = Panel)
            Text(
                when (state.phase) {
                    ScanPhase.SEARCHING -> "Buscando un rostro"
                    ScanPhase.POSITIONING -> "Ajusta la posición y la luz"
                    ScanPhase.STABILIZING -> "Midiendo varios fotogramas"
                    ScanPhase.LANDMARKS -> "Verificando puntos faciales"
                    ScanPhase.PROPORTIONS -> "Comparando proporciones"
                    else -> "Análisis facial"
                },
                Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFBBC4C8)
            )
            if (state.message != null) TextButton(onClick = onRetry) { Text("Reintentar") }
            Text("Procesamiento en este dispositivo · Sin guardar tu rostro",
                Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFBBC4C8))
            if (state.tracking != null && state.message == null) {
                Box {
                    TextButton(onClick = { manualMenu = true }) { Text("Elegir forma manualmente") }
                    DropdownMenu(expanded = manualMenu, onDismissRequest = { manualMenu = false }) {
                        FaceMorphology.entries.filter { it != FaceMorphology.UNKNOWN }.forEach { value ->
                            DropdownMenuItem(text = { Text(value.label) }, onClick = {
                                manager.setMorphology(value); manualMenu = false
                            })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanOverlay(state: FilterFaceUiState) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "faceHud")
    val scan by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(1900),
            androidx.compose.animation.core.RepeatMode.Reverse
        ), label = "scanLine"
    )
    val pulse by transition.animateFloat(
        initialValue = .55f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(900),
            androidx.compose.animation.core.RepeatMode.Reverse
        ), label = "landmarkPulse"
    )
    val frame = state.tracking
    val accent = if (state.phase == ScanPhase.PROPORTIONS) Color(0xFF79D6D2) else Gold
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        val left = size.width * .13f; val right = size.width * .87f
        val top = size.height * .12f; val bottom = size.height * .88f
        val corner = 30.dp.toPx(); val stroke = 2.dp.toPx()
        fun cornerMark(x: Float, y: Float, xDirection: Float, yDirection: Float) {
            val origin = androidx.compose.ui.geometry.Offset(x, y)
            drawLine(accent.copy(alpha = .85f), origin,
                androidx.compose.ui.geometry.Offset(x + corner * xDirection, y), stroke)
            drawLine(accent.copy(alpha = .85f), origin,
                androidx.compose.ui.geometry.Offset(x, y + corner * yDirection), stroke)
        }
        cornerMark(left, top, 1f, 1f)
        cornerMark(right, top, -1f, 1f)
        cornerMark(left, bottom, 1f, -1f)
        cornerMark(right, bottom, -1f, -1f)
        drawLine(accent.copy(alpha = .16f),
            androidx.compose.ui.geometry.Offset(left + 8.dp.toPx(), top + (bottom - top) * scan),
            androidx.compose.ui.geometry.Offset(right - 8.dp.toPx(), top + (bottom - top) * scan), 1.dp.toPx())
        if (frame != null) {
            fun point(index: Int): androidx.compose.ui.geometry.Offset? =
                frame.landmarks.getOrNull(index)?.let {
                    androidx.compose.ui.geometry.Offset((1f - it.x) * size.width, it.y * size.height)
                }
            HudLines.forEach { indices ->
                for (index in 0 until indices.lastIndex) {
                    val from = point(indices[index]); val to = point(indices[index + 1])
                    if (from != null && to != null) drawLine(accent.copy(alpha = .35f), from, to, .8.dp.toPx())
                }
            }
            HudDots.forEach { index ->
                point(index)?.let {
                    drawCircle(accent.copy(alpha = .18f * pulse), 5.dp.toPx(), it)
                    drawCircle(accent.copy(alpha = .9f), 1.7.dp.toPx(), it)
                }
            }
        }
    }
}

private fun scanPhaseLabel(phase: ScanPhase): String = when (phase) {
    ScanPhase.SEARCHING -> "DETECCIÓN"
    ScanPhase.POSITIONING -> "POSICIONAMIENTO"
    ScanPhase.STABILIZING -> "ESTABILIZACIÓN"
    ScanPhase.LANDMARKS -> "PUNTOS FACIALES"
    ScanPhase.PROPORTIONS -> "PROPORCIONES"
    ScanPhase.COMPLETED -> "COMPLETADO"
    ScanPhase.UNDETERMINED -> "SIN RESULTADO"
    ScanPhase.ERROR -> "ERROR"
}

@Composable
private fun FaceResultScene(
    state: FilterFaceUiState,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onSelectShape: (FaceMorphology?) -> Unit,
    onPhoto: (HaircutPhoto) -> Unit,
    onTryWithAi: (HaircutPhoto) -> Unit
) {
    val shape = state.effectiveMorphology(SystemClock.elapsedRealtime())
    val photos = remember(shape) { HaircutPhotoCatalog.forShape(shape) }
    var menu by remember { mutableStateOf(false) }
    var reveal by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { reveal = true }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp), modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onClose) { Text("Volver") }
                    Text("RESULTADO DEL ANÁLISIS", style = MaterialTheme.typography.labelMedium,
                        color = Gold)
                }
                androidx.compose.animation.AnimatedVisibility(visible = reveal,
                    enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(250)) +
                        androidx.compose.animation.scaleIn(initialScale = .97f,
                            animationSpec = androidx.compose.animation.core.tween(250))) {
                Surface(color = Panel, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(22.dp)) {
                        Text(if (shape == FaceMorphology.UNKNOWN) "Análisis sin resultado" else "✓ Análisis completado",
                            style = MaterialTheme.typography.labelMedium, color = Gold)
                        Spacer(Modifier.height(12.dp))
                        Text("FORMA DE ROSTRO", style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFBBC4C8))
                        Spacer(Modifier.height(6.dp))
                        Text(if (shape == FaceMorphology.UNKNOWN) "INDETERMINADA" else shape.label.uppercase(),
                            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = Gold)
                        Text(if (shape == FaceMorphology.UNKNOWN)
                            "No se pudo determinar la forma del rostro. Intenta nuevamente."
                            else if (state.manualMorphology != null) "Forma seleccionada por ti."
                            else LiveMorphologyEstimator.suggestion(shape).subtitle,
                            Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
                        if (shape != FaceMorphology.UNKNOWN && state.manualMorphology == null) {
                            val detail = buildString {
                                append("Estimación geométrica · ")
                                append(if (state.confidence >= .55f) "coincidencia clara" else "coincidencia moderada")
                            }
                            Text(detail,
                                Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFBBC4C8))
                        }
                    }
                }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onRetry) { Text("Escanear nuevamente") }
                    Box {
                        TextButton(onClick = { menu = true }) { Text("Corregir forma") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            FaceMorphology.entries.filter { it != FaceMorphology.UNKNOWN }.forEach { value ->
                                DropdownMenuItem(text = { Text(value.label) },
                                    onClick = { onSelectShape(value); menu = false })
                            }
                        }
                    }
                }
                if (shape != FaceMorphology.UNKNOWN) {
                    Text("Cortes recomendados para tu tipo de rostro",
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp))
                    Text(HaircutPhotoCatalog.reasonFor(shape), Modifier.padding(top = 5.dp),
                        style = MaterialTheme.typography.bodySmall, color = Color(0xFFBBC4C8))
                }
            }
        }
        items(photos, key = { it.photoId }) { photo ->
            Card(onClick = { onPhoto(photo) }, shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)) {
                Box {
                    CutPhoto(photo, Modifier.fillMaxWidth().aspectRatio(.94f), ContentScale.Crop)
                    Surface(
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = Background.copy(alpha = 0.85f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Gold, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("IA", color = Gold, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Column(Modifier.padding(12.dp)) {
                    Text(photo.title, style = MaterialTheme.typography.titleSmall, minLines = 2)
                    Text(photo.detail, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFBBC4C8), maxLines = 2)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { onTryWithAi(photo) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Gold, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Probar con IA", style = MaterialTheme.typography.labelSmall, color = Gold)
                    }
                }
            }
        }
        if (photos.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Adapta textura y largo con tu barbero. Toca una foto para verla completa o probarla con IA.",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFFBBC4C8))
        }
    }
}

@Composable
private fun CutPhotoDialog(
    photo: HaircutPhoto,
    shape: FaceMorphology,
    onClose: () -> Unit,
    onTryWithAi: (HaircutPhoto) -> Unit
) {
    val uriHandler = LocalUriHandler.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), color = Background,
            shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Referencia de corte", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onClose) { Text("Cerrar") }
                }
                CutPhoto(photo, Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(16.dp)), ContentScale.Fit)
                Text(photo.title, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineSmall, color = Gold)
                Text(photo.detail, Modifier.padding(top = 8.dp))
                Text(HaircutPhotoCatalog.reasonFor(shape), Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.bodyMedium)

                Button(
                    onClick = { onTryWithAi(photo) },
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF251C10))
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF251C10))
                    Spacer(Modifier.width(8.dp))
                    Text("✨ Probar este corte con IA", fontWeight = FontWeight.Bold)
                }

                photo.credit?.let { credit ->
                    TextButton(onClick = { runCatching { uriHandler.openUri(photo.sourceUrl) } }) {
                        Text("Foto de referencia: " + credit, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun CutPhoto(photo: HaircutPhoto, modifier: Modifier, scale: ContentScale) {
    SubcomposeAsyncImage(model = photo.assetPath, contentDescription = photo.title,
        modifier = modifier, contentScale = scale,
        loading = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), color = Gold) } },
        error = { Box(Modifier.fillMaxSize().background(Panel), contentAlignment = Alignment.Center) { Text("Foto no disponible", Modifier.padding(12.dp)) } })
}

@Composable
private fun AiTryOnLoadingDialog(title: String, subtitle: String) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Panel,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(color = Gold, strokeWidth = 3.dp, modifier = Modifier.size(52.dp))
                Spacer(Modifier.height(18.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Gold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFBBC4C8),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun AiTryOnSuccessDialog(
    state: AiTryOnState.Success,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp),
            color = Background,
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Gold)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Resultado con IA (FLUX)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Gold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismiss) { Text("Cerrar") }
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    text = state.corte.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Inpainting completado manteniendo idénticas tus facciones faciales.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFBBC4C8)
                )

                Spacer(Modifier.height(12.dp))

                var tabIndex by remember { mutableIntStateOf(0) }
                TabRow(
                    selectedTabIndex = tabIndex,
                    containerColor = Panel,
                    contentColor = Gold,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp))
                ) {
                    Tab(
                        selected = tabIndex == 0,
                        onClick = { tabIndex = 0 },
                        text = { Text("Nuevo Estilo (IA)") }
                    )
                    Tab(
                        selected = tabIndex == 1,
                        onClick = { tabIndex = 1 },
                        text = { Text("Original") }
                    )
                    Tab(
                        selected = tabIndex == 2,
                        onClick = { tabIndex = 2 },
                        text = { Text("Comparar") }
                    )
                }

                Spacer(Modifier.height(12.dp))

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (tabIndex) {
                        0 -> {
                            SubcomposeAsyncImage(
                                model = CloudinaryUrlHelper.optimize(state.resultadoUrl),
                                contentDescription = "Resultado IA",
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)),
                                contentScale = ContentScale.Fit,
                                loading = {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(color = Gold)
                                    }
                                },
                                error = {
                                    Box(Modifier.fillMaxSize().background(Panel), contentAlignment = Alignment.Center) {
                                        Text("No se pudo cargar la imagen generada", color = Color.Red)
                                    }
                                }
                            )
                        }
                        1 -> {
                            if (state.originalBitmap != null) {
                                Image(
                                    bitmap = state.originalBitmap.asImageBitmap(),
                                    contentDescription = "Foto Original",
                                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            } else if (!state.originalUrl.isNullOrBlank()) {
                                SubcomposeAsyncImage(
                                    model = CloudinaryUrlHelper.optimize(state.originalUrl),
                                    contentDescription = "Foto Original",
                                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                        2 -> {
                            Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("Original", style = MaterialTheme.typography.labelSmall, color = Color(0xFFBBC4C8), modifier = Modifier.padding(bottom = 4.dp))
                                    if (state.originalBitmap != null) {
                                        Image(
                                            bitmap = state.originalBitmap.asImageBitmap(),
                                            contentDescription = "Foto Original",
                                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        SubcomposeAsyncImage(
                                            model = CloudinaryUrlHelper.optimize(state.originalUrl),
                                            contentDescription = "Foto Original",
                                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("Con IA", style = MaterialTheme.typography.labelSmall, color = Gold, modifier = Modifier.padding(bottom = 4.dp))
                                    SubcomposeAsyncImage(
                                        model = CloudinaryUrlHelper.optimize(state.resultadoUrl),
                                        contentDescription = "Resultado IA",
                                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                                        contentScale = ContentScale.Crop,
                                        loading = {
                                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                CircularProgressIndicator(color = Gold, modifier = Modifier.size(24.dp))
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF251C10))
                ) {
                    Text("Listo", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
