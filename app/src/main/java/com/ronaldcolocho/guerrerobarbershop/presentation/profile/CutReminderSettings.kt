package com.ronaldcolocho.guerrerobarbershop.presentation.profile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ronaldcolocho.guerrerobarbershop.notifications.CutReminderNotifications
import com.ronaldcolocho.guerrerobarbershop.notifications.CutReminderRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class CutReminderSettingsViewModel @Inject constructor(val repository: CutReminderRepository) : ViewModel()

@Composable
fun CutReminderSettings(viewModel: CutReminderSettingsViewModel = hiltViewModel()) {
    val repository = viewModel.repository
    val state by repository.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val colors = MaterialTheme.colorScheme
    var permitted by remember { mutableStateOf(CutReminderNotifications.permitted(context)) }
    var permissionDenied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permitted = granted && CutReminderNotifications.permitted(context)
        permissionDenied = !permitted
        if (permitted) repository.enable()
    }
    DisposableEffect(owner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permitted = CutReminderNotifications.permitted(context)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CutReminderSetting(
            checked = state.active || state.activating,
            enabled = !state.loading || state.active || state.activating,
            onChange = { enabled ->
                permissionDenied = false
                when {
                    !enabled -> repository.pause()
                    CutReminderNotifications.permitted(context) -> repository.enable()
                    Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
                        context, Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED -> launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else -> permissionDenied = true
                }
            }
        )
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        val status = when {
            state.activating -> "Activando recordatorios…"
            state.pausePending -> "Pausados en este teléfono. La pausa de tu cuenta se sincronizará cuando haya conexión."
            else -> null
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
        state.error?.let {
            Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = repository::refresh) { Text("Reintentar") }
        }
        if (permissionDenied || (state.active && !permitted)) {
            Text(
                "Android tiene bloqueadas estas notificaciones. Puedes permitirlas desde los ajustes.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            TextButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }) { Text("Abrir ajustes de notificaciones") }
        }
    }
}

@Composable
internal fun CutReminderSetting(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Recordatorios de corte", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onChange,
            modifier = Modifier.semantics { contentDescription = "Recordatorios de corte" },
            colors = SwitchDefaults.colors(
                uncheckedThumbColor = colors.onSurfaceVariant,
                uncheckedBorderColor = colors.onSurfaceVariant.copy(alpha = 0.7f),
                uncheckedTrackColor = Color.Transparent
            )
        )
    }
    Text(
        "Te avisamos los días 6, 7, 8 y 11 después de un corte confirmado. Luego paramos hasta el siguiente.",
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant
    )
}
