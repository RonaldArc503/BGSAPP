package com.ronaldcolocho.guerrerobarbershop.presentation.loyalty

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ronaldcolocho.guerrerobarbershop.data.repository.LoyaltyRepository
import com.ronaldcolocho.guerrerobarbershop.domain.model.LoyaltyTransaction
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberButton
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberScreenTitle
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberSectionLabel
import com.ronaldcolocho.guerrerobarbershop.presentation.common.ScreenTopBar
import com.ronaldcolocho.guerrerobarbershop.presentation.services.ServicesViewModel
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.BronzeAccent
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.BronzeLight
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.DeepPetrol
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.PetrolSlate
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.PureWhite
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.SectionLabel
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.SteelPetrol
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.TextSecondaryDark
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun LoyaltyScreen(
    onShowQr: () -> Unit,
    onRegister: () -> Unit,
    viewModel: LoyaltyViewModel = hiltViewModel()
) {
    val state by viewModel.loyalty.collectAsStateWithLifecycle()
    val staff by viewModel.staff.collectAsStateWithLifecycle()
    val scans by viewModel.verifiedScans.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val scanDate = remember {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.forLanguageTag("es-SV"))
            .apply { timeZone = TimeZone.getTimeZone(LoyaltyRepository.TIME_ZONE) }
    }

    LaunchedEffect(staff.canShowQr, state.loading, state.qrToken) {
        if (staff.canShowQr && !state.loading && state.qrToken == null) viewModel.ensureQr()
    }
    LaunchedEffect(staff.role) {
        if (staff.canRegister) viewModel.loadVerifiedScans()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 48.dp)
    ) {
        item { BarberScreenTitle("Club de Lealtad", Modifier.padding(bottom = 28.dp)) }
        when {
            staff.verifyingRole || (staff.canShowQr && state.loading) -> item {
                Box(Modifier.fillMaxWidth().height(220.dp), Alignment.Center) { CircularProgressIndicator() }
            }
            staff.canShowQr -> {
                val account = state.account
                val required = (account?.requiredVisits ?: 7).coerceAtLeast(1)
                val rewardId = account?.availableRewardId
                val percent = state.rewards.firstOrNull { it.id == rewardId && it.status == "AVAILABLE" }
                    ?.discountPercent ?: account?.rewardPercent
                val free = percent == 100
                item {
                    LoyaltyCard(
                        progress = (account?.completedVisits ?: 0).coerceIn(0, required),
                        required = required,
                        available = rewardId != null,
                        free = free,
                        registeredToday = LoyaltyRepository.isRegisteredToday(account?.lastVisitAtMillis)
                    )
                }
                item {
                    if (rewardId != null) {
                        LoyaltyRewardTicket(
                            title = rewardName(percent ?: 0),
                            detail = "Tu premio está listo para canjear en la barbería.",
                            action = if (free) "Canjear mi corte gratis" else "Canjear mi recompensa",
                            onAction = onShowQr,
                            modifier = Modifier.padding(top = 16.dp)
                        )
                    } else {
                        BarberButton(
                            "Mostrar mi QR al barbero",
                            onShowQr,
                            Modifier.fillMaxWidth().padding(top = 20.dp)
                        )
                    }
                }
                (state.error ?: staff.error?.takeIf { state.qrToken == null })?.let { message ->
                    item {
                        Text(message, modifier = Modifier.padding(top = 12.dp), color = colors.error)
                    }
                }
                item {
                    BarberSectionLabel("Historial", Modifier.padding(top = 34.dp, bottom = 12.dp))
                    HorizontalDivider()
                }
                if (state.transactions.isEmpty()) {
                    item {
                        Text(
                            "Aún no tienes visitas registradas.",
                            Modifier.padding(vertical = 16.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        HorizontalDivider()
                    }
                }
                items(state.transactions, key = { "transaction-${it.id}" }) { LoyaltyHistoryRow(it) }
                item {
                    BarberSectionLabel("Reglas del club", Modifier.padding(top = 30.dp, bottom = 10.dp))
                    val rule = when {
                        free -> "Al completar $required sellos, el siguiente corte es gratis."
                        percent != null && percent in 1..99 -> "Al completar $required sellos, obtienes un $percent% de descuento."
                        else -> "Al completar $required sellos, desbloqueas tu recompensa."
                    }
                    Text(
                        "1 visita por día registra 1 sello.\n$rule\nMuestra tu QR al barbero al pagar.",
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            staff.canRegister -> {
                item {
                    BarberSectionLabel("Registro de barbería")
                    Text(
                        "Escanea el QR del cliente después del servicio para registrar un sello o canjear su recompensa.",
                        modifier = Modifier.padding(top = 10.dp, bottom = 20.dp),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    BarberButton("Escanear QR de cliente", onRegister, Modifier.fillMaxWidth())
                }
                item {
                    BarberSectionLabel("Historial de escaneos", Modifier.padding(top = 22.dp, bottom = 12.dp))
                    HorizontalDivider()
                }
                items(scans.entries, key = { it.id }) { scan ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(scan.clientName, style = MaterialTheme.typography.titleSmall)
                        if (scan.redeemed) Text("Canje de premio", style = MaterialTheme.typography.labelLarge, color = colors.primary)
                        val service = scan.serviceName ?: "Servicio sin nombre".takeUnless { scan.redeemed }
                        if (service != null) Text(service, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        scan.createdAt?.let {
                            Text(scanDate.format(Date(it)), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    HorizontalDivider()
                }
                if (scans.loading || scans.error || scans.hasMore || scans.entries.isEmpty()) {
                    item {
                        when {
                            scans.loading -> CircularProgressIndicator(Modifier.size(28.dp))
                            scans.error -> {
                                Text("No pudimos cargar el historial de escaneos.", color = colors.error)
                                OutlinedButton(onClick = viewModel::retryVerifiedScans) { Text("Reintentar") }
                            }
                            scans.hasMore -> OutlinedButton(onClick = { viewModel.loadVerifiedScans(reset = false) }) { Text("Cargar más") }
                            else -> Text("Aún no has registrado visitas ni canjes por QR.", color = colors.onSurfaceVariant)
                        }
                    }
                }
            }
            else -> item {
                Text(staff.roleError ?: "No tienes permiso para acceder a Lealtad.", color = colors.error)
            }
        }
    }
}

@Composable
private fun LoyaltyCard(progress: Int, required: Int, available: Boolean, free: Boolean, registeredToday: Boolean) {
    val colors = MaterialTheme.colorScheme
    val remaining = required - progress
    Surface(
        color = colors.background,
        border = BorderStroke(1.dp, colors.outline),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                BarberSectionLabel("Guerrero VIP Club", Modifier.weight(1f))
                Text("CLÁSICO", style = SectionLabel, color = colors.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    progress.toString(),
                    modifier = Modifier.alignByBaseline(),
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 56.sp, lineHeight = 60.sp),
                    color = colors.primary
                )
                Text(
                    "de $required sellos",
                    modifier = Modifier.alignByBaseline(),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurfaceVariant
                )
            }
            val progressMessage = when {
                available -> if (free) "Tu corte gratis está listo para canjear." else "Tienes una recompensa lista para canjear."
                remaining == 0 -> "Completaste los sellos de este ciclo."
                remaining == 1 -> if (free) "Te falta 1 corte para tu corte gratis." else "Te falta 1 corte para tu recompensa."
                free -> "Te faltan $remaining cortes para tu corte gratis."
                else -> "Te faltan $remaining cortes para tu recompensa."
            }
            Text(progressMessage, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            if (registeredToday) {
                Text("Tu visita de hoy ya quedó registrada.", style = MaterialTheme.typography.bodySmall, color = colors.primary)
            }
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                val gap = 6.dp
                val perRow = minOf(required, 7)
                val size = minOf(38.dp, (maxWidth - gap * (perRow - 1)) / perRow).coerceAtLeast(0.dp)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..required).chunked(perRow).forEach { stamps ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = if (stamps.size == perRow) Arrangement.SpaceBetween else Arrangement.spacedBy(gap)
                        ) {
                            stamps.forEach { stamp ->
                                val filled = stamp <= progress
                                val next = stamp == progress + 1 && !registeredToday
                                Box(
                                    Modifier.size(size)
                                        .then(if (filled) Modifier.background(colors.primary, CircleShape) else Modifier)
                                        .border(1.dp, if (filled || next) colors.primary else colors.outline, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        stamp == required -> Icon(
                                            Icons.Outlined.CardGiftcard,
                                            contentDescription = "Sello de recompensa",
                                            tint = if (filled) colors.onPrimary else colors.primary,
                                            modifier = Modifier.size(size * 0.54f)
                                        )
                                        filled -> Icon(
                                            Icons.Default.ContentCut,
                                            contentDescription = null,
                                            tint = colors.onPrimary,
                                            modifier = Modifier.size(size * 0.53f)
                                        )
                                        next -> Text("+1", color = colors.primary, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        if (free) "GRATIS" else "PREMIO",
                        Modifier.align(Alignment.End),
                        style = SectionLabel,
                        color = colors.primary
                    )
                }
            }
        }
    }
}

internal fun rewardName(percent: Int): String = when (percent) {
    100 -> "Corte gratis"
    in 1..99 -> "$percent% de descuento"
    else -> "Recompensa"
}

@Composable
private fun LoyaltyRewardTicket(
    title: String,
    detail: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(colors.primary.copy(alpha = 0.22f), colors.surface)))
            .border(1.dp, colors.primary.copy(alpha = 0.65f), shape).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CardGiftcard, contentDescription = null, tint = colors.primary)
            Text(title, style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
        }
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Button(onClick = onAction, enabled = enabled, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(action)
        }
    }
}

@Composable
private fun DuplicateLoyaltyVisit(clientName: String, lastVisitMillis: Long?) {
    val colors = MaterialTheme.colorScheme
    var acknowledged by remember(clientName, lastVisitMillis) { mutableStateOf(false) }
    val lastVisitTime = remember(lastVisitMillis) {
        lastVisitMillis?.let {
            DateFormat.getTimeInstance(DateFormat.SHORT, Locale.forLanguageTag("es-SV"))
                .apply { timeZone = TimeZone.getTimeZone(LoyaltyRepository.TIME_ZONE) }.format(Date(it))
        }
    }
    Surface(
        color = colors.primary.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = colors.primary)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Visita ya registrada hoy", style = MaterialTheme.typography.titleSmall)
                Text("Podrá sumar otro sello mañana.", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    if (!acknowledged) {
        val time = lastVisitTime?.let { " a las $it" }.orEmpty()
        AlertDialog(
            onDismissRequest = { acknowledged = true },
            icon = { Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = colors.primary) },
            title = { Text("Visita ya registrada hoy") },
            text = { Text("$clientName ya sumó un sello$time. Podrá sumar otro a partir de la medianoche de El Salvador.") },
            confirmButton = { TextButton(onClick = { acknowledged = true }) { Text("Entendido") } }
        )
    }
}

@Composable
private fun LoyaltyHistoryRow(item: LoyaltyTransaction) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                when (item.type) {
                    "EARN" -> item.serviceName ?: "Corte registrado"
                    "REWARD_UNLOCKED" -> "Recompensa desbloqueada"
                    "REWARD_REDEEMED" -> "Recompensa canjeada"
                    else -> "Ajuste de lealtad"
                },
                style = MaterialTheme.typography.titleLarge
            )
            val date = item.createdAtMillis?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) }
                ?: "Fecha en proceso"
            Text(
                text = listOfNotNull(date, item.barberName?.takeIf { it.isNotBlank() }?.let { "Barbero: $it" }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
        if (item.visits > 0) {
            Text(
                "+${item.visits} ${if (item.visits == 1) "sello" else "sellos"}",
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary
            )
        }
    }
    HorizontalDivider()
}

