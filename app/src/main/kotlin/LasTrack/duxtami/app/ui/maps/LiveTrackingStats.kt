package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.ui.common.Formatters
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Timer
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * Top floating live tracking cockpit chip displaying REC/PAUSED status, distance, duration,
 * and optional live speed & elevation readouts.
 */
@Composable
fun LiveTrackingStats(
    distanceMeters: Double,
    durationMillis: Long,
    recordingStatus: RecordingStatus,
    modifier: Modifier = Modifier,
    speedKmh: Double? = null,
    elevationMeters: Double? = null,
) {
    val isVisible = recordingStatus != RecordingStatus.IDLE
    val isPaused = recordingStatus == RecordingStatus.PAUSED
    val badgeColor = if (isPaused) Color(0xFFF59E0B) else MaterialTheme.colorScheme.error

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.statusBarsPadding(),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            shadowElevation = 6.dp,
            tonalElevation = 3.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(badgeColor),
                    )
                    Text(
                        text = if (isPaused) "PAUSED" else "REC",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = badgeColor,
                    )
                }

                VerticalDivider(
                    modifier = Modifier.size(width = 1.dp, height = 18.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                StatChip(
                    icon = Icons.Filled.NearMe,
                    value = Formatters.distance(distanceMeters),
                    contentDescription = "Distance",
                )

                VerticalDivider(
                    modifier = Modifier.size(width = 1.dp, height = 18.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                StatChip(
                    icon = Icons.Filled.Timer,
                    value = Formatters.duration(durationMillis),
                    contentDescription = "Duration",
                )

                if (speedKmh != null && speedKmh.isFinite() && speedKmh > 0.2) {
                    VerticalDivider(
                        modifier = Modifier.size(width = 1.dp, height = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    StatChip(
                        icon = Icons.Filled.Speed,
                        value = String.format(Locale.US, "%.1f km/h", speedKmh),
                        contentDescription = "Speed",
                    )
                } else if (elevationMeters != null && elevationMeters.isFinite()) {
                    VerticalDivider(
                        modifier = Modifier.size(width = 1.dp, height = 18.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    StatChip(
                        icon = Icons.Filled.Terrain,
                        value = Formatters.elevation(elevationMeters),
                        contentDescription = "Elevation",
                    )
                }
            }
        }
    }
}

@Composable
private fun StatChip(
    icon: ImageVector,
    value: String,
    contentDescription: String,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(15.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
