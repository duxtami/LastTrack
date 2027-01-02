@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package LasTrack.duxtami.app.navigation

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.consumeWindowInsets
import LasTrack.duxtami.app.R
import LasTrack.duxtami.app.core.model.CoordinateParser
import LasTrack.duxtami.app.core.model.NavBarStyle
import LasTrack.duxtami.app.ui.details.RouteDetailsScreen
import LasTrack.duxtami.app.ui.explore.ExplorerScreen
import LasTrack.duxtami.app.ui.glass.GlassNavItem
import LasTrack.duxtami.app.ui.glass.LastTrackGlassNavBar
import LasTrack.duxtami.app.ui.glass.LocalAppBackdrop
import LasTrack.duxtami.app.ui.glass.LocalGlassEffectConfig
import LasTrack.duxtami.app.ui.glass.backdrop.backdrops.layerBackdrop
import LasTrack.duxtami.app.ui.glass.backdrop.backdrops.rememberLayerBackdrop
import LasTrack.duxtami.app.ui.glass.isGlassAllowed
import LasTrack.duxtami.app.ui.glass.rememberLastTrackGlassConfig
import LasTrack.duxtami.app.ui.home.HomeScreen
import LasTrack.duxtami.app.ui.importflow.ImportEvent
import LasTrack.duxtami.app.ui.importflow.ImportHost
import LasTrack.duxtami.app.ui.importflow.ImportViewModel
import LasTrack.duxtami.app.ui.logs.AppLogger
import LasTrack.duxtami.app.ui.maps.MapsScreen
import LasTrack.duxtami.app.ui.places.SavedPlacesScreen
import LasTrack.duxtami.app.ui.settings.SettingsScreen
import LasTrack.duxtami.app.ui.trains.TrainsScreen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.CircularProgressIndicator
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLDecoder
import java.net.URLEncoder

object Routes {
    const val HOME = "home"
    const val ROUTES_PATTERN = "routes?search={search}"
    const val ROUTES = "routes"
    const val MAPS_PATTERN = "maps?routeId={routeId}&lat={lat}&lon={lon}&title={title}&navigate={navigate}&replay={replay}&source={source}"
    const val MAPS = "maps"
    const val EXPLORE = "explore"
    const val SAVED = "saved"
    const val SETTINGS = "settings"
    const val TRAINS = "trains"
    const val DETAILS_PATTERN = "details/{routeId}"

    fun details(id: String) = "details/${java.net.URLEncoder.encode(id, "UTF-8")}"
    fun mapsFor(id: String, startNavigation: Boolean = false, replay: Boolean = false) =
        "maps?routeId=${java.net.URLEncoder.encode(id, "UTF-8")}&navigate=$startNavigation&replay=$replay"
    fun routesSearch() = "routes?search=true"
    fun trainPoint(latitude: Double, longitude: Double, title: String) =
        "maps?lat=$latitude&lon=$longitude&title=${URLEncoder.encode(title, "UTF-8")}&source=loko"
}

