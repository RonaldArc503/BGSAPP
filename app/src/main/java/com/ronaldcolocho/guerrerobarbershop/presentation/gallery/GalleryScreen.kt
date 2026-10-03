package com.ronaldcolocho.guerrerobarbershop.presentation.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as rowItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto

private data class GalleryCategory(
    val id: String?,
    val label: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    viewModel: GalleryViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val favoriteState by viewModel.favoriteState.collectAsStateWithLifecycle()
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedPhoto by remember { mutableStateOf<GalleryPhoto?>(null) }
    val categories = remember(state.photos) { categoriesFor(state.photos) }
    val visiblePhotos = remember(state.photos, selectedCategory) {
        state.photos.filter { selectedCategory == null || it.category == selectedCategory }
    }

    Scaffold(
        topBar = {
            Surface(modifier = Modifier.fillMaxWidth().height(64.dp), color = MaterialTheme.colorScheme.surface) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(horizontal = 16.dp)
                    ) {
                        Text("Galería", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "Encuentra tu próximo estilo",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { viewModel.load(forceRefresh = true) },
                        modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualizar galería")
                    }
                }
            }
        },
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { padding ->
        when {
            state.loading -> LoadingGallery(Modifier.padding(padding))
            state.error -> GalleryError(
                onRetry = { viewModel.load(forceRefresh = true) },
                modifier = Modifier.padding(padding)
            )
            state.photos.isEmpty() -> EmptyGallery(Modifier.padding(padding))
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 158.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Explora por categoría",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowItems(categories, key = { it.id ?: "all" }) { category ->
                                FilterChip(
                                    selected = selectedCategory == category.id,
                                    onClick = { selectedCategory = category.id },
                                    label = { Text(category.label) },
                                    leadingIcon = {
                                        Icon(
                                            category.icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                )
                            }
                        }
                        Text(
                            text = "${visiblePhotos.size} estilos disponibles",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (visiblePhotos.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyGallery(Modifier.fillMaxWidth().padding(vertical = 56.dp))
                    }
                } else {
                    items(visiblePhotos, key = { it.favoriteKey }) { photo ->
                        GalleryPhotoCard(
                            photo = photo,
                            isFavorite = photo.favoriteKey in favoriteState.photoKeys,
                            onOpen = { selectedPhoto = photo },
                            onSetFavorite = { favorite -> viewModel.setFavorite(photo, favorite) },
                            modifier = Modifier.height(224.dp)
                        )
                    }
                }
            }
        }
    }

    selectedPhoto?.let { photo ->
        GalleryImageViewer(
            photo = photo,
            isFavorite = photo.favoriteKey in favoriteState.photoKeys,
            onSetFavorite = { favorite -> viewModel.setFavorite(photo, favorite) },
            onDismiss = { selectedPhoto = null }
        )
    }
}

@Composable
private fun LoadingGallery(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun GalleryError(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("No pudimos cargar la galería.")
            Button(onClick = onRetry) { Text("Reintentar") }
        }
    }
}

@Composable
private fun EmptyGallery(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            "Aún no hay trabajos publicados en esta categoría.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun categoriesFor(photos: List<GalleryPhoto>): List<GalleryCategory> {
    val known = listOf(
        GalleryCategory(null, "Todos", Icons.Default.PhotoLibrary),
        GalleryCategory("hombre", "Hombre", Icons.Default.Person),
        GalleryCategory("mis_cortes", "Barbería", Icons.Default.ContentCut),
        GalleryCategory("destacados_mundial", "Destacados", Icons.Default.Star),
        GalleryCategory("mundial", "Mundial", Icons.Default.Public),
        GalleryCategory("mujer", "Mujer", Icons.Default.Person),
        GalleryCategory("ninos", "Niños", Icons.Default.ChildCare),
        GalleryCategory("rayas", "Diseños", Icons.Default.Brush),
        GalleryCategory("antes_despues", "Antes/Después", Icons.Default.Compare)
    )
    val knownIds = known.mapNotNull { it.id }.toSet()
    val additional = photos.map { it.category }.distinct().filterNot { it in knownIds }.map { category ->
        GalleryCategory(category, category.replace('_', ' ').replaceFirstChar { it.uppercase() }, Icons.Default.PhotoLibrary)
    }
    return known + additional
}
