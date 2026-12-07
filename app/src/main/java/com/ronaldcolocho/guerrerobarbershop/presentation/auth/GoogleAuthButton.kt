package com.ronaldcolocho.guerrerobarbershop.presentation.auth

import android.content.pm.ApplicationInfo
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.ronaldcolocho.guerrerobarbershop.R
import kotlinx.coroutines.launch

private val GoogleSans = FontFamily(Font(R.font.google_sans_medium, FontWeight.Medium))

@Composable
internal fun GoogleAuthButton(
    label: String,
    onToken: suspend (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var requesting by remember { mutableStateOf(false) }

    OutlinedButton(
        onClick = {
            if (requesting) return@OutlinedButton
            requesting = true
            scope.launch {
                try {
                    val option = GetSignInWithGoogleOption.Builder(
                        context.getString(R.string.default_web_client_id)
                    ).build()
                    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                    val credential = CredentialManager.create(context).getCredential(context, request).credential
                    if (credential is CustomCredential &&
                        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                    ) {
                        onToken(GoogleIdTokenCredential.createFrom(credential.data).idToken)
                    } else {
                        onError("No pudimos leer la cuenta de Google. Intenta nuevamente.")
                    }
                } catch (_: GetCredentialCancellationException) {
                    // The system account chooser was dismissed.
                } catch (_: NoCredentialException) {
                    onError("No hay una cuenta de Google disponible. Agrega una en los ajustes de Android.")
                } catch (error: GetCredentialException) {
                    if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                        val status = Regex("""^\[?(\d{1,5})[:\]]""")
                            .find(error.message.orEmpty())?.groupValues?.get(1) ?: "unknown"
                        Log.w("GuerreroGoogleAuth", "Credential Manager: ${error.javaClass.simpleName}, status=$status")
                    }
                    onError("No pudimos abrir el acceso con Google. Intenta nuevamente.")
                } catch (_: GoogleIdTokenParsingException) {
                    onError("No pudimos leer la cuenta de Google. Intenta nuevamente.")
                } finally {
                    requesting = false
                }
            }
        },
        enabled = enabled && !requesting,
        modifier = modifier.heightIn(min = 48.dp),
        shape = CircleShape,
        border = BorderStroke(1.dp, Color(0xFF747775)),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.White,
            contentColor = Color(0xFF1F1F1F),
            disabledContainerColor = Color(0xFFE5E7EB),
            disabledContentColor = Color(0xFF41464C)
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.google_mark),
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = if (requesting) "Un momento…" else label,
                modifier = Modifier.weight(1f),
                fontFamily = GoogleSans,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.width(20.dp))
        }
    }
}