private data class TopLevel(
    val pattern: String,
    val target: String,
    val label: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

private val topLevelDestinations = listOf(
    TopLevel(Routes.HOME, Routes.HOME, R.string.nav_home, Icons.Outlined.Home, Icons.Filled.Home),
    TopLevel(Routes.MAPS_PATTERN, Routes.MAPS, R.string.nav_maps, Icons.Outlined.Map, Icons.Filled.Map),
    TopLevel(Routes.SAVED, Routes.SAVED, R.string.nav_saved_places, Icons.Outlined.Place, Icons.Filled.Place),
)

private val importMimeTypes = arrayOf(
    "application/gpx+xml",
    "application/vnd.google-earth.kml+xml",
    "application/vnd.google-earth.kmz",
    "application/xml",
    "text/xml",
    "application/zip",
    "application/octet-stream",
)

private fun NavHostController.navigateTopLevel(target: String) {
    val currentRoute = currentDestination?.route
    if (currentRoute == target) return
    if (target == Routes.MAPS && currentRoute == Routes.MAPS_PATTERN) return
    AppLogger.i("Nav", "Tab switch -> $target (from ${currentRoute ?: "none"})")
    runCatching {
        if (target == Routes.HOME) {
            val popped = popBackStack(Routes.HOME, inclusive = false)
            if (!popped) {
                navigate(Routes.HOME) {
                    popUpTo(graph.id) { inclusive = true }
                    launchSingleTop = true
                }
            }
            return
        }
        val useSavedState = target != Routes.MAPS && currentRoute != Routes.MAPS_PATTERN
        navigate(target) {
            popUpTo(graph.findStartDestination().id) { saveState = useSavedState }
            launchSingleTop = true
            restoreState = useSavedState
        }
    }.onFailure { err ->
        AppLogger.e("Nav", "Failed navigating to $target", err)
        runCatching {
            navigate(target) {
                popUpTo(graph.id) { inclusive = true }
                launchSingleTop = true
            }
        }
    }
}

@Composable
fun LasTrackApp(
    navBarStyle: NavBarStyle = NavBarStyle.LIQUID_GLASS,
    mapBottomDark: Boolean? = null,
    sharedPlaceInput: String? = null,
    onConsumeSharedPlace: () -> Unit = {},
    onRequestMapTarget: (Double, Double, String?) -> Unit = { _, _, _ -> },
    sharedFileUri: String? = null,
    onConsumeSharedFile: () -> Unit = {},
    openExplore: Boolean = false,
    onConsumeExploreRequest: () -> Unit = {},
    importViewModel: ImportViewModel = hiltViewModel(),
) {
    CompositionLocalProvider(
        LasTrack.duxtami.app.ui.glass.LocalIosIcons provides (navBarStyle == NavBarStyle.LIQUID_GLASS),
    ) {
        val navController = rememberNavController()
        val snackbar = remember { SnackbarHostState() }
        val importState by importViewModel.state.collectAsStateWithLifecycle()
        val scope = rememberCoroutineScope()

        LaunchedEffect(openExplore) {
            if (openExplore) {
                navController.navigateTopLevel(Routes.MAPS)
                navController.navigate(Routes.EXPLORE) { launchSingleTop = true }
                onConsumeExploreRequest()
            }
        }

        var pendingSharedLocation by remember { mutableStateOf<String?>(null) }
        var activePlaceForSavedTab by remember { mutableStateOf<String?>(null) }
        var activePlaceRequestId by remember { mutableLongStateOf(0L) }
        var isResolvingMapTarget by remember { mutableStateOf(false) }
        var sharedLocationError by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(sharedPlaceInput) {
            if (!sharedPlaceInput.isNullOrBlank()) {
                pendingSharedLocation = sharedPlaceInput
                isResolvingMapTarget = false
                sharedLocationError = null
            }
        }

        LaunchedEffect(sharedFileUri) {
            if (!sharedFileUri.isNullOrBlank()) {
                importViewModel.import(sharedFileUri)
                onConsumeSharedFile()
            }
        }

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) importViewModel.import(uri.toString())
        }
        val launchImport = remember(picker) { { picker.launch(importMimeTypes) } }

        val importedMessage = stringResource(R.string.route_imported)
        val openLabel = stringResource(R.string.action_open)
        LaunchedEffect(importViewModel) {
            importViewModel.events.collect { event ->
                when (event) {
                    is ImportEvent.OpenRoute -> navController.navigate(Routes.details(event.routeId))
                    is ImportEvent.Imported -> {
                        val result = snackbar.showSnackbar(importedMessage, actionLabel = openLabel)
                        if (result == SnackbarResult.ActionPerformed) navController.navigate(Routes.details(event.routeId))
                    }
                }
            }
        }

        val backStackEntry by navController.currentBackStackEntryAsState()
        val destination = backStackEntry?.destination
        val showNav = destination?.hierarchy?.any { d -> topLevelDestinations.any { it.pattern == d.route } } == true
        val wide = LocalConfiguration.current.screenWidthDp >= 600
        val isGlassNav = !wide && navBarStyle == NavBarStyle.LIQUID_GLASS
        val selectedTabIndex = topLevelDestinations.indexOfFirst { item ->
            destination?.hierarchy?.any { it.route == item.pattern } == true
        }.coerceAtLeast(0)

        val glassItems = topLevelDestinations.map { item ->
            GlassNavItem(
                route = item.target,
                label = stringResource(item.label),
                selectedIcon = item.selectedIcon,
                unselectedIcon = item.icon,
            )
        }

        val isOnMapsTab = destination?.hierarchy?.any { it.route == Routes.MAPS_PATTERN } == true
        val effectiveMapBottomDark = if (isOnMapsTab) mapBottomDark else null
        val glassConfig = rememberLastTrackGlassConfig(forceDarkBackdrop = effectiveMapBottomDark)
        val appBackdrop = rememberLayerBackdrop()
        var mapGlassBackdrop by remember { mutableStateOf<LasTrack.duxtami.app.ui.glass.backdrop.Backdrop?>(null) }
        val publishMapGlassBackdrop = remember { { backdrop: LasTrack.duxtami.app.ui.glass.backdrop.Backdrop? -> mapGlassBackdrop = backdrop } }
        val useGlassBackdrop = isGlassNav && isGlassAllowed()

        Row(Modifier.fillMaxSize()) {
            if (wide && showNav) {
                NavigationRail {
                    topLevelDestinations.forEach { item ->
                        val selected = destination?.hierarchy?.any { it.route == item.pattern } == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navController.navigateTopLevel(item.target) },
                            icon = { Icon(if (selected) item.selectedIcon else item.icon, contentDescription = null) },
                            label = { Text(stringResource(item.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        )
                    }
                }
            }

            if (isGlassNav) {
                CompositionLocalProvider(
                    LocalAppBackdrop provides (if (isOnMapsTab) mapGlassBackdrop ?: appBackdrop else appBackdrop),
                    LasTrack.duxtami.app.ui.glass.LocalMapGlassBackdrop provides publishMapGlassBackdrop,
                    LocalGlassEffectConfig provides glassConfig,
                    LasTrack.duxtami.app.ui.glass.LocalIsGlassNavBar provides true,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (useGlassBackdrop && showNav) {
                                        Modifier.layerBackdrop(appBackdrop)
                                    } else {
                                        Modifier
                                    },
                                )
                                .background(MaterialTheme.colorScheme.background),
                        ) {
                            AppNavHost(
                                navController = navController,
                                onImportClick = launchImport,
                                sharedPlaceInput = activePlaceForSavedTab,
                                sharedPlaceRequestId = activePlaceRequestId,
                                onConsumeSharedPlace = { activePlaceForSavedTab = null },
                                onRequestMapTarget = onRequestMapTarget,
                            )
                        }

                        androidx.compose.animation.AnimatedVisibility(
                            visible = showNav,
                            enter = fadeIn(tween(200)) + slideInVertically(tween(240)) { it / 2 },
                            exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 2 },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        ) {
                            LastTrackGlassNavBar(
                                items = glassItems,
                                selectedIndex = selectedTabIndex,
                                forceDarkBackdrop = effectiveMapBottomDark,
                                glassConfig = glassConfig,
                                onItemSelected = { index ->
                                    topLevelDestinations.getOrNull(index)?.let {
                                        navController.navigateTopLevel(it.target)
                                    }
                                },
                            )
                        }

                        SnackbarHost(
                            hostState = snackbar,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .imePadding()
                                .padding(
                                    start = 16.dp,
                                    end = 16.dp,
                                    bottom = if (isOnMapsTab) 166.dp else if (showNav) 96.dp else 16.dp,
                                ),
                        )
                    }
                }
            } else {
                CompositionLocalProvider(LasTrack.duxtami.app.ui.glass.LocalIsGlassNavBar provides false) {
                Scaffold(
                    modifier = Modifier.weight(1f),
                    contentWindowInsets = WindowInsets(0),
                    snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = if (isOnMapsTab) 84.dp else 0.dp)) },
                    bottomBar = {
                        if (!wide && showNav) {
                            NavigationBar {
                                topLevelDestinations.forEach { item ->
                                    val selected = destination?.hierarchy?.any { it.route == item.pattern } == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navController.navigateTopLevel(item.target) },
                                        icon = { Icon(if (selected) item.selectedIcon else item.icon, contentDescription = null) },
                                        label = { Text(stringResource(item.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    )
                                }
                            }
                        }
                    },
                ) { padding ->
                    val insetModifier = when {
                        wide && showNav -> Modifier.navigationBarsPadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                        wide -> Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        else -> Modifier
                    }
                    Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).then(insetModifier)) {
                        AppNavHost(
                            navController = navController,
                            onImportClick = launchImport,
                            sharedPlaceInput = activePlaceForSavedTab,
                            sharedPlaceRequestId = activePlaceRequestId,
                            onConsumeSharedPlace = { activePlaceForSavedTab = null },
                            onRequestMapTarget = onRequestMapTarget,
                        )
                    }
                }
                }
            }
        }

        // Modal Choice Sheet when a Google Maps link or location is shared
        pendingSharedLocation?.let { input ->
            ModalBottomSheet(
                onDismissRequest = {
                    if (!isResolvingMapTarget) {
                        pendingSharedLocation = null
                        sharedLocationError = null
                        onConsumeSharedPlace()
                    }
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "Shared Location",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = input,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    sharedLocationError?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }

                    Spacer(Modifier.size(4.dp))

                    // 1. Save to Places
                    Surface(
                        onClick = {
                            activePlaceRequestId += 1L
                            activePlaceForSavedTab = input
                            pendingSharedLocation = null
                            sharedLocationError = null
                            onConsumeSharedPlace()
                            navController.navigateTopLevel(Routes.SAVED)
                        },
                        enabled = !isResolvingMapTarget,
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                Icon(Icons.Filled.BookmarkAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            },
                            headlineContent = { Text("Save to Places", fontWeight = FontWeight.Bold) },
                            supportingContent = { Text("Save with custom name, M3 icon, category & notes") },
                        )
                    }

                    // 2. View on Map
                    Surface(
                        onClick = {
                            val raw = input
                            sharedLocationError = null
                            isResolvingMapTarget = true
                            scope.launch {
                                try {
                                    val target = withTimeoutOrNull(8_000L) {
                                        var placeQuery: String? = null
                                        val parsed = runCatching {
                                            CoordinateParser.resolveAndParse(raw, onPlaceQuery = { placeQuery = it })
                                        }.getOrNull()
                                        if (parsed != null) return@withTimeoutOrNull parsed

                                        val searchFromQuery = placeQuery?.let { q ->
                                            runCatching {
                                                LasTrack.duxtami.app.ui.maps.PlaceSearchManager.search(q).firstOrNull()
                                            }.getOrNull()?.let { r ->
                                                CoordinateParser.ParsedCoordinates(r.latitude, r.longitude, r.title)
                                            }
                                        }
                                        if (searchFromQuery != null) return@withTimeoutOrNull searchFromQuery

                                        val fallbackParsed = CoordinateParser.parse(raw)
                                        if (fallbackParsed != null) return@withTimeoutOrNull fallbackParsed

                                        val textHint = raw
                                            .replace(Regex("""https?://\S+""", RegexOption.IGNORE_CASE), " ")
                                            .replace(Regex("""shared via google maps""", RegexOption.IGNORE_CASE), " ")
                                            .trim()
                                        if (textHint.length >= 2) {
                                            runCatching {
                                                LasTrack.duxtami.app.ui.maps.PlaceSearchManager.search(textHint).firstOrNull()
                                            }.getOrNull()?.let { r ->
                                                CoordinateParser.ParsedCoordinates(r.latitude, r.longitude, r.title)
                                            }
                                        } else null
                                    }

                                    if (target != null) {
                                        val title = target.suggestedName?.takeIf { it.isNotBlank() } ?: "Shared Location"
                                        AppLogger.i("Nav", "Shared location -> maps ($title)")
                                        pendingSharedLocation = null
                                        sharedLocationError = null
                                        onConsumeSharedPlace()
                                        onRequestMapTarget(target.latitude, target.longitude, title)
                                        navController.navigateTopLevel(Routes.MAPS)
                                    } else {
                                        sharedLocationError = "Could not pinpoint exact coordinates for this link. Try Save to Places to search manually, or check your internet connection."
                                    }
                                } catch (e: Exception) {
                                    AppLogger.e("Nav", "Failed resolving shared location", e)
                                    sharedLocationError = "Something went wrong while resolving this location. Please try Save to Places."
                                } finally {
                                    isResolvingMapTarget = false
                                }
                            }
                        },
                        enabled = !isResolvingMapTarget,
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                if (isResolvingMapTarget) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.5.dp,
                                    )
                                } else {
                                    Icon(Icons.Filled.Map, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                }
                            },
                            headlineContent = {
                                Text(
                                    if (isResolvingMapTarget) "Finding location…" else "View / Inspect on Map",
                                    fontWeight = FontWeight.Bold,
                                )
                            },
                            supportingContent = {
                                Text(
                                    if (isResolvingMapTarget) {
                                        "Resolving shared link coordinates"
                                    } else {
                                        "Pinpoint coordinates directly on the active map"
                                    },
                                )
                            },
                        )
                    }
                }
            }
        }

        ImportHost(
            state = importState,
            onCancel = importViewModel::dismiss,
            onRetry = {
                importViewModel.dismiss()
                launchImport()
            },
        )
    }
}

