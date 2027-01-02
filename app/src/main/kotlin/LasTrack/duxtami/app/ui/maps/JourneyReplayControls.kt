package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.ReplayCameraMode
import LasTrack.duxtami.app.core.model.ReplayVehicle
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.Locale

@Composable
fun JourneyReplayControls(
    isPlaying: Boolean,
    progress: Float,
    speed: Float,
    elapsedMillis: Long,
    durationMillis: Long,
    cameraMode: ReplayCameraMode,
    vehicle: ReplayVehicle,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onCameraModeChange: (ReplayCameraMode) -> Unit,
    onVehicleChange: (ReplayVehicle) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    recordedTiming: Boolean = false,
) {
    Surface(
        modifier = modifier.widthIn(max = 560.dp).fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledIconButton(onClick = onPlayPause, enabled = durationMillis > 0L) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause replay" else "Play replay",
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Journey replay",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = (if (recordedTiming) "Recorded timing · " else "Simulated timing · ") +
                            "${replayClock(elapsedMillis)} / ${replayClock(durationMillis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Close replay")
                }
            }
            Slider(
                value = progress.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
                onValueChange = onSeek,
                enabled = durationMillis > 0L,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Replay position" },
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReplayOptionMenu(
                    value = cameraMode,
                    options = ReplayCameraMode.entries,
                    label = { mode ->
                        when (mode) {
                            ReplayCameraMode.TOP -> "Top"
                            ReplayCameraMode.FOLLOW -> "Follow"
                            ReplayCameraMode.ORBIT -> "Orbit"
                        }
                    },
                    icon = Icons.Filled.Videocam,
                    description = "Replay camera",
                    onSelect = onCameraModeChange,
                )
                ReplayOptionMenu(
                    value = vehicle,
                    options = ReplayVehicle.entries,
                    label = { selected ->
                        when (selected) {
                            ReplayVehicle.ARROW -> "Arrow"
                            ReplayVehicle.TRAIN -> "Train"
                            ReplayVehicle.CAR -> "Car"
                            ReplayVehicle.BIKE -> "Bike"
                            ReplayVehicle.WALK -> "Walk"
                        }
                    },
                    icon = when (vehicle) {
                        ReplayVehicle.ARROW -> Icons.Filled.NearMe
                        ReplayVehicle.TRAIN -> Icons.Filled.Train
                        ReplayVehicle.CAR -> Icons.Filled.DirectionsCar
                        ReplayVehicle.BIKE -> Icons.Filled.TwoWheeler
                        ReplayVehicle.WALK -> Icons.Filled.DirectionsWalk
                    },
                    description = "Replay vehicle",
                    onSelect = onVehicleChange,
                )
                ReplayOptionMenu(
                    value = speed,
                    options = listOf(0.5f, 1f, 2f, 5f, 10f, 30f, 60f, 120f, 300f),
                    label = { selected ->
                        NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 }.format(selected) + "×"
                    },
                    icon = Icons.Filled.Speed,
                    description = "Replay speed",
                    onSelect = onSpeedChange,
                )
            }
        }
    }
}

@Composable
private fun <Option> ReplayOptionMenu(
    value: Option,
    options: List<Option>,
    label: (Option) -> String,
    icon: ImageVector,
    description: String,
    onSelect: (Option) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AssistChip(
            onClick = { expanded = true },
            label = { Text(label(value)) },
            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
            modifier = Modifier.semantics { contentDescription = "$description: ${label(value)}" },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                    trailingIcon = {
                        if (option == value) Icon(Icons.Filled.Check, contentDescription = "Selected")
                    },
                )
            }
        }
    }
}

private fun replayClock(milliseconds: Long): String {
    val seconds = milliseconds.coerceAtLeast(0L) / 1000L
    return if (seconds >= 3600L) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600L, seconds / 60L % 60L, seconds % 60L)
    } else {
        String.format(Locale.getDefault(), "%d:%02d", seconds / 60L, seconds % 60L)
    }
}
