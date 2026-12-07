package com.ronaldcolocho.guerrerobarbershop.presentation.profile

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.ronaldcolocho.guerrerobarbershop.presentation.auth.AuthViewModel
import com.ronaldcolocho.guerrerobarbershop.presentation.auth.GoogleAuthButton
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberBackButton
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberScreenTitle
import com.ronaldcolocho.guerrerobarbershop.presentation.common.BarberSectionLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onSecurity: () -> Unit,
    onAppearance: () -> Unit,
    onHelp: () -> Unit,
    onLogout: () -> Unit,
    viewModel: AuthViewModel = hiltViewModel()
) {
    val auth by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsContent(
        onBack = onBack,
        onSecurity = onSecurity,
        onAppearance = onAppearance,
        onHelp = onHelp,
        onLogout = { viewModel.logout(onLogout) },
        reminders = if (auth.user?.role.equals("client", ignoreCase = true)) {
            { CutReminderSettings() }
        } else null
    )
}

@Composable
internal fun SettingsContent(
    onBack: () -> Unit,
    onSecurity: () -> Unit,
    onAppearance: () -> Unit,
    onHelp: () -> Unit,
    onLogout: () -> Unit,
    reminders: (@Composable () -> Unit)?
) {
    val colors = MaterialTheme.colorScheme
    SettingsPage(
        title = "Configuración",
        onBack = onBack,
        footer = {
            OutlinedButton(
                onClick = onLogout,
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp)
                    .heightIn(min = 48.dp),
                shape = RectangleShape,
                border = BorderStroke(1.dp, colors.outline),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error)
            ) {
                Text("Cerrar sesión")
            }
        }
    ) {
        if (reminders != null) {
            SettingsSection("Notificaciones")
            reminders()
            HorizontalDivider()
        }

        SettingsSection("Cuenta y app")
        SettingsLink("Seguridad y privacidad", onSecurity)
        SettingsLink("Tema y apariencia", onAppearance)

        SettingsSection("Ayuda")
        SettingsLink("Preguntas frecuentes", onHelp)
    }
}

@Composable
fun SettingsSecurityScreen(onBack: () -> Unit, viewModel: AuthViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val user = auth.currentUser
    val email = user?.email
    val scope = rememberCoroutineScope()
    var confirm by rememberSaveable { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var feedback by rememberSaveable { mutableStateOf<String?>(null) }
    var googleLinked by remember(user?.uid) {
        mutableStateOf(user?.providerData?.any { it.providerId == GoogleAuthProvider.PROVIDER_ID } == true)
    }
    val colors = MaterialTheme.colorScheme

    SettingsPage("Seguridad y privacidad", onBack) {
        SettingsSection("Cuenta")
        if (!email.isNullOrBlank()) {
            Text(
                email,
                modifier = Modifier.padding(vertical = 14.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            SettingsLink(
                title = if (sending) "Enviando enlace…" else "Restablecer contraseña",
                onClick = { confirm = true },
                enabled = !sending
            )
        }
        if (googleLinked) {
            Text("Google vinculado", modifier = Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodySmall)
        } else if (user != null) {
            GoogleAuthButton(
                label = "Vincular Google",
                onToken = { token ->
                    viewModel.linkGoogle(user.uid, token).fold(
                        onSuccess = { googleLinked = true; feedback = "Tu cuenta de Google quedó vinculada." },
                        onFailure = { feedback = it.message ?: "No pudimos vincular Google." }
                    )
                },
                onError = { feedback = it },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
        }
        feedback?.let {
            Text(it, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }

        SettingsSection("Privacidad")
        Text(
            "Las fotos de Mis cortes aparecen en tu historial. Al publicar una en El Muro, otros clientes pueden verla junto con tu nombre. Puedes retirarla desde Mis cortes.",
            modifier = Modifier.padding(vertical = 16.dp),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
        SettingsLink("Permisos de la aplicación", {
            try {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            } catch (_: ActivityNotFoundException) {
                feedback = "Abre los ajustes de Android para gestionar los permisos de la app."
            }
        })
    }

    if (confirm && !email.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Restablecer contraseña") },
            text = { Text("Enviaremos un enlace a $email para que puedas elegir una nueva contraseña.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    if (sending || auth.currentUser?.email != email) return@TextButton
                    sending = true
                    feedback = null
                    scope.launch {
                        try {
                            auth.sendPasswordResetEmail(email).await()
                            feedback = "Enlace enviado. Revisa tu correo."
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            feedback = "No pudimos enviar el enlace. Intenta nuevamente."
                        } finally {
                            sending = false
                        }
                    }
                }) { Text("Enviar enlace") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
fun SettingsAppearanceScreen(onBack: () -> Unit, highContrast: Boolean, onHighContrastChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    var displayUnavailable by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    SettingsPage("Tema y apariencia", onBack) {
        SettingsSection("Tema")
        Text(
            "Marfil y bronce oscuro",
            modifier = Modifier.padding(vertical = 16.dp),
            style = MaterialTheme.typography.titleLarge
        )
        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().toggleable(highContrast, role = Role.Switch, onValueChange = onHighContrastChange)
                .heightIn(min = 60.dp).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Contraste alto")
                Text("Aclara los textos secundarios y los bordes.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Switch(checked = highContrast, onCheckedChange = null)
        }
        HorizontalDivider()
        SettingsLink("Tamaño de texto y pantalla", {
            try {
                context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                displayUnavailable = true
            }
        })
        if (displayUnavailable) {
            Text(
                "Puedes ajustar el tamaño de letra desde los ajustes de pantalla de Android.",
                modifier = Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SettingsHelpScreen(onBack: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf<Int?>(null) }
    val colors = MaterialTheme.colorScheme
    SettingsPage("Preguntas frecuentes", onBack) {
        SettingsSection("Ayuda")
        listOf(
            "¿Dónde veo mis fotos y cuándo puedo agregar más?" to
                "En Perfil, abre Mis cortes. Puedes guardar hasta 3 fotos por semana. La semana empieza el lunes en El Salvador.",
            "¿Cómo publico o retiro una foto?" to
                "Abre una semana en Mis cortes, mantén presionada la foto y toca Publicar. Para quitarla de El Muro, vuelve a seleccionarla y toca Retirar.",
            "¿Cómo registro un sello de lealtad?" to
                "Entra al Club de Lealtad, abre Mi QR y muéstraselo a tu barbero al pagar.",
            "¿Cuándo recibo recordatorios de corte?" to
                "Puedes activarlos en Configuración. Se envían los días 6, 7, 8 y 11 después de un corte confirmado."
        ).forEachIndexed { index, (question, answer) ->
            SettingsLink(question, { expanded = if (expanded == index) null else index })
            if (expanded == index) {
                Text(
                    answer,
                    modifier = Modifier.padding(vertical = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.safeDrawingPadding()) {
            BarberBackButton(onBack)
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 24.dp)
            ) {
                BarberScreenTitle(title)
                content()
            }
            footer?.invoke()
        }
    }
}

@Composable
private fun SettingsSection(title: String) {
    BarberSectionLabel(title, Modifier.padding(top = 28.dp, bottom = 8.dp))
    HorizontalDivider()
}

@Composable
private fun SettingsLink(title: String, onClick: () -> Unit, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, Modifier.size(16.dp), tint = colors.primary)
    }
    HorizontalDivider()
}
