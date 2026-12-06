package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.AppPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun MapboxSetupDialog(preferences: AppPreferences, onSave: (String, String) -> Unit, onDismiss: () -> Unit) {
    var token by remember { mutableStateOf(preferences.mapboxAccessToken) }
    var style by remember { mutableStateOf(preferences.mapboxStyleUri) }
    val validToken = token.trim().startsWith("pk.")
    val validStyle = style.isBlank() || style.trim().startsWith("mapbox://styles/")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mapbox & Studio") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Connect your Mapbox account with a public access token to use vector maps, 3D buildings and terrain. You can also paste a published Studio style URI.")
                OutlinedTextField(
                    value = token, onValueChange = { token = it },
                    label = { Text("Public access token (pk.…)") },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = style, onValueChange = { style = it },
                    label = { Text("Studio style URI (optional)") },
                    placeholder = { Text("mapbox://styles/username/style-id") },
                    isError = !validStyle, modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = validToken && validStyle, onClick = { onSave(token.trim(), style.trim()); onDismiss() }) { Text("Connect") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}
