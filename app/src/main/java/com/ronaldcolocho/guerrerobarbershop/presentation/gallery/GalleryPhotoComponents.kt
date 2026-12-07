package com.ronaldcolocho.guerrerobarbershop.presentation.gallery

import android.content.Intent
import android.view.WindowManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ronaldcolocho.guerrerobarbershop.data.repository.galleryThumbnailRequest
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import com.ronaldcolocho.guerrerobarbershop.data.repository.galleryImageUrl
import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.CloudinaryUrlHelper
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberDialogLayout
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryPhotoCard(
    photo: GalleryPhoto,
    isFavorite: Boolean,
    onOpen: () -> Unit,
    onSetFavorite: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    showFavoriteBorder: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val request = remember(context, photo.imageUrl) { galleryThumbnailRequest(context, photo.imageUrl) }

    Box(
        modifier.fillMaxWidth().background(colors.surface)
            .combinedClickable(role = Role.Button, onClick = onOpen, onDoubleClick = { if (!isFavorite) onSetFavorite(true) })
    ) {
        AsyncImage(
            model = request,
            contentDescription = photo.title.ifBlank { "Foto de la galería" },
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (isFavorite && showFavoriteBorder) {
            Box(Modifier.matchParentSize().border(1.dp, colors.primary))
        }
        FavoritePhotoButton(
            isFavorite = isFavorite,
            onClick = { onSetFavorite(!isFavorite) },
            modifier = Modifier.align(Alignment.TopEnd),
            withBackdrop = true
        )
    }
}

@Composable
fun GalleryImageViewer(
    initialPhoto: GalleryPhoto,
    photos: List<GalleryPhoto>,
    isFavorite: (GalleryPhoto) -> Boolean,
    onSetFavorite: (GalleryPhoto, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val pages = remember(initialPhoto.favoriteKey) {
        if (photos.any { it.favoriteKey == initialPhoto.favoriteKey }) photos else listOf(initialPhoto)
    }
    val initialPage = remember(pages) { pages.indexOfFirst { it.favoriteKey == initialPhoto.favoriteKey } }
    val pager = rememberPagerState(initialPage = initialPage) { pages.size }
    val thumbnails = rememberLazyListState(initialFirstVisibleItemIndex = maxOf(0, initialPage - 2))
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val currentPhoto = pages[pager.currentPage]
    val favorite = isFavorite(currentPhoto)
    var zoomedKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pager.currentPage) {
        val page = pager.currentPage
        if (thumbnails.layoutInfo.visibleItemsInfo.none { it.index == page && it.offset >= 0 &&
                it.offset + it.size <= thumbnails.layoutInfo.viewportEndOffset }) {
            thumbnails.animateScrollToItem(maxOf(0, page - 2))
        }
    }

    val hostWindow = context.getSystemService(WindowManager::class.java)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BarberDialogLayout(hostWindow, colors.background) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterStart)) {
                    Icon(Icons.Default.Close, contentDescription = "Cerrar imagen")
                }
                Text(
                    "${pager.currentPage + 1} / ${pages.size}",
                    modifier = Modifier.align(Alignment.Center).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant
                )
                Row(Modifier.align(Alignment.CenterEnd)) {
                    FavoritePhotoButton(favorite, onClick = { onSetFavorite(currentPhoto, !favorite) })
                    IconButton(onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, currentPhoto.imageUrl)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, null))
                    }) {
                        Icon(Icons.Outlined.Share, contentDescription = "Compartir foto")
                    }
                }
            }
            HorizontalPager(
                state = pager,
                key = { pages[it].favoriteKey },
                userScrollEnabled = zoomedKey != currentPhoto.favoriteKey,
                modifier = Modifier.weight(1f).fillMaxWidth().background(colors.surface)
            ) { page ->
                val photo = pages[page]
                ViewerPhoto(
                    photo = photo,
                    active = page == pager.currentPage,
                    onZoomChanged = { zoomed ->
                        if (zoomed) zoomedKey = photo.favoriteKey
                        else if (zoomedKey == photo.favoriteKey) zoomedKey = null
                    },
                    onSave = { if (!isFavorite(photo)) onSetFavorite(photo, true) }
                )
            }
            LazyRow(
                state = thumbnails,
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().selectableGroup()
            ) {
                itemsIndexed(pages, key = { _, photo -> photo.favoriteKey }) { index, photo ->
                    val selected = index == pager.currentPage
                    val request = remember(context, photo.imageUrl) { galleryThumbnailRequest(context, photo.imageUrl) }
                    Box(
                        Modifier.size(52.dp).background(colors.surface)
                            .selectable(selected, role = Role.Tab, onClick = {
                                scope.launch { pager.scrollToPage(index) }
                            })
                    ) {
                        AsyncImage(
                            model = request,
                            contentDescription = "Foto ${index + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (selected) Box(Modifier.matchParentSize().border(1.dp, colors.primary))
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoritePhotoButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    withBackdrop: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    IconButton(onClick = onClick, modifier = modifier) {
        val frame = Modifier.size(32.dp)
        Box(
            modifier = if (withBackdrop) frame.background(colors.background.copy(alpha = 0.8f)) else frame,
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.ContentCut,
                contentDescription = if (isFavorite) "Quitar de estilos guardados" else "Guardar estilo",
                tint = if (isFavorite) colors.primary else colors.onBackground,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ViewerPhoto(
    photo: GalleryPhoto,
    active: Boolean,
    onZoomChanged: (Boolean) -> Unit,
    onSave: () -> Unit
) {
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(active) {
        if (!active) {
            scale = 1f
            offset = Offset.Zero
            onZoomChanged(false)
        }
    }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val newScale = (scale * zoomChange).coerceIn(1f, 5f)
        val maxX = containerSize.width * (newScale - 1f) / 2f
        val maxY = containerSize.height * (newScale - 1f) / 2f
        if ((scale > 1f) != (newScale > 1f)) onZoomChanged(newScale > 1f)
        scale = newScale
        offset = Offset(
            x = (offset.x + panChange.x).coerceIn(-maxX, maxX),
            y = (offset.y + panChange.y).coerceIn(-maxY, maxY)
        )
    }
    val context = LocalContext.current
    val request = remember(context, photo.imageUrl) {
        ImageRequest.Builder(context)
            .data(galleryImageUrl(photo.imageUrl, maxWidth = CloudinaryUrlHelper.HIGH_RES_MAX_WIDTH))
            .crossfade(120)
            .build()
    }
    val saveAction by androidx.compose.runtime.rememberUpdatedState(onSave)

    Box(Modifier.fillMaxSize().clipToBounds()) {
        AsyncImage(
            model = request,
            contentDescription = photo.title.ifBlank { "Foto de la galería" },
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
                .onSizeChanged { containerSize = it }
                .pointerInput(photo.favoriteKey) { detectTapGestures(onDoubleTap = { saveAction() }) }
                .transformable(transformState, canPan = { scale > 1f })
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
        )
        if (photo.title.isNotBlank()) {
            Text(
                photo.title,
                modifier = Modifier.align(Alignment.BottomStart)
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.82f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
