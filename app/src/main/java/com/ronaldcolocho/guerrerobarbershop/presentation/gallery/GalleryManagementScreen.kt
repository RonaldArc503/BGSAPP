package com.ronaldcolocho.guerrerobarbershop.presentation.gallery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ronaldcolocho.guerrerobarbershop.data.repository.galleryThumbnailRequest
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import com.ronaldcolocho.guerrerobarbershop.domain.model.publishableGalleryCategories
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberBackButton
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberScreenTitle

@Composable
internal fun GalleryManagementScreen(onBack: () -> Unit, viewModel: GalleryManagementViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    GalleryManagementContent(
        state = state,
        changingCategory = viewModel.changingCategory,
        onBack = onBack,
        onRetry = viewModel::load,
        onSelect = viewModel::toggleSelection,
        onClearSelection = viewModel::clearSelection,
        onApplySelection = viewModel::applySelection
    )
}

@Composable
internal fun GalleryManagementContent(
    state: GalleryManagementState,
    changingCategory: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelect: (String) -> Unit,
    onClearSelection: () -> Unit,
    onApplySelection: (String?) -> Unit
) {
    val selectedCount = state.selected.size
    var showActionDialog by rememberSaveable { mutableStateOf(false) }
    val back = {
        if (!state.updating) {
            if (selectedCount > 0) onClearSelection() else onBack()
        }
    }
    BackHandler(enabled = selectedCount > 0 || state.updating, onBack = back)

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            BarberBackButton(back)
            if (selectedCount == 0) {
                BarberScreenTitle(if (changingCategory) "Cambiar categoría" else "Eliminar cortes", Modifier.weight(1f))
            } else {
                Text(
                    if (selectedCount == 1) "1 seleccionada" else "$selectedCount seleccionadas",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }
                )
                if (!changingCategory) {
                    IconButton(onClick = { showActionDialog = true }, enabled = !state.updating) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Eliminar fotos seleccionadas", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        if (changingCategory && selectedCount > 0) {
            TextButton(
                onClick = { showActionDialog = true },
                enabled = !state.updating,
                modifier = Modifier.align(Alignment.End).padding(end = 16.dp)
            ) { Text("Cambiar categoría") }
        }
        if (state.updating) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.message?.let { Text(it, Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }) }
        state.error?.let {
            Text(it, Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
        }
        when {
            state.loading -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
            state.retryLoad -> TextButton(onRetry, Modifier.padding(horizontal = 16.dp)) { Text("Reintentar") }
            state.photos.isEmpty() && state.error == null && !state.updating -> {
                val text = if (changingCategory) "No hay fotos en la galería." else "No hay fotos publicadas para eliminar."
                Text(text, Modifier.padding(24.dp))
            }
            state.photos.isNotEmpty() -> {
                if (selectedCount == 0 && !state.updating) {
                    Text(
                        if (changingCategory && state.photos.none { it.isPublishedCatalogPhoto }) {
                            "Las fotos de la galería antigua son de solo lectura."
                        } else {
                            "Mantén presionada una foto para seleccionarla."
                        },
                        Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.photos, key = { it.favoriteKey }) { photo ->
                        SelectableGalleryPhoto(
                            photo = photo,
                            selected = photo.id in state.selected,
                            enabled = !state.updating && photo.isPublishedCatalogPhoto,
                            showCategory = changingCategory
                        ) { onSelect(photo.id) }
                    }
                }
            }
        }
    }

    if (showActionDialog && selectedCount > 0 && !state.updating) {
        if (changingCategory) {
            val currentCategory = state.photos.filter { it.id in state.selected }.map { it.category }.distinct().singleOrNull()
            AlertDialog(
                onDismissRequest = { showActionDialog = false },
                title = { Text("Elige la nueva categoría") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        publishableGalleryCategories.forEach { (id, label) ->
                            if (currentCategory != id) {
                                TextButton(
                                    onClick = {
                                        showActionDialog = false
                                        onApplySelection(id)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(label) }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { showActionDialog = false }) { Text("Cancelar") } }
            )
        } else {
            AlertDialog(
                onDismissRequest = { showActionDialog = false },
                title = { Text(if (selectedCount == 1) "¿Eliminar 1 foto?" else "¿Eliminar $selectedCount fotos?") },
                text = { Text("Las fotos se borrarán de la galería y del almacenamiento de imágenes.") },
                confirmButton = {
                    TextButton(onClick = {
                        showActionDialog = false
                        onApplySelection(null)
                    }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { showActionDialog = false }) { Text("Cancelar") } }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SelectableGalleryPhoto(
    photo: GalleryPhoto,
    selected: Boolean,
    enabled: Boolean,
    showCategory: Boolean,
    onSelect: () -> Unit
) {
    val context = LocalContext.current
    val request = remember(context, photo.imageUrl) { galleryThumbnailRequest(context, photo.imageUrl) }
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.aspectRatio(0.8f).background(colors.surface)
            .semantics { this.selected = selected }
            .combinedClickable(
                enabled = enabled, role = Role.Button,
                onClickLabel = if (selected) "Quitar selección" else "Seleccionar foto",
                onLongClickLabel = "Cambiar selección", onLongClick = onSelect, onClick = onSelect
            )
    ) {
        AsyncImage(request, photo.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (selected) {
            Box(Modifier.matchParentSize().background(colors.scrim.copy(alpha = 0.32f)).border(2.dp, colors.primary))
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(28.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Check, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
            }
        }
        if (showCategory) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(colors.surface.copy(alpha = 0.94f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(publishableGalleryCategories[photo.category] ?: photo.category, style = MaterialTheme.typography.labelMedium)
                if (!photo.isPublishedCatalogPhoto) {
                    Text("Solo lectura", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}
