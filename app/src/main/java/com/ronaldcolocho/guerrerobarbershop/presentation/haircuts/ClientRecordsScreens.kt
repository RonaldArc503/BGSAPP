package com.ronaldcolocho.guerrerobarbershop.presentation.haircuts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ronaldcolocho.guerrerobarbershop.data.repository.RecordClient
import com.ronaldcolocho.guerrerobarbershop.domain.model.Haircut
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberBackButton
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberScreenTitle
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberSectionLabel
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

@Composable
internal fun ClientDirectoryScreen(
    onBack: () -> Unit,
    onOpenClient: (String) -> Unit,
    viewModel: ClientDirectoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var search by rememberSaveable { mutableStateOf("") }
    val directory = state.directory
    val sortedClients = remember(directory) {
        val collator = Collator.getInstance(Locale.forLanguageTag("es-SV"))
        directory?.clients.orEmpty().sortedWith(compareBy(collator, RecordClient::name))
    }
    val visible = remember(sortedClients, search) {
        val query = search.trim().searchableName()
        sortedClients.filter { it.name.searchableName().contains(query) }
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        BarberBackButton(onBack)
        BarberScreenTitle("Expedientes", Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Buscar por nombre") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)
        )
        LazyColumn(contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            val error = state.error
            when {
                error != null -> item { RecordsLoadError(error, viewModel::refresh) }
                directory == null -> item { CircularProgressIndicator(Modifier.padding(vertical = 16.dp)) }
                directory.clients.isEmpty() -> item { Text("Aún no hay clientes registrados.") }
                visible.isEmpty() -> item { Text("No se encontraron clientes.") }
            }
            items(visible, key = RecordClient::id) { client ->
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(role = Role.Button, onClick = { onOpenClient(client.id) })
                        .heightIn(min = 56.dp).padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(client.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = MaterialTheme.colorScheme.primary)
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
internal fun ClientHistoryScreen(
    clientName: String?,
    canDelete: Boolean,
    onBack: () -> Unit,
    viewModel: ClientHistoryViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val weeks = remember(state.haircuts) { HaircutDateFormatter.groupByWeek(state.haircuts) }
    val snackbar = remember { SnackbarHostState() }
    var viewingId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingPhoto by remember { mutableStateOf<Haircut?>(null) }

    LaunchedEffect(state.deleteMessage) {
        state.deleteMessage?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissDeleteMessage()
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            BarberBackButton(onBack)
            BarberScreenTitle(clientName ?: "Expediente", Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            BarberSectionLabel("Historial de cortes", Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            LazyColumn(
                contentPadding = PaddingValues(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                items(weeks, key = { it.weekKey }) { week ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(week.formattedRange, style = MaterialTheme.typography.titleLarge)
                        HaircutCollageMosaic(
                            haircuts = week.haircuts,
                            onOpen = { viewingId = it.id },
                            modifier = Modifier.fillMaxWidth().aspectRatio(1.14f)
                        )
                    }
                }
                val error = state.error
                when {
                    state.loading || state.deleting -> item { CircularProgressIndicator() }
                    error != null -> item { RecordsLoadError(error, viewModel::loadPage) }
                    state.hasMore -> item { TextButton(onClick = viewModel::loadPage) { Text("Cargar más") } }
                    weeks.isEmpty() -> item { Text("Este cliente aún no tiene fotos de cortes.") }
                }
            }
        }
    }

    val photoId = viewingId
    val week = weeks.firstOrNull { group -> group.haircuts.any { it.id == photoId } }
    if (photoId != null && week != null) {
        HaircutImageViewer(
            initialPhotoId = photoId,
            photos = week.haircuts,
            onDismiss = { viewingId = null },
            onPhotoSettled = { viewingId = it },
            onDelete = if (canDelete && !state.loading && !state.deleting) {
                { photo -> deletingPhoto = photo }
            } else null
        )
    }

    val photo = deletingPhoto
    if (canDelete && photo != null) {
        ConfirmDeleteHaircutDialog(
            onConfirm = {
                deletingPhoto = null
                viewingId = null
                viewModel.delete(photo)
            },
            onDismiss = { deletingPhoto = null },
            message = "Se quitará del expediente y de El Muro si estaba publicada."
        )
    }
}

@Composable
private fun RecordsLoadError(message: String, onRetry: () -> Unit) {
    Column {
        Text(message, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = onRetry) { Text("Reintentar") }
    }
}

private val nameAccents = Regex("\\p{M}+")

internal fun String.searchableName(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD).replace(nameAccents, "").lowercase(Locale.ROOT)
