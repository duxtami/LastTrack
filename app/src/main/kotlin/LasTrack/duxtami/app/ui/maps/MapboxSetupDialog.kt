package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.R
import LasTrack.duxtami.app.core.model.AppPreferences
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun MapboxSetupDialog(
    preferences: AppPreferences,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val bundledToken = context.getString(R.string.mapbox_access_token).trim()
    var token by remember { mutableStateOf(preferences.mapboxAccessToken.ifBlank { bundledToken }) }
    var style by remember { mutableStateOf(preferences.mapboxStyleUri) }
    var revealToken by remember { mutableStateOf(false) }
    val trimmedToken = token.trim()
    val trimmedStyle = style.trim()
    val tokenError = MapboxRequests.tokenIssue(trimmedToken)
    val validToken = MapboxRequests.validToken(trimmedToken)
    val validStyle = MapboxRequests.validStyleUri(trimmedStyle)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mapbox & Studio") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Enter a public Mapbox token (pk.…) from account.mapbox.com for Satellite, 3D terrain, and Studio styles. Usage limits apply to your Mapbox account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Public access token (pk.…)") },
                    visualTransformation = if (revealToken) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    isError = tokenError != null,
                    supportingText = tokenError?.let { message -> { Text(message) } },
                    trailingIcon = {
                        Row {
                            IconButton(onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val pasted = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                                if (!pasted.isNullOrBlank()) token = pasted
                            }) {
                                Icon(Icons.Filled.ContentPaste, contentDescription = "Paste token")
                            }
                            IconButton(onClick = { revealToken = !revealToken }) {
                                Icon(
                                    if (revealToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (revealToken) "Hide token" else "Show token",
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = style,
                    onValueChange = { style = it },
                    label = { Text("Studio style URI (optional)") },
                    placeholder = { Text("mapbox://styles/username/style-id") },
                    singleLine = true,
                    isError = !validStyle,
                    supportingText = {
                        Text(
                            if (validStyle) "Leave blank to use built-in Mapbox Standard."
                            else "Use the published mapbox://styles/username/style-id URI.",
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (preferences.mapboxAccessToken.isNotBlank()) {
                    TextButton(onClick = {
                        onSave("", "")
                        onDismiss()
                    }) {
                        Text("Clear saved token", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = validToken && validStyle,
                onClick = {
                    onSave(trimmedToken, trimmedStyle)
                    onDismiss()
                },
            ) {
                Text("Connect")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
