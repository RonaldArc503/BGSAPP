package com.ronaldcolocho.guerrerobarbershop.presentation.loyalty

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.ronaldcolocho.guerrerobarbershop.R
import com.ronaldcolocho.guerrerobarbershop.data.repository.LoyaltyRepository
import com.ronaldcolocho.guerrerobarbershop.data.repository.LoyaltyState
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberScreenTitle
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberSectionLabel
import com.ronaldcolocho.guerrerobarbershop.presentation.theme.PriceStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun LoyaltyQrScreen(
    onBack: () -> Unit,
    viewModel: LoyaltyViewModel
) {
    val state by viewModel.loyalty.collectAsStateWithLifecycle()
    val staff by viewModel.staff.collectAsStateWithLifecycle()
    LaunchedEffect(staff.canShowQr, state.loading, state.qrToken) {
        if (staff.canShowQr && !state.loading && state.qrToken == null) viewModel.ensureQr()
    }

    LoyaltyQrContent(state = state, staff = staff, onBack = onBack, onRetry = viewModel::ensureQr)
}

@Composable
internal fun LoyaltyQrContent(
    state: LoyaltyState,
    staff: LoyaltyStaffState,
    onBack: () -> Unit,
    onRetry: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        Column(Modifier.safeDrawingPadding()) {
            IconButton(onClick = onBack, modifier = Modifier.padding(start = 10.dp, top = 6.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Regresar", tint = colors.onBackground)
            }
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 12.dp)
            ) {
                val account = state.account
                val rewardId = account?.availableRewardId
                val claim = staff.canShowQr && rewardId != null
                if (!claim) BarberScreenTitle("Mi QR")
                when {
                    staff.verifyingRole -> Box(
                        Modifier.fillMaxWidth().height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                    !staff.canShowQr -> Text(
                        "El QR de Lealtad es exclusivo para cuentas de clientes. Los barberos y administradores registran las visitas escaneando el QR del cliente.",
                        modifier = Modifier.padding(top = 12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    else -> {
                        val token = state.qrToken.orEmpty()
                        val error = state.error ?: staff.error
                        val required = (account?.requiredVisits ?: LoyaltyRepository.DEFAULT_REQUIRED_VISITS).coerceAtLeast(1)
                        val percent = state.rewards.firstOrNull { it.id == rewardId }?.discountPercent
                            ?: account?.rewardPercent
                        if (claim) {
                            RewardClaimHeader(rewardName(percent ?: 0), required, Modifier.padding(bottom = 16.dp))
                        } else {
                            Text(
                                "Muéstralo a tu barbero al pagar.",
                                modifier = Modifier.padding(top = 8.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                        if (token.isNotBlank() || error == null) {
                            LoyaltyQrCard(
                                token = token,
                                claim = claim,
                                modifier = Modifier.padding(top = if (claim) 0.dp else 30.dp)
                            )
                        }
                        if (!claim) StampProgress(
                            completed = account?.completedVisits ?: 0,
                            required = required,
                            modifier = Modifier.padding(top = 28.dp)
                        )
                        error?.let {
                            Text(it, Modifier.padding(top = 16.dp), color = colors.error)
                            if (token.isBlank()) OutlinedButton(onClick = onRetry) { Text("Reintentar") }
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onBack,
                shape = RectangleShape,
                border = BorderStroke(1.dp, colors.primary),
                modifier = Modifier.fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp)
                    .heightIn(min = 48.dp)
            ) {
                Text("Volver al Club")
            }
        }
    }
}

@Composable
private fun RewardClaimHeader(title: String, required: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) { reveal.animateTo(1f, tween(durationMillis = 520)) }
    Column(
        modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            Modifier.graphicsLayer {
                val scale = 0.7f + 0.3f * reveal.value
                scaleX = scale
                scaleY = scale
                alpha = 0.5f + reveal.value / 2f
            }.size(58.dp).background(colors.primary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.CardGiftcard, contentDescription = null, tint = colors.onPrimary)
        }
        Text(title, style = MaterialTheme.typography.headlineMedium, color = colors.primary)
        Text("¡Completaste tus $required sellos!", textAlign = TextAlign.Center)
        if (required <= 12) {
            Row(Modifier.widthIn(max = 360.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(required) {
                    Box(Modifier.weight(1f).aspectRatio(1f).background(colors.primary, CircleShape), Alignment.Center) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.onPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun LoyaltyQrCard(token: String, claim: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.background,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, colors.outline)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!claim) Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BarberSectionLabel("Guerrero VIP Club", Modifier.weight(1f))
                GuerreroMonogram()
            }
            Box(
                Modifier.widthIn(max = if (claim) 224.dp else 272.dp).fillMaxWidth().aspectRatio(1f),
                contentAlignment = Alignment.Center
            ) {
                key(token) {
                    val bitmap by produceState<ImageBitmap?>(initialValue = null) {
                        if (token.isNotBlank()) {
                            value = withContext(Dispatchers.Default) { qrBitmap(token).asImageBitmap() }
                        }
                    }
                    val qr = bitmap
                    if (qr == null) {
                        CircularProgressIndicator()
                    } else {
                        Image(
                            bitmap = qr,
                            contentDescription = "Código QR de Lealtad",
                            modifier = Modifier.fillMaxSize(),
                            filterQuality = FilterQuality.None
                        )
                    }
                }
            }
            Text(
                if (claim) "Muéstrale este QR al barbero para validar tu premio."
                else "Muéstrale este QR al barbero para registrar tu visita.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun GuerreroMonogram() {
    val logo = ImageBitmap.imageResource(R.drawable.logo_guerrero_barber_shop)
    val monogram = remember(logo) {
        // Crop the monogram from the bundled wordmark, accounting for Android resource density.
        val scale = logo.width / 571f
        val size = (260 * scale).roundToInt()
        BitmapPainter(
            image = logo,
            srcOffset = IntOffset((150 * scale).roundToInt(), (21 * scale).roundToInt()),
            srcSize = IntSize(size, size)
        )
    }
    Icon(
        painter = monogram,
        contentDescription = null,
        modifier = Modifier.size(32.dp).clip(CircleShape),
        tint = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun StampProgress(completed: Int, required: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val progress = completed.coerceIn(0, required)
    val segmentCount = required.coerceAtMost(14)
    val filled = (progress.toLong() * segmentCount / required).toInt()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Tus sellos", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Text("$progress de $required", style = PriceStyle, color = colors.primary)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(segmentCount) { index ->
                val segment = Modifier.weight(1f).height(5.dp)
                Box(
                    if (index < filled) segment.background(colors.primary)
                    else segment.border(1.dp, colors.onSurfaceVariant.copy(alpha = 0.7f))
                )
            }
        }
    }
}

private fun qrBitmap(token: String): Bitmap {
    val matrix = QRCodeWriter().encode("GBL1:$token", BarcodeFormat.QR_CODE, 512, 512)
    val pixels = IntArray(matrix.width * matrix.height) { index ->
        if (matrix[index % matrix.width, index / matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).also { bitmap ->
        bitmap.setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
    }
}
