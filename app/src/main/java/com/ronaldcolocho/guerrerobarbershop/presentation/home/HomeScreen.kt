package com.ronaldcolocho.guerrerobarbershop.presentation.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import com.ronaldcolocho.guerrerobarbershop.R
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import com.ronaldcolocho.guerrerobarbershop.facefilter.ai.CloudinaryUrlHelper
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberButton
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberSectionLabel
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.BrandSubtitle
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.BrandWordmark
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.HeroTitle
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.PriceStyle
import kotlin.math.roundToInt
import kotlinx.coroutines.async
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    onNavigateToServices: () -> Unit,
    onNavigateToGallery: () -> Unit,
    onNavigateToGalleryCategory: (String) -> Unit,
    onNavigateToFaceFilter: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val galleryState by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        withFrameNanos { }
        viewModel.preloadGallery()
    }
    val uriHandler = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    val photos = galleryState.recentBarberPhotos
    val recentPhotos = if (photos.size > 1) photos.drop(1) else photos
    val cover = homeCoverBitmap(photos.firstOrNull()?.imageUrl, galleryState.barberCoverUrls)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 20.dp, bottom = 48.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Image(
                    painter = painterResource(R.drawable.logo_gb_monogram),
                    contentDescription = null,
                    modifier = Modifier.size(50.dp),
                    colorFilter = ColorFilter.tint(colors.primary)
                )
                VerticalDivider(Modifier.height(36.dp), color = colors.outline)
                Column(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text("GUERRERO", style = BrandWordmark)
                    Text("BARBER SHOP", color = colors.primary, style = BrandSubtitle)
                }
            }
        }
        item {
            Crossfade(
                targetState = cover,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 32.dp)
                    .fillMaxWidth()
                    .aspectRatio(COVER_ASPECT_RATIO)
                    .background(colors.surface),
                animationSpec = tween(durationMillis = 650),
                label = "Home cover"
            ) { bitmap ->
                if (bitmap == null) {
                    HomeCoverLogo()
                } else {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "Trabajo de Guerrero Barber Shop",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        item {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp)) {
                Text(
                    text = buildAnnotatedString {
                        append("Tu mejor versión\n")
                        withStyle(SpanStyle(color = colors.primary, fontStyle = FontStyle.Italic)) {
                            append("empieza aquí")
                        }
                    },
                    modifier = Modifier.semantics { heading() },
                    style = HeroTitle
                )
                Text(
                    "Estilo, precisión y atención pensada para ti.",
                    modifier = Modifier.padding(top = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                Row(
                    Modifier.padding(top = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BarberButton("Ver servicios", onNavigateToServices, Modifier.weight(1f, fill = false))
                    TextButton(
                        onClick = onNavigateToGallery,
                        shape = RectangleShape,
                        modifier = Modifier.weight(1f, fill = false).heightIn(min = 48.dp)
                    ) {
                        Text("Galería →")
                    }
                }
            }
        }
        if (galleryState.loading || photos.isNotEmpty()) {
            item {
                Column(Modifier.padding(top = 42.dp)) {
                    BarberSectionLabel("Trabajos recientes", Modifier.padding(start = 24.dp, bottom = 12.dp))
                    RecentBarberCarousel(recentPhotos, galleryState.loading, onNavigateToGalleryCategory)
                }
            }
        }
        item {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 36.dp)) {
                HomeLink("Encuentra tu corte ideal", "Escanear →", onNavigateToFaceFilter)
                HorizontalDivider()
                Text(
                    "Visítanos",
                    modifier = Modifier.padding(top = 18.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge
                )
                BarberSectionLabel("Horario", Modifier.padding(top = 16.dp))
                Text("8:30 AM – 5:30 PM", modifier = Modifier.padding(top = 8.dp), style = PriceStyle)
                Text(
                    "Lunes a sábado",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                HorizontalDivider(Modifier.padding(vertical = 16.dp))
                BarberSectionLabel("Dirección")
                Text(
                    "1a Calle Oriente entre 1a y 3a Avenida Sur, Local 2, frente a Ex Anda, Santa Ana.",
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { uriHandler.openUri(MAPS_URL) },
                    modifier = Modifier.padding(top = 18.dp).fillMaxWidth().heightIn(min = 48.dp),
                    shape = RectangleShape,
                    border = BorderStroke(1.dp, colors.primary),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Outlined.LocationOn, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text("Cómo llegar en Google Maps", modifier = Modifier.padding(start = 10.dp))
                }
            }
        }
    }
}

private data class LoadedHomeCover(val url: String, val bitmap: ImageBitmap)

@Composable
private fun homeCoverBitmap(initialUrl: String?, urls: List<String>): ImageBitmap? {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val width = with(LocalDensity.current) { (screenWidth - 48.dp).roundToPx() }
        .coerceIn(1, CloudinaryUrlHelper.HIGH_RES_MAX_WIDTH)
    val cover by produceState<LoadedHomeCover?>(null, lifecycle, width, initialUrl, urls) {
        suspend fun load(url: String): LoadedHomeCover? {
            val request = ImageRequest.Builder(context)
                .data(CloudinaryUrlHelper.optimize(url, maxWidth = CloudinaryUrlHelper.HIGH_RES_MAX_WIDTH))
                .size(width, (width / COVER_ASPECT_RATIO).roundToInt().coerceAtLeast(1))
                .scale(Scale.FILL)
                .allowHardware(false)
                .build()
            val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
            return LoadedHomeCover(url, result.drawable.toBitmap().asImageBitmap())
        }

        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (value?.url !in urls) {
                val first = initialUrl?.takeIf { it in urls } ?: urls.randomOrNull()
                value = first?.let { load(it) }
                if (value == null) {
                    value = urls.filterNot { it == first }.randomOrNull()?.let { load(it) }
                }
            }
            while (true) {
                val next = urls.filterNot { it == value?.url }.randomOrNull() ?: break
                // Prepare one image before the change so a slow download does not blank the cover.
                delay(COVER_INTERVAL_MS - COVER_PRELOAD_MS)
                val pendingCover = async { load(next) }
                delay(COVER_PRELOAD_MS)
                pendingCover.await()?.let { value = it }
            }
        }
    }
    return cover?.bitmap
}

