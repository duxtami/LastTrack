@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package LasTrack.duxtami.app.ui.home

import LasTrack.duxtami.app.R
import LasTrack.duxtami.app.core.model.ListPreviewMode
import LasTrack.duxtami.app.core.model.RouteSortOrder
import LasTrack.duxtami.app.core.model.RouteSummary
import LasTrack.duxtami.app.theme.GroupedItemShapes
import LasTrack.duxtami.app.ui.common.DeleteRouteDialog
import LasTrack.duxtami.app.ui.common.EmptyState
import LasTrack.duxtami.app.ui.common.Formatters
import LasTrack.duxtami.app.ui.common.RouteImageStore
import LasTrack.duxtami.app.ui.common.RouteListItem
import LasTrack.duxtami.app.ui.glass.LocalIsGlassNavBar
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    onImportClick: () -> Unit,
    onOpenMapRecord: () -> Unit = {},
    onOpenRoute: (String) -> Unit,
    onOpenRoutes: () -> Unit = {},
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isGlassNav = LocalIsGlassNavBar.current

    val routes by viewModel.filteredRoutes.collectAsStateWithLifecycle()
    val allRoutes by viewModel.allRoutes.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val visibleRouteIds by viewModel.visibleRouteIds.collectAsStateWithLifecycle()
    val prefs by viewModel.appPreferences.collectAsStateWithLifecycle()
    val geometries by viewModel.geometries.collectAsStateWithLifecycle()
    val imageRevision by RouteImageStore.revision.collectAsStateWithLifecycle()

    var actionRoute by remember { mutableStateOf<RouteSummary?>(null) }
    var deleteRoute by remember { mutableStateOf<RouteSummary?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }
    var imagePickRouteId by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val routeId = imagePickRouteId
        imagePickRouteId = null
        if (uri != null && routeId != null) {
            scope.launch {
                val path = RouteImageStore.saveImage(context, routeId, uri.toString())
                Toast.makeText(
                    context,
                    if (path != null) "Custom route image updated" else "Could not save image",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.nav_home),
                        fontWeight = FontWeight.SemiBold,
                    )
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
                modifier = if (isGlassNav) {
                    Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 82.dp)
                } else {
                    Modifier
                },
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
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = if (isGlassNav) 168.dp else 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                // Text-only pill filter chips + Sort by chip (no leading icons!)
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HomeRouteFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { viewModel.selectFilter(filter) },
                                shape = CircleShape,
                                label = { Text(filter.label, maxLines = 1) },
                            )
                        }

                        Box {
                            FilterChip(
                                selected = sortOrder != RouteSortOrder.NEWEST,
                                onClick = { showSortMenu = true },
                                shape = CircleShape,
                                label = { Text("Sort: ${sortOrder.label}", maxLines = 1) },
                            )
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false },
                            ) {
                                RouteSortOrder.entries.forEach { order ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = order.label,
                                                fontWeight = if (order == sortOrder) FontWeight.Bold else FontWeight.Normal,
                                                color = if (order == sortOrder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            )
                                        },
                                        onClick = {
                                            viewModel.selectSortOrder(order)
                                            showSortMenu = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // Active pinned-on-map summary pill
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
                            title = if (allRoutes.isNullOrEmpty()) stringResource(R.string.empty_home_title) else "No matching routes",
                            description = when (selectedFilter) {
                                HomeRouteFilter.ALL -> stringResource(R.string.empty_home_message)
                                HomeRouteFilter.RECORDED -> "Record a live GPS track on the Map tab and it will appear here."
                                HomeRouteFilter.ON_MAP -> "Long-press any route to pin it on the map."
                                else -> "Try another filter chip or import a GPX, KML, or KMZ file."
                            },
                            actionLabel = if (selectedFilter != HomeRouteFilter.RECORDED && selectedFilter != HomeRouteFilter.ON_MAP) {
                                stringResource(R.string.import_route)
                            } else null,
                            onAction = if (selectedFilter != HomeRouteFilter.RECORDED && selectedFilter != HomeRouteFilter.ON_MAP) {
                                onImportClick
                            } else null,
                        )
                    }
                    else -> itemsIndexed(list, key = { _, it -> it.id }) { idx, route ->
                        val isOnMap = route.id in visibleRouteIds
                        val customPath = remember(route.id, imageRevision) { RouteImageStore.getImagePath(context, route.id) }
                        LaunchedEffect(route.id) {
                            if (prefs.routePreviewMode == ListPreviewMode.MINI_MAP || customPath == null) {
                                viewModel.loadGeometryIfNeeded(route.id)
                            }
                        }
                        Surface(
                            shape = GroupedItemShapes.forIndex(idx, list.size),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            RouteListItem(
                                route = route,
                                isShownOnMap = isOnMap,
                                previewMode = prefs.routePreviewMode,
                                geometry = geometries[route.id],
                                customImagePath = customPath,
                                routeColorMode = prefs.routeColorMode,
                                routeLineColor = prefs.routeLineColor,
                                onClick = { onOpenRoute(route.id) },
                                onLongClick = { actionRoute = route },
                            )
                        }
                    }
                }

                if (!routes.isNullOrEmpty()) {
                    item {
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = "Tip: Long-press any route to pin on map, add a custom image, or flip A ↔ B.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }

    actionRoute?.let { route ->
        val isOnMap = route.id in visibleRouteIds
        val hasImage = remember(route.id, imageRevision) { RouteImageStore.getImagePath(context, route.id) != null }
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
                    shape = GroupedItemShapes.Top,
                    color = if (isOnMap) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.toggleRouteOnMap(route.id) },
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
                            Text(if (isOnMap) "Always visible on map" else "Pin this route's line on the map")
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
                    shape = GroupedItemShapes.Middle,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            imagePickRouteId = route.id
                            actionRoute = null
                            imagePicker.launch("image/*")
                        },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text(if (hasImage) "Change custom image" else "Set custom image") },
                        supportingContent = { Text("Shown on route card instead of mini map preview") },
                    )
                }

                Surface(
                    shape = GroupedItemShapes.Middle,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val id = route.id
                            actionRoute = null
                            viewModel.reverseRoute(id)
                            Toast.makeText(context, "Route direction flipped (B → A)", Toast.LENGTH_SHORT).show()
                        },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Filled.SwapVert, contentDescription = null, tint = MaterialTheme.colorScheme.secondary) },
                        headlineContent = { Text("Flip Route Direction (A ↔ B)") },
                    )
                }

                Surface(
                    shape = GroupedItemShapes.Middle,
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
                        headlineContent = { Text("Open details & directions") },
                    )
                }

                Surface(
                    shape = GroupedItemShapes.Bottom,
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
                RouteImageStore.deleteImage(context, route.id)
                viewModel.deleteRoute(route.id)
                deleteRoute = null
            },
            onDismiss = { deleteRoute = null },
        )
    }
}
