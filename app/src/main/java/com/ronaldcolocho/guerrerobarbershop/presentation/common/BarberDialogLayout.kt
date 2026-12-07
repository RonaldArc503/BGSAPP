package com.ronaldcolocho.guerrerobarbershop.presentation.common

import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntRect
import kotlin.math.roundToInt

@Composable
internal fun BarberDialogLayout(
    windowManager: WindowManager?,
    background: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    val dialogView = LocalView.current
    var safeArea by remember(windowManager) { mutableStateOf(windowManager.viewerSafeArea()) }
    var viewport by remember { mutableStateOf<IntRect?>(null) }

    DisposableEffect(dialogView, windowManager) {
        val observer = dialogView.viewTreeObserver
        val update = ViewTreeObserver.OnGlobalLayoutListener { safeArea = windowManager.viewerSafeArea() }
        observer.addOnGlobalLayoutListener(update)
        onDispose {
            if (observer.isAlive) observer.removeOnGlobalLayoutListener(update)
        }
    }

    val safe = safeArea
    val bounds = viewport
    // The dialog may already be below the status bar while extending behind navigation.
    val safePadding = if (safe != null && bounds != null) with(LocalDensity.current) {
        Modifier.absolutePadding(
            left = (safe.left - bounds.left).coerceIn(0, bounds.width).toDp(),
            top = (safe.top - bounds.top).coerceIn(0, bounds.height).toDp(),
            right = (bounds.right - safe.right).coerceIn(0, bounds.width).toDp(),
            bottom = (bounds.bottom - safe.bottom).coerceIn(0, bounds.height).toDp()
        )
    } else Modifier.safeDrawingPadding()

    Box(
        Modifier.fillMaxSize().background(background)
            .onGloballyPositioned { coordinates ->
                val position = coordinates.positionOnScreen()
                if (position.x.isFinite() && position.y.isFinite()) {
                    val left = position.x.roundToInt()
                    val top = position.y.roundToInt()
                    viewport = IntRect(left, top, left + coordinates.size.width, top + coordinates.size.height)
                }
            }
    ) {
        Column(Modifier.fillMaxSize().then(safePadding), content = content)
    }
}

private fun WindowManager?.viewerSafeArea(): IntRect? {
    val metrics = this?.currentWindowMetrics ?: return null
    val bounds = metrics.bounds
    val bars = metrics.windowInsets.getInsetsIgnoringVisibility(
        WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
    )
    return IntRect(bounds.left + bars.left, bounds.top + bars.top, bounds.right - bars.right, bounds.bottom - bars.bottom)
}