@Composable
private fun AppNavHost(
    navController: NavHostController,
    onImportClick: () -> Unit,
    sharedPlaceInput: String? = null,
    sharedPlaceRequestId: Long = 0L,
    onConsumeSharedPlace: () -> Unit = {},
    onRequestMapTarget: (Double, Double, String?) -> Unit = { _, _, _ -> },
) {
    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None },
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                onImportClick = onImportClick,
                onOpenMapRecord = { navController.navigateTopLevel(Routes.MAPS) },
                onOpenRoute = { navController.navigate(Routes.details(it)) },
                onOpenRoutes = { navController.navigate(Routes.ROUTES) },
                onOpenSearch = { navController.navigate(Routes.routesSearch()) { launchSingleTop = true } },
                onOpenTrains = { navController.navigate(Routes.TRAINS) { launchSingleTop = true } },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(
            Routes.ROUTES_PATTERN,
            arguments = listOf(navArgument("search") { type = NavType.BoolType; defaultValue = false }),
        ) { entry ->
            HomeScreen(
                onImportClick = onImportClick,
                onOpenMapRecord = { navController.navigateTopLevel(Routes.MAPS) },
                onOpenRoute = { navController.navigate(Routes.details(it)) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                initialSearch = entry.arguments?.getBoolean("search") ?: false,
            )
        }
        composable(
            Routes.MAPS_PATTERN,
            arguments = listOf(
                navArgument("routeId") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("lat") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("lon") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("title") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("navigate") { type = NavType.BoolType; defaultValue = false },
                navArgument("replay") { type = NavType.BoolType; defaultValue = false },
                navArgument("source") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { entry ->
            val lat = entry.arguments?.getString("lat")?.toDoubleOrNull()
            val lon = entry.arguments?.getString("lon")?.toDoubleOrNull()
            val routeId = entry.arguments?.getString("routeId")?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            }
            val startNav = entry.arguments?.getBoolean("navigate") ?: false
            val title = entry.arguments?.getString("title")?.let {
                runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            }
            MapsScreen(
                onTrains = { navController.navigate(Routes.TRAINS) },
                onExplore = { pin ->
                    navController.currentBackStackEntry?.savedStateHandle?.set("destinationPin",
                        pin?.let { arrayOf(it.name,it.lat.toString(),it.lon.toString()) })
                    navController.navigate(Routes.EXPLORE)
                },
                targetLat = lat,
                targetLon = lon,
                targetTitle = title,
                initialRouteId = routeId,
                startNavigation = startNav,
                startReplay = entry.arguments?.getBoolean("replay") ?: false,
                trainDataAttribution = entry.arguments?.getString("source") == "loko",
            )
        }
        composable(Routes.EXPLORE) {
            val data = remember { navController.previousBackStackEntry?.savedStateHandle?.get<Array<String>>("destinationPin") }
            ExplorerScreen(destination = data?.let {
                LasTrack.duxtami.app.ui.maps.StopPin(it[0],it[1].toDouble(),it[2].toDouble())
            }, onBack = { navController.popBackStack() }, onOpenSettings = { navController.navigate(Routes.SETTINGS) })
        }
        composable(Routes.TRAINS) {
            TrainsScreen(
                onBack = { navController.popBackStack() },
                onShowOnMap = { latitude, longitude, title ->
                    navController.navigate(Routes.trainPoint(latitude, longitude, title)) { launchSingleTop = true }
                },
            )
        }
        composable(Routes.SAVED) {
            SavedPlacesScreen(
                onOpenOnMap = { lat, lon, name ->
                    AppLogger.i("Nav", "SavedPlace -> maps ($name)")
                    onRequestMapTarget(lat, lon, name)
                    navController.navigateTopLevel(Routes.MAPS)
                },
                sharedPlaceInput = sharedPlaceInput,
                sharedPlaceRequestId = sharedPlaceRequestId,
                onConsumeSharedPlace = onConsumeSharedPlace,
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
        composable(
            Routes.DETAILS_PATTERN,
            arguments = listOf(navArgument("routeId") { type = NavType.StringType }),
        ) {
            RouteDetailsScreen(
                onBack = { navController.popBackStack() },
                onOpenOnMap = { navController.navigate(Routes.mapsFor(it, startNavigation = false)) },
                onStartDirections = { navController.navigate(Routes.mapsFor(it, startNavigation = true)) },
                onReplayRoute = { navController.navigate(Routes.mapsFor(it, replay = true)) },
            )
        }
    }
}
