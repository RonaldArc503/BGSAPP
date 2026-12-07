package com.ronaldcolocho.guerrerobarbershop.presentation.faceanalysis

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.view.doOnLayout
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ronaldcolocho.guerrerobarbershop.domain.face.*
import kotlinx.coroutines.delay

private fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

@Composable
fun FaceAnalysisScreen(
    onBack: () -> Unit,
    onViewServices: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FaceAnalysisViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var asked by rememberSaveable { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var attempt by remember { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        asked = true
    }

    LaunchedEffect(state.feedbackMessage) {
        state.feedbackMessage?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeFeedbackMessage()
        }
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                resumed = true
            } else if (event == Lifecycle.Event.ON_PAUSE) {
                resumed = false
                viewModel.reset()
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); viewModel.reset() }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, modifier = modifier.fillMaxSize()) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Surface {
                Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
                    Text("Análisis facial", style = MaterialTheme.typography.titleLarge)
                }
            }
            if (!granted) {
                PermissionContent(asked = asked, context = context) {
                    asked = true
                    permission.launch(Manifest.permission.CAMERA)
                }
            } else {
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(28.dp))) {
                    val configuration = LocalConfiguration.current
                    if (resumed && state.status !in setOf(FaceStatus.ANALYZING, FaceStatus.CAPTURED)) {
                        key(attempt, configuration.screenWidthDp, configuration.screenHeightDp) {
                            CameraSurface(onState = viewModel::update)
                        }
                    }
                    FaceOverlay(state)
                    if (state.status == FaceStatus.CAPTURED) {
                        ResultContent(
                            state = state,
                            viewModel = viewModel,
                            onRetry = { viewModel.reset(); attempt++ },
                            onViewServices = { id -> viewModel.servicesOpened(id); onViewServices() }
                        )
                    }
                }
                if (state.status != FaceStatus.CAPTURED) {
                    GuidanceFooter(state = state, onRetry = { viewModel.reset(); attempt++ })
                }
            }
        }
    }
}

@Composable
private fun PermissionContent(asked: Boolean, context: Context, requestPermission: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Necesitamos acceso a la cámara para analizar las proporciones de tu rostro.", textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        val permanent = asked && context.activity()?.let {
            !ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.CAMERA)
        } == true
        Button(onClick = {
            if (permanent) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
            else requestPermission()
        }) { Text(if (permanent) "Abrir ajustes" else "Permitir cámara") }
    }
}

@Composable
private fun ResultContent(
    state: FaceUiState,
    viewModel: FaceAnalysisViewModel,
    onRetry: () -> Unit,
    onViewServices: (String) -> Unit
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.CheckCircle, null, Modifier.size(46.dp), tint = MaterialTheme.colorScheme.primary)
            Text("Análisis completado", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            FaceResultSummary(state)
            Spacer(Modifier.height(12.dp))
            Text("¿No coincide? Puedes corregirlo. La cámara solo entrega una estimación geométrica.",
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            ShapeSelector(state.selectedShape, viewModel::selectShape)

            OutlinedButton(onClick = viewModel::toggleStyleProfile, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Tune, null)
                Spacer(Modifier.width(8.dp))
                Text(if (state.showStyleProfile) "Ocultar preferencias" else "Personalizar según mi cabello y estilo")
            }
            if (state.showStyleProfile) {
                StyleProfileEditor(state, viewModel)
            }

            Spacer(Modifier.height(20.dp))
            Text("Estilos recomendados para tu tipo de rostro", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("El orden combina proporciones, preferencias declaradas y mantenimiento.",
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            state.recommendations.forEach { recommendation ->
                RecommendationCard(
                    recommendation = recommendation,
                    selected = state.selectedHaircutId == recommendation.id,
                    onSelect = { viewModel.selectRecommendation(recommendation.id) },
                    onLike = { viewModel.likeRecommendation(recommendation.id) },
                    onDislike = { viewModel.dislikeRecommendation(recommendation.id, it) },
                    onCustomerResult = { rating, repeat -> viewModel.submitCustomerResult(recommendation.id, rating, repeat) },
                    onBarberFeedback = { event, adjustments -> viewModel.submitBarberFeedback(recommendation.id, event, adjustments) },
                    onViewServices = { onViewServices(recommendation.id) }
                )
            }
            Spacer(Modifier.height(18.dp))
            MetricsSummary(state.metrics)
            Spacer(Modifier.height(18.dp))
            Button(onClick = onRetry) { Text("Repetir análisis") }
            Text("Procesamiento facial local · Sin guardar fotos, landmarks ni medidas",
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp, bottom = 16.dp))
        }
    }
}

