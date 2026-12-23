@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package LasTrack.duxtami.app.ui.home

import LasTrack.duxtami.app.R
import LasTrack.duxtami.app.core.model.RouteSummary
import LasTrack.duxtami.app.theme.GroupedItemShapes
import LasTrack.duxtami.app.ui.common.DeleteRouteDialog
import LasTrack.duxtami.app.ui.common.EmptyState
import LasTrack.duxtami.app.ui.common.Formatters
import LasTrack.duxtami.app.ui.common.RouteListItem
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun HomeScreen(
    onImportClick: () -> Unit,
    onOpenMapRecord: () -> Unit = {},
    onOpenRoute: (String) -> Unit,
    onOpenRoutes: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val routes by viewModel.filteredRoutes.collectAsStateWithLifecycle()
    val allRoutes by viewModel.allRoutes.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val visibleRouteIds by viewModel.visibleRouteIds.collectAsStateWithLifecycle()
    val savedCount by viewModel.savedCount.collectAsStateWithLifecycle()
    val importedCount by viewModel.importedCount.collectAsStateWithLifecycle()

    var actionRoute by remember { mutableStateOf<RouteSummary?>(null) }
    var deleteRoute by remember { mutableStateOf<RouteSummary?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_lasttrack_logo),
                            contentDescription = null,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape),
                        )
                        Text(stringResource(R.string.app_name))
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSearch) {
                        Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.cd_search_routes))
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.nav_settings))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onImportClick,
                shape = RoundedCornerShape(18.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                elevation = FloatingActionButtonDefaults.elevation(6.dp),
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp),
            ) {
                Icon(
                    Icons.Filled.UploadFile,
                    contentDescription = stringResource(R.string.import_route),
                )
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 128.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                // Pill Filter Chips for All / Saved Routes / Imported Routes
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val totalCount = allRoutes?.size ?: 0
                        FilterChip(
                            selected = selectedFilter == HomeRouteFilter.ALL,
                            onClick = { viewModel.selectFilter(HomeRouteFilter.ALL) },
                            shape = CircleShape,
                            leadingIcon = if (selectedFilter == HomeRouteFilter.ALL) {
                                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                            } else null,
                            label = { Text("All ($totalCount)") },
                        )
                        FilterChip(
                            selected = selectedFilter == HomeRouteFilter.SAVED,
                            onClick = { viewModel.selectFilter(HomeRouteFilter.SAVED) },
                            shape = CircleShape,
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.FiberManualRecord,
                                    contentDescription = null,
                                    modifier = Modifier.size(10.dp),
                                    tint = if (selectedFilter == HomeRouteFilter.SAVED) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    },
                                )
                            },
                            label = { Text("Saved routes ($savedCount)") },
                        )
                        FilterChip(
                            selected = selectedFilter == HomeRouteFilter.IMPORTED,
                            onClick = { viewModel.selectFilter(HomeRouteFilter.IMPORTED) },
                            shape = CircleShape,
                            leadingIcon = if (selectedFilter == HomeRouteFilter.IMPORTED) {
                                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize)) }
                            } else {
                                { Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            },
                            label = { Text("Imported routes ($importedCount)") },
                        )
                    }
                }

                // Active pinned-on-map summary chip
                if (visibleRouteIds.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clickable { onOpenMapRecord() },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Map,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "${visibleRouteIds.size} route${if (visibleRouteIds.size == 1) "" else "s"} pinned on map",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "View map",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }

                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 6.dp, start = 4.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = when (selectedFilter) {
                                HomeRouteFilter.ALL -> stringResource(R.string.recent_routes)
                                HomeRouteFilter.SAVED -> "Saved routes"
                                HomeRouteFilter.IMPORTED -> "Imported routes"
                            },
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (!allRoutes.isNullOrEmpty()) {
                            TextButton(onClick = onOpenRoutes) { Text(stringResource(R.string.see_all)) }
                        }
                    }
                }

                val list = routes
                when {
                    list == null -> item {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            LoadingIndicator()
                        }
                    }
                    list.isEmpty() -> item {
                        EmptyState(
                            icon = Icons.Filled.Route,
                            title = when (selectedFilter) {
                                HomeRouteFilter.ALL -> stringResource(R.string.empty_home_title)
                                HomeRouteFilter.SAVED -> "No saved recordings yet"
                                HomeRouteFilter.IMPORTED -> "No imported routes yet"
                            },
                            description = when (selectedFilter) {
                                HomeRouteFilter.ALL -> stringResource(R.string.empty_home_message)
                                HomeRouteFilter.SAVED -> "Record a live GPS track on the Map tab and it will appear here."
                                HomeRouteFilter.IMPORTED -> "Tap the import button on the bottom right to load a GPX, KML, or KMZ file."
                            },
                            actionLabel = if (selectedFilter != HomeRouteFilter.SAVED) stringResource(R.string.import_route) else null,
                            onAction = if (selectedFilter != HomeRouteFilter.SAVED) onImportClick else null,
                        )
                    }
                    else -> itemsIndexed(list, key = { _, it -> it.id }) { idx, route ->
                        val isOnMap = route.id in visibleRouteIds
                        Surface(
                            shape = GroupedItemShapes.forIndex(idx, list.size),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            RouteListItem(
                                route = route,
                                isShownOnMap = isOnMap,
                                onClick = { onOpenRoute(route.id) },
                                onLongClick = { actionRoute = route },
                            )
                        }
                    }
                }

                item {
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "Tip: Long-press any route to pin or hide it on the map.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }

    actionRoute?.let { route ->
        val isOnMap = route.id in visibleRouteIds
        ModalBottomSheet(
            onDismissRequest = { actionRoute = null },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = route.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${Formatters.distance(route.stats.distanceMeters)} · ${Formatters.date(route.importedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.size(6.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isOnMap) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            viewModel.toggleRouteOnMap(route.id)
                        },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = {
                            Icon(
                                if (isOnMap) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = null,
                                tint = if (isOnMap) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        headlineContent = { Text("Show route on map", fontWeight = FontWeight.SemiBold) },
                        supportingContent = {
                            Text(if (isOnMap) "Always visible on map, even after restart" else "Pin this route's line on the map")
                        },
                        trailingContent = {
                            Switch(
                                checked = isOnMap,
                                onCheckedChange = { viewModel.toggleRouteOnMap(route.id) },
                            )
                        },
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val id = route.id
                            actionRoute = null
                            onOpenRoute(id)
                        },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Filled.FileOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text("Open details") },
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            deleteRoute = route
                            actionRoute = null
                        },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        headlineContent = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                    )
                }
            }
        }
    }

    deleteRoute?.let { route ->
        DeleteRouteDialog(
            routeName = route.name,
            onConfirm = {
                viewModel.deleteRoute(route.id)
                deleteRoute = null
            },
            onDismiss = { deleteRoute = null },
        )
    }
}
