package com.ronaldcolocho.guerrerobarbershop.presentation.haircuts

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ronaldcolocho.guerrerobarbershop.domain.model.Haircut
import com.ronaldcolocho.guerrerobarbershop.domain.model.WeeklyHaircutCollage
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberBackButton
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberScreenTitle

@Composable
fun MyHaircutsScreen(
    onBack: () -> Unit,
    viewModel: MyHaircutsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var cameraOpen by remember { mutableStateOf(false) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionDenied = !granted
        cameraOpen = granted
    }
    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let {
            snackbar.showSnackbar(it)
            viewModel.clearError(it)
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.feedback.collect { snackbar.showSnackbar(it) }
    }

    if (cameraOpen) {
        HaircutCamera(
            onClose = { cameraOpen = false },
            onCapture = { jpeg ->
                viewModel.onPhotoCaptured(jpeg)
                cameraOpen = false
            }
        )
    } else {
        HaircutsContent(
            state = state,
            onBack = onBack,
            onOpenCamera = {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted) {
                    permissionDenied = false
                    cameraOpen = true
                } else permissionLauncher.launch(Manifest.permission.CAMERA)
            },
            permissionDenied = permissionDenied,
            snackbar = snackbar,
            onLoadMore = viewModel::loadMore,
            onRetry = viewModel::refresh,
            onRetryPhoto = viewModel::retryPhoto,
            onSetPublished = viewModel::setPublished,
            onDelete = viewModel::delete
        )
    }
}

@Composable
internal fun HaircutsContent(
    state: MyHaircutsUiState,
    onBack: () -> Unit,
    onOpenCamera: () -> Unit,
    permissionDenied: Boolean,
    snackbar: SnackbarHostState,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onRetryPhoto: () -> Unit,
    onSetPublished: (Haircut, Boolean) -> Unit,
    onDelete: (Haircut) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var weekKey by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var viewingId by rememberSaveable { mutableStateOf<String?>(null) }
    val week = state.weeklyCollages.firstOrNull { it.weekKey == weekKey }
    val openPhotoId = viewingId
    LaunchedEffect(state.isLoading, week?.weekKey, weekKey) {
        if (!state.isLoading && weekKey != null && week == null) {
            weekKey = null
            selectedId = null
            viewingId = null
        }
    }
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            Column(Modifier.fillMaxSize()) {
                BarberBackButton(onBack)
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp)
                ) {
                    item {
                        BarberScreenTitle("Mis cortes")
                        Text(
                            "Guarda hasta ${state.maxPhotosPerWeek} fotos de tu corte cada semana.",
                            modifier = Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    if (state.isLoading && state.weeklyCollages.isEmpty()) {
                        item {
                            Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (state.weeklyCollages.isEmpty()) {
                        item {
                            Text(
                                "Aún no has registrado cortes.",
                                modifier = Modifier.padding(top = 36.dp),
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                    items(state.weeklyCollages, key = { it.weekKey }) { collage ->
                        HaircutWeekPreview(
                            collage = collage,
                            onOpenWeek = {
                                weekKey = collage.weekKey
                                selectedId = null
                                viewingId = null
                            },
                            onSelectPhoto = { photo ->
                                weekKey = collage.weekKey
                                selectedId = photo.id
                                viewingId = null
                            }
                        )
                    }
                    val canRetryFeed = state.errorMessage != null && state.saveState != HaircutSaveState.RETRY
                    if (state.hasMore || canRetryFeed) {
                        item {
                            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.Center) {
                                if (state.hasMore) TextButton(onClick = onLoadMore, enabled = !state.isLoading) { Text("Cargar más") }
                                if (canRetryFeed) TextButton(onClick = onRetry) { Text("Reintentar") }
                            }
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 24.dp)) {
                    if (state.isWeeklyLimitReached || permissionDenied) {
                        Text(
                            when {
                                state.currentWeekPhotosCount > state.maxPhotosPerWeek ->
                                    "Deja menos de ${state.maxPhotosPerWeek} fotos esta semana para agregar otra."
                                state.isWeeklyLimitReached -> "Semana completa. Elimina una foto para liberar espacio."
                                else -> "Necesitamos permiso de cámara para tomar la foto."
                            },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            color = if (state.isWeeklyLimitReached) colors.onSurfaceVariant else colors.error,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    val enabled = !state.isWeeklyLimitReached && !state.isUploading && !state.isLoading
                    if (state.saveState == HaircutSaveState.RETRY && !state.isLoading) {
                        TextButton(onClick = onRetryPhoto, modifier = Modifier.fillMaxWidth()) {
                            Text("Reintentar guardar la foto")
                        }
                    }
                    if (state.isUploading) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 8.dp))
                    }
                    Button(
                        onClick = onOpenCamera,
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RectangleShape,
                        border = if (enabled) null else BorderStroke(1.dp, colors.outline),
                        colors = ButtonDefaults.buttonColors(
                            disabledContainerColor = colors.surface,
                            disabledContentColor = colors.onSurfaceVariant
                        )
                    ) {
                        Text(state.saveState.progressLabel ?: "Tomar foto del corte")
                    }
                }
            }
            if (week == null) {
                val snackbarBottom = if (state.saveState == HaircutSaveState.RETRY) 128.dp else 72.dp
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = snackbarBottom))
            }
        }
    }

    if (week != null && openPhotoId != null) {
        HaircutImageViewer(
            initialPhotoId = openPhotoId,
            photos = week.haircuts,
            onPhotoSettled = { viewingId = it },
            onManage = { photo ->
                selectedId = photo.id
                viewingId = null
            },
            onDismiss = { viewingId = null }
        )
    } else if (week != null) {
        WeeklyHaircutsSheet(
            collage = week,
            selectedId = selectedId,
            publishedHaircutIds = state.publishedHaircutIds,
            pendingHaircutIds = state.pendingHaircutIds,
            onSelect = { selectedId = it },
            onSetPublished = onSetPublished,
            onDismiss = {
                weekKey = null
                selectedId = null
                viewingId = null
            },
            onPhotoClick = { viewingId = it.id },
            onDeletePhoto = onDelete,
            snackbarHostState = snackbar
        )
    }
}

