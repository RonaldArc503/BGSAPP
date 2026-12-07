package com.ronaldcolocho.guerrerobarbershop.presentation.gallery

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ronaldcolocho.guerrerobarbershop.domain.model.publishableGalleryCategories
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberBackButton
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberScreenTitle
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryUploadPhase.CHECKING_ACCESS
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryUploadPhase.EDITING
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryUploadPhase.GALLERY_READY
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryUploadPhase.NO_ACCESS
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryUploadPhase.OPENING_GALLERY
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryUploadPhase.PREPARING
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryUploadPhase.PUBLISHING
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryUploadPhase.RESULTS

@Composable
internal fun GalleryUploadScreen(
    onBack: () -> Unit,
    onViewGallery: (String) -> Unit,
    viewModel: GalleryUploadViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pickPhotos = rememberLauncherForActivityResult(PickMultipleVisualMedia(), viewModel::addPhotos)
    var confirmExit by rememberSaveable { mutableStateOf(false) }
    val requestBack = {
        if (!state.busy) {
            if (state.hasPendingResults) confirmExit = true else onBack()
        }
    }
    BackHandler(onBack = requestBack)
    LaunchedEffect(state.phase, state.category) {
        if (state.phase == GALLERY_READY) state.category?.let(onViewGallery)
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        BarberBackButton(requestBack)
        BarberScreenTitle("Subir cortes", Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        when (state.phase) {
            CHECKING_ACCESS -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
            NO_ACCESS -> Column(Modifier.padding(24.dp)) {
                Text(state.message ?: "Solo los administradores pueden publicar fotos.")
                if (state.message != null) TextButton(onClick = viewModel::verifyAccess) { Text("Reintentar") }
            }
            else -> {
                val editing = state.phase == EDITING
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        UploadCategoryPicker(state.category, editing, viewModel::selectCategory)
                        if (editing) {
                            OutlinedButton(
                                onClick = { pickPhotos.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
                                enabled = state.category != null,
                                shape = RectangleShape,
                                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 48.dp)
                            ) {
                                Text(if (state.photos.isEmpty()) "Seleccionar fotos" else "Agregar más fotos")
                            }
                        }
                    }
                    if (state.photos.isNotEmpty()) {
                        item {
                            val label = when (state.phase) {
                                EDITING, PREPARING -> if (state.photos.size == 1) "1 foto seleccionada" else "${state.photos.size} fotos seleccionadas"
                                else -> "${state.publishedCount} de ${state.photos.size} publicadas"
                            }
                            Text(label, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        }
                    }
                    itemsIndexed(state.photos, key = { _, photo -> photo.key }) { index, photo ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val photoNumber = "Foto ${index + 1}"
                            AsyncImage(photo.file, contentDescription = null, modifier = Modifier.size(68.dp), contentScale = ContentScale.Crop)
                            Column(Modifier.weight(1f)) {
                                Text(photoNumber, style = MaterialTheme.typography.titleMedium)
                                if (!editing) {
                                    Text(
                                        if (photo.published) "Publicada" else photo.error ?: "Pendiente",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (photo.error == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            if (editing) {
                                IconButton(onClick = { viewModel.removePhoto(photo.key) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Quitar foto ${index + 1}")
                                }
                            }
                        }
                        HorizontalDivider(Modifier.padding(top = 12.dp))
                    }
                }
                Column(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.message?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                    when (state.phase) {
                        PREPARING, PUBLISHING, OPENING_GALLERY -> {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(when (state.phase) {
                                PREPARING -> "Preparando fotos…"
                                PUBLISHING -> "Publicando fotos…"
                                else -> "Actualizando la galería…"
                            })
                        }
                        EDITING -> UploadAction("Publicar fotos", enabled = state.photos.isNotEmpty(), onClick = viewModel::publish)
                        RESULTS -> if (state.hasPendingResults) {
                            UploadAction("Reintentar pendientes", onClick = viewModel::publish)
                        } else {
                            UploadAction("Ver en galería", onClick = viewModel::openGallery)
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    if (confirmExit && state.hasPendingResults) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("¿Salir de la publicación?") },
            text = { Text("Se descartarán las fotos pendientes de este lote. Las fotos publicadas seguirán en la galería.") },
            confirmButton = { TextButton(onClick = onBack) { Text("Salir") } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("Volver al lote") } }
        )
    }
}

@Composable
private fun UploadCategoryPicker(category: String?, enabled: Boolean, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text("Categoría", style = MaterialTheme.typography.labelLarge)
        OutlinedButton(
            onClick = { expanded = true }, enabled = enabled, shape = RectangleShape,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp)
        ) {
            Text(publishableGalleryCategories[category] ?: "Elegir categoría", Modifier.weight(1f))
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
            publishableGalleryCategories.forEach { (id, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { onSelect(id); expanded = false })
            }
        }
    }
}

@Composable
private fun UploadAction(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, shape = RectangleShape, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(text)
    }
}
