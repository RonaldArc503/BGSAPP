package com.ronaldcolocho.guerrerobarbershop.presentation.services

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ronaldcolocho.guerrerobarbershop.domain.model.Service
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberButton
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberScreenTitle
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberSectionLabel
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.PriceStyle
import java.math.BigDecimal
import java.text.Normalizer
import java.text.NumberFormat
import java.util.Locale

@Composable
fun ServicesScreen(viewModel: ServicesViewModel = hiltViewModel(), modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val error = state.errorMessage
    val groups = remember(state.services) { state.services.groupBy(ServiceSection::forService) }

    if (state.isLoading || error != null || state.services.isEmpty()) {
        Column(modifier.fillMaxSize()) {
            ServicesHeader(Modifier.padding(horizontal = 24.dp))
            ServiceStateContainer {
                when {
                    state.isLoading -> CircularProgressIndicator()
                    error != null -> {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text(error, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            BarberButton("Reintentar", viewModel::loadServices)
                        }
                    }
                    else -> Text("Aún no hay servicios disponibles.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp)
    ) {
        item { ServicesHeader() }
        ServiceSection.entries.forEach { section ->
            val services = groups[section].orEmpty()
            if (services.isNotEmpty()) {
                item(key = section) {
                    BarberSectionLabel(section.label, Modifier.padding(top = 20.dp, bottom = 6.dp))
                }
                items(services, key = { it.id }) { ServiceRow(it) }
            }
        }
    }
}

@Composable
private fun ServicesHeader(modifier: Modifier = Modifier) {
    Column(
        modifier.padding(top = 20.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BarberScreenTitle("Servicios")
        Text(
            "Cuidado preciso, estilo que se nota",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ServiceStateContainer(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun ServiceRow(service: Service) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 19.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(service.name, style = MaterialTheme.typography.titleLarge)
            if (service.description.isNotBlank()) {
                Text(service.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (service.durationMinutes > 0) {
                Text(
                    "${service.durationMinutes} min aprox.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            formatUsd(service.priceInCents),
            style = PriceStyle,
            color = MaterialTheme.colorScheme.primary
        )
    }
    HorizontalDivider()
}

private enum class ServiceSection(val label: String) {
    CUTS("Cortes"),
    FACE("Barba y rostro"),
    TREATMENTS("Tratamientos"),
    OTHER("Otros servicios");

    companion object {
        private val word = Regex("[a-z]+")
        private val diacritics = Regex("\\p{M}+")

        fun forService(service: Service): ServiceSection {
            val name = Normalizer.normalize(service.name.lowercase(Locale.ROOT), Normalizer.Form.NFD)
                .replace(diacritics, "")
            val terms = word.findAll(name).map { it.value }.toSet()
            return when {
                terms.any { it in setOf("barba", "cejas", "mascarilla", "facial", "afeitado", "rostro") } -> FACE
                terms.any { it in setOf("risado", "rizado", "permanente", "tratamiento", "tinte", "alisado", "decoloracion") } -> TREATMENTS
                terms.any { it in setOf("corte", "cortes", "lineas", "diseno", "fade", "degradado") } -> CUTS
                else -> OTHER
            }
        }
    }
}

private fun formatUsd(priceInCents: Long): String =
    NumberFormat.getCurrencyInstance(Locale.US).format(BigDecimal.valueOf(priceInCents, 2))
