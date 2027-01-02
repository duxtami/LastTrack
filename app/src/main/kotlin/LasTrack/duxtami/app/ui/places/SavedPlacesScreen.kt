@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)

package LasTrack.duxtami.app.ui.places

import LasTrack.duxtami.app.ui.maps.PlaceSearchManager
import LasTrack.duxtami.app.ui.maps.PlaceSearchResult
import LasTrack.duxtami.app.ui.common.LastTrackSegments
import LasTrack.duxtami.app.R
import LasTrack.duxtami.app.core.model.CoordinateParser
import LasTrack.duxtami.app.core.model.GeoPoint
import LasTrack.duxtami.app.core.model.ListPreviewMode
import LasTrack.duxtami.app.core.model.PlaceCategory
import LasTrack.duxtami.app.core.model.SavedPlace
import LasTrack.duxtami.app.core.parser.GeoMath
import LasTrack.duxtami.app.theme.GroupedItemShapes
import LasTrack.duxtami.app.ui.common.AsyncLocalThumbnail
import LasTrack.duxtami.app.ui.common.GoogleMapsLauncher
import LasTrack.duxtami.app.ui.common.MiniPlaceMapPreview
import LasTrack.duxtami.app.ui.common.decodeSampledBitmap
import LasTrack.duxtami.app.ui.glass.LocalIsGlassNavBar
import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import LasTrack.duxtami.app.ui.glass.LastWaveIcon as Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SavedPlacesScreen(
    onOpenOnMap: (lat: Double, lon: Double, name: String) -> Unit,
    sharedPlaceInput: String? = null,
    sharedPlaceRequestId: Long = 0L,
    onConsumeSharedPlace: () -> Unit = {},
    viewModel: SavedPlacesViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isGlassNav = LocalIsGlassNavBar.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var editingPlace by remember { mutableStateOf<SavedPlace?>(null) }
    var viewingPhoto by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showActionChoiceSheet by rememberSaveable { mutableStateOf(false) }
    var showManageChipsSheet by rememberSaveable { mutableStateOf(false) }
    var searchActive by rememberSaveable { mutableStateOf(false) }
    var actionPlace by remember { mutableStateOf<SavedPlace?>(null) }
    var placeToDelete by remember { mutableStateOf<SavedPlace?>(null) }

    var sharedImport by rememberSaveable { mutableStateOf(false) }
    var initialCoords by rememberSaveable { mutableStateOf<String?>(null) }
    var initialName by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingLocationCallback by remember { mutableStateOf<((Double, Double) -> Unit)?>(null) }

    BackHandler(enabled = searchActive) {
        viewModel.setSearchQuery("")
        searchActive = false
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val callback = pendingLocationCallback
        pendingLocationCallback = null
        if (granted) {
            if (callback != null) {
                fetchAndSetCurrentLocation(context, callback)
            } else {
                fetchAndSetCurrentLocation(context) { lat, lon ->
                    initialCoords = "$lat, $lon"
                    initialName = "My Location (${SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())})"
                    showAddDialog = true
                }
            }
        } else {
            Toast.makeText(context, "Location permission denied. Enter coordinates manually or enable it in Settings.", Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(sharedPlaceRequestId, sharedPlaceInput) {
        if (!sharedPlaceInput.isNullOrBlank()) {
            sharedImport = true
            viewModel.setFilter(null)
            viewModel.setSearchQuery("")
            initialCoords = sharedPlaceInput
            initialName = ""
            showAddDialog = true
            onConsumeSharedPlace()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = {
                    if (searchActive) {
                        OutlinedTextField(
                            value = state.searchQuery,
                            onValueChange = viewModel::setSearchQuery,
                            placeholder = { Text(stringResource(R.string.search_places_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            trailingIcon = {
                                IconButton(onClick = {
                                    viewModel.setSearchQuery("")
                                    searchActive = false
                                }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Close search")
                                }
                            },
                        )
                    } else {
                        Text(stringResource(R.string.nav_saved_places), fontWeight = FontWeight.SemiBold)
                    }
                },
                actions = {
                    if (!searchActive) {
                        IconButton(onClick = { searchActive = true }) {
                            Icon(Icons.Filled.Search, contentDescription = "Search")
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showActionChoiceSheet = true },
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
                Icon(Icons.Filled.Add, contentDescription = "Add Place")
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // Text-only Category, "On Map", Custom Label Filter Chips + Edit Pencil Button at the end
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val labels = listOf(stringResource(R.string.all_categories), "On Map") +
                    state.availableCategories.map { it.displayName } + state.availableCustomLabels
                val filters = listOf(null, FILTER_ON_MAP) +
                    state.availableCategories.map { it.name } + state.availableCustomLabels
                val selected = filters.indexOfFirst { it.equals(state.selectedFilter, ignoreCase = true) }
                    .takeIf { it >= 0 } ?: labels.indexOf(state.selectedFilter.orEmpty())
                LastTrackSegments(
                    labels = labels,
                    selected = selected,
                    modifier = Modifier.weight(1f),
                ) { index ->
                    viewModel.setFilter(if (index == selected) null else filters[index])
                }
                // Pencil button pinned on the right to manage / add / remove filter chips
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(40.dp),
                ) {
                    IconButton(
                        onClick = { showManageChipsSheet = true },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = "Edit filter chips",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Places Segmented List (weight(1f) + generous bottom padding ensures smooth scrolling under Liquid Glass!)
            if (state.filteredPlaces.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            modifier = Modifier.size(72.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Place, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Text(
                            text = if (state.searchQuery.isNotBlank() || state.selectedFilter != null) {
                                stringResource(R.string.no_matching_places)
                            } else {
                                stringResource(R.string.no_saved_places)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = stringResource(R.string.add_coordinates_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.widthIn(max = 380.dp),
                        )
                        Button(
                            onClick = { showActionChoiceSheet = true },
                            modifier = Modifier.padding(top = 8.dp),
                        ) {
                            Text(stringResource(R.string.add_place_button))
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 6.dp,
                        bottom = (if (isGlassNav) 168.dp else 96.dp) + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                    ),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    itemsIndexed(state.filteredPlaces, key = { _, it -> it.id }) { idx, place ->
                        Surface(
                            shape = GroupedItemShapes.forIndex(idx, state.filteredPlaces.size),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            SavedPlaceRow(
                                place = place,
                                previewMode = state.previewMode,
                                currentLocation = state.currentLocation,
                                onOpenOnMap = { onOpenOnMap(place.latitude, place.longitude, place.name) },
                                onOpenActions = { actionPlace = place },
                                onViewImage = { path -> viewingPhoto = path to place.name },
                            )
                        }
                    }
                }
            }
        }
    }

    // --- Manage Filter Chips Sheet ---
    if (showManageChipsSheet) {
        ManageChipsBottomSheet(
            hiddenCategories = state.hiddenCategories,
            customChips = state.availableCustomLabels,
            previewMode = state.previewMode,
            onToggleCategory = viewModel::toggleCategoryHidden,
            onAddCustomChip = viewModel::addCustomLabel,
            onRemoveCustomChip = viewModel::removeCustomLabel,
            onChangePreviewMode = viewModel::setPreviewMode,
            onDismiss = { showManageChipsSheet = false },
        )
    }

    // --- Add Choice Sheet ---
    if (showActionChoiceSheet) {
        ModalBottomSheet(
            onDismissRequest = { showActionChoiceSheet = false },
            sheetState = rememberModalBottomSheetState(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Add to Places",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 6.dp),
                )

                Surface(
                    shape = GroupedItemShapes.Top,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showActionChoiceSheet = false
                            val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            if (fine || coarse) {
                                fetchAndSetCurrentLocation(context) { lat, lon ->
                                    initialCoords = "$lat, $lon"
                                    initialName = "Current Location (${SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())})"
                                    showAddDialog = true
                                }
                            } else {
                                permissionLauncher.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                )
                            }
                        },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = {
                            Icon(Icons.Filled.MyLocation, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        },
                        headlineContent = { Text("Add Current Location", fontWeight = FontWeight.Bold) },
                        supportingContent = { Text("Save current GPS spot with icon, photo & note") },
                    )
                }

                Surface(
                    shape = GroupedItemShapes.Bottom,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showActionChoiceSheet = false
                            initialCoords = null
                            initialName = null
                            showAddDialog = true
                        },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = {
                            Icon(Icons.Filled.EditLocationAlt, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        },
                        headlineContent = { Text("Add Coordinates / Maps Link", fontWeight = FontWeight.Bold) },
                        supportingContent = { Text("Paste Google Maps URL, DMS, or lat/lon") },
                    )
                }
            }
        }
    }

    // --- Add Place Sheet ---
    if (showAddDialog) {
        PlaceFormBottomSheet(
            title = stringResource(R.string.add_saved_place_title),
            submitLabel = stringResource(R.string.save_location_button),
            initialCoords = initialCoords,
            initialName = initialName,
            initialCategory = if (sharedImport) PlaceCategory.FAVORITE else PlaceCategory.PARKING,
            initialCustomLabel = null,
            initialDesc = "",
            initialImageUri = null,
            initialIconKey = null,
            availableCategories = state.availableCategories,
            availableCustomLabels = state.availableCustomLabels,
            onDismiss = {
                showAddDialog = false
                sharedImport = false
                initialCoords = null
                initialName = null
            },
            onRequestLocation = { onLocationReady ->
                val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (fine || coarse) {
                    fetchAndSetCurrentLocation(context, onLocationReady)
                } else {
                    pendingLocationCallback = onLocationReady
                    permissionLauncher.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                    )
                }
            },
            onAddCustomLabel = viewModel::addCustomLabel,
            onSubmit = { name, coords, category, customLabel, desc, imgUri, _, iconKey, iconColor, onDone ->
                scope.launch {
                    val ok = try {
                        viewModel.addPlaceAsync(name, coords, category, customLabel, desc, imgUri, iconKey, iconColor)
                    } finally {
                        onDone()
                    }
                    if (ok) {
                        viewModel.setFilter(null)
                        viewModel.setSearchQuery("")
                        Toast.makeText(context, R.string.place_saved_success, Toast.LENGTH_SHORT).show()
                        showAddDialog = false
                        sharedImport = false
                        initialCoords = null
                        initialName = null
                    } else {
                        Toast.makeText(context, R.string.invalid_coordinates_error, Toast.LENGTH_LONG).show()
                    }
                }
            },
        )
    }

    // --- Edit Place Sheet (Organized Segmented Design!) ---
    editingPlace?.let { place ->
        PlaceFormBottomSheet(
            title = "Edit Place",
            submitLabel = "Save Changes",
            initialCoords = "${place.latitude}, ${place.longitude}",
            initialName = place.name,
            initialCategory = place.category,
            initialCustomLabel = place.customLabel,
            initialDesc = (place.description ?: place.reminderNote).orEmpty(),
            initialImageUri = place.imagePath,
            initialIconKey = place.iconKey,
            initialIconColor = place.iconColor,
            availableCategories = state.availableCategories,
            availableCustomLabels = state.availableCustomLabels,
            onDismiss = { editingPlace = null },
            onRequestLocation = { onLocationReady ->
                val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (fine || coarse) {
                    fetchAndSetCurrentLocation(context, onLocationReady)
                } else {
                    pendingLocationCallback = onLocationReady
                    permissionLauncher.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                    )
                }
            },
            onAddCustomLabel = viewModel::addCustomLabel,
            onSubmit = { name, coords, category, customLabel, desc, imgUri, removeImg, iconKey, iconColor, onDone ->
                scope.launch {
                    val ok = try {
                        viewModel.updatePlaceAsync(
                            id = place.id,
                            name = name,
                            rawCoordinates = coords,
                            category = category,
                            customLabel = customLabel,
                            description = desc,
                            imageUri = imgUri,
                            removeImage = removeImg,
                            iconKey = iconKey,
                            iconColor = iconColor,
                        )
                    } finally {
                        onDone()
                    }
                    if (ok) {
                        Toast.makeText(context, "Place updated successfully", Toast.LENGTH_SHORT).show()
                        editingPlace = null
                    } else {
                        Toast.makeText(context, R.string.invalid_coordinates_error, Toast.LENGTH_LONG).show()
                    }
                }
            },
        )
    }

    // --- Long Press / More Action Sheet ---
    actionPlace?.let { currentActionPlace ->
        val livePlace = state.places.firstOrNull { it.id == currentActionPlace.id } ?: currentActionPlace
        PlaceActionBottomSheet(
            place = livePlace,
            onDismiss = { actionPlace = null },
            onToggleShowOnMap = { show -> viewModel.setShowOnMap(livePlace.id, show) },
            onOpenOnMap = {
                actionPlace = null
                onOpenOnMap(livePlace.latitude, livePlace.longitude, livePlace.name)
            },
            onOpenGoogleMaps = {
                actionPlace = null
                GoogleMapsLauncher.openCoordinates(context, livePlace.latitude, livePlace.longitude, livePlace.name)
            },
            onEdit = {
                editingPlace = livePlace
                actionPlace = null
            },
            onDelete = {
                placeToDelete = livePlace
                actionPlace = null
            },
            onCopyCoordinates = {
                val coordsText = String.format(Locale.US, "%.5f, %.5f", livePlace.latitude, livePlace.longitude)
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Coordinates", coordsText))
                Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
            },
            onShare = {
                val coordsText = String.format(Locale.US, "%.5f, %.5f", livePlace.latitude, livePlace.longitude)
                val shareText = "${livePlace.name}\n$coordsText\nhttps://maps.google.com/?q=${livePlace.latitude},${livePlace.longitude}"
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    putExtra(Intent.EXTRA_TEXT, shareText)
                    type = "text/plain"
                }
                runCatching {
                    context.startActivity(Intent.createChooser(sendIntent, "Share Location"))
                }.onFailure {
                    Toast.makeText(context, "No app available to share location", Toast.LENGTH_SHORT).show()
                }
            },
            onViewPhoto = livePlace.imagePath?.let { imgPath ->
                {
                    actionPlace = null
                    viewingPhoto = imgPath to livePlace.name
                }
            },
        )
    }

    placeToDelete?.let { place ->
        AlertDialog(
            onDismissRequest = { placeToDelete = null },
            title = { Text("Delete Place") },
            text = { Text("Are you sure you want to delete \"${place.name}\"?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePlace(place.id)
                        placeToDelete = null
                        Toast.makeText(context, "Place deleted", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { placeToDelete = null }) { Text("Cancel") }
            },
        )
    }

    viewingPhoto?.let { (imagePath, title) ->
        PhotoViewerDialog(imagePath = imagePath, title = title, onDismiss = { viewingPhoto = null })
    }
}

@SuppressLint("MissingPermission")
private fun fetchAndSetCurrentLocation(context: Context, onLocation: (Double, Double) -> Unit) {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
    try {
        val lastGps = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        val lastNet = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        val best = lastGps ?: lastNet
        if (best != null) {
            onLocation(best.latitude, best.longitude)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val provider = when {
                runCatching { lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) }.getOrDefault(false) -> LocationManager.FUSED_PROVIDER
                runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) -> LocationManager.GPS_PROVIDER
                else -> LocationManager.NETWORK_PROVIDER
            }
            Toast.makeText(context, "Acquiring GPS fix…", Toast.LENGTH_SHORT).show()
            lm.getCurrentLocation(provider, CancellationSignal(), ContextCompat.getMainExecutor(context)) { loc ->
                if (loc != null) {
                    onLocation(loc.latitude, loc.longitude)
                } else {
                    Toast.makeText(context, "Couldn’t get a GPS fix. Try moving outdoors or enter coordinates manually.", Toast.LENGTH_LONG).show()
                }
            }
        } else {
            Toast.makeText(context, "Acquiring GPS fix… please try again in a moment", Toast.LENGTH_SHORT).show()
        }
    } catch (_: SecurityException) {
        Toast.makeText(context, "Location permission is required to read current GPS.", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Clean segmented Place row:
 * - Left thumbnail: Custom Photo (if added) OR Mini Map View centered on the place
 * - Clean middle column: Title, Category · Distance, optional note
 * - NO coordinates and NO eye button anywhere on the card!
 */
@Composable
fun SavedPlaceRow(
    place: SavedPlace,
    previewMode: ListPreviewMode,
    currentLocation: GeoPoint?,
    onOpenOnMap: () -> Unit,
    onOpenActions: () -> Unit,
    onViewImage: (path: String) -> Unit,
) {
    val distanceMeters = remember(place.latitude, place.longitude, currentLocation) {
        currentLocation?.let { cur ->
            GeoMath.haversineMeters(cur.latitude, cur.longitude, place.latitude, place.longitude)
        }
    }
    val pinColor = place.iconColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    val imgPath = place.imagePath?.takeIf { it.isNotBlank() }
    val showPhoto = imgPath != null && previewMode == ListPreviewMode.CUSTOM_IMAGE

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onOpenOnMap,
                onLongClick = onOpenActions,
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Left-side Thumbnail: Custom photo OR Mini Map View
        if (showPhoto && imgPath != null) {
            AsyncLocalThumbnail(
                imagePath = imgPath,
                contentDescription = place.name,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onViewImage(imgPath) },
            )
        } else {
            MiniPlaceMapPreview(
                latitude = place.latitude,
                longitude = place.longitude,
                pinColor = pinColor,
                modifier = Modifier.size(72.dp),
            )
        }

        // Right content: strictly clean (no coordinates, no eye icon!)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = place.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            val metaParts = buildList {
                add(place.displayCategory)
                distanceMeters?.let { d ->
                    val distFormatted = if (d < 1000) "${d.roundToInt()} m" else String.format(Locale.US, "%.1f km", d / 1000.0)
                    add(distFormatted)
                }
            }
            Text(
                text = metaParts.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            (place.reminderNote ?: place.description)?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        IconButton(
            onClick = onOpenActions,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                Icons.Filled.MoreVert,
                contentDescription = "Place options",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Sheet triggered by the edit pencil icon at the end of the Places chips bar.
 * Lets users hide/restore default chips, add/remove custom chips, and switch left-side preview mode.
 */
@Composable
private fun ManageChipsBottomSheet(
    hiddenCategories: Set<String>,
    customChips: List<String>,
    previewMode: ListPreviewMode,
    onToggleCategory: (PlaceCategory) -> Unit,
    onAddCustomChip: (String) -> Unit,
    onRemoveCustomChip: (String) -> Unit,
    onChangePreviewMode: (ListPreviewMode) -> Unit,
    onDismiss: () -> Unit,
) {
    var newChipInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Customize Chips & View",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            // Segmented Preview Mode Selector
            Surface(
                shape = GroupedItemShapes.Single,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Place Thumbnail Style", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    ) {
                        ListPreviewMode.entries.forEachIndexed { idx, mode ->
                            val shapes = if (idx == 0) {
                                ButtonGroupDefaults.connectedLeadingButtonShapes()
                            } else {
                                ButtonGroupDefaults.connectedTrailingButtonShapes()
                            }
                            ToggleButton(
                                checked = previewMode == mode,
                                onCheckedChange = { onChangePreviewMode(mode) },
                                shapes = shapes,
                                colors = ToggleButtonDefaults.toggleButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    checkedContainerColor = MaterialTheme.colorScheme.primary,
                                    checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(if (mode == ListPreviewMode.CUSTOM_IMAGE) "Photo / Map" else "Mini Map", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Add New Custom Chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = newChipInput,
                    onValueChange = { newChipInput = it },
                    placeholder = { Text("New chip (e.g. Gym, Spot)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val trimmed = newChipInput.trim()
                        if (trimmed.isNotBlank()) {
                            onAddCustomChip(trimmed)
                            newChipInput = ""
                        }
                    },
                    enabled = newChipInput.isNotBlank(),
                ) {
                    Text("Add")
                }
            }

            if (customChips.isNotEmpty()) {
                Text("Your Custom Chips", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    customChips.forEachIndexed { idx, chip ->
                        Surface(
                            shape = GroupedItemShapes.forIndex(idx, customChips.size),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(chip, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                IconButton(onClick = { onRemoveCustomChip(chip) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Remove $chip", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }

            Text("Default Category Chips", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                PlaceCategory.entries.forEachIndexed { idx, cat ->
                    val visible = cat.name !in hiddenCategories
                    Surface(
                        shape = GroupedItemShapes.forIndex(idx, PlaceCategory.entries.size),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(GroupedItemShapes.forIndex(idx, PlaceCategory.entries.size))
                            .toggleable(
                                value = visible,
                                role = Role.Switch,
                                onValueChange = { onToggleCategory(cat) },
                            ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(cat.displayName, style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = visible,
                                onCheckedChange = null,
                                thumbContent = {
                                    Icon(
                                        if (visible) Icons.Filled.Check else Icons.Filled.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaceActionBottomSheet(
    place: SavedPlace,
    onDismiss: () -> Unit,
    onToggleShowOnMap: (Boolean) -> Unit,
    onOpenOnMap: () -> Unit,
    onOpenGoogleMaps: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCopyCoordinates: () -> Unit,
    onShare: () -> Unit,
    onViewPhoto: (() -> Unit)? = null,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    MiniPlaceMapPreview(
                        latitude = place.latitude,
                        longitude = place.longitude,
                        pinColor = place.iconColor?.let { Color(it) } ?: MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            place.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            place.displayCategory,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            Surface(
                shape = GroupedItemShapes.Single,
                color = if (place.showOnMap) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(GroupedItemShapes.Single)
                    .toggleable(
                        value = place.showOnMap,
                        role = Role.Switch,
                        onValueChange = onToggleShowOnMap,
                    ),
            ) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = {
                        Icon(
                            if (place.showOnMap) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            contentDescription = null,
                            tint = if (place.showOnMap) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    headlineContent = { Text("Show on Map", fontWeight = FontWeight.SemiBold) },
                    supportingContent = {
                        Text(if (place.showOnMap) "Visible on the map with your icon" else "Hidden from the map")
                    },
                    trailingContent = {
                        Switch(
                            checked = place.showOnMap,
                            onCheckedChange = null,
                            thumbContent = {
                                Icon(
                                    if (place.showOnMap) Icons.Filled.Check else Icons.Filled.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            },
                        )
                    },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Surface(
                    shape = GroupedItemShapes.Top,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().clickable { onOpenOnMap() },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Filled.Map, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text("Open on Map", fontWeight = FontWeight.SemiBold) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                    )
                }
                if (onViewPhoto != null) {
                    Surface(
                        shape = GroupedItemShapes.Middle,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth().clickable { onViewPhoto() },
                    ) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            leadingContent = { Icon(Icons.Filled.Photo, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            headlineContent = { Text("View Photo", fontWeight = FontWeight.SemiBold) },
                            trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                        )
                    }
                }
                Surface(
                    shape = GroupedItemShapes.Middle,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().clickable { onEdit() },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Filled.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                        headlineContent = { Text("Edit Place", fontWeight = FontWeight.SemiBold) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                    )
                }
                Surface(
                    shape = GroupedItemShapes.Middle,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().clickable { onOpenGoogleMaps() },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Filled.MyLocation, contentDescription = null, tint = MaterialTheme.colorScheme.secondary) },
                        headlineContent = { Text("Navigate in Google Maps", fontWeight = FontWeight.SemiBold) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                    )
                }
                Surface(
                    shape = GroupedItemShapes.Middle,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().clickable { onDismiss(); onCopyCoordinates() },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = MaterialTheme.colorScheme.secondary) },
                        headlineContent = { Text("Copy Coordinates", fontWeight = FontWeight.SemiBold) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                    )
                }
                Surface(
                    shape = GroupedItemShapes.Middle,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().clickable { onDismiss(); onShare() },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Filled.Share, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
                        headlineContent = { Text("Share Location", fontWeight = FontWeight.SemiBold) },
                        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                    )
                }
                Surface(
                    shape = GroupedItemShapes.Bottom,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth().clickable { onDelete() },
                ) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        headlineContent = { Text("Delete Place", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error) },
                    )
                }
            }
        }
    }
}

@Composable
fun PhotoViewerDialog(
    imagePath: String,
    title: String,
    onDismiss: () -> Unit,
) {
    var isLoading by remember(imagePath) { mutableStateOf(true) }
    val bitmap by produceState<Bitmap?>(initialValue = null, imagePath) {
        isLoading = true
        try {
            value = decodeSampledBitmap(imagePath, reqSizePx = 1280)
        } finally {
            isLoading = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }

            val bmp = bitmap
            when {
                bmp != null -> {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 64.dp),
                    )
                }
                isLoading -> {
                    CircularProgressIndicator(color = Color.White)
                }
                else -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Icon(
                            Icons.Filled.Photo,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(48.dp),
                        )
                        Text(
                            "Photo unavailable or file was moved",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clean, organized, segmented Place Form Bottom Sheet (Add / Edit Place).
 * Groups controls into 3 clean segmented tabs: Details | Category | Style & Photo
 */
@Composable
fun PlaceFormBottomSheet(
    title: String,
    submitLabel: String,
    initialCoords: String? = null,
    initialName: String? = null,
    initialCategory: PlaceCategory = PlaceCategory.PARKING,
    initialCustomLabel: String? = null,
    initialDesc: String = "",
    initialImageUri: String? = null,
    initialIconKey: String? = null,
    initialIconColor: Int? = null,
    availableCategories: List<PlaceCategory> = PlaceCategory.entries,
    availableCustomLabels: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onRequestLocation: ((latitude: Double, longitude: Double) -> Unit) -> Unit,
    onAddCustomLabel: (String) -> Unit,
    onSubmit: (
        name: String,
        coords: String,
        category: PlaceCategory,
        customLabel: String?,
        desc: String?,
        imgUri: String?,
        removeImage: Boolean,
        iconKey: String?,
        iconColor: Int?,
        onDone: () -> Unit,
    ) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeSection by rememberSaveable(initialCoords) { mutableIntStateOf(0) }
    var name by rememberSaveable(initialCoords, initialName) { mutableStateOf(initialName.orEmpty()) }
    var coordinatesInput by rememberSaveable(initialCoords) { mutableStateOf(initialCoords.orEmpty()) }
    var selectedCategory by rememberSaveable(initialCoords, initialCategory) { mutableStateOf(initialCategory) }
    var customLabelInput by rememberSaveable { mutableStateOf(initialCustomLabel.orEmpty()) }
    var isCustomSelected by rememberSaveable { mutableStateOf(!initialCustomLabel.isNullOrBlank()) }
    var selectedIconKey by rememberSaveable { mutableStateOf(initialIconKey) }
    var selectedIconColor by rememberSaveable { mutableStateOf(initialIconColor) }
    var description by rememberSaveable { mutableStateOf(initialDesc) }
    var selectedImageUri by rememberSaveable { mutableStateOf(initialImageUri) }
    var removeExistingImage by rememberSaveable { mutableStateOf(false) }
    var isResolvingUrl by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var pendingQuery by rememberSaveable(initialCoords) { mutableStateOf<String?>(null) }
    var matches by remember(initialCoords) { mutableStateOf(emptyList<PlaceSearchResult>()) }
    var showCreateLabelDialog by rememberSaveable { mutableStateOf(false) }
    var newLabelInput by rememberSaveable { mutableStateOf("") }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            selectedImageUri = uri.toString()
            removeExistingImage = false
        }
    }

    LaunchedEffect(initialCoords) {
        val raw = initialCoords?.trim().orEmpty()
        if (raw.isNotEmpty() && (raw.contains("://") || CoordinateParser.parse(raw) == null)) {
            isResolvingUrl = true
            try {
                var query: String? = null
                val parsed = runCatching { CoordinateParser.resolveAndParse(raw) { query = it } }.getOrNull()
                    ?: CoordinateParser.parse(raw)
                if (coordinatesInput.trim() == raw && parsed != null) {
                    coordinatesInput = "${parsed.latitude}, ${parsed.longitude}"
                    if (name.isBlank()) name = parsed.suggestedName.orEmpty()
                } else if (coordinatesInput.trim() == raw && query != null) {
                    pendingQuery = query
                    coordinatesInput = ""
                    if (name.isBlank()) name = query.orEmpty().substringBefore(',').trim()
                } else if (coordinatesInput.trim() == raw && parsed == null) {
                    val textHint = raw
                        .replace(Regex("""https?://\S+""", RegexOption.IGNORE_CASE), " ")
                        .replace(Regex("""shared via google maps""", RegexOption.IGNORE_CASE), " ")
                        .trim()
                    if (textHint.length >= 2) {
                        pendingQuery = textHint
                        coordinatesInput = ""
                        if (name.isBlank()) name = textHint.substringBefore('\n').trim().take(80)
                    } else {
                        Toast.makeText(context, "Couldn’t identify one pin. Check your connection or paste coordinates.", Toast.LENGTH_LONG).show()
                    }
                }
            } finally {
                isResolvingUrl = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            // Segmented Section Selector
            val sections = listOf("Details", "Category", "Style & Photo")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                sections.forEachIndexed { idx, label ->
                    val shapes = when (idx) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        sections.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    }
                    ToggleButton(
                        checked = activeSection == idx,
                        onCheckedChange = { activeSection = idx },
                        shapes = shapes,
                        colors = ToggleButtonDefaults.toggleButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            checkedContainerColor = MaterialTheme.colorScheme.primary,
                            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (activeSection) {
                    0 -> {
                        Surface(
                            shape = GroupedItemShapes.Top,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedTextField(
                                    value = name,
                                    onValueChange = { name = it },
                                    label = { Text(stringResource(R.string.place_name_label)) },
                                    placeholder = { Text("e.g. Connaught Place, My Bike") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                pendingQuery?.let { query ->
                                    Text("This link contains an address without a pin. Confirm a search result or enter coordinates.",
                                        style = MaterialTheme.typography.bodyMedium)
                                    OutlinedTextField(value = query, onValueChange = {
                                        pendingQuery = it
                                        matches = emptyList()
                                    }, label = { Text("Place or address") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedButton(enabled = !isResolvingUrl && query.isNotBlank(), onClick = {
                                        scope.launch {
                                            isResolvingUrl = true
                                            val results = PlaceSearchManager.search(query).filter {
                                                it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0
                                            }
                                            isResolvingUrl = false
                                            if (pendingQuery == query) {
                                                matches = results
                                                if (results.isEmpty()) Toast.makeText(context,
                                                    "No matches. Check your connection or try a shorter address.",
                                                    Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }) { Text("Search for matching places") }
                                    matches.forEach { match ->
                                        Surface(onClick = {
                                            coordinatesInput = "%s, %s".format(Locale.US, match.latitude, match.longitude)
                                            name = match.title
                                            pendingQuery = null
                                        }, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(),
                                            color = MaterialTheme.colorScheme.secondaryContainer) {
                                            Column(Modifier.padding(12.dp)) {
                                                Text(match.title, fontWeight = FontWeight.Bold)
                                                Text(match.subtitle, style = MaterialTheme.typography.bodySmall)
                                                Text("%.5f, %.5f".format(Locale.US, match.latitude, match.longitude),
                                                    style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = coordinatesInput,
                                    onValueChange = { coordinatesInput = it },
                                    label = {
                                        Text(if (isResolvingUrl) "Resolving link…" else stringResource(R.string.coordinates_or_link_label))
                                    },
                                    placeholder = { Text("28.6139, 77.2090 or Maps URL") },
                                    trailingIcon = {
                                        IconButton(
                                            enabled = !isResolvingUrl,
                                            onClick = {
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                val clip = clipboard.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
                                                if (!clip.isNullOrBlank()) {
                                                    coordinatesInput = clip
                                                    scope.launch {
                                                        isResolvingUrl = true
                                                        var query: String? = null
                                                        val parsed = CoordinateParser.resolveAndParse(clip) { query = it }
                                                        isResolvingUrl = false
                                                        if (coordinatesInput.trim() == clip) {
                                                            if (parsed != null) {
                                                                coordinatesInput = "${parsed.latitude}, ${parsed.longitude}"
                                                                if (name.isBlank() && !parsed.suggestedName.isNullOrBlank()) {
                                                                    name = parsed.suggestedName.orEmpty()
                                                                }
                                                            } else if (query != null) {
                                                                pendingQuery = query
                                                                coordinatesInput = ""
                                                                if (name.isBlank()) name = query.orEmpty().substringBefore(',').trim()
                                                            } else {
                                                                Toast.makeText(context, "Couldn’t find coordinates in the pasted text.", Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                        ) {
                                            Icon(Icons.Filled.ContentPaste, contentDescription = "Paste")
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                FilledTonalButton(
                                    onClick = {
                                        onRequestLocation { lat, lon ->
                                            coordinatesInput = "$lat, $lon"
                                            if (name.isBlank()) {
                                                name = "Current Location (${SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())})"
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(8.dp))
                                    Text("Use Current GPS Location")
                                }
                            }
                        }

                        Surface(
                            shape = GroupedItemShapes.Bottom,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            OutlinedTextField(
                                value = description,
                                onValueChange = { description = it },
                                label = { Text(stringResource(R.string.description_reminder_label)) },
                                placeholder = { Text("e.g. Parked near pillar B4, floor 2") },
                                minLines = 3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                            )
                        }
                    }

                    1 -> {
                        Surface(
                            shape = GroupedItemShapes.Single,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("Choose Category", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    TextButton(onClick = { showCreateLabelDialog = true }) {
                                        Text("+ New Label")
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    availableCategories.forEach { cat ->
                                        FilterChip(
                                            selected = !isCustomSelected && selectedCategory == cat,
                                            onClick = {
                                                selectedCategory = cat
                                                isCustomSelected = false
                                                customLabelInput = ""
                                            },
                                            shape = CircleShape,
                                            label = { Text(cat.displayName) },
                                        )
                                    }
                                    availableCustomLabels.forEach { customLbl ->
                                        FilterChip(
                                            selected = isCustomSelected && customLabelInput.equals(customLbl, ignoreCase = true),
                                            onClick = {
                                                selectedCategory = PlaceCategory.CUSTOM
                                                isCustomSelected = true
                                                customLabelInput = customLbl
                                            },
                                            shape = CircleShape,
                                            label = { Text(customLbl) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        Surface(
                            shape = GroupedItemShapes.Top,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text("Map Icon", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    PlaceIcons.allIcons.forEach { item ->
                                        val isSelected = selectedIconKey == item.key
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clickable { selectedIconKey = if (isSelected) null else item.key },
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    item.icon,
                                                    contentDescription = item.label,
                                                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                                Text("Icon Color", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    val colorOptions = listOf<Pair<Int?, String>>(
                                        null to "Auto color",
                                        0xFF1565C0.toInt() to "Blue",
                                        0xFFD81B60.toInt() to "Pink",
                                        0xFF7E57C2.toInt() to "Purple",
                                        0xFF00897B.toInt() to "Teal",
                                        0xFFEF6C00.toInt() to "Orange",
                                        0xFFE53935.toInt() to "Red",
                                        0xFF43A047.toInt() to "Green",
                                        0xFFFFC107.toInt() to "Amber",
                                    )
                                    colorOptions.forEach { (colorValue, label) ->
                                        val isSelected = selectedIconColor == colorValue
                                        val checkTint = if (colorValue == 0xFFFFC107.toInt()) Color.Black else Color.White
                                        Surface(
                                            onClick = { selectedIconColor = colorValue },
                                            shape = CircleShape,
                                            color = colorValue?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceContainerHigh,
                                            border = if (isSelected) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else null,
                                            modifier = Modifier
                                                .size(40.dp)
                                                .semantics {
                                                    contentDescription = label
                                                    selected = isSelected
                                                },
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                if (colorValue == null) Text("Auto", style = MaterialTheme.typography.labelSmall)
                                                else if (isSelected) Icon(Icons.Filled.Check, contentDescription = null, tint = checkTint)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = GroupedItemShapes.Bottom,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(stringResource(R.string.photo_attachment_label), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                if (selectedImageUri != null && !removeExistingImage) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Filled.Photo, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Text(stringResource(R.string.photo_attached), style = MaterialTheme.typography.bodyMedium)
                                        }
                                        Row {
                                            TextButton(onClick = { imagePicker.launch("image/*") }) { Text("Change") }
                                            IconButton(onClick = { selectedImageUri = null; removeExistingImage = true }) {
                                                Icon(Icons.Filled.Clear, contentDescription = "Remove photo")
                                            }
                                        }
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { imagePicker.launch("image/*") },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null)
                                        Spacer(Modifier.size(8.dp))
                                        Text(stringResource(R.string.import_photo_button))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    if (isSubmitting) return@Button
                    isSubmitting = true
                    val finalCustomLabel = if (isCustomSelected) customLabelInput.trim().ifEmpty { null } else null
                    onSubmit(
                        name,
                        coordinatesInput,
                        selectedCategory,
                        finalCustomLabel,
                        description,
                        selectedImageUri,
                        removeExistingImage,
                        selectedIconKey,
                        selectedIconColor,
                    ) { isSubmitting = false }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isResolvingUrl && !isSubmitting && coordinatesInput.isNotBlank(),
            ) {
                Text(if (isSubmitting) "Saving…" else submitLabel)
            }
        }
    }

    if (showCreateLabelDialog) {
        AlertDialog(
            onDismissRequest = { showCreateLabelDialog = false },
            title = { Text("Create Custom Label") },
            text = {
                OutlinedTextField(
                    value = newLabelInput,
                    onValueChange = { newLabelInput = it },
                    label = { Text("Label Name") },
                    placeholder = { Text("e.g. Gym, Viewpoint") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newLabelInput.trim()
                        if (trimmed.isNotBlank()) {
                            onAddCustomLabel(trimmed)
                            selectedCategory = PlaceCategory.CUSTOM
                            isCustomSelected = true
                            customLabelInput = trimmed
                            showCreateLabelDialog = false
                            newLabelInput = ""
                        }
                    },
                    enabled = newLabelInput.isNotBlank(),
                ) { Text("Add Label") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateLabelDialog = false }) { Text("Cancel") }
            },
        )
    }
}
