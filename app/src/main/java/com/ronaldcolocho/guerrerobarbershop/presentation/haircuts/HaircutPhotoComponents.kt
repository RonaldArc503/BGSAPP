package com.ronaldcolocho.guerrerobarbershop.presentation.haircuts

import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import com.ronaldcolocho.guerrerobarbershop.domain.model.Haircut
import com.ronaldcolocho.guerrerobarbershop.domain.model.WeeklyHaircutCollage
import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.CloudinaryUrlHelper
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberDialogLayout
import kotlinx.coroutines.launch

@Composable
internal fun HaircutCollageMosaic(
    haircuts: List<Haircut>,
    onOpen: (Haircut) -> Unit,
    onSelect: ((Haircut) -> Unit)? = null,
    modifier: Modifier = Modifier,
    selectedId: String? = null,
    onOpenLabel: String = "Ver foto completa"
) {
    val gap = 4.dp
    val cell: @Composable (Int, Modifier) -> Unit = { index, cellModifier ->
        val photo = haircuts[index]
        HaircutTile(
            haircut = photo,
            index = index,
            dimmed = selectedId != null && selectedId != photo.id,
            onOpen = { onOpen(photo) },
            onOpenLabel = onOpenLabel,
            onSelect = onSelect?.let { select -> { select(photo) } },
            modifier = cellModifier
        )
    }

    when (haircuts.size) {
        0 -> Unit
        1 -> cell(0, modifier)
        2, 3 -> Row(modifier, horizontalArrangement = Arrangement.spacedBy(gap)) {
            cell(0, Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                cell(1, Modifier.fillMaxWidth().weight(1f))
                if (haircuts.size == 3) cell(2, Modifier.fillMaxWidth().weight(1f))
            }
        }
        else -> Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
            haircuts.indices.chunked(2).forEach { indices ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    indices.forEach { index -> cell(index, Modifier.weight(1f).fillMaxHeight()) }
                    if (indices.size == 1) Box(Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HaircutTile(
    haircut: Haircut,
    index: Int,
    dimmed: Boolean,
    onOpen: () -> Unit,
    onOpenLabel: String,
    onSelect: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier.background(MaterialTheme.colorScheme.surface)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = onOpenLabel,
                onLongClickLabel = onSelect?.let { "Publicar o eliminar foto" },
                onClick = onOpen,
                onLongClick = onSelect
            )
    ) {
        HaircutPhoto(
            haircut = haircut,
            contentDescription = "Foto ${index + 1}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (dimmed) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.56f)))
    }
}

@Composable
internal fun WeeklyHaircutsSheet(
    collage: WeeklyHaircutCollage,
    selectedId: String?,
    publishedHaircutIds: Set<String>,
    pendingHaircutIds: Set<String>,
    onSelect: (String?) -> Unit,
    onSetPublished: (Haircut, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onPhotoClick: (Haircut) -> Unit,
    onDeletePhoto: (Haircut) -> Unit,
    snackbarHostState: SnackbarHostState
) {
    val colors = MaterialTheme.colorScheme
    val hostWindow = LocalContext.current.getSystemService(WindowManager::class.java)
    val selectedIndex = collage.haircuts.indexOfFirst { it.id == selectedId }
    val selected = collage.haircuts.getOrNull(selectedIndex)
    var deletingId by remember(collage.weekKey) { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false)
    ) {
        BarberDialogLayout(hostWindow, colors.background.copy(alpha = 0.75f)) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                Box(Modifier.matchParentSize().clickable(onClickLabel = "Cerrar semana", onClick = onDismiss))
                Surface(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = maxHeight * 0.94f),
                    color = colors.surface,
                    shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                    border = BorderStroke(1.dp, colors.outline)
                ) {
                    Column {
                        WeekSheetHandle(onDismiss)
                        Column(
                            Modifier.verticalScroll(rememberScrollState())
                                .padding(start = 24.dp, end = 24.dp, bottom = 32.dp)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 72.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selected == null) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(collage.formattedRange, style = MaterialTheme.typography.headlineSmall)
                                        Text(
                                            HaircutDateFormatter.photoCount(collage.haircuts.size),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = onDismiss) {
                                        Icon(Icons.Default.Close, contentDescription = "Cerrar semana")
                                    }
                                } else {
                                    IconButton(onClick = { onSelect(null) }, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = "Salir de selección")
                                    }
                                    Text(
                                        "Foto ${selectedIndex + 1}",
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    val published = selected.id in publishedHaircutIds
                                    val pending = selected.id in pendingHaircutIds
                                    WeekPhotoAction(
                                        if (published) "Retirar" else "Publicar",
                                        Icons.Outlined.Public,
                                        if (published) "Retirar de El Muro" else "Publicar en El Muro",
                                        colors.primary,
                                        !pending
                                    ) { onSetPublished(selected, !published) }
                                    WeekPhotoAction(
                                        "Eliminar", Icons.Outlined.DeleteOutline, "Eliminar foto", colors.error, !pending
                                    ) { deletingId = selected.id }
                                }
                            }
                            HaircutCollageMosaic(
                                haircuts = collage.haircuts,
                                selectedId = selected?.id,
                                onOpen = { photo ->
                                    if (selected == null || selected.id == photo.id) onPhotoClick(photo)
                                    else onSelect(photo.id)
                                },
                                onSelect = { onSelect(it.id) },
                                modifier = Modifier.padding(top = 18.dp).fillMaxWidth().aspectRatio(0.78f)
                            )
                            HaircutDateFormatter.captureDates(collage.haircuts)?.let { dates ->
                                Text(
                                    dates, Modifier.padding(top = 16.dp),
                                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
                                )
                            }
                            Text(
                                "Mantén presionada una foto para publicarla o eliminarla.",
                                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 44.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
            }
        }
    }

    collage.haircuts.firstOrNull { it.id == deletingId }?.let { photo ->
        ConfirmDeleteHaircutDialog(
            onConfirm = {
                deletingId = null
                onDeletePhoto(photo)
            },
            onDismiss = { deletingId = null }
        )
    }
}

@Composable
private fun WeekSheetHandle(onDismiss: () -> Unit) {
    val threshold = with(LocalDensity.current) { 56.dp.toPx() }
    var dragged by remember { mutableFloatStateOf(0f) }
    val track = rememberDraggableState { delta -> dragged = (dragged + delta).coerceAtLeast(0f) }
    Box(
        Modifier.fillMaxWidth().height(32.dp).draggable(
            state = track,
            orientation = Orientation.Vertical,
            onDragStarted = { dragged = 0f },
            onDragStopped = { if (dragged >= threshold) onDismiss() }
        ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.width(36.dp).height(3.dp)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f))
        )
    }
}