@Composable
private fun HaircutWeekPreview(
    collage: WeeklyHaircutCollage,
    onOpenWeek: () -> Unit,
    onSelectPhoto: (Haircut) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 30.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = "Abrir fotos de la semana", onClick = onOpenWeek),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                HaircutDateFormatter.weekTitle(collage.startOfWeek),
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                HaircutDateFormatter.photoCount(collage.haircuts.size, includePhotos = false),
                style = MaterialTheme.typography.bodySmall,
                color = colors.primary
            )
        }
        HaircutCollageMosaic(
            haircuts = collage.haircuts,
            onOpen = { onOpenWeek() },
            onOpenLabel = "Abrir fotos de la semana",
            onSelect = onSelectPhoto,
            modifier = Modifier.padding(top = 8.dp).fillMaxWidth().aspectRatio(1.14f)
        )
        Text(
            "Toca el collage para ver las fotos de la semana.",
            modifier = Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
    }
}

@Composable
private fun HaircutCamera(
    onClose: () -> Unit,
    onCapture: (ByteArray) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var capturing by remember { mutableStateOf(false) }
    val previewView = remember { PreviewView(context) }
    val session = remember {
        HaircutCameraSession(context.applicationContext, previewView, lifecycleOwner) { message ->
            errorMessage = message
            capturing = false
        }
    }

    DisposableEffect(Unit) {
        previewView.post { session.start() }
        onDispose { session.close() }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .background(Color.Black.copy(alpha = 0.48f), CircleShape)
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cerrar cámara", tint = Color.White)
        }

        IconButton(
            onClick = { session.switchCamera() },
            enabled = !capturing,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .background(Color.Black.copy(alpha = 0.48f), CircleShape)
        ) {
            Icon(Icons.Default.Cameraswitch, contentDescription = "Cambiar cámara", tint = Color.White)
        }

        IconButton(
            onClick = {
                if (!capturing) {
                    capturing = true
                    errorMessage = null
                    session.capture(onCapture)
                }
            },
            enabled = !capturing,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 40.dp)
                .size(76.dp)
                .background(Color.White, CircleShape)
        ) {
            if (capturing) {
                CircularProgressIndicator(Modifier.size(34.dp), color = Color.Black)
            } else {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = "Tomar foto",
                    tint = Color.Black,
                    modifier = Modifier.size(34.dp)
                )
            }
        }

        errorMessage?.let { message ->
            Text(
                text = message,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    .padding(16.dp)
            )
        }
    }
}