@Composable
private fun HomeCoverLogo() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Image(
            painter = painterResource(R.drawable.logo_guerrero_barber_shop),
            contentDescription = null,
            modifier = Modifier.size(96.dp)
        )
    }
}

@Composable
private fun RecentBarberCarousel(
    photos: List<GalleryPhoto>,
    loading: Boolean,
    onOpenGalleryCategory: (String) -> Unit
) {
    val frame = Modifier.size(width = 150.dp, height = 190.dp).background(MaterialTheme.colorScheme.surface)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (loading) {
            items(3) { Box(frame) }
        } else {
            items(photos, key = { it.favoriteKey }) { photo ->
                AsyncImage(
                    model = CloudinaryUrlHelper.optimize(photo.imageUrl, maxWidth = CloudinaryUrlHelper.THUMBNAIL_MAX_WIDTH),
                    contentDescription = photo.title.ifBlank { "Trabajo reciente de barbería" },
                    contentScale = ContentScale.Crop,
                    modifier = frame.clickable(role = Role.Button, onClickLabel = "Abrir galería") {
                        onOpenGalleryCategory(photo.category)
                    }
                )
            }
        }
    }
}

@Composable
private fun HomeLink(title: String, action: String, onClick: () -> Unit) {
    HorizontalDivider()
    Row(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        Text(action, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private const val COVER_ASPECT_RATIO = 1.37f
private const val COVER_INTERVAL_MS = 55_000L
private const val COVER_PRELOAD_MS = 10_000L
private const val MAPS_URL = "https://maps.app.goo.gl/71QyxtTnvrGbezqx5"
