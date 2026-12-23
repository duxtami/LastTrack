@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package LasTrack.duxtami.app.ui.settings

import LasTrack.duxtami.app.R
import LasTrack.duxtami.app.core.model.DEFAULT_BASEMAP_ID
import LasTrack.duxtami.app.core.model.MapProviderId
import LasTrack.duxtami.app.core.model.NavBarStyle
import LasTrack.duxtami.app.core.model.RouteLineStyle
import LasTrack.duxtami.app.core.model.RouteLineWidth
import LasTrack.duxtami.app.core.model.ThemeMode
import LasTrack.duxtami.app.theme.GroupedItemShapes
import LasTrack.duxtami.app.ui.common.ChoiceDialog
import LasTrack.duxtami.app.ui.maps.providerName
import LasTrack.duxtami.app.ui.maps.providerRequirement
import LasTrack.duxtami.app.ui.maps.MapboxSetupDialog
import LasTrack.duxtami.app.ui.settings.backup.BackupRestoreScreen
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Launch
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LineStyle
import androidx.compose.material.icons.filled.LineWeight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private enum class SettingsDialog { PROVIDER, BASEMAP, PRIVACY, LICENSES }

@Composable
fun SettingsScreen(
    onBack: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = state.preferences
    val context = LocalContext.current
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    var showBackupRestore by remember { mutableStateOf(false) }

    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0.1.0"
    }

    if (showBackupRestore) {
        BackHandler { showBackupRestore = false }
        BackupRestoreScreen(
            backupManager = viewModel.backupManager,
            onBack = { showBackupRestore = false },
        )
        return
    }

    var showMapboxSetup by remember { mutableStateOf(false) }
    if (showMapboxSetup) {
        MapboxSetupDialog(
            preferences = prefs,
            onSave = { token, style -> viewModel.update { it.copy(mapboxAccessToken = token, mapboxStyleUri = style) } },
            onDismiss = { showMapboxSetup = false },
        )
    }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.nav_settings)) },
                subtitle = { Text("Personalize theme, maps & route experience") },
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
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .padding(bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // =============================================================
                // 1. Appearance & Expressive Theme
                // =============================================================
                SettingsSection(title = stringResource(R.string.settings_appearance)) {
                    // Connected Expressive ButtonGroup for App Theme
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
                                    Text(
                                        text = stringResource(R.string.setting_theme),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        text = "Switch between System, Light or Dark appearance",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                            ) {
                                val modes = ThemeMode.entries
                                modes.forEachIndexed { index, mode ->
                                    val checked = prefs.themeMode == mode
                                    val shapes = when (index) {
                                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                        modes.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                                    }
                                    ToggleButton(
                                        checked = checked,
                                        onCheckedChange = { viewModel.update { it.copy(themeMode = mode) } },
                                        shapes = shapes,
                                        colors = ToggleButtonDefaults.toggleButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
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
                                            text = when (mode) {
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
                                IconBadge(Icons.Filled.Layers, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                                Column {
                                    Text(
                                        text = "Navigation tabs",
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        text = "Switch between floating liquid glass and standard tabs",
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
                                    val checked = prefs.navBarStyle == style
                                    val shapes = if (index == 0) {
                                        ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    } else {
                                        ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    }
                                    ToggleButton(
                                        checked = checked,
                                        onCheckedChange = { viewModel.update { it.copy(navBarStyle = style) } },
                                        shapes = shapes,
                                        colors = ToggleButtonDefaults.toggleButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            checkedContainerColor = MaterialTheme.colorScheme.primary,
                                            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = when (style) {
                                                NavBarStyle.LIQUID_GLASS -> "Liquid Glass"
                                                NavBarStyle.NORMAL -> "Normal"
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val showDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    if (showDynamic) {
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
                // 2. Maps & Live Places
                // =============================================================
                SettingsSection(title = stringResource(R.string.settings_maps)) {
                    ExpressiveValueRow(
                        icon = Icons.Filled.Layers,
                        title = "Mapbox & Studio",
                        value = if (prefs.mapboxAccessToken.isNotBlank()) "Connected · configure styles" else "Connect a public access token",
                        shape = GroupedItemShapes.Top,
                        onClick = { showMapboxSetup = true },
                    )
                    ExpressiveValueRow(
                        icon = Icons.Filled.Map,
                        title = stringResource(R.string.setting_default_provider),
                        value = providerName(prefs.mapProvider),
                        supportingExtra = providerRequirement(prefs.mapProvider),
                        shape = GroupedItemShapes.Top,
                        onClick = { dialog = SettingsDialog.PROVIDER },
                    )

                    ExpressiveValueRow(
                        icon = Icons.Filled.Layers,
                        title = stringResource(R.string.setting_default_basemap),
                        value = state.selectedBasemap?.name ?: "Default",
                        shape = GroupedItemShapes.Middle,
                        onClick = { dialog = SettingsDialog.BASEMAP },
                    )

                    ExpressiveSwitchRow(
                        icon = Icons.Filled.Storefront,
                        title = stringResource(R.string.setting_show_map_places),
                        subtitle = stringResource(R.string.setting_show_map_places_desc),
                        checked = prefs.showMapPlaces,
                        shape = GroupedItemShapes.Middle,
                        onCheckedChange = { v -> viewModel.update { it.copy(showMapPlaces = v) } },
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
                // 3. Routes Styling & Import (with Connected ToggleButtons)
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

                    // Inline Expressive Width Selector
                    Surface(
                        shape = GroupedItemShapes.Middle,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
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
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        ),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(lineWidthLabel(w), maxLines = 1)
                                    }
                                }
                            }
                        }
                    }

                    // Inline Expressive Line Style Selector
                    Surface(
                        shape = GroupedItemShapes.Bottom,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Filled.LineStyle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(stringResource(R.string.setting_line_style), style = MaterialTheme.typography.titleSmall)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                            ) {
                                val styles = RouteLineStyle.entries
                                styles.forEachIndexed { idx, s ->
                                    val shapes = if (idx == 0) {
                                        ButtonGroupDefaults.connectedLeadingButtonShapes()
                                    } else {
                                        ButtonGroupDefaults.connectedTrailingButtonShapes()
                                    }
                                    ToggleButton(
                                        checked = prefs.routeLineStyle == s,
                                        onCheckedChange = { viewModel.update { it.copy(routeLineStyle = s) } },
                                        shapes = shapes,
                                        colors = ToggleButtonDefaults.toggleButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        ),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(lineStyleLabel(s), maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }

                // =============================================================
                // 4. Backup & Local Storage
                // =============================================================
                SettingsSection(title = stringResource(R.string.settings_storage)) {
                    Surface(
                        shape = GroupedItemShapes.Top,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showBackupRestore = true },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                IconBadge(
                                    Icons.Filled.Backup,
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.onPrimary,
                                )
                                Column {
                                    Text(
                                        text = "Backup & Restore",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Text(
                                        text = "Export or restore saved places and tracks",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                    )
                                }
                            }
                            Icon(
                                Icons.Filled.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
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
                                Text(
                                    stringResource(
                                        R.string.storage_summary,
                                        state.routeCount,
                                        Formatter.formatShortFileSize(context, state.importedBytes),
                                    )
                                )
                            },
                        )
                    }
                }

                // =============================================================
                // 5. About LastTrack Brand Hero Card
                // =============================================================
                SettingsSection(title = stringResource(R.string.settings_about)) {
                    Surface(
                        shape = GroupedItemShapes.Top,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_lasttrack_logo),
                                contentDescription = stringResource(R.string.app_name),
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Text(
                                    text = "Material 3 Expressive · Google Sans Flex",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                            ) {
                                Text(
                                    text = "v$versionName",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }

                    Surface(
                        shape = GroupedItemShapes.Middle,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { dialog = SettingsDialog.PRIVACY },
                    ) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            headlineContent = { Text(stringResource(R.string.about_privacy)) },
                            trailingContent = { Icon(Icons.Filled.ChevronRight, contentDescription = null) },
                        )
                    }

                    Surface(
                        shape = GroupedItemShapes.Bottom,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { dialog = SettingsDialog.LICENSES },
                    ) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            headlineContent = { Text(stringResource(R.string.about_licenses)) },
                            trailingContent = { Icon(Icons.Filled.ChevronRight, contentDescription = null) },
                        )
                    }
                }
            }
        }
    }

    when (dialog) {
        SettingsDialog.PROVIDER -> ChoiceDialog(
            title = stringResource(R.string.setting_default_provider),
            options = MapProviderId.entries.map { it to providerName(it) },
            selected = prefs.mapProvider,
            onSelect = { provider -> viewModel.update { if (it.mapProvider == provider) it else it.copy(mapProvider = provider, basemapId = DEFAULT_BASEMAP_ID) } },
            onDismiss = { dialog = null },
        )
        SettingsDialog.BASEMAP -> ChoiceDialog(
            title = stringResource(R.string.setting_default_basemap),
            options = state.basemaps.map { it.id to it.name },
            selected = state.selectedBasemap?.id ?: "",
            onSelect = { id -> viewModel.update { it.copy(basemapId = id) } },
            onDismiss = { dialog = null },
        )
        SettingsDialog.PRIVACY -> InfoDialog(R.string.about_privacy, R.string.about_privacy_text) { dialog = null }
        SettingsDialog.LICENSES -> InfoDialog(R.string.about_licenses, R.string.about_licenses_text) { dialog = null }
        null -> Unit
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
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = container,
        modifier = Modifier.size(42.dp),
    ) {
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
            trailingContent = { Icon(Icons.Filled.ChevronRight, contentDescription = null) },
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
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    ) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
            supportingContent = subtitle?.let { { Text(it) } },
            trailingContent = {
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
