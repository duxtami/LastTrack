@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package LasTrack.duxtami.app.ui.home

import LasTrack.duxtami.app.R
import LasTrack.duxtami.app.core.model.RouteSortOrder
import LasTrack.duxtami.app.core.model.RouteSummary
import LasTrack.duxtami.app.theme.GroupedItemShapes
import LasTrack.duxtami.app.ui.common.DeleteRouteDialog
import LasTrack.duxtami.app.ui.common.EmptyState
import LasTrack.duxtami.app.ui.common.Formatters
import LasTrack.duxtami.app.ui.common.LastTrackSegments
import LasTrack.duxtami.app.ui.common.RenameRouteDialog
import LasTrack.duxtami.app.ui.common.RouteImageStore
import LasTrack.duxtami.app.ui.common.RouteListItem
import LasTrack.duxtami.app.ui.common.UiMessage
import LasTrack.duxtami.app.ui.common.rememberRouteFileActions
import LasTrack.duxtami.app.ui.common.text
import LasTrack.duxtami.app.ui.glass.LocalIsGlassNavBar
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Train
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
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
    onOpenSearch: () -> Unit = {},
    onOpenTrains: (() -> Unit)? = null,
    onOpenSettings: () -> Unit,
    initialSearch: Boolean = false,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isGlassNav = LocalIsGlassNavBar.current
    val snackbar = remember { SnackbarHostState() }
    val searchFocusRequester = remember { FocusRequester() }

    val routes by viewModel.filteredRoutes.collectAsStateWithLifecycle()
    val allRoutes by viewModel.allRoutes.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val visibleRouteIds by viewModel.visibleRouteIds.collectAsStateWithLifecycle()
    val prefs by viewModel.appPreferences.collectAsStateWithLifecycle()
    val geometries by viewModel.geometries.collectAsStateWithLifecycle()
    val imageRevision by RouteImageStore.revision.collectAsStateWithLifecycle()

    var searchActive by rememberSaveable(initialSearch) { mutableStateOf(initialSearch) }
    var actionRoute by remember { mutableStateOf<RouteSummary?>(null) }
    var renameRoute by remember { mutableStateOf<RouteSummary?>(null) }
    var deleteRoute by remember { mutableStateOf<RouteSummary?>(null) }
    var showSortMenu by rememberSaveable { mutableStateOf(false) }
    var imagePickRouteId by rememberSaveable { mutableStateOf<String?>(null) }

    val fileActions = rememberRouteFileActions(
        prepareShare = viewModel::prepareShare,
        onExportToUri = viewModel::exportRoute,
    )

    val messageTexts = UiMessage.entries.associateWith { it.text() }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { snackbar.showSnackbar(messageTexts.getValue(it)) }
    }

    LaunchedEffect(searchActive) {
        if (searchActive) {
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    BackHandler(enabled = searchActive) {
        viewModel.setSearchQuery("")
        searchActive = false
    }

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
        snackbarHost = {
            SnackbarHost(
                hostState = snackbar,
                modifier = if (isGlassNav) Modifier.navigationBarsPadding().padding(bottom = 80.dp) else Modifier.navigationBarsPadding(),
            )
        },
        topBar = {
            TopAppBar(
                title = {
                    if (searchActive) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = viewModel::setSearchQuery,
                            placeholder = { Text(stringResource(R.string.search_routes_hint)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester),
                            trailingIcon = {
                                IconButton(onClick = {
                                    viewModel.setSearchQuery("")
                                    searchActive = false
                                }) {
                                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_clear_search))
                                }
                            },
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.nav_home),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                },
                actions = {
                    if (!searchActive) {
                        IconButton(onClick = { searchActive = true }) {
                            Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.cd_search_routes))
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.nav_settings))
                        }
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
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = if (isGlassNav) 168.dp else 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LastTrackSegments(
                            labels = HomeRouteFilter.entries.map { it.label },
                            selected = selectedFilter.ordinal,
                            modifier = Modifier.weight(1f),
                        ) {
                            viewModel.selectFilter(HomeRouteFilter.entries[it])
                        }
                        Box {
                            val isCustomSort = sortOrder != RouteSortOrder.NEWEST
                            Surface(
                                onClick = { showSortMenu = true },
                                shape = CircleShape,
                                color = if (isCustomSort) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier.size(44.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Sort,
                                        contentDescription = "Sort routes (${sortOrder.label})",
                                        tint = if (isCustomSort) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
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

                if (onOpenTrains != null && !searchActive) {
                    item(key = "trains") {
                        Surface(
                            onClick = onOpenTrains,
                            shape = GroupedItemShapes.Single,
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        ) {
                            ListItem(
                                headlineContent = { Text("Search trains", fontWeight = FontWeight.SemiBold) },
                                supportingContent = { Text("Between stations or by train number and name") },
                                leadingContent = {
                                    Icon(Icons.Filled.Train, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                },
                                trailingContent = { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            )
                        }
                    }
                }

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
                            icon = if (searchQuery.isNotBlank()) Icons.Filled.Search else Icons.Filled.Route,
                            title = when {
                                allRoutes.isNullOrEmpty() -> stringResource(R.string.empty_home_title)
                                searchQuery.isNotBlank() -> stringResource(R.string.no_results_title)
                                else -> "No matching routes"
                            },
                            description = when {
                                searchQuery.isNotBlank() -> stringResource(R.string.no_results_message)
                                selectedFilter == HomeRouteFilter.ALL -> stringResource(R.string.empty_home_message)
                                selectedFilter == HomeRouteFilter.RECORDED -> "Record a live GPS track on the Map tab and it will appear here."
                                selectedFilter == HomeRouteFilter.ON_MAP -> "Tap the menu on any route to pin it on the map."
                                else -> "Try another filter chip or import a GPX, KML, or KMZ file."
                            },
                            actionLabel = when {
                                searchQuery.isNotBlank() -> "Clear search"
                                selectedFilter == HomeRouteFilter.RECORDED -> "Open map"
                                !allRoutes.isNullOrEmpty() && selectedFilter != HomeRouteFilter.ALL -> "Show all routes"
                                else -> stringResource(R.string.import_route)
                            },
                            onAction = when {
                                searchQuery.isNotBlank() -> ({ viewModel.setSearchQuery("") })
                                selectedFilter == HomeRouteFilter.RECORDED -> onOpenMapRecord
                                !allRoutes.isNullOrEmpty() && selectedFilter != HomeRouteFilter.ALL -> ({ viewModel.selectFilter(HomeRouteFilter.ALL) })
                                else -> onImportClick
                            },
                        )
                    }
                    else -> itemsIndexed(list, key = { _, it -> it.id }) { idx, route ->
                        val isOnMap = route.id in visibleRouteIds
                        val customPath = remember(route.id, imageRevision) { RouteImageStore.getImagePath(context, route.id) }
                        LaunchedEffect(route.id, customPath) {
                            if (customPath == null) {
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
                                geometry = geometries[route.id],
                                customImagePath = customPath,
                                routeColorMode = prefs.routeColorMode,
                                routeLineColor = prefs.routeLineColor,
                                onClick = { onOpenRoute(route.id) },
                                onLongClick = { actionRoute = route },
                                trailing = {
                                    IconButton(onClick = { actionRoute = route }) {
                                        Icon(
                                            Icons.Filled.MoreVert,
                                            contentDescription = "Route options",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                            )
                        }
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
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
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

                Spacer(Modifier.size(4.dp))

                Surface(
                    shape = GroupedItemShapes.Top,
                    color = if (isOnMap) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = isOnMap,
                            role = Role.Switch,
                            onValueChange = { viewModel.toggleRouteOnMap(route.id) },
                        ),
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
                                onCheckedChange = null,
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
                    shape = GroupedItemShapes.Middle,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            renameRoute = route
                            actionRoute = null
                        },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Filled.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text(stringResource(R.string.action_rename)) },
                    )
                }

                Surface(
                    shape = GroupedItemShapes.Middle,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            actionRoute = null
                            fileActions.share(route)
                        },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Filled.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text(stringResource(R.string.action_share)) },
                    )
                }

                Surface(
                    shape = GroupedItemShapes.Middle,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            actionRoute = null
                            fileActions.export(route)
                        },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Filled.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text(stringResource(R.string.action_export)) },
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
                        },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Filled.SwapVert, contentDescription = null, tint = MaterialTheme.colorScheme.secondary) },
                        headlineContent = { Text("Flip Route Direction (A ↔ B)") },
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

    renameRoute?.let { route ->
        RenameRouteDialog(
            initialName = route.name,
            onConfirm = { newName ->
                viewModel.renameRoute(route.id, newName)
                renameRoute = null
            },
            onDismiss = { renameRoute = null },
        )
    }

    deleteRoute?.let { route ->
        DeleteRouteDialog(
            routeName = route.name,
            onConfirm = {
                val id = route.id
                deleteRoute = null
                viewModel.deleteRoute(id) {
                    RouteImageStore.deleteImage(context, id)
                }
            },
            onDismiss = { deleteRoute = null },
        )
    }
}
