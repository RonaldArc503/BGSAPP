package com.ronaldcolocho.guerrerobarbershop.presentation.profile

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import com.ronaldcolocho.guerrerobarbershop.domain.model.User
import com.ronaldcolocho.guerrerobarbershop.domain.model.canManageGalleryPhotos
import com.ronaldcolocho.guerrerobarbershop.presentation.auth.AuthViewModel
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberScreenTitle
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberSectionLabel
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryImageViewer
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryPhotoCard

@Composable
fun ProfileScreen(
    onNavigateToSettings: () -> Unit,
    onNavigateToHaircuts: () -> Unit,
    onNavigateToClientRecords: () -> Unit,
    onNavigateToGalleryUpload: () -> Unit,
    onNavigateToGalleryDelete: () -> Unit,
    onNavigateToGalleryChangeCategory: () -> Unit,
    onNavigateToGallery: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel(),
    favoriteCutsViewModel: FavoriteCutsViewModel = hiltViewModel()
) {
    val auth by viewModel.uiState.collectAsStateWithLifecycle()
    val favorites by favoriteCutsViewModel.uiState.collectAsStateWithLifecycle()
    val firebaseAuth = remember { FirebaseAuth.getInstance() }
    val uid = auth.user?.uid
    var googlePhotoUrl by remember(uid) { mutableStateOf<String?>(null) }
    LifecycleResumeEffect(uid) {
        googlePhotoUrl = firebaseAuth.currentUser?.takeIf { it.uid == uid }?.googleProfilePhotoUrl()
        onPauseOrDispose {}
    }

    ProfileContent(
        user = auth.user,
        googlePhotoUrl = googlePhotoUrl,
        favorites = favorites,
        onNavigateToSettings = onNavigateToSettings,
        onNavigateToHaircuts = onNavigateToHaircuts,
        onNavigateToClientRecords = onNavigateToClientRecords,
        onNavigateToGalleryUpload = onNavigateToGalleryUpload,
        onNavigateToGalleryDelete = onNavigateToGalleryDelete,
        onNavigateToGalleryChangeCategory = onNavigateToGalleryChangeCategory,
        onNavigateToGallery = onNavigateToGallery,
        onRemoveFavorite = favoriteCutsViewModel::removeFavorite,
        onRetryFavorites = favoriteCutsViewModel::refresh
    )
}