@Composable
fun LoyaltyRegisterScreen(
    onBack: () -> Unit,
    viewModel: LoyaltyViewModel = hiltViewModel()
) {
    val state by viewModel.staff.collectAsStateWithLifecycle()
    val clientScroll = if (state.client != null) Modifier.verticalScroll(rememberScrollState()) else Modifier

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        ScreenTopBar(
            title = if (state.client?.availableRewards?.isNotEmpty() == true || state.rewardRedeemed) "Canje de Lealtad"
            else "Registrar visita de lealtad",
            onBack = onBack
        )
        Column(
            Modifier
                .fillMaxSize()
                .weight(1f)
                .then(clientScroll)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.verifyingRole) {
                Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = BronzeAccent) }
                return@Column
            }
            if (!state.canRegister) {
                Text(
                    text = state.roleError ?: "Solo las cuentas BARBER o ADMIN pueden registrar sellos de Lealtad.",
                    color = MaterialTheme.colorScheme.error
                )
                OutlinedButton(onClick = onBack) { Text("Volver") }
                return@Column
            }

            when {
                state.completed != null -> {
                    val result = state.completed!!
                    Surface(
                        color = PetrolSlate,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = if (state.rewardRedeemed) "Premio validado" else "Visita registrada",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = BronzeLight
                            )
                            Text(
                                text = "${result.name} · ${result.progress} de ${result.requiredVisits} sellos",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PureWhite
                            )

                            val milestoneFeedback = when {
                                state.rewardRedeemed -> "El canje quedó registrado y la tarjeta nueva ya está activa."
                                result.availableRewards.isNotEmpty() ->
                                    "Completó los ${result.requiredVisits} sellos. Premio disponible: ${rewardName(result.availableRewards.first().discountPercent)}."
                                else -> "Sellos para desbloquear el premio: ${(result.requiredVisits - result.progress).coerceAtLeast(0)}."
                            }
                            Text(milestoneFeedback, color = BronzeAccent, fontWeight = FontWeight.Medium)
                        }
                    }

                    Button(
                        onClick = viewModel::scanAnother,
                        colors = ButtonDefaults.buttonColors(containerColor = BronzeAccent, contentColor = DeepPetrol),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) {
                        Text("Escanear a otro cliente", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Finalizar")
                    }
                }
                state.client == null -> {
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        LoyaltyQrScanner(onCode = viewModel::lookup, modifier = Modifier.fillMaxSize())
                    }
                    Text(
                        text = if (state.loadingClient) "Validando QR del cliente..." else "Apunta la cámara al código QR de Lealtad del cliente",
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                        color = PureWhite
                    )
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
                }
                else -> {
                    val client = state.client!!

                    // Customer Header Card
                    Card(
                        colors = CardDefaults.cardColors(containerColor = PetrolSlate),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Cliente identificado:", style = MaterialTheme.typography.labelMedium, color = BronzeLight)
                            Text(client.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = PureWhite)
                            Text("Progreso actual: ${client.progress} / ${client.requiredVisits} cortes", fontWeight = FontWeight.SemiBold, color = BronzeAccent)
                        }
                    }

                    val reward = client.availableRewards.firstOrNull()
                    if (reward != null) {
                        LoyaltyRewardTicket(
                            title = rewardName(reward.discountPercent),
                            detail = "Al validar el premio, se registrará el canje y comenzará una tarjeta nueva.",
                            action = if (state.loadingClient) "Validando…" else "Validar premio",
                            enabled = !state.loadingClient,
                            onAction = { viewModel.redeem(reward.id) }
                        )
                        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        OutlinedButton(onClick = viewModel::scanAnother, enabled = !state.loadingClient) { Text("Escanear otro QR") }
                        return@Column
                    }

                    if (client.alreadyRegisteredToday) {
                        DuplicateLoyaltyVisit(client.name, client.lastVisitMillis)
                        OutlinedButton(onClick = viewModel::scanAnother) { Text("Escanear otro QR") }
                        return@Column
                    }

                    val servicesViewModel: ServicesViewModel = hiltViewModel()
                    val catalog by servicesViewModel.uiState.collectAsStateWithLifecycle()
                    var selectedService by remember(client.clientId) { mutableStateOf<String?>(null) }

                    when {
                        catalog.isLoading -> Text("Cargando servicios…", color = BronzeLight)
                        catalog.services.isEmpty() -> {
                            val error = catalog.errorMessage
                            Text(
                                text = error ?: "No hay servicios activos para registrar la visita.",
                                color = if (error == null) BronzeLight else MaterialTheme.colorScheme.error
                            )
                            OutlinedButton(onClick = servicesViewModel::loadServices) { Text("Reintentar") }
                        }
                        else -> {
                            Text("Selecciona el servicio de hoy (+1 sello):", fontWeight = FontWeight.Bold, color = PureWhite)
                            catalog.services.forEach { service ->
                                val isSelected = selectedService == service.id
                                OutlinedButton(
                                    onClick = { selectedService = service.id },
                                    enabled = !state.loadingClient,
                                    colors = if (isSelected) ButtonDefaults.outlinedButtonColors(containerColor = BronzeAccent.copy(alpha = 0.2f)) else ButtonDefaults.outlinedButtonColors(),
                                    border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) BronzeAccent else SteelPetrol),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = (if (isSelected) "✓ " else "") + service.name,
                                        color = if (isSelected) BronzeLight else PureWhite,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }

                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

                    val serviceToConfirm = catalog.services.find { it.id == selectedService }?.id
                    val canConfirm = serviceToConfirm != null && !catalog.isLoading && !state.loadingClient
                    Button(
                        onClick = { serviceToConfirm?.let(viewModel::confirm) },
                        enabled = canConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BronzeAccent,
                            contentColor = DeepPetrol,
                            disabledContainerColor = PetrolSlate,
                            disabledContentColor = TextSecondaryDark
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                    ) {
                        Text(
                            text = if (state.loadingClient) "Registrando visita…" else "Confirmar +1 Sello de Visita",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = viewModel::scanAnother,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cancelar / Escanear otro")
                    }
                }
            }
        }
    }
}