@Composable
private fun FaceResultSummary(state: FaceUiState) {
    val result = state.result
    val selected = state.selectedShape ?: result?.shape ?: FaceShape.UNDETERMINED
    val clarity = when {
        selected == FaceShape.UNDETERMINED -> "Sin forma predominante clara"
        result?.secondaryShape != null -> "Resultado mixto"
        (result?.confidence ?: 0f) >= .55f -> "Coincidencia geométrica clara"
        else -> "Coincidencia geométrica moderada"
    }
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Forma aproximada", style = MaterialTheme.typography.labelLarge)
            Text(selected.label, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text(clarity, style = MaterialTheme.typography.bodySmall)
            result?.secondaryShape?.takeIf { selected == result.shape }?.let {
                Text("También presenta rasgos ${it.label.lowercase()}s", style = MaterialTheme.typography.bodyMedium)
            }
            result?.measurements?.let { measurements ->
                val mapping = when {
                    measurements.asymmetryScore <= .06f -> "Mapeo bilateral estable"
                    measurements.asymmetryScore <= .12f -> "Mapeo bilateral aceptable"
                    else -> "Variación bilateral visible; conviene repetir de frente"
                }
                Text(mapping, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun ShapeSelector(selected: FaceShape?, onSelect: (FaceShape) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FaceShape.entries.forEach { shape ->
            FilterChip(selected = selected == shape, onClick = { onSelect(shape) }, label = { Text(shape.label) })
        }
    }
}

@Composable
private fun StyleProfileEditor(state: FaceUiState, viewModel: FaceAnalysisViewModel) {
    Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Tu perfil de estilo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Estos datos los declaras tú; la cámara no infiere cabello, barba, edad ni género.", style = MaterialTheme.typography.bodySmall)
            ChoiceRow("Textura", HairTexture.entries, state.styleProfile.texture, { it.label }, viewModel::setTexture)
            ChoiceRow("Densidad", HairDensity.entries, state.styleProfile.density, { it.label }, viewModel::setDensity)
            ChoiceRow("Largo actual", HairLength.entries, state.styleProfile.currentLength, { it.label }, viewModel::setCurrentLength)
            ChoiceRow("Largo deseado", HairLength.entries, state.styleProfile.desiredLength, { it.label }, viewModel::setDesiredLength)
            ChoiceRow("Mantenimiento", MaintenanceLevel.entries, state.styleProfile.maintenance, { it.label }, viewModel::setMaintenance)
            MultiChoiceRow("Estilo", StylePreference.entries, state.styleProfile.preferences, { it.label }, viewModel::togglePreference)
            MultiChoiceRow("Evitar", StyleRestriction.entries, state.styleProfile.restrictions, { it.label }, viewModel::toggleRestriction)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Recordar preferencias")
                    Text("Se guardan únicamente en este dispositivo.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = state.saveStyleProfile, onCheckedChange = viewModel::setSaveStyleProfile)
            }
        }
    }
}

@Composable
private fun <T> ChoiceRow(title: String, values: List<T>, selected: T?, label: (T) -> String, onSelect: (T?) -> Unit) {
    Text(title, style = MaterialTheme.typography.labelLarge)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text("Sin indicar") })
        values.forEach { value -> FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(label(value)) }) }
    }
}

@Composable
private fun <T> MultiChoiceRow(title: String, values: List<T>, selected: Set<T>, label: (T) -> String, onToggle: (T) -> Unit) {
    Text(title, style = MaterialTheme.typography.labelLarge)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { value -> FilterChip(selected = value in selected, onClick = { onToggle(value) }, label = { Text(label(value)) }) }
    }
}

@Composable
private fun RecommendationCard(
    recommendation: HaircutRecommendation,
    selected: Boolean,
    onSelect: () -> Unit,
    onLike: () -> Unit,
    onDislike: (RecommendationIssue) -> Unit,
    onCustomerResult: (Int, Boolean) -> Unit,
    onBarberFeedback: (RecommendationEvent, Set<BarberAdjustment>) -> Unit,
    onViewServices: () -> Unit
) {
    var dislikeDialog by remember { mutableStateOf(false) }
    var ratingDialog by remember { mutableStateOf(false) }
    var barberDialog by remember { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth().padding(top = 12.dp).clickable(onClick = onSelect),
        colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(recommendation.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Mantenimiento ${recommendation.maintenance.label.lowercase()} · Largo mínimo ${recommendation.minimumLength.label.lowercase()}", style = MaterialTheme.typography.labelSmall)
                }
                if (selected) Icon(Icons.Default.Bookmark, "Seleccionado", tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(6.dp))
            Text(recommendation.description)
            Text(recommendation.reason, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            recommendation.warnings.forEach { Text("• $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onLike) { Icon(Icons.Default.ThumbUp, "Me gusta") }
                IconButton(onClick = { dislikeDialog = true }) { Icon(Icons.Default.ThumbDown, "No me gusta") }
            }
            Button(onClick = onViewServices, modifier = Modifier.fillMaxWidth()) { Text("Ver servicio / reservar") }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { ratingDialog = true }) { Text("Ya me hice este corte") }
                TextButton(onClick = { barberDialog = true }) { Text("Validación del barbero") }
            }
        }
    }
    if (dislikeDialog) IssueDialog(onDismiss = { dislikeDialog = false }) { onDislike(it); dislikeDialog = false }
    if (ratingDialog) RatingDialog(onDismiss = { ratingDialog = false }) { rating, repeat -> onCustomerResult(rating, repeat); ratingDialog = false }
    if (barberDialog) BarberFeedbackDialog(onDismiss = { barberDialog = false }) { event, adjustments -> onBarberFeedback(event, adjustments); barberDialog = false }
}

