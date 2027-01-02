package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.core.model.RouteColorMode
import LasTrack.duxtami.app.core.model.RouteSummary
import LasTrack.duxtami.app.core.parser.GeoMath
import LasTrack.duxtami.app.core.parser.RouteDirectionStep
import LasTrack.duxtami.app.core.parser.RouteDirectionsPlan
import LasTrack.duxtami.app.core.parser.RouteNavigationProgress
import LasTrack.duxtami.app.core.parser.RouteTravelMode
import LasTrack.duxtami.app.core.parser.TurnManeuver
import LasTrack.duxtami.app.ui.common.Formatters
import LasTrack.duxtami.app.ui.details.maneuverIcon
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private val NavGreenPrimary = Color(0xFF0F6A46)
private val NavGreenSecondary = Color(0xFF0A4F34)
private val NavApproachBlue = Color(0xFF1A73E8)
private val NavOffRouteRed = Color(0xFFB3261E)
private val NavExitRed = Color(0xFFD93025)
private val NavEtaGreenLight = Color(0xFF137333)
private val NavEtaGreenDark = Color(0xFF6DD58C)

internal fun travelModeIcon(mode: RouteTravelMode): ImageVector = when (mode) {
    RouteTravelMode.BIKE -> Icons.Filled.TwoWheeler
    RouteTravelMode.DRIVE -> Icons.Filled.DirectionsCar
    RouteTravelMode.CYCLE -> Icons.Filled.DirectionsBike
    RouteTravelMode.WALK -> Icons.Filled.DirectionsWalk
}

internal fun formatEtaDuration(seconds: Long): String {
    if (seconds <= 0L) return "0 min"
    val totalMinutes = ((seconds + 30L) / 60L).coerceAtLeast(1L)
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    return when {
        hours == 0L -> "$totalMinutes min"
        mins == 0L -> "$hours hr"
        else -> "$hours hr $mins min"
    }
}

internal fun formatArrivalClock(remainingSeconds: Long): String {
    val formatter = SimpleDateFormat("h:mm a", Locale.getDefault())
    return formatter.format(Date(System.currentTimeMillis() + remainingSeconds * 1000L))
}

/**
 * Small, unobtrusive floating pill shown when a route is opened on the Maps tab.
 * Includes a dedicated compact Directions button that opens the full Directions page.
 */
@Composable
internal fun CompactRoutePill(
    route: RouteSummary,
    routeColorArgb: Int,
    onOpenDirections: () -> Unit,
    onCloseRoute: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.96f),
        shadowElevation = 6.dp,
        modifier = modifier.widthIn(max = 460.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(Color(routeColorArgb)),
            )
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = route.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = Formatters.distance(route.stats.distanceMeters),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            // Dedicated compact in-app Directions button
            IconButton(
                onClick = onOpenDirections,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = NavGreenPrimary,
                    contentColor = Color.White,
                ),
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Directions,
                    contentDescription = "Open in-app directions",
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onCloseRoute,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close route",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Full-screen Google Maps-style Directions Page opened from the compact route pill's Directions button.
 * Plans from the user's live GPS location -> Route Start -> Route End.
 */
