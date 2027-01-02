@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package LasTrack.duxtami.app.ui.settings

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.RadioButton
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import LasTrack.duxtami.app.R
import LasTrack.duxtami.app.core.model.EndMarkerStyle
import LasTrack.duxtami.app.core.model.ListPreviewMode
import LasTrack.duxtami.app.core.model.MapProviderId
import LasTrack.duxtami.app.core.model.NavBarStyle
import LasTrack.duxtami.app.core.model.ParkingMarkerStyle
import LasTrack.duxtami.app.core.model.RouteColorMode
import LasTrack.duxtami.app.core.model.RouteLineStyle
import LasTrack.duxtami.app.core.model.RouteLineWidth
import LasTrack.duxtami.app.core.model.StartMarkerStyle
import LasTrack.duxtami.app.core.model.ThemeMode
import LasTrack.duxtami.app.core.model.WaypointMarkerStyle
import LasTrack.duxtami.app.core.parser.RouteColorizer
import LasTrack.duxtami.app.theme.GroupedItemShapes
import LasTrack.duxtami.app.ui.common.ChoiceDialog
import LasTrack.duxtami.app.ui.logs.AppLogger
import LasTrack.duxtami.app.ui.logs.LogsScreen
import LasTrack.duxtami.app.ui.maps.MapMarkerArt
import LasTrack.duxtami.app.ui.maps.MapboxSetupDialog
import LasTrack.duxtami.app.ui.maps.providerName
import LasTrack.duxtami.app.ui.maps.providerRequirement
import LasTrack.duxtami.app.ui.settings.backup.BackupRestoreScreen
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LineStyle
import androidx.compose.material.icons.filled.LineWeight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Train
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private sealed interface SettingsDialog {
    data object Provider : SettingsDialog
    data class ProviderBasemap(val provider: MapProviderId) : SettingsDialog
    data object RouteColorModeDialog : SettingsDialog
    data object Privacy : SettingsDialog
    data object Licenses : SettingsDialog
}

private val RouteSolidColors = listOf(
    0xFF1E88E5.toInt(),
    0xFF00A859.toInt(),
    0xFFE53935.toInt(),
    0xFFFB8C00.toInt(),
    0xFF8E24AA.toInt(),
    0xFF00ACC1.toInt(),
    0xFFD81B60.toInt(),
    0xFF3949AB.toInt(),
    0xFFFDD835.toInt(),
)