@Composable
private fun IssueDialog(onDismiss: () -> Unit, onIssue: (RecommendationIssue) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("¿Qué no te gustó?") },
        text = { Column { RecommendationIssue.entries.forEach { TextButton(onClick = { onIssue(it) }, modifier = Modifier.fillMaxWidth()) { Text(it.label) } } } },
        confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun RatingDialog(onDismiss: () -> Unit, onSubmit: (Int, Boolean) -> Unit) {
    var rating by remember { mutableIntStateOf(0) }
    var repeat by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("¿Cómo quedó el corte?") },
        text = {
            Column {
                Row { (1..5).forEach { star -> IconButton(onClick = { rating = star }) { Icon(Icons.Default.Star, "$star estrellas", tint = if (star <= rating) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline) } } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = repeat, onCheckedChange = { repeat = it })
                    Text("Lo volvería a elegir")
                }
            }
        },
        confirmButton = { Button(onClick = { onSubmit(rating, repeat) }, enabled = rating > 0) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun BarberFeedbackDialog(onDismiss: () -> Unit, onSubmit: (RecommendationEvent, Set<BarberAdjustment>) -> Unit) {
    var event by remember { mutableStateOf(RecommendationEvent.BARBER_USEFUL) }
    var adjustments by remember { mutableStateOf(emptySet<BarberAdjustment>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Validación profesional") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("¿La sugerencia fue útil?", fontWeight = FontWeight.Bold)
                listOf(
                    RecommendationEvent.BARBER_USEFUL to "Sí",
                    RecommendationEvent.BARBER_PARTIAL to "Parcialmente",
                    RecommendationEvent.BARBER_NOT_USEFUL to "No"
                ).forEach { (value, label) ->
                    FilterChip(selected = event == value, onClick = { event = value }, label = { Text(label) })
                }
                Text("Ajustes realizados", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                BarberAdjustment.entries.forEach { adjustment ->
                    FilterChip(
                        selected = adjustment in adjustments,
                        onClick = { adjustments = if (adjustment in adjustments) adjustments - adjustment else adjustments + adjustment },
                        label = { Text(adjustment.label) }
                    )
                }
            }
        },
        confirmButton = { Button(onClick = { onSubmit(event, adjustments) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun MetricsSummary(metrics: FaceRecommendationMetrics) {
    if (metrics.recommendationsSelected == 0 && metrics.positiveFeedback == 0 && metrics.barberValidations == 0) return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Aprendizaje local", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("${metrics.recommendationsSelected} estilos elegidos · ${metrics.positiveFeedback} valoraciones positivas · ${metrics.barberValidations} validaciones de barbero", style = MaterialTheme.typography.bodySmall)
            if (metrics.ratingCount > 0) Text("Satisfacción promedio: ${String.format(java.util.Locale.getDefault(), "%.1f", metrics.averageRating)}/5", style = MaterialTheme.typography.bodySmall)
            Text("Estas métricas son agregadas y permanecen en el dispositivo.", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun GuidanceFooter(state: FaceUiState, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedContent(targetState = state.error ?: state.status.message(), label = "face-instruction") { message ->
            Text(message, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(8.dp))
        if (state.status == FaceStatus.ERROR) Button(onClick = onRetry) { Text("Reintentar") }
        else Text("Mira de frente, con expresión neutra, buena luz y el rostro despejado.", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        Text("Procesamiento local · Sin guardar fotografías", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun CameraSurface(onState: (FaceUiState) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val preview = remember { PreviewView(context).apply {
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        scaleType = PreviewView.ScaleType.FILL_CENTER
    } }
    DisposableEffect(preview, owner) {
        var disposed = false
        var session: FaceCameraSession? = null
        preview.doOnLayout {
            if (!disposed) {
                session = FaceCameraSession(context, preview, owner, onState)
                session?.start()
            }
        }
        onDispose { disposed = true; session?.close() }
    }
    AndroidView(factory = { preview }, modifier = Modifier.fillMaxSize())
}

@Composable
private fun FaceOverlay(state: FaceUiState) {
    val transition = rememberInfiniteTransition(label = "scanner")
    val scan by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "scan")
    val pulse by transition.animateFloat(.65f, 1f, infiniteRepeatable(tween(1300), RepeatMode.Reverse), label = "pulse")
    val ready by animateFloatAsState(if (state.status == FaceStatus.READY) 1f else 0f, label = "ready")
    val progress by animateFloatAsState(state.progress, label = "stability")
    val color = MaterialTheme.colorScheme.primary
    val measurementColor = MaterialTheme.colorScheme.tertiary
    val shade = MaterialTheme.colorScheme.scrim
    Canvas(Modifier.fillMaxSize()) {
        val oval = Rect(size.width * .16f, size.height * .10f, size.width * .84f, size.height * .90f)
        val mask = Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addOval(oval) }
        drawPath(mask, shade.copy(alpha = .45f))
        drawOval(color.copy(alpha = pulse * (1 - ready) + ready), oval.topLeft, oval.size, style = Stroke(2.dp.toPx()))
        drawArc(color, -90f, 360 * progress, false, oval.topLeft, oval.size, style = Stroke(4.dp.toPx()))
        if (state.status !in setOf(FaceStatus.READY, FaceStatus.CAPTURED, FaceStatus.ERROR)) {
            val y = oval.top + oval.height * (.15f + scan * .7f)
            drawLine(color.copy(alpha = .25f), Offset(oval.left + oval.width * .22f, y), Offset(oval.right - oval.width * .22f, y), 1.dp.toPx())
        }
        state.face?.landmarks?.let { points ->
            fun mapped(index: Int): Offset? = points.getOrNull(index)?.let {
                val (x, y) = previewPoint(it)
                Offset(x * size.width, y * size.height)
            }
            fun polyline(indices: List<Int>, alpha: Float, strokeDp: Float) {
                indices.zipWithNext().forEach { (start, end) ->
                    val from = mapped(start)
                    val to = mapped(end)
                    if (from != null && to != null) drawLine(color.copy(alpha = alpha), from, to, strokeDp.dp.toPx())
                }
            }

            polyline(FaceMeshTopology.faceOval, .90f, 1.5f)
            polyline(FaceMeshTopology.symmetryAxis, .65f, 1f)
            polyline(FaceMeshTopology.rightEye, .45f, .8f)
            polyline(FaceMeshTopology.leftEye, .45f, .8f)
            polyline(FaceMeshTopology.nose, .45f, .8f)
            FaceMeshTopology.measurementPairs.forEach { (left, right) ->
                val from = mapped(left)
                val to = mapped(right)
                if (from != null && to != null) drawLine(measurementColor.copy(alpha = .55f), from, to, 1.dp.toPx())
            }
            val detailPoints = (
                FaceMeshTopology.faceOval + FaceMeshTopology.symmetryAxis +
                    FaceMeshTopology.rightEye + FaceMeshTopology.leftEye +
                    FaceMeshTopology.rightEyebrow + FaceMeshTopology.leftEyebrow + FaceMeshTopology.nose
                ).distinct()
            detailPoints.forEach { index -> mapped(index)?.let {
                drawCircle(color.copy(alpha = .75f), 1.4.dp.toPx(), it)
            } }
        }
    }
}

private fun FaceStatus.message(): String = when (this) {
    FaceStatus.INITIALIZING -> "Preparando cámara…"
    FaceStatus.NO_FACE -> "Coloca tu rostro dentro del marco"
    FaceStatus.MULTIPLE_FACES -> "Debe aparecer una sola persona"
    FaceStatus.TOO_FAR -> "Acércate un poco"
    FaceStatus.TOO_CLOSE -> "Aléjate un poco"
    FaceStatus.MOVE_LEFT -> "Muévete un poco a la izquierda"
    FaceStatus.MOVE_RIGHT -> "Muévete un poco a la derecha"
    FaceStatus.MOVE_UP -> "Sube un poco"
    FaceStatus.MOVE_DOWN -> "Baja un poco"
    FaceStatus.LOOK_STRAIGHT -> "Mira de frente"
    FaceStatus.RELAX_EXPRESSION -> "Relaja el rostro y mantén una expresión neutra"
    FaceStatus.HOLD_STILL -> "Mantente quieto"
    FaceStatus.READY -> "Perfecto"
    FaceStatus.CAPTURING -> "Capturando…"
    FaceStatus.ANALYZING -> "Analizando rostro…"
    FaceStatus.CAPTURED -> "Captura completada"
    FaceStatus.ERROR -> "No pudimos completar la captura"
}
