package com.ronaldcolocho.guerrerobarbershop.presentation.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.ronaldcolocho.guerrerobarbershop.data.repository.GalleryImagePreloader
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import com.ronaldcolocho.guerrerobarbershop.domain.model.additionalGalleryCategories
import com.ronaldcolocho.guerrerobarbershop.domain.model.primaryGalleryCategories
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberButton
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberScreenTitle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val otherCategories = mapOf("el_muro" to "El Muro") + additionalGalleryCategories

@Composable
fun GalleryScreen(
    requestedCategory: String?,
    onCategoryRequestHandled: () -> Unit,
    viewModel: GalleryViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val favorites by viewModel.favoriteState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.observeCatalog()
        }
    }
    var selectedCategory by rememberSaveable { mutableStateOf(requestedCategory ?: "hombre") }
    var selectedPhoto by remember { mutableStateOf<GalleryPhoto?>(null) }
    val categories = remember(state.photos) {
        primaryGalleryCategories + otherCategories + state.photos.map { it.category }.distinct()
            .filterNot { it in primaryGalleryCategories || it in otherCategories }
            .associateWith { it.replace('_', ' ').replaceFirstChar { first -> first.uppercase() } }
    }
    val visiblePhotos = remember(state.photos, selectedCategory) {
        state.photos.filter { it.category == selectedCategory }
    }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val selectCategory: (String) -> Unit = { category ->
        if (selectedCategory != category) {
            selectedCategory = category
            scope.launch { gridState.scrollToItem(0) }
        }
    }
    LaunchedEffect(requestedCategory) {
        if (requestedCategory != null) {
            selectCategory(requestedCategory)
            onCategoryRequestHandled()
        }
    }
    LaunchedEffect(visiblePhotos) {
        snapshotFlow { gridState.firstVisibleItemIndex / 6 * 6 }.collect { start ->
            viewModel.prefetch(visiblePhotos.drop(start).take(GalleryImagePreloader.WINDOW_SIZE))
        }
    }

    Column(modifier.fillMaxSize()) {
        BarberScreenTitle("Galería", Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 12.dp))
        GalleryCategories(selectedCategory, categories, selectCategory)
        HorizontalDivider()

        when {
            state.loading && state.photos.isEmpty() -> GalleryMessage {
                CircularProgressIndicator()
            }
            state.error && state.photos.isEmpty() -> GalleryMessage {
                Text("No pudimos cargar la galería. Se volverá a intentar automáticamente.")
            }
            else -> LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (visiblePhotos.isEmpty() && (selectedCategory != "el_muro" || !state.wallLoading)) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            "Aún no hay trabajos publicados en esta categoría.",
                            modifier = Modifier.padding(vertical = 32.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(visiblePhotos, key = { it.favoriteKey }) { photo ->
                    GalleryPhotoCard(
                        photo = photo,
                        isFavorite = photo.favoriteKey in favorites.photoKeys,
                        onOpen = { selectedPhoto = photo },
                        onSetFavorite = { viewModel.setFavorite(photo, it) },
                        modifier = Modifier.aspectRatio(0.8f)
                    )
                }
                if (selectedCategory == "el_muro") {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            state.wallError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            if (state.wallLoading) CircularProgressIndicator()
                            else if (state.wallHasMore) BarberButton("Cargar más", viewModel::loadMoreWall)
                            else if (state.wallError != null) BarberButton("Reintentar", viewModel::retryWall)
                        }
                    }
                }
            }
        }
    }

    selectedPhoto?.let { photo ->
        GalleryImageViewer(
            initialPhoto = photo,
            photos = visiblePhotos,
            isFavorite = { it.favoriteKey in favorites.photoKeys },
            onSetFavorite = viewModel::setFavorite,
            onDismiss = { selectedPhoto = null }
        )
    }
}

@Composable
private fun GalleryCategories(
    selection: String,
    categories: Map<String, String>,
    onSelect: (String) -> Unit
) {
    val chips = remember(categories) { categories.toList() }
    val listState = rememberLazyListState()
    val selectedIndex = chips.indexOfFirst { (id, _) -> id == selection }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex < 0) return@LaunchedEffect
        val layout = snapshotFlow { listState.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
        val selectedItem = layout.visibleItemsInfo.firstOrNull { it.index == selectedIndex }
        if (selectedItem == null ||
            selectedItem.offset < layout.viewportStartOffset ||
            selectedItem.offset + selectedItem.size > layout.viewportEndOffset
        ) {
            listState.animateScrollToItem(selectedIndex)
        }
    }

    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(chips, key = { (id, _) -> id }) { (id, label) ->
            GalleryCategoryChip(label, selected = id == selection, onClick = { onSelect(id) })
        }
    }
}

@Composable
private fun GalleryCategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.surface,
            labelColor = colors.onSurfaceVariant,
            selectedContainerColor = colors.primary,
            selectedLabelColor = colors.onPrimary
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = colors.outline,
            selectedBorderColor = colors.primary
        )
    )
}

@Composable
private fun GalleryMessage(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { content() }
}
