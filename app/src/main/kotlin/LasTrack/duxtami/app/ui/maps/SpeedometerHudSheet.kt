package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.parser.GeoMath
import LasTrack.duxtami.app.ui.common.Formatters
import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Full-screen OLED pure-black GPS Speedometer & windshield HUD mode,
 * inspired by starred repos Wayneedle and roam. Keeps the display awake while open.
 */
@Composable
fun SpeedometerHudDialog(
    stats: RecordingStats,
    isRecording: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var useMph by rememberSaveable { mutableStateOf(false) }
    var mirrorHud by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(context) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    val unitFactor = if (useMph) 0.621371 else 1.0
    val unitLabel = if (useMph) "mph" else "km/h"
    val displaySpeed = stats.currentSpeedKmh * unitFactor
    val maxSpeed = stats.maxSpeedKmh * unitFactor
    val avgSpeed = stats.avgSpeedKmh * unitFactor
    val headingText = stats.liveBearingDegrees?.let { b ->
        "${b.roundToInt()}° ${GeoMath.cardinalDirection(b.toDouble()).take(2).uppercase()}"
    } ?: "—"

    val hudAccent = if (isRecording) Color(0xFF5ADBBC) else Color(0xFF64B5F6)
    val dimText = Color(0xFF9AA7A3)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(
            color = Color.Black,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top Control Row (not mirrored so controls stay easy to tap)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = !useMph,
                            onClick = { useMph = false },
                            label = { Text("km/h") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color(0xFF14181A),
                                labelColor = dimText,
                                selectedContainerColor = hudAccent.copy(alpha = 0.22f),
                                selectedLabelColor = hudAccent,
                            ),
                        )
                        FilterChip(
                            selected = useMph,
                            onClick = { useMph = true },
                            label = { Text("mph") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color(0xFF14181A),
                                labelColor = dimText,
                                selectedContainerColor = hudAccent.copy(alpha = 0.22f),
                                selectedLabelColor = hudAccent,
                            ),
                        )
                        FilterChip(
                            selected = mirrorHud,
                            onClick = { mirrorHud = !mirrorHud },
                            leadingIcon = { Icon(Icons.Filled.Flip, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("HUD") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color(0xFF14181A),
                                labelColor = dimText,
                                iconColor = dimText,
                                selectedContainerColor = hudAccent.copy(alpha = 0.22f),
                                selectedLabelColor = hudAccent,
                                selectedLeadingIconColor = hudAccent,
                            ),
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close speedometer", tint = Color.White)
                    }
                }

                // Mirrored content block (for windshield reflection)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { scaleX = if (mirrorHud) -1f else 1f },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Filled.GpsFixed, contentDescription = null, tint = hudAccent, modifier = Modifier.size(16.dp))
                        Text(
                            text = stats.accuracyMeters?.let { "GPS ±${it.roundToInt()} m" } ?: "Waiting for GPS",
                            color = dimText,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (displaySpeed < 10.0) String.format(Locale.US, "%.1f", displaySpeed)
                        else String.format(Locale.US, "%.0f", displaySpeed),
                        color = Color.White,
                        fontSize = 112.sp,
                        lineHeight = 112.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = unitLabel.uppercase(Locale.US),
                        color = hudAccent,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 2.sp,
                    )
                    Spacer(Modifier.height(28.dp))

                    // Telemetry grid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        HudMetricCard("MAX", String.format(Locale.US, "%.1f %s", maxSpeed, unitLabel), hudAccent, dimText, Modifier.weight(1f))
                        HudMetricCard("AVG", String.format(Locale.US, "%.1f %s", avgSpeed, unitLabel), Color.White, dimText, Modifier.weight(1f))
                        HudMetricCard("HEADING", headingText, Color.White, dimText, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        HudMetricCard("DISTANCE", Formatters.distance(stats.distanceMeters), Color.White, dimText, Modifier.weight(1f))
                        HudMetricCard("TIME", Formatters.duration(stats.durationMillis), Color.White, dimText, Modifier.weight(1f))
                        HudMetricCard(
                            "CLIMB",
                            if (stats.elevationGainMeters > 0) Formatters.elevation(stats.elevationGainMeters)
                            else stats.currentElevationMeters?.let { Formatters.elevation(it) } ?: "—",
                            Color.White,
                            dimText,
                            Modifier.weight(1f),
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isRecording) "Back to Recording Map" else "Done")
                }
            }
        }
    }
}

@Composable
private fun HudMetricCard(
    label: String,
    value: String,
    valueColor: Color,
    labelColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF0E1314),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = label, color = labelColor, style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp)
            Text(text = value, color = valueColor, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
