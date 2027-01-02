package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.GeoPoint
import LasTrack.duxtami.app.core.parser.GeoMath
import LasTrack.duxtami.app.ui.common.Formatters
import LasTrack.duxtami.app.ui.common.GoogleMapsLauncher
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material3.FilledTonalButton
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlin.math.roundToInt

/**
 * Offline point-to-point compass arrow dialog ("Walk Back" radar), inspired by Loadstone
 * and Nothing-Compass. Guides the user back to a parked vehicle, saved place, or map pin
 * using device orientation sensors and live GPS distance + bearing.
 */
@Composable
fun CompassGuideDialog(
    targetName: String,
    targetLat: Double,
    targetLon: Double,
    currentLocation: GeoPoint?,
    accuracyMeters: Float?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var deviceHeading by remember { mutableFloatStateOf(0f) }
    var hasSensor by remember { mutableStateOf(true) }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotationVector = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensorManager == null || rotationVector == null) {
            hasSensor = false
            return@DisposableEffect onDispose {}
        }
        val rotationMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientation)
                val deg = ((Math.toDegrees(orientation[0].toDouble()).toFloat() + 360f) % 360f)
                deviceHeading = deg
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager.registerListener(listener, rotationVector, SensorManager.SENSOR_DELAY_UI)
        onDispose { sensorManager.unregisterListener(listener) }
    }

    val distanceMeters = currentLocation?.let {
        GeoMath.haversineMeters(it.latitude, it.longitude, targetLat, targetLon)
    }
    val targetBearing = currentLocation?.let {
        GeoMath.bearingDegrees(it.latitude, it.longitude, targetLat, targetLon).toFloat()
    } ?: 0f
    val rawArrowAngle = if (currentLocation != null && hasSensor) {
        val delta = ((targetBearing - deviceHeading + 540f) % 360f) - 180f
        delta
    } else {
        targetBearing
    }
    val arrived = distanceMeters != null && distanceMeters <= 25.0

    // Keep rotation continuous across the -180/180 boundary.
    var continuousAngle by remember { mutableFloatStateOf(rawArrowAngle) }
    val diff = ((rawArrowAngle - (continuousAngle % 360f) + 540f) % 360f) - 180f
    continuousAngle += diff

    val animatedRotation by animateFloatAsState(
        targetValue = continuousAngle,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 260f),
        label = "compassArrow",
    )

    val primaryColor = if (arrived) Color(0xFF16A34A) else MaterialTheme.colorScheme.primary
    val ringColor = MaterialTheme.colorScheme.outlineVariant

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            Icons.Filled.Explore,
                            contentDescription = null,
                            tint = primaryColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = targetName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close compass")
                    }
                }

                // Compass Dial
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(224.dp),
                ) {
                    Canvas(modifier = Modifier.size(216.dp)) {
                        val radius = size.minDimension / 2f - 8.dp.toPx()
                        val center = Offset(size.width / 2f, size.height / 2f)

                        drawCircle(
                            color = ringColor.copy(alpha = 0.35f),
                            radius = radius,
                            center = center,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.08f),
                            radius = radius - 6.dp.toPx(),
                            center = center,
                        )

                        // 24 subtle dial ticks
                        for (i in 0 until 24) {
                            val angle = i * 15f
                            rotate(angle, pivot = center) {
                                val major = i % 6 == 0
                                drawLine(
                                    color = if (major) primaryColor.copy(alpha = 0.8f) else ringColor.copy(alpha = 0.5f),
                                    start = Offset(center.x, center.y - radius + if (major) 14.dp.toPx() else 8.dp.toPx()),
                                    end = Offset(center.x, center.y - radius),
                                    strokeWidth = if (major) 2.5.dp.toPx() else 1.2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                        }

                        // Rotating target pointer arrow
                        if (currentLocation != null && !arrived) {
                            rotate(animatedRotation, pivot = center) {
                                val path = Path().apply {
                                    moveTo(center.x, center.y - radius * 0.72f)
                                    lineTo(center.x + 26.dp.toPx(), center.y + 34.dp.toPx())
                                    lineTo(center.x, center.y + 12.dp.toPx())
                                    lineTo(center.x - 26.dp.toPx(), center.y + 34.dp.toPx())
                                    close()
                                }
                                drawPath(path = path, color = primaryColor)
                            }
                        }
                    }

                    if (arrived) {
                        Surface(
                            shape = CircleShape,
                            color = primaryColor.copy(alpha = 0.16f),
                            modifier = Modifier.size(96.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = "Arrived",
                                    tint = primaryColor,
                                    modifier = Modifier.size(56.dp),
                                )
                            }
                        }
                    }
                }

                // Distance & Bearing readout
                Text(
                    text = when {
                        arrived -> "You're right here!"
                        distanceMeters != null -> Formatters.distance(distanceMeters)
                        else -> "Waiting for GPS…"
                    },
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 36.sp,
                    ),
                    color = primaryColor,
                    textAlign = TextAlign.Center,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (currentLocation != null) {
                                "${targetBearing.roundToInt()}° ${GeoMath.cardinalDirection(targetBearing.toDouble()).take(2).uppercase()}"
                            } else "—",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text("Target", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (hasSensor) "${deviceHeading.roundToInt()}°" else "N/A",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text("Heading", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = accuracyMeters?.let { "±${it.roundToInt()}m" } ?: "—",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text("GPS Acc.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (!hasSensor) {
                    Text(
                        text = "No compass sensor on this device — showing map bearing from North.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(Modifier.height(2.dp))
                FilledTonalButton(
                    onClick = { GoogleMapsLauncher.openCoordinates(context, targetLat, targetLon, targetName) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Open Turn-by-Turn")
                }
            }
        }
    }
}