@Composable
private fun WeekPhotoAction(
    label: String,
    icon: ImageVector,
    action: String,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val tint = if (enabled) color else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier.clickable(enabled = enabled, role = Role.Button, onClickLabel = action, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 3.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(21.dp), tint = tint)
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HaircutImageViewer(
    initialPhotoId: String,
    photos: List<Haircut>,
    onDismiss: () -> Unit,
    onPhotoSettled: ((String) -> Unit)? = null,
    onManage: ((Haircut) -> Unit)? = null,
    onDelete: ((Haircut) -> Unit)? = null
) {
    if (photos.isEmpty()) return
    val initialPage = photos.indexOfFirst { it.id == initialPhotoId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = initialPage) { photos.size }
    val thumbnails = rememberLazyListState(initialFirstVisibleItemIndex = (initialPage - 2).coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val hostWindow = LocalContext.current.getSystemService(WindowManager::class.java)
    val activePage = pager.currentPage.coerceAtMost(photos.lastIndex)
    var photoZoomed by remember(photos[activePage].id) { mutableStateOf(false) }
    val settledId = photos.getOrNull(pager.settledPage)?.id

    LaunchedEffect(settledId) { settledId?.let { onPhotoSettled?.invoke(it) } }
    LaunchedEffect(activePage) {
        val layout = thumbnails.layoutInfo
        val alreadyVisible = layout.visibleItemsInfo.any { item ->
            item.index == activePage && item.offset >= layout.viewportStartOffset &&
                item.offset + item.size <= layout.viewportEndOffset
        }
        if (!alreadyVisible) thumbnails.animateScrollToItem((activePage - 2).coerceAtLeast(0))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BarberDialogLayout(hostWindow, colors.background) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(Icons.Default.Close, contentDescription = "Cerrar foto")
                }
                Text(
                    "${activePage + 1} / ${photos.size}",
                    modifier = Modifier.align(Alignment.Center).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant
                )
                if (onDelete != null) {
                    IconButton(
                        onClick = { onDelete(photos[activePage]) },
                        modifier = Modifier.align(Alignment.CenterEnd)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Eliminar foto", tint = colors.error)
                    }
                }
            }

            HorizontalPager(
                state = pager,
                key = { photos[it].id },
                userScrollEnabled = photos.size > 1 && !photoZoomed,
                modifier = Modifier.weight(1f).fillMaxWidth().background(colors.surface)
            ) { index ->
                val photo = photos[index]
                val pageModifier = Modifier.fillMaxSize()
                Column(if (onManage == null) pageModifier else pageModifier.combinedClickable(
                    onClick = {},
                    onLongClick = { onManage(photo) },
                    onLongClickLabel = "Publicar o eliminar foto"
                )) {
                    ZoomableHaircutPhoto(
                        photo = photo,
                        contentDescription = "Foto ${index + 1} del corte",
                        active = index == activePage,
                        onZoomChanged = { photoZoomed = it },
                        modifier = Modifier.fillMaxWidth().weight(1f)
                    )
                    val date = HaircutDateFormatter.format(photo.createdAt)
                    if (date.isNotBlank()) {
                        Text(
                            date, Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
                        )
                    }
                }
            }

            LazyRow(
                state = thumbnails,
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().selectableGroup()
            ) {
                itemsIndexed(photos, key = { _, photo -> photo.id }) { index, photo ->
                    val selected = index == activePage
                    Box(
                        Modifier.size(52.dp).background(colors.surface).selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { scope.launch { pager.scrollToPage(index) } }
                        )
                    ) {
                        HaircutPhoto(photo, "Miniatura ${index + 1}", ContentScale.Crop, Modifier.fillMaxSize())
                        if (selected) Box(Modifier.matchParentSize().border(1.dp, colors.primary))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ZoomableHaircutPhoto(
    photo: Haircut,
    contentDescription: String,
    active: Boolean,
    onZoomChanged: (Boolean) -> Unit,
    modifier: Modifier
) {
    var scale by remember(photo.id, active) { mutableFloatStateOf(1f) }
    var offset by remember(photo.id, active) { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var imageSize by remember(photo.imageUrl) { mutableStateOf(IntSize.Zero) }

    val transform = rememberTransformableState { zoomChange, panChange, _ ->
        val newScale = (scale * zoomChange).coerceIn(1f, 5f)
        val source = imageSize.takeIf { it != IntSize.Zero } ?: viewport
        val fit = if (source == IntSize.Zero) 0f else
            minOf(viewport.width.toFloat() / source.width, viewport.height.toFloat() / source.height)
        val maxX = ((source.width * fit * newScale - viewport.width) / 2f).coerceAtLeast(0f)
        val maxY = ((source.height * fit * newScale - viewport.height) / 2f).coerceAtLeast(0f)
        val translated = offset * (newScale / scale) + panChange
        offset = Offset(translated.x.coerceIn(-maxX, maxX), translated.y.coerceIn(-maxY, maxY))

        val zoomWasActive = scale > 1f
        scale = newScale
        if (zoomWasActive != (scale > 1f)) onZoomChanged(scale > 1f)
    }

    LaunchedEffect(transform.isTransformInProgress) {
        if (active && !transform.isTransformInProgress && scale > 1f && scale <= 1.02f) {
            scale = 1f
            offset = Offset.Zero
            onZoomChanged(false)
        }
    }

    Box(
        modifier.clipToBounds()
            .onSizeChanged { viewport = it }
            .transformable(transform, canPan = { scale > 1f }, enabled = active)
    ) {
        HaircutPhoto(
            photo, contentDescription, ContentScale.Fit,
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
            fullSize = true,
            onSuccess = { state ->
                val drawable = state.result.drawable
                if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                    imageSize = IntSize(drawable.intrinsicWidth, drawable.intrinsicHeight)
                }
            }
        )
    }
}

@Composable
private fun HaircutPhoto(
    haircut: Haircut,
    contentDescription: String,
    contentScale: ContentScale,
    modifier: Modifier,
    fullSize: Boolean = false,
    onSuccess: ((AsyncImagePainter.State.Success) -> Unit)? = null
) {
    val context = LocalContext.current
    val request = remember(context, haircut.imageUrl, fullSize) {
        val maxWidth = if (fullSize) CloudinaryUrlHelper.HIGH_RES_MAX_WIDTH else CloudinaryUrlHelper.THUMBNAIL_MAX_WIDTH
        ImageRequest.Builder(context)
            .data(CloudinaryUrlHelper.optimize(haircut.imageUrl, maxWidth = maxWidth))
            .crossfade(120)
            .build()
    }
    AsyncImage(request, contentDescription, modifier = modifier, contentScale = contentScale, onSuccess = onSuccess)
}

@Composable
internal fun ConfirmDeleteHaircutDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    message: String = "Se quitará de Mis cortes y de El Muro si estaba publicada."
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("¿Eliminar esta foto?") },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
