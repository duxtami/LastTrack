@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package LasTrack.duxtami.app.ui.details

import LasTrack.duxtami.app.R
import LasTrack.duxtami.app.core.model.RouteGeometry
import LasTrack.duxtami.app.core.model.RouteSummary
import LasTrack.duxtami.app.core.parser.RouteDirectionStep
import LasTrack.duxtami.app.core.parser.RouteDirectionsPlan
import LasTrack.duxtami.app.core.parser.TurnManeuver
import LasTrack.duxtami.app.theme.GroupedItemShapes
import LasTrack.duxtami.app.ui.common.AsyncLocalThumbnail
import LasTrack.duxtami.app.ui.common.DeleteRouteDialog
import LasTrack.duxtami.app.ui.common.EmptyState
import LasTrack.duxtami.app.ui.common.Formatters
import LasTrack.duxtami.app.ui.common.GoogleMapsLauncher
import LasTrack.duxtami.app.ui.common.MiniRoutePreview
import LasTrack.duxtami.app.ui.common.RenameRouteDialog
import LasTrack.duxtami.app.ui.common.RouteImageStore
import LasTrack.duxtami.app.ui.common.UiMessage
import LasTrack.duxtami.app.ui.common.rememberRouteFileActions
import LasTrack.duxtami.app.ui.common.text
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.TurnLeft
import androidx.compose.material.icons.filled.TurnRight
import androidx.compose.material.icons.filled.TurnSharpLeft
import androidx.compose.material.icons.filled.TurnSharpRight
import androidx.compose.material.icons.filled.TurnSlightLeft
import androidx.compose.material.icons.filled.TurnSlightRight
import androidx.compose.material.icons.filled.UTurnLeft
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