@Composable
fun SettingsScreen(
    onBack: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = state.preferences
    val context = LocalContext.current
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    var showBackupRestore by rememberSaveable { mutableStateOf(false) }
    var showLogs by rememberSaveable { mutableStateOf(false) }
    val hasRecentCrash = remember(showLogs) { AppLogger.hasRecentCrash(context) }

    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0.2.0"
    }

    if (showBackupRestore) {
        BackHandler { showBackupRestore = false }
        BackupRestoreScreen(
            backupManager = viewModel.backupManager,
            preferencesRepository = viewModel.preferencesRepository,
            onBack = { showBackupRestore = false },
        )
        return
    }

    if (showLogs) {
        BackHandler { showLogs = false }
        LogsScreen(onBack = { showLogs = false })
        return
    }

    var showMapboxSetup by rememberSaveable { mutableStateOf(false) }
    if (showMapboxSetup) {
        MapboxSetupDialog(
            preferences = prefs,
            onSave = { token, style -> viewModel.update { it.copy(mapboxAccessToken = token, mapboxStyleUri = style) } },
            onDismiss = { showMapboxSetup = false },
        )
    }
    var showGooglePlacesSetup by rememberSaveable { mutableStateOf(false) }
    if (showGooglePlacesSetup) {
        LasTrack.duxtami.app.ui.maps.GooglePlacesSetupDialog(
            preferences = prefs,
            onSave = { key -> viewModel.update { it.copy(googlePlacesApiKey = key) } },
            onDismiss = { showGooglePlacesSetup = false },
        )
    }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.nav_settings)) },
                subtitle = { Text("Personalize theme, maps, colors & marker icons") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                if (hasRecentCrash) {
                    Surface(
                        onClick = { showLogs = true },
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Recent crash detected", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                                Text("Tap to view, copy, or share diagnostic logs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }

                // =============================================================
                // 1. Appearance & Expressive Theme
                // =============================================================
                SettingsSection(title = stringResource(R.string.settings_appearance)) {
                    Surface(
                        shape = GroupedItemShapes.Top,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                IconBadge(Icons.Filled.DarkMode, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                                Column {
                                    Text(stringResource(R.string.setting_theme), style = MaterialTheme.typography.titleMedium)
                                    Text("System, Light or Dark appearance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                            ) {
                                val modes = ThemeMode.entries
                                modes.forEachIndexed { index, mode ->
                                    val shapes = when (index) {
                                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                        modes.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                    }
                                    ToggleButton(
                                        checked = prefs.themeMode == mode,
                                        onCheckedChange = { viewModel.update { it.copy(themeMode = mode) } },
                                        shapes = shapes,
                                        colors = ToggleButtonDefaults.toggleButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            checkedContainerColor = MaterialTheme.colorScheme.primary,
                                            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = when (mode) {
                                                ThemeMode.SYSTEM -> Icons.Filled.BrightnessAuto
                                                ThemeMode.LIGHT -> Icons.Filled.LightMode
                                                ThemeMode.DARK -> Icons.Filled.DarkMode
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.size(6.dp))
                                        Text(
                                            when (mode) {
                                                ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
                                                ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                                                ThemeMode.DARK -> stringResource(R.string.theme_dark)
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Surface(
                        shape = GroupedItemShapes.Middle,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                IconBadge(
                                    if (prefs.navBarStyle == NavBarStyle.LIQUID_GLASS) {
                                        ImageVector.vectorResource(R.drawable.ic_cupertino_logo_apple)
                                    } else {
                                        Icons.Filled.Layers
                                    },
                                    MaterialTheme.colorScheme.secondaryContainer,
                                    MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Column {
                                    Text(stringResource(R.string.setting_interface_style), style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        if (prefs.navBarStyle == NavBarStyle.NORMAL) {
                                            stringResource(R.string.ios_material_style_description)
                                        } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                            stringResource(R.string.setting_interface_style_compat_desc)
                                        } else {
                                            stringResource(R.string.ios_icon_style_description)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                            ) {
                                val styles = NavBarStyle.entries
                                styles.forEachIndexed { index, style ->
                                    val shapes = if (index == 0) {
                                        ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    } else {
                                        ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    }
                                    ToggleButton(
                                        checked = prefs.navBarStyle == style,
                                        onCheckedChange = { viewModel.update { it.copy(navBarStyle = style) } },
                                        shapes = shapes,
                                        colors = ToggleButtonDefaults.toggleButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            checkedContainerColor = MaterialTheme.colorScheme.primary,
                                            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        if (style == NavBarStyle.LIQUID_GLASS) {
                                            Icon(
                                                painterResource(R.drawable.ic_cupertino_logo_apple),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        } else {
                                            Icon(Icons.Filled.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                        Spacer(Modifier.size(6.dp))
                                        Text(
                                            stringResource(
                                                if (style == NavBarStyle.LIQUID_GLASS) R.string.ios_interface_name
                                                else R.string.interface_style_material,
                                            ),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        ExpressiveSwitchRow(
                            icon = Icons.Filled.Palette,
                            title = stringResource(R.string.setting_dynamic_color),
                            subtitle = stringResource(R.string.setting_dynamic_color_desc),
                            checked = prefs.dynamicColor,
                            shape = GroupedItemShapes.Middle,
                            onCheckedChange = { v -> viewModel.update { it.copy(dynamicColor = v) } },
                        )
                    }

                    ExpressiveSwitchRow(
                        icon = Icons.Filled.Contrast,
                        title = stringResource(R.string.setting_amoled),
                        subtitle = stringResource(R.string.setting_amoled_desc),
                        checked = prefs.amoled,
                        shape = GroupedItemShapes.Bottom,
                        onCheckedChange = { v -> viewModel.update { it.copy(amoled = v) } },
                    )
                }

                // =============================================================
                // 2. Maps & Per-Provider Map Styles
                // =============================================================
                SettingsSection(title = stringResource(R.string.settings_maps)) {
                    ExpressiveValueRow(
                        icon = Icons.Filled.Layers,
                        title = "Mapbox & Studio",
                        value = if (prefs.mapboxAccessToken.isNotBlank()) "Connected · configure token/style" else "Connect a public access token",
                        shape = GroupedItemShapes.Top,
                        onClick = { showMapboxSetup = true },
                    )
                    ExpressiveValueRow(
                        icon = Icons.Filled.Storefront,
                        title = "Google Places (Photos & Reviews)",
                        value = if (prefs.googlePlacesApiKey.isNotBlank()) "Connected · live Google photos & reviews" else "Optional · add API key for live Google data",
                        shape = GroupedItemShapes.Middle,
                        onClick = { showGooglePlacesSetup = true },
                    )
                    ExpressiveValueRow(
                        icon = Icons.Filled.Map,
                        title = stringResource(R.string.setting_default_provider),
                        value = providerName(prefs.mapProvider),
                        supportingExtra = providerRequirement(prefs.mapProvider),
                        shape = GroupedItemShapes.Middle,
                        onClick = { dialog = SettingsDialog.Provider },
                    )

                    // Individual Map Style picker for EVERY available map provider!
                    MapProviderId.entries.forEach { provider ->
                        val styleName = state.selectedProviderBasemaps[provider]?.name ?: "Default"
                        ExpressiveValueRow(
                            icon = Icons.Filled.Layers,
                            title = "${providerName(provider)} style",
                            value = styleName,
                            shape = GroupedItemShapes.Middle,
                            onClick = { dialog = SettingsDialog.ProviderBasemap(provider) },
                        )
                    }

                    ExpressiveSwitchRow(
                        icon = Icons.Filled.Storefront,
                        title = stringResource(R.string.setting_show_map_places),
                        subtitle = stringResource(R.string.setting_show_map_places_desc),
                        checked = prefs.showMapPlaces,
                        shape = GroupedItemShapes.Middle,
                        onCheckedChange = { v -> viewModel.update { it.copy(showMapPlaces = v) } },
                    )
                    ExpressiveSwitchRow(
                        icon = Icons.Filled.Train,
                        title = stringResource(R.string.setting_show_live_trains),
                        subtitle = stringResource(R.string.setting_show_live_trains_desc),
                        checked = prefs.showLiveTrains,
                        shape = GroupedItemShapes.Middle,
                        onCheckedChange = { enabled -> viewModel.update { it.copy(showLiveTrains = enabled) } },
                    )
                    ExpressiveSwitchRow(
                        icon = Icons.Filled.FitScreen,
                        title = stringResource(R.string.setting_auto_fit),
                        subtitle = stringResource(R.string.setting_auto_fit_desc),
                        checked = prefs.autoFitRoute,
                        shape = GroupedItemShapes.Middle,
                        onCheckedChange = { v -> viewModel.update { it.copy(autoFitRoute = v) } },
                    )
                    ExpressiveSwitchRow(
                        icon = Icons.Filled.Flag,
                        title = stringResource(R.string.setting_start_end),
                        subtitle = null,
                        checked = prefs.showStartEndMarkers,
                        shape = GroupedItemShapes.Middle,
                        onCheckedChange = { v -> viewModel.update { it.copy(showStartEndMarkers = v) } },
                    )
                    ExpressiveSwitchRow(
                        icon = Icons.Filled.Place,
                        title = stringResource(R.string.setting_waypoints),
                        subtitle = null,
                        checked = prefs.showWaypoints,
                        shape = GroupedItemShapes.Middle,
                        onCheckedChange = { v -> viewModel.update { it.copy(showWaypoints = v) } },
                    )
                    ExpressiveSwitchRow(
                        icon = Icons.Filled.Explore,
                        title = stringResource(R.string.setting_compass),
                        subtitle = null,
                        checked = prefs.showCompass,
                        shape = GroupedItemShapes.Middle,
                        onCheckedChange = { v -> viewModel.update { it.copy(showCompass = v) } },
                    )
                    ExpressiveSwitchRow(
                        icon = Icons.Filled.Straighten,
                        title = stringResource(R.string.setting_scale),
                        subtitle = null,
                        checked = prefs.showScale,
                        shape = GroupedItemShapes.Bottom,
                        onCheckedChange = { v -> viewModel.update { it.copy(showScale = v) } },
                    )
                }

                // =============================================================
                // 3. Dedicated Map Icons & Marker Styles
                // =============================================================
                SettingsSection(title = "Map Icons & Marker Styles") {
                    MarkerStylePickerCard(
                        title = "Parking Icon",
                        icon = Icons.Filled.DirectionsBike,
                        shape = GroupedItemShapes.Top,
                        options = ParkingMarkerStyle.entries,
                        selected = prefs.parkingMarkerStyle,
                        labelOf = { it.label },
                        bitmapOf = { MapMarkerArt.createParkingMarker(context, it) },
                        onSelect = { style -> viewModel.update { it.copy(parkingMarkerStyle = style) } },
                    )
                    MarkerStylePickerCard(
                        title = "Route Start Icon (A)",
                        icon = Icons.Filled.PlayArrow,
                        shape = GroupedItemShapes.Middle,
                        options = StartMarkerStyle.entries,
                        selected = prefs.startMarkerStyle,
                        labelOf = { it.label },
                        bitmapOf = { MapMarkerArt.createStartMarker(context, it) },
                        onSelect = { style -> viewModel.update { it.copy(startMarkerStyle = style) } },
                    )
                    MarkerStylePickerCard(
                        title = "Route End Icon (B)",
                        icon = Icons.Filled.Flag,
                        shape = GroupedItemShapes.Middle,
                        options = EndMarkerStyle.entries,
                        selected = prefs.endMarkerStyle,
                        labelOf = { it.label },
                        bitmapOf = { MapMarkerArt.createEndMarker(context, it) },
                        onSelect = { style -> viewModel.update { it.copy(endMarkerStyle = style) } },
                    )
                    MarkerStylePickerCard(
                        title = "Waypoint Icon",
                        icon = Icons.Filled.Place,
                        shape = GroupedItemShapes.Bottom,
                        options = WaypointMarkerStyle.entries,
                        selected = prefs.waypointMarkerStyle,
                        labelOf = { it.label },
                        bitmapOf = { MapMarkerArt.createWaypointMarker(context, it) },
                        onSelect = { style -> viewModel.update { it.copy(waypointMarkerStyle = style) } },
                    )
                }

                // =============================================================
                // 4. Route Line Styling, Color Modes & Arrows
                // =============================================================
                SettingsSection(title = stringResource(R.string.settings_routes)) {
                    ExpressiveSwitchRow(
                        icon = Icons.Filled.Launch,
                        title = stringResource(R.string.setting_auto_open),
                        subtitle = stringResource(R.string.setting_auto_open_desc),
                        checked = prefs.autoOpenImported,
                        shape = GroupedItemShapes.Top,
                        onCheckedChange = { v -> viewModel.update { it.copy(autoOpenImported = v) } },
                    )

                    // Route Line Color Mode Picker with live gradient preview bar
                    Surface(
                        onClick = { dialog = SettingsDialog.RouteColorModeDialog },
                        shape = GroupedItemShapes.Middle,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column {
                                        Text("Route line color mode", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            prefs.routeColorMode.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                            }
                            val legend = RouteColorizer.legendFor(prefs.routeColorMode, prefs.routeLineColor)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(prefs.routeColorMode.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(Brush.horizontalGradient(legend.gradientArgb.map { Color(it) })),
                                )
                            }
                        }
                    }

                    // Solid Color Swatches
                    if (prefs.routeColorMode == RouteColorMode.SOLID) {
                        Surface(
                            shape = GroupedItemShapes.Middle,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text("Custom route color", style = MaterialTheme.typography.titleSmall)
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    RouteSolidColors.forEach { argb ->
                                        val isSel = prefs.routeLineColor == argb
                                        Surface(
                                            onClick = { viewModel.update { it.copy(routeLineColor = argb) } },
                                            shape = CircleShape,
                                            color = Color(argb),
                                            border = if (isSel) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else null,
                                            modifier = Modifier.size(38.dp),
                                        ) {
                                            if (isSel) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Line Width Selector
                    Surface(
                        shape = GroupedItemShapes.Middle,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(Icons.Filled.LineWeight, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(stringResource(R.string.setting_line_width), style = MaterialTheme.typography.titleSmall)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                            ) {
                                val widths = RouteLineWidth.entries
                                widths.forEachIndexed { idx, w ->
                                    val shapes = when (idx) {
                                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                        widths.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                    }
                                    ToggleButton(
                                        checked = prefs.routeLineWidth == w,
                                        onCheckedChange = { viewModel.update { it.copy(routeLineWidth = w) } },
                                        shapes = shapes,
                                        colors = ToggleButtonDefaults.toggleButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        ),
                                        modifier = Modifier.weight(1f),
                                    ) { Text(lineWidthLabel(w), maxLines = 1) }
                                }
                            }
                        }
                    }

                    // Line Style Selector (Solid / Dashed / Arrows!)
                    Surface(
                        shape = GroupedItemShapes.Bottom,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(Icons.Filled.LineStyle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Column {
                                    Text(stringResource(R.string.setting_line_style), style = MaterialTheme.typography.titleSmall)
                                    Text("Choose Arrows to show forward direction (A → B)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                            ) {
                                val styles = RouteLineStyle.entries
                                styles.forEachIndexed { idx, s ->
                                    val shapes = when (idx) {
                                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                        styles.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                    }
                                    ToggleButton(
                                        checked = prefs.routeLineStyle == s,
                                        onCheckedChange = { viewModel.update { it.copy(routeLineStyle = s) } },
                                        shapes = shapes,
                                        colors = ToggleButtonDefaults.toggleButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        ),
                                        modifier = Modifier.weight(1f),
                                    ) { Text(lineStyleLabel(s), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                }
                            }
                        }
                    }


                }

                // =============================================================
                // 5. Backup & Storage
                // =============================================================
                SettingsSection(title = stringResource(R.string.settings_storage)) {
                    Surface(
                        shape = GroupedItemShapes.Top,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth().clickable { showBackupRestore = true },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                IconBadge(Icons.Filled.Backup, MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
                                Column {
                                    Text("Backup & Restore", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text("Export or restore saved places and tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                                }
                            }
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }

                    Surface(
                        shape = GroupedItemShapes.Bottom,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Icon(Icons.Filled.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            headlineContent = { Text(stringResource(R.string.storage_saved_routes), fontWeight = FontWeight.SemiBold) },
                            supportingContent = {
                                Text(stringResource(R.string.storage_summary, state.routeCount, Formatter.formatShortFileSize(context, state.importedBytes)))
                            },
                        )
                    }
                }

                // =============================================================
                // 6. About
                // =============================================================
                SettingsSection(title = stringResource(R.string.settings_about)) {
                    Surface(
                        shape = GroupedItemShapes.Top,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_lasttrack_logo),
                                contentDescription = stringResource(R.string.app_name),
                                modifier = Modifier.size(56.dp).clip(CircleShape),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                                Text("Material 3 Expressive · Google Sans Flex", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer) {
                                Text("v$versionName", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onTertiaryContainer, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        }
                    }

                    Surface(
                        shape = GroupedItemShapes.Middle,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { dialog = SettingsDialog.Privacy },
                    ) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            headlineContent = { Text(stringResource(R.string.about_privacy)) },
                            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                        )
                    }

                    Surface(
                        shape = GroupedItemShapes.Middle,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { showLogs = true },
                    ) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = {
                                Icon(
                                    Icons.Filled.BugReport,
                                    contentDescription = null,
                                    tint = if (hasRecentCrash) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                )
                            },
                            headlineContent = { Text("Crash & App Logs") },
                            supportingContent = {
                                Text(
                                    text = if (hasRecentCrash) "Recent crash detected — tap to view" else "View, copy, or share diagnostic logs",
                                    color = if (hasRecentCrash) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                        )
                    }

                    Surface(
                        shape = GroupedItemShapes.Bottom,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { dialog = SettingsDialog.Licenses },
                    ) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            headlineContent = { Text(stringResource(R.string.about_licenses)) },
                            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                        )
                    }
                }
            }
        }
    }

    when (val activeDialog = dialog) {
        SettingsDialog.Provider -> ChoiceDialog(
            title = stringResource(R.string.setting_default_provider),
            options = MapProviderId.entries.map { it to providerName(it) },
            selected = prefs.mapProvider,
            onSelect = { provider -> viewModel.update { if (it.mapProvider == provider) it else it.withSelectedProvider(provider) } },
            onDismiss = { dialog = null },
        )
        is SettingsDialog.ProviderBasemap -> {
            val provider = activeDialog.provider
            val options = state.allProviderBasemaps[provider].orEmpty().map { it.id to it.name }
            val current = state.selectedProviderBasemaps[provider]?.id ?: prefs.basemapFor(provider)
            ChoiceDialog(
                title = "${providerName(provider)} Style",
                options = options,
                selected = current,
                onSelect = { styleId -> viewModel.update { it.withProviderBasemap(provider, styleId) } },
                onDismiss = { dialog = null },
            )
        }
        SettingsDialog.RouteColorModeDialog -> ModalBottomSheet(
            onDismissRequest = { dialog = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().selectableGroup(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                item {
                    Text("Route line color mode", style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp))
                }
                items(RouteColorMode.entries.size) { index ->
                    val mode = RouteColorMode.entries[index]
                    val selected = mode == prefs.routeColorMode
                    val scheme = MaterialTheme.colorScheme
                    Surface(
                        shape = GroupedItemShapes.forIndex(index, RouteColorMode.entries.size),
                        color = if (selected) scheme.primaryContainer else scheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton) {
                            viewModel.update { it.copy(routeColorMode = mode) }
                            dialog = null
                        },
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            RadioButton(selected, onClick = null)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(mode.label, style = MaterialTheme.typography.titleMedium)
                                Text(mode.subtitle, style = MaterialTheme.typography.bodyMedium)
                                val colors = RouteColorizer.legendFor(mode, prefs.routeLineColor).gradientArgb
                                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
                                    .background(Brush.horizontalGradient(colors.map { Color(it) })))
                            }
                        }
                    }
                }
            }
        }
        SettingsDialog.Privacy -> InfoDialog(R.string.about_privacy, R.string.about_privacy_text) { dialog = null }
        SettingsDialog.Licenses -> InfoDialog(R.string.about_licenses, R.string.about_licenses_text) { dialog = null }
        null -> Unit
    }
}

@Composable
private fun <T> MarkerStylePickerCard(
    title: String,
    icon: ImageVector,
    shape: Shape,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    bitmapOf: (T) -> android.graphics.Bitmap,
    onSelect: (T) -> Unit,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            options.chunked(4).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                row.forEach { option ->
                    val isSelected = option == selected
                    val bmp = remember(option) { bitmapOf(option) }
                    Surface(
                        modifier = Modifier.weight(1f),
                        onClick = { onSelect(option) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = labelOf(option),
                                modifier = Modifier.size(34.dp),
                            )
                            Text(
                                text = labelOf(option),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, bottom = 6.dp),
        )
        content()
    }
}

@Composable
private fun IconBadge(icon: ImageVector, container: Color, tint: Color) {
    Surface(shape = RoundedCornerShape(14.dp), color = container, modifier = Modifier.size(42.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun ExpressiveValueRow(
    icon: ImageVector,
    title: String,
    value: String,
    shape: Shape,
    supportingExtra: String? = null,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
            supportingContent = {
                Column {
                    Text(value, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    if (!supportingExtra.isNullOrBlank()) {
                        Text(supportingExtra, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        )
    }
}

@Composable
private fun ExpressiveSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    checked: Boolean,
    shape: Shape,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
            supportingContent = subtitle?.let { { Text(it) } },
            trailingContent = {
                if (LasTrack.duxtami.app.ui.glass.LocalIsGlassNavBar.current) {
                    LasTrack.duxtami.app.ui.glass.IosLiquidSwitch(
                        checked = checked,
                        onCheckedChange = null,
                    )
                } else {
                    Switch(
                        checked = checked,
                        onCheckedChange = null,
                        thumbContent = {
                            Icon(
                                imageVector = if (checked) Icons.Filled.Check else Icons.Filled.Close,
                                contentDescription = null,
                                modifier = Modifier.size(SwitchDefaults.IconSize),
                            )
                        },
                    )
                }
            },
        )
    }
}

@Composable
private fun lineWidthLabel(w: RouteLineWidth): String = stringResource(
    when (w) {
        RouteLineWidth.THIN -> R.string.width_thin
        RouteLineWidth.MEDIUM -> R.string.width_medium
        RouteLineWidth.THICK -> R.string.width_thick
    },
)

@Composable
private fun lineStyleLabel(s: RouteLineStyle): String = stringResource(
    when (s) {
        RouteLineStyle.SOLID -> R.string.style_solid
        RouteLineStyle.DASHED -> R.string.style_dashed
        RouteLineStyle.ARROWS -> R.string.style_arrows
    },
)

@Composable
private fun InfoDialog(title: Int, message: Int, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(message), modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
    )
}
