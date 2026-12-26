package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.AppPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun GooglePlacesSetupDialog(
    preferences: AppPreferences,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var apiKey by remember { mutableStateOf(preferences.googlePlacesApiKey) }
    val trimmed = apiKey.trim()
    val isValid = trimmed.isEmpty() || trimmed.length >= 20

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Google Places (Photos & Reviews)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Add a Google Places API (New) key to load live Google Maps photos, ratings, opening hours, and reviews when you tap a place. Leave blank to use free Wikipedia and Wikimedia Commons data instead.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("Places API Key (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    isError = !isValid,
                    supportingText = if (!isValid) {
                        { Text("Key looks too short — check and try again.") }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = isValid,
                onClick = {
                    onSave(trimmed)
                    onDismiss()
                },
            ) {
                Text(if (trimmed.isEmpty()) "Clear" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