@Composable
fun RouteDetailsScreen(
    onBack: () -> Unit,
    onOpenOnMap: (String) -> Unit,
    onStartDirections: (String) -> Unit = onOpenOnMap,
    onReplayRoute: (String) -> Unit = onOpenOnMap,
    viewModel: RouteDetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs by viewModel.appPreferences.collectAsStateWithLifecycle()
    val geometry by viewModel.geometry.collectAsStateWithLifecycle()
    val directionsPlan by viewModel.directionsPlan.collectAsStateWithLifecycle()
    val isShownOnMap by viewModel.isShownOnMap.collectAsStateWithLifecycle()
    val imageRevision by RouteImageStore.revision.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val messageTexts = UiMessage.entries.associateWith { it.text() }
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(messageTexts.getValue(it)) } }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var showStepsSheet by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val path = RouteImageStore.saveImage(context, viewModel.routeId, uri.toString())
                Toast.makeText(context, if (path != null) "Route image saved" else "Failed to save image", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val fileActions = rememberRouteFileActions(
        prepareShare = { viewModel.prepareShare() },
        onExportToUri = { _, uri -> viewModel.export(uri) },
    )
    val loaded = state as? DetailsUiState.Loaded
    val customImagePath = remember(viewModel.routeId, imageRevision) { RouteImageStore.getImagePath(context, viewModel.routeId) }

    val handleOpenInGoogleMaps = {
        if (loaded != null) {
            scope.launch {
                val geom = viewModel.getRouteGeometry()
                GoogleMapsLauncher.openRoute(context, loaded.route.name, geom)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(loaded?.route?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (loaded != null) {
                        IconButton(onClick = viewModel::flipRoute) {
                            Icon(Icons.Filled.SwapVert, contentDescription = "Flip route A ↔ B")
                        }
                        IconButton(onClick = { renaming = true }) {
                            Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_rename))
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.navigationBarsPadding()) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            when (val s = state) {
                DetailsUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
                DetailsUiState.NotFound -> EmptyState(
                    icon = Icons.Filled.Route,
                    title = stringResource(R.string.route_not_found_title),
                    description = stringResource(R.string.route_not_found_message),
                    actionLabel = stringResource(R.string.cd_back),
                    onAction = onBack,
                )
                is DetailsUiState.Loaded -> DetailsContent(
                    route = s.route,
                    geometry = geometry,
                    directionsPlan = directionsPlan,
                    colorMode = prefs.routeColorMode,
                    solidColor = prefs.routeLineColor,
                    customImagePath = customImagePath,
                    isShownOnMap = isShownOnMap,
                    onToggleShowOnMap = viewModel::toggleShowOnMap,
                    onOpenOnMap = { onOpenOnMap(s.route.id) },
                    onStartDirections = { onStartDirections(s.route.id) },
                    onReplayRoute = { onReplayRoute(s.route.id) },
                    onShowSteps = { showStepsSheet = true },
                    onPickCustomImage = { imagePicker.launch("image/*") },
                    onRemoveCustomImage = { RouteImageStore.deleteImage(context, s.route.id) },
                    onOpenInGoogleMaps = handleOpenInGoogleMaps,
                    onExport = { fileActions.export(s.route) },
                    onShare = { fileActions.share(s.route) },
                    onDelete = { deleting = true },
                )
            }
        }
    }

    if (showStepsSheet && directionsPlan != null) {
        ModalBottomSheet(
            onDismissRequest = { showStepsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            val activePlan = directionsPlan ?: return@ModalBottomSheet
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp),
            ) {
                Text("Route Turn-by-Turn Steps", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Generated 100% from your exact route line (${activePlan.steps.size} steps)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    itemsIndexed(activePlan.steps) { idx, step ->
                        Surface(
                            shape = GroupedItemShapes.forIndex(idx, activePlan.steps.size),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(maneuverIcon(step.maneuver), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(step.instruction, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        "At ${Formatters.distance(step.distanceFromStartMeters)}" +
                                            if (step.distanceToNextMeters > 0) " · for ${Formatters.distance(step.distanceToNextMeters)}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (renaming && loaded != null) {
        RenameRouteDialog(
            initialName = loaded.route.name,
            onConfirm = { viewModel.rename(it); renaming = false },
            onDismiss = { renaming = false },
        )
    }
    if (deleting && loaded != null) {
        DeleteRouteDialog(
            routeName = loaded.route.name,
            onConfirm = {
                deleting = false
                val routeId = loaded.route.id
                viewModel.delete(onDone = {
                    RouteImageStore.deleteImage(context, routeId)
                    onBack()
                })
            },
            onDismiss = { deleting = false },
        )
    }
}

private data class Metric(val icon: ImageVector, val label: Int, val value: String)

fun maneuverIcon(maneuver: TurnManeuver): ImageVector = when (maneuver) {
    TurnManeuver.DEPART -> Icons.Filled.Navigation
    TurnManeuver.STRAIGHT -> Icons.Filled.ArrowUpward
    TurnManeuver.SLIGHT_LEFT -> Icons.Filled.TurnSlightLeft
    TurnManeuver.TURN_LEFT -> Icons.Filled.TurnLeft
    TurnManeuver.SHARP_LEFT -> Icons.Filled.TurnSharpLeft
    TurnManeuver.U_TURN -> Icons.Filled.UTurnLeft
    TurnManeuver.SHARP_RIGHT -> Icons.Filled.TurnSharpRight
    TurnManeuver.TURN_RIGHT -> Icons.Filled.TurnRight
    TurnManeuver.SLIGHT_RIGHT -> Icons.Filled.TurnSlightRight
    TurnManeuver.WAYPOINT -> Icons.Filled.Place
    TurnManeuver.ARRIVE -> Icons.Filled.Flag
}

@Composable
private fun DetailsContent(
    route: RouteSummary,
    geometry: RouteGeometry?,
    directionsPlan: RouteDirectionsPlan?,
    colorMode: LasTrack.duxtami.app.core.model.RouteColorMode,
    solidColor: Int,
    customImagePath: String?,
    isShownOnMap: Boolean,
    onToggleShowOnMap: () -> Unit,
    onOpenOnMap: () -> Unit,
    onStartDirections: () -> Unit,
    onReplayRoute: () -> Unit,
    onShowSteps: () -> Unit,
    onPickCustomImage: () -> Unit,
    onRemoveCustomImage: () -> Unit,
    onOpenInGoogleMaps: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val stats = route.stats

    val metrics = buildList {
        add(Metric(Icons.Filled.Straighten, R.string.metric_distance, Formatters.distance(stats.distanceMeters)))
        stats.durationMillis?.let { add(Metric(Icons.Filled.Schedule, R.string.metric_duration, Formatters.duration(it))) }
        stats.averageSpeedMetersPerSecond?.let { add(Metric(Icons.Filled.Speed, R.string.metric_avg_speed, Formatters.speedKmh(it))) }
        stats.elevationGainMeters?.let { add(Metric(Icons.Filled.TrendingUp, R.string.metric_elevation_gain, Formatters.signedElevation(it, true))) }
        stats.elevationLossMeters?.let { add(Metric(Icons.Filled.TrendingDown, R.string.metric_elevation_loss, Formatters.signedElevation(it, false))) }
        stats.maxElevationMeters?.let { add(Metric(Icons.Filled.Terrain, R.string.metric_highest, Formatters.elevation(it))) }
        stats.minElevationMeters?.let { add(Metric(Icons.Filled.ArrowDownward, R.string.metric_lowest, Formatters.elevation(it))) }
        add(Metric(Icons.Filled.Timeline, R.string.metric_points, Formatters.count(stats.pointCount)))
        if (stats.waypointCount > 0) add(Metric(Icons.Filled.Place, R.string.metric_waypoints, Formatters.count(stats.waypointCount)))
    }

    Column(
        Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Hero Route Mini-Map Preview Card
        MiniRoutePreview(
            geometry = geometry,
            colorMode = colorMode,
            solidColorArgb = solidColor,
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp),
        )

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                route.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                buildString {
                    append(stringResource(R.string.imported_on, Formatters.dateTime(route.importedAt)))
                    if (stats.segmentCount > 1) {
                        append(" · ")
                        append(Formatters.count(stats.segmentCount))
                        append(" segments")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            route.description?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
            }
        }

        // Primary Actions: Exact Route Directions + Flip A ↔ B
        Button(
            onClick = onStartDirections,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
            Text("Start Exact Route Directions")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledTonalButton(onClick = onOpenOnMap, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Open Map", maxLines = 1)
            }
            OutlinedButton(onClick = onReplayRoute, enabled = geometry != null, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Replay", maxLines = 1)
            }
        }

        if (directionsPlan != null && directionsPlan.steps.isNotEmpty()) {
            Surface(
                onClick = onShowSteps,
                shape = GroupedItemShapes.Single,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            "${directionsPlan.steps.size} Turn-by-Turn Steps",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Strictly from your recorded route polyline",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text("View", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            }
        }

        ElevationProfileCard(
            geometry = geometry,
            gainMeters = stats.elevationGainMeters,
            lossMeters = stats.elevationLossMeters,
        )

        metrics.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { MetricCard(it, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        if (!stats.hasElevation) {
            Text(
                stringResource(R.string.elevation_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Custom Route Image Card
        Surface(
            shape = GroupedItemShapes.Single,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Custom Route Thumbnail", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (customImagePath != null) {
                    AsyncLocalThumbnail(
                        imagePath = customImagePath,
                        contentDescription = route.name,
                        reqSizePx = 720,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalButton(onClick = onPickCustomImage, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Change Image")
                        }
                        IconButton(onClick = onRemoveCustomImage) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove image")
                        }
                    }
                } else {
                    OutlinedButton(onClick = onPickCustomImage, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text("Add Custom Image")
                    }
                }
            }
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = if (isShownOnMap) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .toggleable(
                    value = isShownOnMap,
                    role = Role.Switch,
                    onValueChange = { onToggleShowOnMap() },
                ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        if (isShownOnMap) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        contentDescription = null,
                        tint = if (isShownOnMap) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column {
                        Text("Show route on map", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (isShownOnMap) "Always visible on map, even after restart" else "Keep this route line pinned on the map",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(checked = isShownOnMap, onCheckedChange = null)
            }
        }

        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.file_section), style = MaterialTheme.typography.titleMedium)
                Text(route.fileName, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${route.format.displayName} · ${Formatter.formatShortFileSize(context, route.fileSizeBytes)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        OutlinedButton(onClick = onOpenInGoogleMaps, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.open_in_google_maps))
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.action_export))
            }
            OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.action_share))
            }
        }
        TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun MetricCard(metric: Metric, modifier: Modifier = Modifier) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(metric.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(metric.value, style = MaterialTheme.typography.titleLarge)
            Text(stringResource(metric.label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