@Composable
internal fun ProfileContent(
    user: User?,
    googlePhotoUrl: String?,
    favorites: FavoriteCutsUiState,
    onNavigateToSettings: () -> Unit,
    onNavigateToHaircuts: () -> Unit,
    onNavigateToClientRecords: () -> Unit,
    onNavigateToGalleryUpload: () -> Unit,
    onNavigateToGalleryDelete: () -> Unit,
    onNavigateToGalleryChangeCategory: () -> Unit,
    onNavigateToGallery: () -> Unit,
    onRemoveFavorite: (GalleryPhoto) -> Unit,
    onRetryFavorites: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val isStaff = user?.role.equals("barber", ignoreCase = true) || user?.role.equals("admin", ignoreCase = true)
    var selectedFavorite by remember { mutableStateOf<GalleryPhoto?>(null) }
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 32.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BarberScreenTitle("Mi Perfil", Modifier.weight(1f))
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Outlined.Settings, contentDescription = "Configuración")
                    }
                }
                ProfileIdentity(user, googlePhotoUrl, Modifier.padding(top = 22.dp))
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 36.dp, bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BarberSectionLabel("Estilos guardados", Modifier.weight(1f))
                    if (!favorites.isLoading && !favorites.error) {
                        val count = favorites.photos.size
                        Text(
                            if (count == 1) "1 guardado" else "$count guardados",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
                when {
                    favorites.isLoading -> Box(
                        Modifier.fillMaxWidth().heightIn(min = 104.dp), contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator() }
                    favorites.error -> Column {
                        Text("No pudimos cargar tus estilos guardados.", color = colors.onSurfaceVariant)
                        TextButton(onClick = onRetryFavorites) { Text("Reintentar") }
                    }
                    else -> BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val tileSize = (maxWidth - 28.dp) / 3
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(favorites.photos, key = { it.favoriteKey }) { photo ->
                                GalleryPhotoCard(
                                    photo = photo,
                                    isFavorite = true,
                                    onOpen = { selectedFavorite = photo },
                                    onSetFavorite = { if (!it) onRemoveFavorite(photo) },
                                    modifier = Modifier.size(tileSize),
                                    showFavoriteBorder = false
                                )
                            }
                            item { AddStyleTile(onNavigateToGallery, Modifier.size(tileSize)) }
                        }
                    }
                }
            }

            if (user != null) {
                item {
                    BarberSectionLabel("Actividad", Modifier.padding(top = 36.dp, bottom = 12.dp))
                    HorizontalDivider()
                    ProfileActivityRow(
                        title = if (isStaff) "Expedientes" else "Mis cortes",
                        subtitle = if (isStaff) "Historial de cortes de clientes" else "Historial de tus visitas",
                        onClick = if (isStaff) onNavigateToClientRecords else onNavigateToHaircuts
                    )
                    if (user.canManageGalleryPhotos()) {
                        ProfileActivityRow("Subir cortes", "Publica fotos en la galería", onNavigateToGalleryUpload)
                        ProfileActivityRow("Eliminar cortes", "Borra fotos publicadas en la galería", onNavigateToGalleryDelete)
                        ProfileActivityRow("Cambiar categoría", "Mueve fotos a otra categoría", onNavigateToGalleryChangeCategory)
                    }
                }
            }
        }
    }

    selectedFavorite?.let { photo ->
        GalleryImageViewer(
            initialPhoto = photo,
            photos = favorites.photos,
            isFavorite = { true },
            onSetFavorite = { currentPhoto, favorite ->
                if (!favorite) {
                    onRemoveFavorite(currentPhoto)
                    selectedFavorite = null
                }
            },
            onDismiss = { selectedFavorite = null }
        )
    }
}

@Composable
private fun ProfileActivityRow(title: String, subtitle: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 66.dp).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, Modifier.size(16.dp), tint = colors.primary)
    }
    HorizontalDivider()
}

@Composable
private fun ProfileIdentity(user: User?, googlePhotoUrl: String?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val name = user?.name?.trim()?.takeIf { it.isNotEmpty() } ?: "Usuario"
    val initial = name.take(1).uppercase()
    var photoLoaded by remember(googlePhotoUrl) { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(66.dp).border(1.dp, colors.primary, CircleShape), contentAlignment = Alignment.Center) {
            if (!photoLoaded) Text(initial, style = MaterialTheme.typography.headlineMedium, color = colors.primary)
            if (googlePhotoUrl != null) {
                AsyncImage(
                    model = googlePhotoUrl,
                    contentDescription = if (photoLoaded) "Foto de perfil de Google" else null,
                    modifier = Modifier.matchParentSize().clip(CircleShape),
                    contentScale = ContentScale.Crop,
                    onSuccess = { photoLoaded = true },
                    onError = { photoLoaded = false }
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(name, style = MaterialTheme.typography.headlineSmall)
            user?.email?.takeIf { it.isNotBlank() }?.let { email ->
                Text(email, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

internal fun FirebaseUser.googleProfilePhotoUrl(): String? = providerData
    .firstOrNull { it.providerId == GoogleAuthProvider.PROVIDER_ID }
    ?.photoUrl?.takeIf { it.scheme == "https" }?.toString()

@Composable
private fun AddStyleTile(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.clickable(onClickLabel = "Buscar estilos en Galería", role = Role.Button, onClick = onClick)
            .drawWithCache {
                val line = 1.dp.toPx()
                val dash = 3.dp.toPx()
                val style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)))
                onDrawBehind {
                    drawRect(
                        color = colors.onSurfaceVariant.copy(alpha = 0.65f),
                        topLeft = Offset(line / 2f, line / 2f),
                        size = Size(size.width - line, size.height - line),
                        style = style
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Outlined.Add, contentDescription = null, tint = colors.primary)
            Text("Agregar", style = MaterialTheme.typography.labelMedium, color = colors.primary)
        }
    }
}