@Composable
internal fun GoogleMapsDirectionsPage(
    route: RouteSummary,
    plan: RouteDirectionsPlan?,
    hasLiveLocation: Boolean,
    isLoadingApproach: Boolean,
    travelMode: RouteTravelMode,
    colorMode: RouteColorMode,
    onSelectTravelMode: (RouteTravelMode) -> Unit,
    onFlipRoute: () -> Unit,
    onRefreshLocation: () -> Unit,
    onStartNavigation: () -> Unit,
    onStepSelected: (RouteDirectionStep) -> Unit,
    onClose: () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.surface.let { (it.red * 0.299f + it.green * 0.587f + it.blue * 0.114f) < 0.5f }
    val etaColor = if (isDark) NavEtaGreenDark else NavEtaGreenLight
    val totalDist = plan?.totalDistanceMeters ?: route.stats.distanceMeters
    val approachDist = plan?.approachDistanceMeters ?: 0.0
    val routeDist = plan?.routeDistanceMeters ?: route.stats.distanceMeters
    val totalSec = plan?.estimateTotalDurationSeconds(travelMode)
        ?: (totalDist / travelMode.speedMetersPerSecond).toLong().coerceAtLeast(1L)
    val elevGain = plan?.totalElevationGainMeters ?: route.stats.elevationGainMeters ?: 0.0

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top route header (Google Maps style From / To card)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shadowElevation = 3.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to map")
                        }

                        // Origin -> Destination connectors
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                onClick = onRefreshLocation,
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MyLocation,
                                        contentDescription = null,
                                        tint = NavApproachBlue,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = when {
                                            isLoadingApproach -> "Routing from your live location…"
                                            hasLiveLocation && approachDist > 25.0 ->
                                                "Your location (${Formatters.distance(approachDist)} to start)"
                                            hasLiveLocation -> "Saved path · tap for online route to start"
                                            else -> "Waiting for live GPS (tap to retry)"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isLoadingApproach) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Flag,
                                        contentDescription = null,
                                        tint = NavExitRed,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = route.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        FilledTonalIconButton(
                            onClick = onFlipRoute,
                            modifier = Modifier
                                .padding(top = 20.dp)
                                .size(40.dp),
                        ) {
                            Icon(Icons.Filled.SwapVert, contentDescription = "Flip route A ↔ B")
                        }
                    }

                    // Travel Mode Pills with live ETA inside each pill
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RouteTravelMode.entries.filterNot { it == RouteTravelMode.BIKE }.forEach { mode ->
                            val selected = mode == travelMode
                            val modeSec = plan?.estimateTotalDurationSeconds(mode)
                                ?: (totalDist / mode.speedMetersPerSecond).toLong().coerceAtLeast(1L)
                            Surface(
                                onClick = { onSelectTravelMode(mode) },
                                shape = CircleShape,
                                color = if (selected) {
                                    etaColor.copy(alpha = if (isDark) 0.24f else 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                contentColor = if (selected) etaColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = travelModeIcon(mode),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "${mode.label} · ${formatEtaDuration(modeSec)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Summary + CTA bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = formatEtaDuration(totalSec),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = etaColor,
                                )
                                Text(
                                    text = "(${Formatters.distance(totalDist)})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val breakdown = buildList {
                                if (approachDist > 25.0) add("To start ${Formatters.distance(approachDist)}")
                                add("Route ${Formatters.distance(routeDist)}")
                                if (elevGain >= 5.0) add("+${elevGain.roundToInt()} m climb")
                                add(colorMode.label)
                            }
                            Text(
                                text = breakdown.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Button(
                            onClick = onStartNavigation,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NavGreenPrimary,
                                contentColor = Color.White,
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        ) {
                            Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Start", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            HorizontalDivider()

            // Turn-by-turn Timeline List (from live location -> route start -> route end)
            val steps = plan?.steps.orEmpty()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                if (steps.isEmpty()) {
                    Text(
                        text = "Loading route steps…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    Text(
                        text = "Step-by-step (${steps.size} steps)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    steps.forEachIndexed { idx, step ->
                        val isLast = idx == steps.lastIndex
                        val badgeColor = when {
                            step.isApproach -> NavApproachBlue
                            step.maneuver == TurnManeuver.ARRIVE -> NavExitRed
                            step.instruction.startsWith("Start route") -> NavGreenPrimary
                            else -> MaterialTheme.colorScheme.primaryContainer
                        }
                        val iconTint = when {
                            step.isApproach || step.maneuver == TurnManeuver.ARRIVE || step.instruction.startsWith("Start route") -> Color.White
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onStepSelected(step) }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.fillMaxHeight(),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = badgeColor,
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = maneuverIcon(step.maneuver),
                                            contentDescription = null,
                                            tint = iconTint,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                                if (!isLast) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.5.dp)
                                            .weight(1f)
                                            .height(24.dp)
                                            .background(
                                                if (step.isApproach) NavApproachBlue.copy(alpha = 0.45f)
                                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                            ),
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(top = 4.dp, bottom = if (isLast) 8.dp else 16.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = step.instruction,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (step.isApproach || step.instruction.startsWith("Start route") || step.maneuver == TurnManeuver.ARRIVE) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Medium
                                        },
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (step.isApproach) {
                                        Surface(
                                            shape = CircleShape,
                                            color = NavApproachBlue.copy(alpha = 0.14f),
                                        ) {
                                            Text(
                                                text = "To start",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = NavApproachBlue,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                val metaParts = buildList {
                                    add("At ${Formatters.distance(step.distanceFromStartMeters)}")
                                    if (step.distanceToNextMeters > 0.0) {
                                        add("continue ${Formatters.distance(step.distanceToNextMeters)}")
                                    }
                                    step.elevationMeters?.let { add("${it.roundToInt()} m elev") }
                                }
                                Text(
                                    text = metaParts.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (step.isApproach) NavApproachBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Official Google Maps-style active turn-by-turn navigation header banner.
 * Shows large maneuver icon, crisp distance-to-turn, instruction, and connected "Then" sub-pill.
 */
@Composable
internal fun GoogleMapsNavBanner(
    locked: Boolean = false,
    plan: RouteDirectionsPlan,
    progress: RouteNavigationProgress?,
    onFlipRoute: () -> Unit,
    onShowSteps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isOffRoute = progress?.isOffRoute == true
    val hasArrived = progress?.hasArrived == true
    val step = progress?.nextStep ?: plan.steps.firstOrNull() ?: return
    val isApproaching = step.isApproach && !hasArrived && !isOffRoute
    val thenStep = progress?.thenStep ?: plan.steps.getOrNull(1)?.takeIf { progress == null && it.maneuver != TurnManeuver.DEPART }

    val primaryColor = when {
        isOffRoute -> NavOffRouteRed
        hasArrived -> Color(0xFF137333)
        isApproaching -> NavApproachBlue
        else -> NavGreenPrimary
    }
    val secondaryColor = when {
        isOffRoute -> Color(0xFF8C1D18)
        isApproaching -> Color(0xFF1558B0)
        else -> NavGreenSecondary
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (thenStep != null && !isOffRoute && !hasArrived) 4.dp else 20.dp,
                bottomEnd = 20.dp,
            ),
            color = primaryColor,
            contentColor = Color.White,
            shadowElevation = 10.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onShowSteps),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = when {
                            isOffRoute -> Icons.Filled.Warning
                            hasArrived -> Icons.Filled.CheckCircle
                            else -> maneuverIcon(step.maneuver)
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(32.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val distanceHeader = when {
                        hasArrived -> "You have arrived"
                        isOffRoute && progress != null ->
                            "Off route · ${Formatters.distance(progress.offRouteDistanceMeters)}"
                        progress != null ->
                            Formatters.distance(progress.distanceToNextStepMeters)
                        else ->
                            "${Formatters.distance(plan.totalDistanceMeters)} route"
                    }
                    Text(
                        text = distanceHeader,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val instructionLine = when {
                        hasArrived -> "Destination reached"
                        isOffRoute && progress != null ->
                            "Head ${GeoMath.cardinalDirection(progress.bearingBackToRouteDegrees)} to rejoin"
                        else -> step.instruction
                    }
                    Text(
                        text = instructionLine,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.94f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (!locked) IconButton(
                    onClick = onFlipRoute,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapVert,
                        contentDescription = "Flip route A ↔ B",
                        tint = Color.White.copy(alpha = 0.9f),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = thenStep != null && !isOffRoute && !hasArrived,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            thenStep?.let { next ->
                Surface(
                    shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
                    color = secondaryColor,
                    contentColor = Color.White,
                    shadowElevation = 6.dp,
                    modifier = Modifier.clickable(onClick = onShowSteps),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (isApproaching) "Then start" else "Then",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.88f),
                        )
                        Icon(
                            imageVector = maneuverIcon(next.maneuver),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Official Google Maps-style bottom navigation bar during active turn-by-turn guidance.
 */
@Composable
internal fun GoogleMapsNavBottomBar(
    plan: RouteDirectionsPlan,
    progress: RouteNavigationProgress?,
    travelMode: RouteTravelMode,
    onShowSteps: () -> Unit,
    onRecenter: () -> Unit,
    onStopNavigation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.surface.let { (it.red * 0.299f + it.green * 0.587f + it.blue * 0.114f) < 0.5f }
    val etaColor = if (isDark) NavEtaGreenDark else NavEtaGreenLight
    val remainingMeters = progress?.distanceRemainingMeters ?: plan.totalDistanceMeters
    val remainingSec = progress?.estimateRemainingSeconds(travelMode) ?: plan.estimateTotalDurationSeconds(travelMode)
    val arrivalTimeText = remember(remainingSec / 60L) { formatArrivalClock(remainingSec) }
    val elevLeft = progress?.elevationGainRemainingMeters ?: plan.totalElevationGainMeters
    val progressFrac = progress?.progressFraction ?: 0f

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.98f),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { progressFrac },
                color = etaColor,
                trackColor = etaColor.copy(alpha = 0.16f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (progress?.hasArrived == true) "Arrived" else formatEtaDuration(remainingSec),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = etaColor,
                        maxLines = 1,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${Formatters.distance(remainingMeters)} · $arrivalTimeText",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                        if (elevLeft >= 5.0) {
                            Icon(
                                Icons.Filled.Terrain,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "+${elevLeft.roundToInt()} m",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }

                FilledTonalIconButton(
                    onClick = onRecenter,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = "Recenter on route", modifier = Modifier.size(20.dp))
                }

                FilledTonalIconButton(
                    onClick = onShowSteps,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.FormatListBulleted,
                        contentDescription = "All route steps",
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(
                    onClick = onStopNavigation,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = NavExitRed,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Exit navigation", modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

/**
 * Quick turn-by-turn steps modal bottom sheet accessible while navigating.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GoogleMapsDirectionsStepsSheet(
    locked: Boolean = false,
    plan: RouteDirectionsPlan,
    progress: RouteNavigationProgress?,
    travelMode: RouteTravelMode,
    onSelectTravelMode: (RouteTravelMode) -> Unit,
    onFlipRoute: () -> Unit,
    onStepSelected: (RouteDirectionStep) -> Unit,
    onDismiss: () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.surface.let { (it.red * 0.299f + it.green * 0.587f + it.blue * 0.114f) < 0.5f }
    val etaColor = if (isDark) NavEtaGreenDark else NavEtaGreenLight
    val totalSec = plan.estimateTotalDurationSeconds(travelMode)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Directions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "${formatEtaDuration(totalSec)} · ${Formatters.distance(plan.totalDistanceMeters)} · ${plan.steps.size} steps",
                        style = MaterialTheme.typography.bodySmall,
                        color = etaColor,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (!locked) FilledTonalIconButton(onClick = onFlipRoute) {
                    Icon(Icons.Filled.SwapVert, contentDescription = "Flip route A ↔ B")
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RouteTravelMode.entries.filter { it != RouteTravelMode.BIKE && (!locked || it == travelMode) }.forEach { mode ->
                    val selected = mode == travelMode
                    Surface(
                        onClick = { onSelectTravelMode(mode) },
                        shape = CircleShape,
                        color = if (selected) etaColor.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = if (selected) etaColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(travelModeIcon(mode), contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(
                                text = "${mode.label} · ${formatEtaDuration(plan.estimateTotalDurationSeconds(mode))}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                plan.steps.forEachIndexed { idx, step ->
                    val isActive = progress?.nextStep?.index == step.index
                    val isPassed = progress != null && step.index < progress.nextStep.index
                    val isLast = idx == plan.steps.lastIndex

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isActive) etaColor.copy(alpha = 0.12f) else Color.Transparent,
                            )
                            .clickable { onStepSelected(step) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxHeight(),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = when {
                                    isActive -> NavGreenPrimary
                                    step.isApproach -> NavApproachBlue
                                    step.maneuver == TurnManeuver.ARRIVE -> NavExitRed
                                    isPassed -> MaterialTheme.colorScheme.surfaceContainerHighest
                                    else -> MaterialTheme.colorScheme.primaryContainer
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = maneuverIcon(step.maneuver),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = when {
                                            isActive || step.isApproach || step.maneuver == TurnManeuver.ARRIVE -> Color.White
                                            isPassed -> MaterialTheme.colorScheme.onSurfaceVariant
                                            else -> MaterialTheme.colorScheme.primary
                                        },
                                    )
                                }
                            }
                            if (!isLast) {
                                Box(
                                    modifier = Modifier
                                        .width(2.5.dp)
                                        .weight(1f)
                                        .height(22.dp)
                                        .background(
                                            when {
                                                isPassed -> MaterialTheme.colorScheme.outlineVariant
                                                step.isApproach -> NavApproachBlue.copy(alpha = 0.45f)
                                                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                            },
                                        ),
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = 4.dp, bottom = if (isLast) 4.dp else 14.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = step.instruction,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                color = if (isPassed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            )
                            val metaParts = buildList {
                                if (step.isApproach) add("To route start")
                                add("At ${Formatters.distance(step.distanceFromStartMeters)}")
                                if (step.distanceToNextMeters > 0.0) {
                                    add("continue ${Formatters.distance(step.distanceToNextMeters)}")
                                }
                                step.elevationMeters?.let { add("${it.roundToInt()} m elev") }
                            }
                            Text(
                                text = metaParts.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isActive) etaColor else if (step.isApproach) NavApproachBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}
